/**
 * src/main.ts
 * ---------------------------------------------------------------------------
 * 应用入口：挂 Pinia / Router / 图标白名单 / 全局样式，然后 mount。
 *
 * 【T-C1 · 按需引入后的变化（答辩要讲的三句）】
 *   ① 不再 `import ElementPlus from 'element-plus'` + `app.use(ElementPlus)`：
 *      组件与组件样式改由 `unplugin-vue-components` + `ElementPlusResolver`
 *      在**编译期**按模板里实际用到的标签自动引入（见 vite.config.ts）。
 *   ② 不再全量注册 `@element-plus/icons-vue`（1000+ 个 SVG）：改注册
 *      `src/plugins/icons.ts` 里的白名单（约 30 个），菜单按名动态渲染照旧可用。
 *   ③ 不再 `import 'element-plus/dist/index.css'`（整包 367 kB 样式）：
 *      每个组件的 css 随组件按需注入。
 *      ⚠ 中文语言包因此不能再走 `app.use(ElementPlus, { locale })`，
 *        改由 `App.vue` 里的 `<el-config-provider :locale="zhCn">` 提供（硬约束 1）。
 *      ⚠ 我们覆盖的 `--el-*` 变量提权到 `html:root`，与注入顺序无关（硬约束 2）。
 *
 * 【D43 · mock 只服务 dev，绝不进生产产物】三道闸门：
 *   ① `vite.config.ts`：`VITE_USE_MOCK === 'true' && mode !== 'production'` 才
 *      **动态 import** `vite-plugin-mock` 并注册中间件（真正的请求拦截发生在这一层）；
 *   ② 本文件：`import.meta.env.VITE_USE_MOCK === 'true' && import.meta.env.DEV`
 *      两个条件都是**编译期常量**，生产构建被 Vite 静态替换为 `false`，
 *      分支整体被消除，`mock/` 不会进入产物（`grep -r "A4复印纸" dist/` 应为 0 命中）；
 *   ③ `.env.production`：`VITE_USE_MOCK=false`（第一道开关的源头）。
 *
 *   ⚠ 这里的动态 import 只是**启动自检日志**（打印覆盖的接口数量），
 *   不是请求拦截的实现；拦截由 dev server 中间件完成。
 *   若某天发现生产产物里出现了 mock 数据，第一嫌疑就是这一段被错误地保留。
 *
 * 【样式引入顺序】`./styles/tokens.css` → `./styles/index.scss`（后者依赖前者的变量）。
 *   Element Plus 的组件样式已不由本文件统一引入，而是随组件按需注入，
 *   因此 tokens.css 的 `--el-*` 覆盖提权为 `html:root`，不再依赖加载顺序。
 * ---------------------------------------------------------------------------
 */
import { createApp } from 'vue'
import { createPinia } from 'pinia'

import App from './App.vue'
import router from './router'
import { registerIcons } from './plugins/icons'

/* ---- 样式（顺序不能换） ---- */
import './styles/tokens.css'
import './styles/index.scss'

const app = createApp(App)

/* ---- Pinia（必须在 router 之前：路由守卫里要用 useUserStore） ---- */
app.use(createPinia())

/* ---- 图标白名单注册：菜单 icon 由后端下发图标名，必须能按名动态渲染 ---- */
registerIcons(app)

app.use(router)
app.mount('#app')

/* -------------------------------------------------------------------------- */
/* 【D43 ②】dev 期打印一次 mock 覆盖的接口数量                                  */
/* -------------------------------------------------------------------------- */
if (import.meta.env.VITE_USE_MOCK === 'true' && import.meta.env.DEV) {
  void (async () => {
    try {
      /*
       * 路径**特意用 string 变量承载**而不是直接写字面量：
       *   - TS 只对「字符串字面量」参数的 import() 做模块解析，写成变量后 mock/
       *     **不会进入应用侧类型检查程序**，因此 mock 的类型问题不可能挡住
       *     `npm run build`（主理人裁定：生产构建不得依赖 dev 数据的类型正确性）。
       *   - 同一行的 vite-ignore 注释让 Vite 不对它做静态分包分析，dev 下由浏览器
       *     按相对路径直接向 dev server 取 /mock/index.ts，Vite 照常转译 .ts。
       *   - 生产下整个 if 分支被 Vite 静态替换为 false 后消除，这行根本不会执行。
       * 若要改回字面量写法，请同步把 mock/ 加回 tsconfig.json 的 include —— 两者二选一。
       */
      // 带上 .ts 后缀：vite-ignore 后不再走 Vite 的扩展名补全，浏览器要能直接取到文件
      const MOCK_ENTRY: string = '../mock/index.ts'
      const mod: { MOCK_COUNT: number } = await import(/* @vite-ignore */ MOCK_ENTRY)
      console.info(`[mock] 已挂载 dev mock，覆盖 ${mod.MOCK_COUNT} 个接口（仅开发环境生效）`)
    } catch (err) {
      console.warn('[mock] 加载失败，将直接走真实后端：', err)
    }
  })()
}
