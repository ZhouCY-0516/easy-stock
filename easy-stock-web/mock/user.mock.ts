/**
 * mock/user.mock.ts
 * ---------------------------------------------------------------------------
 * 对应契约：docs/site-spec.md §5.15「用户与角色 /api/users、/api/roles」
 * 覆盖接口编号：
 *   #61 GET    /api/users                     用户分页（**不含 password**）   user:list
 *   #62 POST   /api/users                     新建，账号重复 → 409            user:edit
 *   #63 PUT    /api/users/{id}                编辑，password 为空表示不改密码  user:edit
 *   #64 DELETE /api/users/{id}                禁止删除自己与唯一管理员 → 409   user:edit
 *   #65 PUT    /api/users/{id}/status         启停，停用自己 → 409            user:edit
 *   #66 GET    /api/roles                     角色列表                        role:edit
 *   #67 GET    /api/permissions/tree          权限树                          role:edit
 *   #68 GET    /api/roles/{id}/permissions    角色已勾选权限 { permissionIds } role:edit
 *   #69 PUT    /api/roles/{id}/permissions    全量覆盖，不许清空 ADMIN 基础权限 role:edit
 *
 * 安全约定（§4.1）：`password` 字段**明文永不返回前端**，VO 里根本不带这个字段。
 * 【D44】权限树与角色权限里都不含已随操作日志接口删除的那个权限码。
 * ---------------------------------------------------------------------------
 */

import type { MockMethod } from 'vite-plugin-mock'
import { ok, bizFail, toPage, readPage, csvNumbers, likeKeyword, tailId, idOf, now } from './types'
import { currentUser } from './auth.mock'
import {
  users,
  roles,
  permissionTree,
  rolePermissionIds,
  ROLE_PERMISSIONS,
  ALL_PERMISSIONS,
  filterMenu,
  MENU_TREE,
  nextId,
  type UserRow,
} from './db'

/** ADMIN 不可被清空的基础权限（#69 校验用） */
const ADMIN_BASE_PERMISSIONS = ['dashboard:view', 'user:list', 'user:edit', 'role:edit']

/** 用户 VO：剔除 password */
function toUserVO(u: UserRow) {
  return {
    id: u.id,
    username: u.username,
    realName: u.realName,
    phone: u.phone,
    email: u.email,
    roleId: u.roleId,
    roleName: u.roleName,
    status: u.status,
    lastLoginTime: u.lastLoginTime,
    createTime: u.createTime,
  }
}

