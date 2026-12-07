/**
 * mock/auth.mock.ts
 * ---------------------------------------------------------------------------
 * 对应契约：docs/site-spec.md §5.3「认证模块 /api/auth」
 * 覆盖接口编号：#1 POST /api/auth/login
 *              #2 GET  /api/auth/userInfo
 *              #3 POST /api/auth/logout
 *              #4 PUT  /api/auth/password
 *
 * 三个演示账号（口令统一 123456，仅 dev 有效）：
 *   admin / 系统管理员 / ADMIN      —— 全权限、含利润报表
 *   store / 陈仓管   / WAREHOUSE   —— 制单入库、审出库、盘点、处理预警
 *   sale  / 刘销售   / SALES       —— 制单出库、维护客户、看销量报表
 *
 * 【D44】`permissions` 数组由 db.ts 的 ROLE_PERMISSIONS 生成，其中**不含**已随操作日志接口一并删除的那个权限码。
 * ---------------------------------------------------------------------------
 */

import type { MockMethod } from 'vite-plugin-mock'
import { ok, bizFail, now } from './types'
import { users, type UserRow } from './db'

/* -------------------------------------------------------------------------- */
/* token：无状态、身份编在 token 里                                            */
/* -------------------------------------------------------------------------- */

/**
 * 【为什么不再用「token → userId」的内存 Map】
 * vite-plugin-mock 用 esbuild **逐个文件** 打包各个 `*.mock.ts`，而 user / order /
 * dashboard / report 等文件都 `import { currentUser } from './auth.mock'`，
 * 于是 `auth.mock.ts` 被复制进每一个 bundle，每个 bundle 里各有一份 `tokenMap`：
 * `#1 login` 写进的是 auth 那份，`user.mock.ts` 查的是它自己那份 → 永远查不到
 * → 所有鉴权接口一律 401（这是 dev 期一直存在的假故障）。
 *
 * 解法：把身份编码进 token 本身，解析过程不依赖任何进程内共享状态（= 真实 JWT 的做法）。
 * token 形如 `mock-token-{userId}-{issuedAt}-{sign}`，userId 是 D47 的字符串 id。
 *
 * 签名**不是**安全措施（盐是公开的 dev 常量），作用是让「手写 / 篡改一个 token」当场对不上，
 * 从而守住「伪造 token 必须 401」这条底线，别让「无状态」退化成「谁来都放行」。
 */
const TOKEN_PREFIX = 'mock-token'
const DEV_SALT = 'easystock-mock-dev'
/** 与 #1 下发的 expiresIn=28800（秒）保持一致，让 token 自己携带过期信息 */
const TOKEN_TTL_MS = 28800 * 1000

/** 极简校验和（djb2 变体 → base36）。只为发现篡改，不承担任何加密职责 */
function sign(userId: string, issuedAt: number): string {
  const raw = `${userId}.${issuedAt}.${DEV_SALT}`
  let h = 5381
  for (let i = 0; i < raw.length; i += 1) {
    h = ((h << 5) + h + raw.charCodeAt(i)) | 0
  }
  return (h >>> 0).toString(36)
}

function makeToken(userId: string): string {
  const issuedAt = Date.now()
  return `${TOKEN_PREFIX}-${userId}-${issuedAt}-${sign(userId, issuedAt)}`
}

/** 从 Authorization 头取 token 串（剥掉 `Bearer ` 前缀） */
function readToken(headers: Record<string, unknown>): string {
  const raw = String(headers?.authorization ?? headers?.Authorization ?? '')
  return raw.replace(/^Bearer\s+/i, '').trim()
}

/**
 * 无状态解析 token → 用户行。
 * 缺 token / 结构不符 / 签名不符 / 已过期 / 查不到该 id —— 任一条命中都返回 undefined，
 * 调用方据此回 401。校验一步都没少，只是不再依赖内存。
 */
function userFromToken(headers: Record<string, unknown>): UserRow | undefined {
  const token = readToken(headers)
  if (!token) return undefined
  // userId 在最前、时间戳是 10 位以上数字、签名在最后；`(.+)` 贪婪可容忍 id 里出现 `-`
  const m = new RegExp(`^${TOKEN_PREFIX}-(.+)-(\\d{10,})-(\\w+)$`).exec(token)
  if (!m) return undefined
  const userId = m[1]
  const issuedAt = Number(m[2])
  if (sign(userId, issuedAt) !== m[3]) return undefined
  // 过期，或签发时间在未来（时钟被改过）—— 都按无效处理
  if (Math.abs(Date.now() - issuedAt) > TOKEN_TTL_MS) return undefined
  return users.find((u) => u.id === userId)
}

