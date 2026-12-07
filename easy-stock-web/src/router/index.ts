/**
 * src/router/index.ts
 * ---------------------------------------------------------------------------
 * 静态路由表 + 路由守卫。编号与路径**照抄 frontend-design §3.1 总表**（P01–P17）。
 *
 * 【本表 15 行 = P01 登录 + 14 个业务页】
 *   P02 工作台 / P03 商品管理 / P04 商品分类 / P05 供应商管理 / P06 客户管理 /
 *   P07 采购入库 / P09 销售出库 / P11 实时库存 / P12 库存预警 / P13 库存盘点 /
 *   P14 库存流水 / P15 销量报表 / P16 利润报表 / P17 用户管理
 *   （P08 入库记录、P10 出库记录是页内 Tab，**不是路由**，编号保留）
 *
 * 【D44 · 反验收 R-9】**没有操作日志路由**，也不存在操作日志页面。
 *   全站搜该路径串必须 0 命中（本文件的注释也刻意不写出那串路径，避免误判）；
 *   `src/views/system/` 下只有用户管理，没有别的子目录。
 *
 * 【§3.4 不做 addRoute 动态注入】
 *   15 条路由全部静态注册；后端 `menus` 只决定「渲染哪些菜单项」与父子关系。
 *   好处：① 编译期就能发现组件路径写错；② 菜单脏数据不会导致白屏。
 *
 * 【守卫六步】见 frontend-design §3.3，本文件按 1–6 顺序实现。
 * ---------------------------------------------------------------------------
 */
import { createRouter, createWebHistory, type RouteRecordRaw } from 'vue-router'
// ElMessage 由 unplugin-auto-import + ElementPlusResolver 按需引入（含 message 样式），不再显式 import
import { useUserStore } from '@/stores/user'
import { getToken } from '@/utils/token'

/** 骨架阶段：除登录页与工作台外，13 个业务页统一指向占位视图（本次交付不实现业务页） */
const placeholder = () => import('@/views/placeholder/index.vue')

/**
 * 业务路由元信息（与 §3.1 总表逐行对应）。
 * meta.roles 用于守卫第 4 步；meta.perm 用于菜单未下发时的兜底与面包屑反查；
 * meta.keepAlive 见 §3.5（分类 / 盘点 / 两个报表 / 403 / 404 / 登录不缓存）。
 */
