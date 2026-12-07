/**
 * src/utils/token.ts
 * ---------------------------------------------------------------------------
 * token 存取的唯一出口（对应 frontend-design §2 的 `utils/storage.ts` 里的 LOCAL_KEYS）。
 *
 * 【为什么用 localStorage 而不是 sessionStorage】
 *   frontend-design §8.1 ⑥-3：答辩会频繁切账号演示，session 会被标签页隔离误伤。
 *   token 有效期 8 小时（§5.3 expiresIn = 28800）。
 *
 * 【D43】这里只存真实登录后拿到的 token；mock 期的 token（`mock-token-*`）
 *   同样是登录接口返回的，dev 重启即失效，不涉及任何演示数据入库。
 * ---------------------------------------------------------------------------
 */

const TOKEN_KEY = 'es_token'

export function getToken(): string {
  return localStorage.getItem(TOKEN_KEY) ?? ''
}

export function setToken(token: string): void {
  localStorage.setItem(TOKEN_KEY, token)
}

export function clearToken(): void {
  localStorage.removeItem(TOKEN_KEY)
}