/**
 * 取当前登录人。供 dashboard / report 等需要「按角色裁字段」的 mock 复用，
 * 未登录返回 undefined（调用方自行决定返回 401 还是降级为游客口径）。
 */
export function currentUser(headers: Record<string, unknown>): UserRow | undefined {
  return userFromToken(headers)
}

/**
 * 登出。无状态 token 没有服务端会话可吊销（真实 JWT 亦然），
 * `#3` 靠前端清掉本地 token 即已生效，故这里保留函数签名但**不做实际动作**。
 *
 * 【已知取舍】登出后旧 token 在有效期内仍能通过校验。dev 期无实际影响，已写进交付说明。
 */
export function dropToken(_headers: Record<string, unknown>): void {
  // 有意留空：见上方注释
}

/** 脱敏：password 永不返回前端（§4.1 sys_user 明文永不返回） */
function toUserInfo(u: UserRow) {
  return {
    id: u.id,
    username: u.username,
    realName: u.realName,
    roleCode: u.roleCode,
    roleName: u.roleName,
    permissions: u.permissions,
    menus: u.menus,
  }
}

const authMock: MockMethod[] = [
  /* #1 —— 登录（匿名可访问） */
  {
    url: '/api/auth/login',
    method: 'post',
    response: ({ body }: { body: { username?: string; password?: string } }) => {
      const username = String(body?.username ?? '').trim()
      const password = String(body?.password ?? '')
      if (!username) return bizFail.badRequest('请输入登录账号')
      if (!password) return bizFail.badRequest('请输入登录密码')

      const user = users.find((u) => u.username === username)
      if (!user || user.password !== password) {
        // 401：前端清空 token → router.replace('/login')
        return bizFail.unauthorized('账号或密码不正确')
      }
      if (user.status === 0) {
        // 409：业务冲突（账号停用），前端原样展示该文案
        return bizFail.conflict('该账号已停用，请联系系统管理员')
      }

      user.lastLoginTime = now()
      return ok({
        token: makeToken(user.id),
        tokenType: 'Bearer',
        expiresIn: 28800,
        userInfo: toUserInfo(user),
      })
    },
  },

  /* #2 —— 当前登录人信息（刷新页面后恢复权限与菜单用） */
  {
    url: '/api/auth/userInfo',
    method: 'get',
    response: ({ headers }: { headers: Record<string, unknown> }) => {
      const user = userFromToken(headers)
      if (!user) return bizFail.unauthorized()
      return ok(toUserInfo(user))
    },
  },

  /* #3 —— 登出：服务端清掉内存 token，前端仍需自行清 Pinia */
  {
    url: '/api/auth/logout',
    method: 'post',
    response: ({ headers }: { headers: Record<string, unknown> }) => {
      dropToken(headers)
      return ok(null)
    },
  },

  /* #4 —— 修改密码：旧密码错误返回 409 */
  {
    url: '/api/auth/password',
    method: 'put',
    response: ({
      body,
      headers,
    }: {
      body: { oldPassword?: string; newPassword?: string }
      headers: Record<string, unknown>
    }) => {
      const user = userFromToken(headers)
      if (!user) return bizFail.unauthorized()

      const oldPassword = String(body?.oldPassword ?? '')
      const newPassword = String(body?.newPassword ?? '')
      if (!oldPassword) return bizFail.badRequest('请输入原密码')
      if (!newPassword) return bizFail.badRequest('请输入新密码')
      if (newPassword.length < 6 || newPassword.length > 20) {
        return bizFail.badRequest('新密码长度须为 6-20 位')
      }
      if (oldPassword !== user.password) {
        return bizFail.conflict('原密码不正确，请重新输入')
      }
      if (oldPassword === newPassword) {
        return bizFail.conflict('新密码不能与原密码相同')
      }

      user.password = newPassword
      return ok(null)
    },
  },
]

export default authMock