const userMock: MockMethod[] = [
  /* #61 用户分页 */
  {
    url: '/api/users',
    method: 'get',
    response: ({ query, headers }: { query: Record<string, unknown>; headers: Record<string, unknown> }) => {
      const user = currentUser(headers)
      if (!user) return bizFail.unauthorized()
      if (!user.permissions.includes('user:list')) return bizFail.forbidden()

      const roleId = idOf(query?.roleId)
      const statuses = csvNumbers(query?.status)
      const list = users
        .filter((u) => {
          if (roleId && u.roleId !== roleId) return false
          if (statuses && !statuses.includes(u.status)) return false
          if (!likeKeyword(query?.username, u.username)) return false
          if (!likeKeyword(query?.realName, u.realName)) return false
          return true
        })
        .map(toUserVO)
      return toPage(list, readPage(query))
    },
  },

  /* #62 新建用户 */
  {
    url: '/api/users',
    method: 'post',
    response: ({ body, headers }: { body: Record<string, unknown>; headers: Record<string, unknown> }) => {
      const user = currentUser(headers)
      if (!user) return bizFail.unauthorized()
      if (!user.permissions.includes('user:edit')) return bizFail.forbidden()

      const username = String(body?.username ?? '').trim()
      const password = String(body?.password ?? '')
      const realName = String(body?.realName ?? '').trim()
      const roleId = idOf(body?.roleId)

      if (username.length < 4 || username.length > 20) return bizFail.badRequest('登录账号长度须为 4-20 位')
      if (password.length < 6 || password.length > 20) return bizFail.badRequest('密码长度须为 6-20 位')
      if (!realName) return bizFail.badRequest('请填写姓名')
      const role = roles.find((r) => r.id === roleId)
      if (!role) return bizFail.badRequest('请选择角色')
      if (users.some((u) => u.username === username)) {
        return bizFail.conflict(`账号「${username}」已存在，请更换`)
      }

      const id = nextId.user()
      const row: UserRow = {
        id,
        username,
        password,
        realName,
        phone: String(body?.phone ?? ''),
        email: String(body?.email ?? ''),
        roleId,
        roleCode: role.roleCode,
        roleName: role.roleName,
        permissions: ROLE_PERMISSIONS[role.roleCode],
        menus: filterMenu(MENU_TREE, ROLE_PERMISSIONS[role.roleCode]),
        status: body?.status === undefined ? 1 : Number(body.status),
        lastLoginTime: '',
        createTime: now(),
      }
      users.push(row)
      return ok(id)
    },
  },

  /* #63 编辑用户（password 为空表示不改密码） */
  {
    url: '/api/users/:id',
    method: 'put',
    response: ({ url, body, headers }: { url: Record<string, any>; body: Record<string, unknown>; headers: Record<string, unknown> }) => {
      const user = currentUser(headers)
      if (!user) return bizFail.unauthorized()
      if (!user.permissions.includes('user:edit')) return bizFail.forbidden()

      const id = tailId(url)
      const row = users.find((u) => u.id === id)
      if (!row) return bizFail.notFound('用户不存在或已被删除')

      const username = String(body?.username ?? row.username).trim()
      if (username.length < 4 || username.length > 20) return bizFail.badRequest('登录账号长度须为 4-20 位')
      if (users.some((u) => u.username === username && u.id !== id)) {
        return bizFail.conflict(`账号「${username}」已存在，请更换`)
      }
      const password = String(body?.password ?? '')
      if (password && (password.length < 6 || password.length > 20)) {
        return bizFail.badRequest('密码长度须为 6-20 位')
      }
      const roleId = idOf(body?.roleId ?? row.roleId)
      const role = roles.find((r) => r.id === roleId)
      if (!role) return bizFail.badRequest('请选择角色')

      row.username = username
      if (password) row.password = password // 为空表示不改密码
      row.realName = String(body?.realName ?? row.realName).trim()
      row.phone = String(body?.phone ?? row.phone)
      row.email = String(body?.email ?? row.email)
      row.roleId = roleId
      row.roleCode = role.roleCode
      row.roleName = role.roleName
      row.permissions = ROLE_PERMISSIONS[role.roleCode]
      row.menus = filterMenu(MENU_TREE, ROLE_PERMISSIONS[role.roleCode])
      row.status = body?.status === undefined ? row.status : Number(body.status)
      return ok(null)
    },
  },

  /* #64 删除用户（禁止删除自己与唯一管理员 → 409） */
  {
    url: '/api/users/:id',
    method: 'delete',
    response: ({ url, headers }: { url: Record<string, any>; headers: Record<string, unknown> }) => {
      const user = currentUser(headers)
      if (!user) return bizFail.unauthorized()
      if (!user.permissions.includes('user:edit')) return bizFail.forbidden()

      const id = tailId(url)
      const idx = users.findIndex((u) => u.id === id)
      if (idx < 0) return bizFail.notFound('用户不存在或已被删除')
      if (id === user.id) return bizFail.conflict('不能删除当前登录的账号')
      const adminCount = users.filter((u) => u.roleCode === 'ADMIN' && u.status === 1).length
      if (users[idx].roleCode === 'ADMIN' && adminCount <= 1) {
        return bizFail.conflict('系统至少需要保留一个启用状态的管理员，不能删除')
      }
      users.splice(idx, 1)
      return ok(null)
    },
  },

  /* #65 启停用户（停用自己 → 409） */
  {
    url: '/api/users/:id/status',
    method: 'put',
    response: ({ url, body, headers }: { url: Record<string, any>; body: { status?: number }; headers: Record<string, unknown> }) => {
      const user = currentUser(headers)
      if (!user) return bizFail.unauthorized()
      if (!user.permissions.includes('user:edit')) return bizFail.forbidden()

      const id = tailId(url)
      const row = users.find((u) => u.id === id)
      if (!row) return bizFail.notFound('用户不存在或已被删除')
      const status = Number(body?.status)
      if (status !== 0 && status !== 1) return bizFail.badRequest('状态值只能为 0（停用）或 1（启用）')
      if (id === user.id && status === 0) return bizFail.conflict('不能停用当前登录的账号')

      const adminCount = users.filter((u) => u.roleCode === 'ADMIN' && u.status === 1).length
      if (row.roleCode === 'ADMIN' && status === 0 && adminCount <= 1) {
        return bizFail.conflict('系统至少需要保留一个启用状态的管理员')
      }
      row.status = status
      return ok(null)
    },
  },

  /* #66 角色列表 */
  {
    url: '/api/roles',
    method: 'get',
    response: ({ headers }: { headers: Record<string, unknown> }) => {
      const user = currentUser(headers)
      if (!user) return bizFail.unauthorized()
      if (!user.permissions.includes('role:edit')) return bizFail.forbidden()
      return ok(roles)
    },
  },

  /* #67 权限树 */
  {
    url: '/api/permissions/tree',
    method: 'get',
    response: ({ headers }: { headers: Record<string, unknown> }) => {
      const user = currentUser(headers)
      if (!user) return bizFail.unauthorized()
      if (!user.permissions.includes('role:edit')) return bizFail.forbidden()
      return ok(permissionTree)
    },
  },

  /* #68 角色已勾选权限 */
  {
    url: '/api/roles/:id/permissions',
    method: 'get',
    response: ({ url, headers }: { url: Record<string, any>; headers: Record<string, unknown> }) => {
      const user = currentUser(headers)
      if (!user) return bizFail.unauthorized()
      if (!user.permissions.includes('role:edit')) return bizFail.forbidden()
      const roleId = tailId(url)
      const role = roles.find((r) => r.id === roleId)
      if (!role) return bizFail.notFound('角色不存在')
      return ok({ permissionIds: rolePermissionIds[roleId] ?? [] })
    },
  },

  /* #69 保存角色权限（全量覆盖；不允许清空 ADMIN 的基础权限） */
  {
    url: '/api/roles/:id/permissions',
    method: 'put',
    response: ({ url, body, headers }: { url: Record<string, any>; body: { permissionIds?: string[] }; headers: Record<string, unknown> }) => {
      const user = currentUser(headers)
      if (!user) return bizFail.unauthorized()
      if (!user.permissions.includes('role:edit')) return bizFail.forbidden()

      const roleId = tailId(url)
      const role = roles.find((r) => r.id === roleId)
      if (!role) return bizFail.notFound('角色不存在')

      // D47：入参是字符串数组。这里折成 1-based 序号做合法性过滤（保持原顺序、不去重），
      // 再原样还原成字符串形态存回去，保证 #68 回来的 permissionIds 与 el-tree 的
      // checked-keys（字符串）能直接对上。
      const indices = (body?.permissionIds ?? [])
        .map((v) => Number(idOf(v)))
        .filter((n) => Number.isFinite(n) && n > 0 && n <= ALL_PERMISSIONS.length)
      const codes = indices.map((i) => ALL_PERMISSIONS[i - 1])
      if (role.roleCode === 'ADMIN') {
        const missing = ADMIN_BASE_PERMISSIONS.filter((c) => !codes.includes(c))
        if (missing.length) {
          return bizFail.conflict(`管理员角色必须保留基础权限：${missing.join('、')}`)
        }
      }

      rolePermissionIds[roleId] = indices.map(String)
      // 同步刷新已登录用户的 permissions / menus（内存态，重启失效）
      users
        .filter((u) => u.roleId === roleId)
        .forEach((u) => {
          u.permissions = codes
          u.menus = filterMenu(MENU_TREE, codes)
        })
      return ok(null)
    },
  },
]

export default userMock
