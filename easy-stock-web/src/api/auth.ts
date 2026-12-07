/**
 * src/api/auth.ts
 * ---------------------------------------------------------------------------
 * 认证模块（契约 §5.3 /api/auth）四个接口，**一个不多一个不少**：
 *   #1 POST /api/auth/login      登录
 *   #2 GET  /api/auth/userInfo   当前登录人信息（刷新页面后恢复权限与菜单）
 *   #3 POST /api/auth/logout     登出
 *   #4 PUT  /api/auth/password   修改本人密码（旧密码错误返回 409）
 *
 * 约定：
 *   - 只发请求、不做业务判断；错误统一由 `request.ts` 按 **body.code** 处理（D46）。
 *   - 401 / 403 / 409 的提示文案**不在本文件里写**，交给拦截器，避免两处口径。
 *   - D47：userInfo.id 等 ID 一律 string，本文件不做任何到数字的转换。
 *   - D44：本模块**没有**任何操作日志接口（相关接口与权限码已一并删除）。
 * ---------------------------------------------------------------------------
 */
import { get, post, put } from './request'
import type {
  ChangePasswordDTO,
  LoginDTO,
  LoginVO,
  UserInfo,
} from './types'

/** #1 登录。响应含 token / userInfo（内含 permissions 与 menus） */
export function login(data: LoginDTO): Promise<LoginVO> {
  return post<LoginVO>('/auth/login', data)
}

/** #2 当前登录人信息。刷新页面后由路由守卫调用，用来恢复 permissions / menus */
export function fetchUserInfo(): Promise<UserInfo> {
  return get<UserInfo>('/auth/userInfo')
}

/** #3 登出。服务端清 token，前端仍需自行清 Pinia（见 stores/user.ts） */
export function logout(): Promise<null> {
  return post<null>('/auth/logout')
}

/** #4 修改本人密码。旧密码错误 / 新旧相同都返回 409，文案由拦截器原样展示 */
export function changePassword(data: ChangePasswordDTO): Promise<null> {
  return put<null>('/auth/password', data)
}
