/**
 * vite.config.ts
 * ---------------------------------------------------------------------------
 * 工程入口配置。五处关键约定：
 *
 * 1. `@` 别名 → `./src`（tsconfig.json 里同步声明 paths，两边必须一致）。
 * 2. `server.proxy['/api']` → `http://localhost:8080`（真实后端端口）。
 *    mock 中间件注册在 proxy 之前：命中 mock 路由就直接返回，不会转发到 8080。
 * 3. 【D43 硬约束 3】mock 用**动态 import** 且仅 dev 挂载：
 *    `useMock = env.VITE_USE_MOCK === 'true' && mode !== 'production'`（双保险之一），
 *    动态 `await import('vite-plugin-mock')`（双保险之二）。
 *    生产构建时该分支整体不执行，`vite-plugin-mock` 与 `mock/` 都不会进入产物，
 *    因此 `grep -r "A4复印纸" dist/` 应为 0 命中。
 * 4. `prodEnabled: false` + `injectCode: ''`：生产不注入任何 mock 引导代码。
 * 5. 【T-C1 · 按需引入 + 分包】
 *    - `unplugin-vue-components` + 自定义 `elementPlusOnDemandResolver`：
 *      模板里用到哪个 `<el-xxx>` 就引入哪个组件 + 它自己的 css，
 *      不再全量 `import ElementPlus` 与 `element-plus/dist/index.css`
 *      （光这一项就占 367 kB css / 数百 kB js）。
 *    - `unplugin-auto-import` + 同一个 resolver：承担 `ElMessage` 这类
 *      **只在 .ts 里被调用、不出现在模板里**的 API，连同 message 的 css 一起注入
 *      （硬约束 3；产物里 `grep -c 'el-message' dist/assets/*.css` 必须 > 0）。
 *    - 图标改成白名单注册（`src/plugins/icons.ts`），不再全量注册 1000+ 个 SVG。
 *    - `manualChunks`：把 vue 全家桶 / element-plus / 图标 / 业务代码分开，
 *      让首屏主 chunk 只留业务代码，第三方库可长期缓存。
 *    - `chunkSizeWarningLimit` 从骨架期的 1200 **收紧回 600**：
 *      不再靠调大阈值掩盖体积问题，超了就是真的有人在引整包依赖。
 *
 * 配置片段来源：docs/api/mock-guide.md §三（原样落地，未改语义）。
 * ---------------------------------------------------------------------------
 */
import { existsSync, readdirSync, readFileSync } from 'node:fs'
import { join } from 'node:path'
import { defineConfig, loadEnv } from 'vite'
import vue from '@vitejs/plugin-vue'
import AutoImport from 'unplugin-auto-import/vite'
import Components from 'unplugin-vue-components/vite'
import type { ComponentResolver } from 'unplugin-vue-components'
import { fileURLToPath, URL } from 'node:url'

/* ==========================================================================
 * 【T-C1 · 为什么不用官方 ElementPlusResolver】
 *
 * 官方 resolver 把组件解析成 `import { ElButton } from 'element-plus/es'`，
 * 也就是从**桶文件（barrel）** `element-plus/es/index.mjs` 里取。
 * 实测（本次改造第一步的产物）表明：桶文件会绕过 tree-shaking，
 * `element-plus-*.js` 直接 791.68 kB —— 里面躺着 ElTour / ElTable / ElUpload
 * 这些我们根本没用到的组件（`grep -oE "El[A-Z][A-Za-z]{2,}" dist/assets/element-plus-*.js`
 * 能看到 ElTour、ElSplitterPanel、ElTimeSelect 等一长串）。
 *
 * 因此这里自己写一个 resolver：**直接指向组件自己的入口**
 *   `element-plus/es/components/button` → `import { ElButton } from '...'`
 * Rollup 就不再经过桶文件，只打包真正被引用的那十几个组件。
 *
 * 组件名 → 目录名**不是**简单的 kebab-case：
 *   `ElMenuItem` / `ElSubMenu` 在 `components/menu/` 里（没有独立的 menu-item 入口），
 *   `ElFormItem` 在 `form/`、`ElDropdownItem` 在 `dropdown/`、`ElSkeletonItem` 在 `skeleton/`。
 * 硬编码映射表迟早会和版本脱节，所以下面**在配置加载时扫一遍真实产物目录**自动生成映射。
 * ========================================================================== */

