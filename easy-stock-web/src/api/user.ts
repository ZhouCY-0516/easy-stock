/**
 * src/api/user.ts
 * ---------------------------------------------------------------------------
 * 用户模块（契约 §5.15 `/api/users`，#61–#65）。**五个接口，一个不多一个不少**：
 *   #61 GET    /api/users              用户分页列表（不含 password）   user:list
 *   #62 POST   /api/users              新增用户（账号重复 → 409）      user:edit
 *   #63 PUT    /api/users/{id}         修改用户（password 为空 = 不改） user:edit
 *   #64 DELETE /api/users/{id}         删除用户（删自己/唯一管理员 → 409）user:edit
 *   #65 PUT    /api/users/{id}/status  启用/停用（停用自己 → 409）     user:edit
 *
 * 【为什么没有「重置密码」接口】
 *   content-plan P17 的行操作里写了「重置密码」，但冻结的契约里**没有**这个 endpoint，
 *   且接口数必须守 69（D44）。做法是复用 #63：`password` 传新值即改密、传空串即不改，
 *   这与 openapi 对 UserDTO.password 的描述完全一致，不需要（也不允许）新增第 70 个接口。
 *
 * 【硬约束】
 *   - D47：`id` 一律 string；#62 返回的 data 也是 string 形态的雪花 ID，不做 Number() 转换。
 *   - D46：错误只看 `body.code`，由 request.ts 统一处理并**原样弹出后端 message**
 *     （例如「不能删除当前登录的账号」「系统至少需要保留一个启用状态的管理员」），
 *     本文件不改写、不兜底、不自己拼文案。
 *   - D43：本文件不 import mock，也不含任何示例值。
 * ---------------------------------------------------------------------------
 */
import { get, post, put, del } from './request'
import type { PageResult, UserDTO, UserQuery, UserStatusDTO, UserVO } from './types'

/** #61 用户分页列表。`records` 是 §5.1 硬约定的分页数组字段名 */
export function fetchUserPage(params: UserQuery): Promise<PageResult<UserVO>> {
  return get<PageResult<UserVO>>('/users', params)
}

/** #62 新增用户。返回新建记录的主键 id（D47：string） */
export function createUser(data: UserDTO): Promise<string> {
  return post<string>('/users', data)
}

/** #63 修改用户。`data.password` 传空串表示不改密码 */
export function updateUser(id: string, data: UserDTO): Promise<null> {
  return put<null>(`/users/${id}`, data)
}

/** #64 删除用户（逻辑删除）。删自己或唯一管理员时后端返回 409 */
export function deleteUser(id: string): Promise<null> {
  return del<null>(`/users/${id}`)
}

/** #65 启用 / 停用用户。停用自己或唯一管理员时后端返回 409 */
export function updateUserStatus(id: string, data: UserStatusDTO): Promise<null> {
  return put<null>(`/users/${id}/status`, data)
}
