/**
 * src/env.d.ts
 * ---------------------------------------------------------------------------
 * 1. `*.vue` 模块声明：`vue-tsc` 认识 .vue 单文件组件。
 * 2. `ImportMetaEnv` 显式声明：
 *    【D28 硬约束 ②】`VITE_DEMO_ACCOUNT_ENABLED` **必须在 env.d.ts 里显式声明**，
 *    否则 `vue-tsc` 会报 `Property 'VITE_DEMO_ACCOUNT_ENABLED' does not exist`。
 *    另外记住：**环境变量是字符串**，判断要写 `=== 'true'`（写 `!!` 会把 'false' 判成真）。
 * 3. 【D43】`VITE_USE_MOCK` 只在 vite.config.ts 里被 `loadEnv` 读取，
 *    业务代码不得依赖它去切换行为（mock 只在 dev server 中间件层生效）。
 * ---------------------------------------------------------------------------
 */
/// <reference types="vite/client" />

declare module '*.vue' {
  import type { DefineComponent } from 'vue'
  const component: DefineComponent<{}, {}, unknown>
  export default component
}

interface ImportMetaEnv {
  /** 应用标题 */
  readonly VITE_APP_TITLE: string
  /** 接口基址，dev 为 /api（走 proxy），生产由 Nginx 反代 */
  readonly VITE_API_BASE: string
  /** 【D43】mock 开关。仅 vite.config.ts 使用；dev=true / prod=false */
  readonly VITE_USE_MOCK: string
  /** dev 联调真实后端时 proxy 的目标地址 */
  readonly VITE_PROXY_TARGET: string
  /** 【D28】登录页演示账号一键填充开关：dev='true' / prod='false'（字符串，勿用 !!） */
  readonly VITE_DEMO_ACCOUNT_ENABLED: string
}

interface ImportMeta {
  readonly env: ImportMetaEnv
}
