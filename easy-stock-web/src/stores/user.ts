/**
 * src/stores/user.ts
 * --------------------------------------------------------------------------
 * 用户会话 Store：token / userInfo / permissions / menus + login / logout。
 *
 * 【D47】`userInfo.id` 等 ID 一律 string，本文件不做任何到数字的转换。
 * 【D44】菜单里不会有操作日志项（后端不下发），本文件也不兜底补它。
 * 【D45】permissions 只做「权限码集合」判断，成本/金额字段的 null 判断交给页面。
 *
 * 【为什么 menus 放在这个 store 而不是 permission.ts】
 *   骨架阶段只有一个 store；`menus` 来自登录响应（§3.4），
 *   后续若要拆 `stores/permission.ts`，只需把 menus / permissions 两个 state 搬过去。
 * --------------------------------------------------------------------------
 */
import { defineStore } from 'pinia'
import * as authApi from '@/api/auth'
import type { LoginDTO, MenuTreeVO, RoleCode, UserInfo } from '@/api/types'
import { getToken, setToken, clearToken } from '@/utils/token'

interface UserState {
  token: string
  /** 用户信息是否已加载（路由守卫第 3 步依赖这个标记） */
  loaded: boolean
  userInfo: UserInfo | null
  /** 权限码集合，供按钮级显隐用 */
  permissions: string[]
  /** 后端下发的菜单树，侧边导航唯一数据源 */
  menus: MenuTreeVO[]
}

export const useUserStore = defineStore('user', {
  state: (): UserState => ({
    token: getToken(),
    loaded: false,
    userInfo: null,
    permissions: [],
    menus: [],
  }),

  getters: {
    /** 角色码。未登录时返回空串，页面判断一律走权限码而不是拿它硬比（§13.2 #14） */
    roleCode: (state): RoleCode | '' => state.userInfo?.roleCode ?? '',
    realName: (state): string => state.userInfo?.realName ?? '',
    username: (state): string => state.userInfo?.username ?? '',

    /** 是否持有某个权限码 */
    hasPerm:
      (state) =>
      (code: string): boolean =>
        state.permissions.includes(code),
  },

  actions: {
    /**
     * #1 登录。成功后必须**先把 menus / permissions 落进 store 再跳转**，
     * 否则动态菜单未就绪会渲染出空侧栏（frontend-design §8.1 ⑥-1）。
     */
    async login(payload: LoginDTO): Promise<void> {
      const vo = await authApi.login(payload)
      this.token = vo.token
      setToken(vo.token)
      this.applyUserInfo(vo.userInfo)
    },

    /**
     * #2 拉当前登录人信息。刷新页面后由路由守卫调用，用来恢复 permissions / menus。
     * 失败时（401）由 request.ts 清 token，这里只重置本地状态并向上抛错。
     */
    async fetchUserInfo(): Promise<void> {
      const info = await authApi.fetchUserInfo()
      this.applyUserInfo(info)
    },

    /** 把用户信息铺到 state（登录与刷新两条路共用同一段逻辑，避免两处走样） */
    applyUserInfo(info: UserInfo): void {
      this.userInfo = info
      this.permissions = info.permissions ?? []
      this.menus = info.menus ?? []
      this.loaded = true
    },

    /** #3 登出：先清服务端 token，再无条件清本地（后端失败也要退出，避免卡死） */
    async logout(): Promise<void> {
      try {
        await authApi.logout()
      } catch {
        // 登出接口失败不影响本地退出
      }
      this.reset()
    },

    /** 清空会话（登出与 401 共用） */
    reset(): void {
      this.token = ''
      this.loaded = false
      this.userInfo = null
      this.permissions = []
      this.menus = []
      clearToken()
    },
  },
})