const routes: RouteRecordRaw[] = [
  /* ---- P01 登录（匿名，BlankLayout 只提供一个干净的 router-view 出口） ---- */
  {
    path: '/login',
    component: () => import('@/layouts/BlankLayout.vue'),
    children: [
      {
        path: '',
        name: 'Login',
        component: () => import('@/views/login/index.vue'),
        meta: { title: '登录', keepAlive: false, public: true },
      },
    ],
  },

  /* ---- BlankLayout 包裹的错误页 ---- */
  {
    path: '/403',
    component: () => import('@/layouts/BlankLayout.vue'),
    children: [
      {
        path: '',
        name: 'Forbidden',
        component: () => import('@/views/error/403.vue'),
        meta: { title: '无权限', keepAlive: false, public: true },
      },
    ],
  },
  {
    path: '/404',
    component: () => import('@/layouts/BlankLayout.vue'),
    children: [
      {
        path: '',
        name: 'NotFound',
        component: () => import('@/views/error/404.vue'),
        meta: { title: '页面不存在', keepAlive: false, public: true },
      },
    ],
  },

  /* ---- 登录后的主框架 ---- */
  {
    path: '/',
    component: () => import('@/layouts/BasicLayout.vue'),
    redirect: '/dashboard',
    children: [
      /* P02 工作台 */
      {
        path: 'dashboard',
        name: 'Dashboard',
        component: () => import('@/views/dashboard/index.vue'),
        meta: {
          title: '工作台',
          icon: 'Odometer',
          perm: 'dashboard:view',
          roles: ['ADMIN', 'WAREHOUSE', 'SALES'],
          keepAlive: true,
        },
      },
      /* P03 商品管理（已实现：KPI + 分页表格 + 增删改） */
      {
        path: 'base/product',
        name: 'Product',
        component: () => import('@/views/base/product/index.vue'),
        meta: {
          title: '商品管理',
          icon: 'Goods',
          perm: 'product:list',
          roles: ['ADMIN', 'WAREHOUSE', 'SALES'],
          keepAlive: true,
        },
      },
      /* P04 商品分类（已实现：两级树形表格） */
      {
        path: 'base/category',
        name: 'Category',
        component: () => import('@/views/base/category/index.vue'),
        meta: {
          title: '商品分类',
          icon: 'Menu',
          perm: 'category:list',
          roles: ['ADMIN', 'WAREHOUSE', 'SALES'],
          keepAlive: false,
        },
      },
      /* P05 供应商管理（已实现：搜索 + 分页表格 + 增删改 + 启停） */
      {
        path: 'base/supplier',
        name: 'Supplier',
        component: () => import('@/views/base/supplier/index.vue'),
        meta: {
          title: '供应商管理',
          icon: 'Shop',
          perm: 'supplier:list',
          roles: ['ADMIN', 'WAREHOUSE'],
          keepAlive: true,
        },
      },
      /* P06 客户管理（已实现：搜索 + 分页表格 + 增删改 + 启停 + 等级） */
      {
        path: 'base/customer',
        name: 'Customer',
        component: () => import('@/views/base/customer/index.vue'),
        meta: {
          title: '客户管理',
          icon: 'User',
          perm: 'customer:list',
          roles: ['ADMIN', 'SALES'],
          keepAlive: true,
        },
      },
      /* P07 采购入库 */
      {
        path: 'purchase/inbound',
        name: 'Inbound',
        component: () => import('@/views/purchase/inbound/index.vue'),
        meta: {
          title: '采购入库',
          icon: 'ShoppingCart',
          perm: 'inbound:list',
          roles: ['ADMIN', 'WAREHOUSE'],
          keepAlive: true,
        },
      },
      /* P09 销售出库 */
      {
        path: 'sale/outbound',
        name: 'Outbound',
        component: () => import('@/views/sale/outbound/index.vue'),
        meta: {
          title: '销售出库',
          icon: 'Sell',
          perm: 'outbound:list',
          /*
           * 必须带上 WAREHOUSE：制单是 ADMIN + SALES（outbound:edit），
           * 但**审核是 ADMIN + WAREHOUSE**（outbound:audit，D58-2）。
           * 守卫第 4 步按 meta.roles 拦人，漏了仓管就等于仓管进不了审核入口。
           */
          roles: ['ADMIN', 'SALES', 'WAREHOUSE'],
          keepAlive: true,
        },
      },
      /* P11 实时库存 */
      {
        path: 'inventory/stock',
        name: 'Stock',
        component: () => import('@/views/inventory/stock/index.vue'),
        meta: {
          title: '实时库存',
          icon: 'Box',
          perm: 'inventory:view',
          roles: ['ADMIN', 'WAREHOUSE', 'SALES'],
          keepAlive: true,
        },
      },
      /* P12 库存预警 */
      {
        path: 'inventory/alert',
        name: 'Alert',
        component: () => import('@/views/inventory/alert/index.vue'),
        meta: {
          title: '库存预警',
          icon: 'WarningFilled',
          perm: 'alert:view',
          roles: ['ADMIN', 'WAREHOUSE', 'SALES'],
          keepAlive: true,
        },
      },
      /* P13 库存盘点 */
      {
        path: 'inventory/stocktaking',
        name: 'Stocktaking',
        component: () => import('@/views/inventory/stocktaking/index.vue'),
        meta: {
          title: '库存盘点',
          icon: 'Finished',
          perm: 'stocktake:list',
          roles: ['ADMIN', 'WAREHOUSE'],
          keepAlive: false,
        },
      },
      /* P14 库存流水 */
      {
        path: 'inventory/transaction',
        name: 'Transaction',
        component: () => import('@/views/inventory/transaction/index.vue'),
        meta: {
          title: '库存流水',
          icon: 'Tickets',
          perm: 'transaction:view',
          roles: ['ADMIN', 'WAREHOUSE'],
          keepAlive: true,
        },
      },
      /* P15 销量报表 */
      {
        path: 'report/sales',
        name: 'ReportSales',
        component: () => import('@/views/report/sales/index.vue'),
        meta: {
          title: '销量报表',
          icon: 'Histogram',
          perm: 'report:sales',
          roles: ['ADMIN', 'WAREHOUSE', 'SALES'],
          keepAlive: false,
        },
      },
      /* P16 利润报表（仅 ADMIN，D10） */
      {
        path: 'report/profit',
        name: 'ReportProfit',
        component: () => import('@/views/report/profit/index.vue'),
        meta: {
          title: '利润报表',
          icon: 'TrendCharts',
          perm: 'report:profit',
          roles: ['ADMIN'],
          keepAlive: false,
        },
      },
      /* P17 用户管理（仅 ADMIN）。已实现：用户 / 角色权限 两个 Tab */
      {
        path: 'system/user',
        name: 'SystemUser',
        component: () => import('@/views/system/user/index.vue'),
        meta: {
          title: '用户管理',
          icon: 'UserFilled',
          perm: 'user:list',
          roles: ['ADMIN'],
          keepAlive: true,
        },
      },
    ],
  },

  /* ---- 兜底：未匹配到任何路由记录（守卫第 5 步） ---- */
  {
    path: '/:pathMatch(.*)*',
    component: () => import('@/layouts/BlankLayout.vue'),
    children: [
      {
        path: '',
        name: 'CatchAll',
        component: () => import('@/views/error/404.vue'),
        meta: { title: '页面不存在', keepAlive: false, public: true },
      },
    ],
  },
]