const EP_ES_COMPONENTS = fileURLToPath(
  new URL('./node_modules/element-plus/es/components', import.meta.url),
)

/**
 * 扫描 `element-plus/es/components/<dir>/index.mjs` 的具名导出，
 * 得到 { ElButton: 'button', ElMenuItem: 'menu', ElFormItem: 'form', ... }。
 * 只认 `El` 开头且不是 `as default` 的导出名。
 */
function buildElementPlusEntryMap(): Record<string, string> {
  const map: Record<string, string> = {}
  for (const dir of readdirSync(EP_ES_COMPONENTS)) {
    const entry = join(EP_ES_COMPONENTS, dir, 'index.mjs')
    if (!existsSync(entry)) continue // 有些目录只有 style/（如 menu-item），没有组件入口
    const code = readFileSync(entry, 'utf8')
    for (const matched of code.matchAll(/export\s*\{([^}]*)\}/g)) {
      for (const raw of matched[1].split(',')) {
        // `ElButton as default` → 取 as 后的名字（default），再被下面的正则筛掉
        const name = raw.trim().split(/\s+as\s+/).pop()?.trim() ?? ''
        if (/^El[A-Z]/.test(name) && !map[name]) map[name] = dir
      }
    }
  }
  return map
}

const EP_ENTRY_MAP = buildElementPlusEntryMap()

/** Element Plus 按需引入 resolver：组件本体 + 该组件的 css 一起引入 */
function elementPlusOnDemandResolver(): ComponentResolver {
  return {
    type: 'component',
    resolve: (name: string) => {
      if (!/^El[A-Z]/.test(name)) return undefined
      // `ElIcon<Name>` 是 @element-plus/icons-vue 的写法（本项目没用到，保留兼容）
      if (/^ElIcon[A-Z]/.test(name)) {
        return { name: name.slice(6), from: '@element-plus/icons-vue' }
      }
      const dir = EP_ENTRY_MAP[name]
      if (!dir) return undefined // 认不出的名字交回给其它 resolver，不强行解析
      /*
       * 必须写到 `/index`（而不是 `/components/message`）：
       * element-plus 的 exports 是 `"./es/*": { "import": "./es/*.mjs" }`，
       * 不带 /index 会被拼成 `es/components/message.mjs`，文件不存在 → 构建失败。
       */
      return {
        name,
        from: `element-plus/es/components/${dir}/index`,
        sideEffects: [
          // base 里有 EP 自己的 :root { --el-* }，必须带上，否则整套组件失去基础变量
          'element-plus/es/components/base/style/css',
          `element-plus/es/components/${dir}/style/css`,
        ],
      }
    },
  }
}

