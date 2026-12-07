/**
 * src/api/role.ts
 * ---------------------------------------------------------------------------
 * 角色与权限模块（契约 §5.15 `/api/roles`、`/api/permissions`，#66–#69）。
 * **四个接口**：
 *   #66 GET /api/roles                   角色列表（不分页）           role:edit
 *   #67 GET /api/permissions/tree        权限树（授权勾选数据源）      role:edit
 *   #68 GET /api/roles/{id}/permissions  角色已授权权限 id 集合        role:edit
 *   #69 PUT /api/roles/{id}/permissions  保存角色权限（**全量覆盖**）  role:edit
 *
 * 注意 #67/#68/#69 的业务归属是「角色」模块，但 #67 的**路径挂在 `/api/permissions` 之下**
 * （openapi 里有专门的注释说明这条路径不在 /api/roles 下），照抄，不要自作主张改路径。
 *
 * 【静默丢权限事故的防线（三条，缺一条就会重演）】
 *   1. #68 返回的 `permissionIds` 与 el-tree 的 `node-key`（此处为 `id`）必须是**同一种类型**，
 *      D47 规定都是 string；若一边是 number 一边是 string，`setCheckedKeys` 会静默不匹配。
 *   2. 保存时用 `getCheckedKeys()` 取到的 id 必须**过滤掉 permCode 为空的目录节点**再提交，
 *      否则目录 id 被后端丢弃 → 权限变少且无任何报错（详见 types.ts 里 PermissionTreeVO 的注释）。
 *   3. #69 是**全量覆盖**：少了哪一个 id 就等于取消哪一项授权，因此必须传全量而非增量。
 *
 * 【D46】清空 ADMIN 基础权限时后端返回 409，message 由 request.ts 原样展示，本文件不改写。
 * ---------------------------------------------------------------------------
 */
import { get, put } from './request'
import type { PermissionTreeVO, RolePermissionIdsVO, RoleVO } from './types'

/** #66 角色列表（不分页）。供用户表单的角色下拉与「角色权限」Tab 的角色选择使用 */
export function fetchRoles(): Promise<RoleVO[]> {
  return get<RoleVO[]>('/roles')
}

/** #67 权限树：目录 / 菜单 / 按钮三级（与登录接口下发的菜单树同源同形） */
export function fetchPermissionTree(): Promise<PermissionTreeVO[]> {
  return get<PermissionTreeVO[]>('/permissions/tree')
}

/** #68 查询角色已授权的权限 id 集合，供 el-tree 勾选回填 */
export function fetchRolePermissions(roleId: string): Promise<RolePermissionIdsVO> {
  return get<RolePermissionIdsVO>(`/roles/${roleId}/permissions`)
}

/** #69 保存角色权限。全量覆盖：body.permissionIds 必须是该角色最终的完整权限 id 列表 */
export function updateRolePermissions(roleId: string, data: RolePermissionIdsVO): Promise<null> {
  return put<null>(`/roles/${roleId}/permissions`, data)
}