const router = createRouter({
  history: createWebHistory(),
  routes,
  scrollBehavior: () => ({ top: 0 }),
})

/* -------------------------------------------------------------------------- */
/* 守卫（§3.3 六步）                                                            */
/* -------------------------------------------------------------------------- */

router.beforeEach(async (to) => {
  const userStore = useUserStore()
  const token = getToken()

  // 第 1 步：目标 /login 且已有 token → 直接进工作台
  if (to.path === '/login' && token) {
    return { path: '/dashboard' }
  }

  // 第 2 步：无 token 且目标不是公开页 → 去登录，并带上回跳地址
  if (!token && !to.meta.public) {
    return {
      path: '/login',
      query: { redirect: encodeURIComponent(to.fullPath) },
    }
  }

  // 公开页（登录 / 403 / 404）不需要用户信息
  if (to.meta.public) return true

  // 第 3 步：有 token 但用户信息还没加载 → 拉 #2，失败清 token 走第 2 步
  if (!userStore.loaded) {
    try {
      await userStore.fetchUserInfo()
    } catch {
      // 401 已由 request.ts 清 token；这里只负责回到登录页
      return {
        path: '/login',
        query: { redirect: encodeURIComponent(to.fullPath) },
      }
    }
  }

  // 第 4 步：角色守卫。没有权限 → 403（**不是 404**）
  const roles = to.meta.roles as string[] | undefined
  if (roles && roles.length && !roles.includes(userStore.roleCode)) {
    ElMessage.warning('当前角色无此操作权限，请联系系统管理员')
    return { path: '/403' }
  }

  // 第 5 步：未匹配到任何路由记录 → 404
  if (!to.matched.length) return { path: '/404' }

  // 第 6 步：放行
  return true
})

router.afterEach((to) => {
  const title = (to.meta.title as string) || ''
  document.title = title
    ? `${title} · 存易通 · 小微企业进销存管理系统`
    : '存易通 · 小微企业进销存管理系统'
})

export default router
