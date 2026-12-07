/**
 * src/api/request.ts
 * ---------------------------------------------------------------------------
 * axios 实例 + 拦截器（对应 frontend-design §6.1 / site-spec §6.1 的 `utils/request.ts`，
 * 本骨架按交付清单放在 `api/` 下，职责不变）。
 *
 * 【D46 · 错误码分支的唯一来源】
 *   后端与 mock 一致：**HTTP 状态码恒为 200**，业务码在 `body.code`。
 *   因此：
 *     - 响应拦截器**只按 `body.code` 分支**，不写第二套、不依赖 HTTP 状态码；
 *     - 409（超卖 / 编码重复 / 关联不可删）**原样弹出后端给的 message**
 *       例如「当前账面库存 13 箱，本次出库 50 箱，缺口 37 箱」，禁止前端自己拼文案；
 *     - 401 → 清 token + 跳登录页；
 *     - 403 → 提示无权限。
 *   只有真正的**网络层**失败（超时 / 断网 / 网关 5xx）才走 error 回调，
 *   那里也直接给中文人话，不把 `Error 500` 抛给用户。
 *
 * 【frontend-design §2 目录级硬规则 2】
 *   本文件**不在模块顶层 import store**（会形成 store ↔ api 循环）。
 *   token 从 `utils/token.ts` 读（localStorage），router 用**函数体内动态 import**。
 *
 * 【D43】本文件不含任何 mock 示例值，也不 import mock 目录。
 * ---------------------------------------------------------------------------
 */
import axios, { type AxiosResponse, type AxiosRequestConfig } from 'axios'
// ElMessage 不再显式 import：由 unplugin-auto-import + ElementPlusResolver 按需引入
// （组件本体 + `element-plus/es/components/message/style/css` 一起注入，见 vite.config.ts）。
// 这样本文件不会把 element-plus 整包拖回产物，弹窗样式也不会丢（硬约束 3）。
import { BizError, NetworkError, type Result } from './types'
import { getToken, clearToken } from '@/utils/token'

/** axios 实例：baseURL 来自环境变量，业务代码不写死域名 */
const service = axios.create({
  baseURL: import.meta.env.VITE_API_BASE || '/api',
  timeout: 15000,
})

/* -------------------------------------------------------------------------- */
/* 请求拦截：带 token                                                          */
/* -------------------------------------------------------------------------- */

service.interceptors.request.use((config) => {
  const token = getToken()
  if (token) {
    // 后端 #2 与 mock 一致：从 Authorization 头里剥掉 Bearer 前缀取 token
    config.headers.Authorization = `Bearer ${token}`
  }
  return config
})

/* -------------------------------------------------------------------------- */
/* 响应拦截：只按 body.code 分支（D46）                                         */
/* -------------------------------------------------------------------------- */

/** 401 并发去重：多个请求同时 401 时只跳一次登录页、只弹一次提示 */
let redirecting = false

/** 跳登录页。用动态 import 打破 api → router 的循环依赖 */
async function goLogin(): Promise<void> {
  if (redirecting) return
  redirecting = true
  try {
    const { default: router } = await import('@/router')
    const current = router.currentRoute.value
    if (current.path !== '/login') {
      await router.replace({
        path: '/login',
        query: { redirect: encodeURIComponent(current.fullPath) },
      })
    }
  } finally {
    // 允许后续再次触发（例如用户又手输了一个受限地址）
    redirecting = false
  }
}

service.interceptors.response.use(
  (response: AxiosResponse<Result<unknown>>) => {
    const body = response.data
    const code = body?.code

    // 成功：直接把 data 交给调用方，业务代码不认识 Result 包装
    if (code === 0) return body.data as never

    const message = typeof body?.message === 'string' ? body.message : ''

    switch (code) {
      case 401:
        // 未登录 / Token 过期
        clearToken()
        ElMessage.error(message || '登录已过期，请重新登录')
        void goLogin()
        break

      case 403:
        // 无权限：给一句人话，不用英文权限码
        ElMessage.warning(message || '你没有该操作权限')
        break

      case 409:
        // 业务冲突：后端 message 本来就是一句人话，**原样展示**（D32 / BR-49-3）
        ElMessage.warning(message || '操作冲突，请刷新后重试')
        break

      case 400:
        ElMessage.warning(message || '提交的信息有误，请检查后重试')
        break

      case 404:
        ElMessage.warning(message || '记录不存在或已被删除')
        break

      case 500:
        console.error('[request] 服务端异常：', message)
        ElMessage.error('系统繁忙，请稍后再试')
        break

      default:
        console.error('[request] 未知业务码：', code, message)
        ElMessage.error(message || '操作失败，请稍后重试')
        break
    }

    return Promise.reject(new BizError(code, message))
  },

  (error: unknown) => {
    // 只有网络层错误会走到这里（D46：业务错误永远走上面的成功回调）
    const message = toNetworkMessage(error)
    console.error('[request] 网络层错误：', error)
    return Promise.reject(new NetworkError(message))
  },
)

/** 把 axios 的网络错误翻成人话（§8.0.6 三态：错误态文案） */
function toNetworkMessage(error: unknown): string {
  if (axios.isAxiosError(error)) {
    if (error.code === 'ECONNABORTED') return '请求超时，请稍后重试'
    if (!error.response) return '网络连接失败，请检查网络后重试'
    // 网关 / Nginx 层抛出的非 200：这里仍然只作兜底文案，不参与业务分支（D46）
    const status = error.response.status
    if (status === 502 || status === 503 || status === 504) {
      return '服务暂时不可用，请稍后再试'
    }
    return '加载失败，请检查网络后重试'
  }
  return '加载失败，请检查网络后重试'
}

/* -------------------------------------------------------------------------- */
/* 四个语法糖：业务层只看见 T，看不见 Result 包装                               */
/* -------------------------------------------------------------------------- */

/**
 * axios ≥1.21 把方法返回值改成了条件类型 `AxiosResponseResult<T, R, D, P>`：
 * `R extends AxiosResponseDefault ? AxiosResponse<T, D> : R`。
 * 当我们把 R 传成**尚未实例化的泛型 T** 时，TS 无法把这个条件类型收敛成 T，
 * 于是报 TS2322（Promise<AxiosResponseResult<...>> 不能赋给 Promise<T>）。
 *
 * 但运行时是确定的：响应拦截器已经把 `Result` 剥掉、只把 `data` 往下传（见上方第 81 行）。
 * 所以这里**集中断言一次**，全工程只此一处，避免每个 api 模块各写各的 `as`。
 */
function settled<T>(p: Promise<unknown>): Promise<T> {
  return p as Promise<T>
}

export function get<T>(url: string, params?: unknown, config?: AxiosRequestConfig): Promise<T> {
  return settled<T>(service.get<Result<T>, T>(url, { params, ...config }))
}

export function post<T>(url: string, data?: unknown, config?: AxiosRequestConfig): Promise<T> {
  return settled<T>(service.post<Result<T>, T>(url, data, config))
}

export function put<T>(url: string, data?: unknown, config?: AxiosRequestConfig): Promise<T> {
  return settled<T>(service.put<Result<T>, T>(url, data, config))
}

export function del<T>(url: string, params?: unknown, config?: AxiosRequestConfig): Promise<T> {
  return settled<T>(service.delete<Result<T>, T>(url, { params, ...config }))
}

export default service