export default defineConfig(async ({ mode }) => {
  // 第三个参数传 '' → 读取全部 VITE_ 前缀变量（含 VITE_USE_MOCK / VITE_PROXY_TARGET）
  const env = loadEnv(mode, process.cwd(), '')

  // ★ 双保险之一：只有「非生产 且 开关为 true」才启用 mock
  const useMock = env.VITE_USE_MOCK === 'true' && mode !== 'production'

  const plugins = [
    vue(),

    /*
     * 【T-C1】Element Plus 按需引入（组件 + 组件样式）。
     * `dts` 落在 src/types/ 下：tsconfig.json 的 include 只有 `src/**\/*.d.ts`，
     * 生成到项目根目录的话 vue-tsc 看不见，会把 ElMessage 判成未定义（TS2304）。
     */
    AutoImport({
      // 只让自定义 resolver 兜 `El*` 开头的标识符；
      // 不启用 vue / vue-router 预设 —— 业务代码里 ref/computed 一律显式 import，
      // 保持「每个标识符从哪来」在文件头上就能看见（骨架期可读性优先）。
      imports: [],
      resolvers: [elementPlusOnDemandResolver()],
      dts: 'src/types/auto-imports.d.ts',
    }),
    Components({
      resolvers: [elementPlusOnDemandResolver()],
      dts: 'src/types/components.d.ts',
      // 不自动把 src/components 下的 .vue 当全局组件（本工程目前没有该目录）
      dirs: [],
    }),
  ]

  if (useMock) {
    // ★ 双保险之二：动态 import。生产构建时这个分支整体不执行，
    //   vite-plugin-mock 与 mock/ 都不会被打进产物（D43 硬约束 3）
    const { viteMockServe } = await import('vite-plugin-mock')
    plugins.push(
      viteMockServe({
        mockPath: 'mock', // 相对项目根目录，即 easy-stock-web/mock/
        supportTs: true, // mock 用 TypeScript 编写
        localEnabled: true, // dev 生效
        prodEnabled: false, // ★ 生产构建关闭
        injectCode: '', // 不在生产注入任何 mock 引导代码
        logger: true, // 控制台打印命中的 mock 路由，方便排查
      }),
    )
  }

  return {
    plugins,
    resolve: {
      alias: { '@': fileURLToPath(new URL('./src', import.meta.url)) },
    },
    server: {
      port: 5173,
      // mock 中间件注册在 proxy 之前：命中 mock 路由就直接返回，不会转发到 8080
      proxy: {
        '/api': {
          target: env.VITE_PROXY_TARGET || 'http://localhost:8080',
          changeOrigin: true,
        },
      },
    },
    /*
     * preview 默认**不继承 server.proxy**，所以必须显式再写一份，否则 `npm run preview`
     * 下所有 /api 请求会 404。preview 没有 mock 中间件（viteMockServe 只在 dev 生效），
     * 因此它天然是「拿构建产物 + 连真后端」的形态 —— 这正是验收 UI 时想要的环境：
     * 与生产一致的分包产物，加上真实数据。
     */
    preview: {
      port: 4173,
      proxy: {
        '/api': {
          target: env.VITE_PROXY_TARGET || 'http://localhost:8080',
          changeOrigin: true,
        },
      },
    },
    build: {
      // 生产构建默认 sourcemap 关闭：避免产物里出现可读的源码片段
      sourcemap: false,
      /*
       * 【T-C1】骨架期为「先跑通」临时放大到 1200，现在按需引入落地后收紧回 600。
       * 超 600 kB 就会告警 —— 这是**有意的**：答辩要能回答「包为什么这么大」，
       * 靠调阈值把警告藏起来是最差的一种答案。
       */
      chunkSizeWarningLimit: 600,
      rollupOptions: {
        output: {
          /**
           * 分包策略（只切 node_modules，业务代码交给路由级动态 import 自然分片）：
           *   vue-vendor     vue + @vue/* + vue-router + pinia
           *   element-plus   element-plus 组件与样式入口
           *   element-icons  @element-plus/icons-vue（白名单里的那 28 个）
           *   axios          HTTP 客户端
           *   vendor         其余第三方
           * 目的：主 chunk（index-*.js）只剩入口 + 路由 + store，
           *      第三方库独立成长期不变的 chunk，改业务代码不会让缓存全失效。
           */
          manualChunks(id: string): string | undefined {
            const p = id.replace(/\\/g, '/')

            // 只切第三方；业务代码按路由动态 import 已经天然分片
            if (!p.includes('/node_modules/')) return undefined

            // 样式文件交给 Vite 自己的 css 处理，不参与 JS 分包
            if (/\.(css|scss|sass|less|styl)(?:$|\?)/.test(p)) return undefined

            if (p.includes('/node_modules/element-plus/')) return 'element-plus'
            if (p.includes('/node_modules/@element-plus/')) return 'element-icons'
            if (
              p.includes('/node_modules/vue/') ||
              p.includes('/node_modules/@vue/') ||
              p.includes('/node_modules/vue-router/') ||
              p.includes('/node_modules/pinia/')
            ) {
              return 'vue-vendor'
            }
            if (p.includes('/node_modules/axios/')) return 'axios'
            return 'vendor'
          },
        },
      },
    },
  }
})
