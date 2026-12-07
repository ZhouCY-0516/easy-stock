/**
 * mock/report.mock.ts
 * ---------------------------------------------------------------------------
 * 对应契约：docs/site-spec.md §5.14「报表 /api/reports」+ D20 参数扩展说明
 * 覆盖接口编号：
 *   #57 GET /api/reports/sales/summary   销量排名分页 **＋ summary 汇总对象**（D20①）  report:sales
 *   #58 GET /api/reports/sales/trend     销量趋势 [{ date, value }]，缺失日期补 0     report:sales
 *   #59 GET /api/reports/profit/summary  利润汇总（**仅 ADMIN，其它角色 403**）       report:profit
 *   #60 GET /api/reports/profit/list     利润排名分页 **＋ 可选 trend**（D20①）      report:profit
 *
 * 【利润口径（答辩标准答案，D25）】
 *   salesAmount = Σ 出库明细 amount            = 185 × 26.00      = 4810.00
 *   costAmount  = Σ (明细 quantity × unit_cost) = 185 × 19.0000    = 3515.00
 *                                               （unit_cost 取出库审核那一刻的移动加权均价快照，
 *                                                 因此入库价波动不会污染历史利润）
 *   grossProfit = 4810.00 - 3515.00 = 1295.00
 *   grossProfitRate = 1295 / 4810 = 0.2692（26.92%）
 *
 * 【BR-70-3 / AC-3.12.12 · 必守】
 *   summary.grossProfit：ADMIN 返回数值，**WAREHOUSE / SALES 返回 null**。
 *   不得返回 0 占位 —— 前端会渲染出「毛利 ¥0.00」，同样是泄露，且比 null 更难发现。
 *   前端纪律：null 时整卡隐藏，不用破折号 / '--' / 0 占位，也不留空白格。
 *
 * 【D20 结算口径补充】
 *   WAREHOUSE 的金额列同样返回 null（隐藏金额列）；SALES 按「仅本人单据」口径聚合。
 *   ⚠ 这两条写在 D20 说明里、没写进 §5.14 的响应列，mock 按 D20 实现；
 *     若主理人认为应以 §5.14 为准，改本文件 `maskAmount` 一处即可。
 *
 * 【BR-70-1】summary 由后端聚合返回，**前端严禁拉明细在浏览器里累加**（分页只给得到当前页）。
 * ---------------------------------------------------------------------------
 */

import type { MockMethod } from 'vite-plugin-mock'
import { ok, bizFail, toPage, readPage, lastDays, money, rate } from './types'
import { currentUser } from './auth.mock'

/** 演示链路定格值（D24 / D25） */
const DEMO = {
  quantity: 185,
  salePrice: 26.0,
  salesAmount: 4810.0, // 185 × 26.00
  costAmount: 3515.0, // 185 × 19.0000
  grossProfit: 1295.0, // 4810.00 - 3515.00
  unitCost: 19.0,
  orderNo: 'CK20241108000001',
  productName: 'A4复印纸 70g',
  categoryName: '纸品',
  customerName: '启明科技有限公司',
  month: '2024-11',
}

/** groupBy 决定 groupKey 取什么维度（排名表按什么分组，与时间粒度正交） */
function groupKeyOf(groupBy: string): string {
  switch (groupBy) {
    case 'CATEGORY':
      return DEMO.categoryName
    case 'CUSTOMER':
      return DEMO.customerName
    case 'MONTH':
      return DEMO.month
    case 'PRODUCT':
    default:
      return DEMO.productName
  }
}

/** 近 6 个自然月（yyyy-MM），供 trendGroupBy=MONTH 使用 */
function lastMonths(n: number): string[] {
  const out: string[] = []
  const base = new Date()
  for (let i = n - 1; i >= 0; i -= 1) {
    const d = new Date(base.getFullYear(), base.getMonth() - i, 1)
    out.push(`${d.getFullYear()}-${String(d.getMonth() + 1).padStart(2, '0')}`)
  }
  return out
}

const reportMock: MockMethod[] = [
  /* #57 销量报表排名 + summary */
  {
    url: '/api/reports/sales/summary',
    method: 'get',
    response: ({ query, headers }: { query: Record<string, unknown>; headers: Record<string, unknown> }) => {
      const user = currentUser(headers)
      if (!user) return bizFail.unauthorized()
      if (!user.permissions.includes('report:sales')) return bizFail.forbidden()

      const startDate = String(query?.startDate ?? '').trim()
      const endDate = String(query?.endDate ?? '').trim()
      if (!startDate) return bizFail.badRequest('请选择开始日期')
      if (!endDate) return bizFail.badRequest('请选择结束日期')

      const isAdmin = user.roleCode === 'ADMIN'
      const isWarehouse = user.roleCode === 'WAREHOUSE'
      // WAREHOUSE 隐藏金额列：金额类字段一律 null（D20）
      const maskAmount = (v: number) => (isWarehouse ? null : money(v))

      const groupBy = String(query?.groupBy ?? 'PRODUCT').toUpperCase()
      // 演示链路只造了 1 笔已完成出库单，故排名表只有 1 行；
      // 想看多行排行，先把 mock 里其它草稿 / 待审出库单审核通过即可。
      const records = [
        {
          rank: 1,
          groupKey: groupKeyOf(groupBy),
          quantity: DEMO.quantity,
          amount: maskAmount(DEMO.salesAmount),
          orderCount: 1,
          avgPrice: maskAmount(DEMO.salePrice),
        },
      ]

      return toPage(records, readPage(query), {
        summary: {
          salesAmount: maskAmount(DEMO.salesAmount),
          orderCount: 1,
          totalQuantity: DEMO.quantity,
          // ★ 仅 ADMIN 返回毛利；WAREHOUSE / SALES 为 null，前端整卡隐藏
          grossProfit: isAdmin ? DEMO.grossProfit : null,
        },
      })
    },
  },

  /* #58 销量趋势（按天，缺失日期补 0） */
  {
    url: '/api/reports/sales/trend',
    method: 'get',
    response: ({ query, headers }: { query: Record<string, unknown>; headers: Record<string, unknown> }) => {
      const user = currentUser(headers)
      if (!user) return bizFail.unauthorized()
      if (!user.permissions.includes('report:sales')) return bizFail.forbidden()

      const type = String(query?.type ?? 'AMOUNT').toUpperCase()
      const startDate = String(query?.startDate ?? '').trim()
      const endDate = String(query?.endDate ?? '').trim()

      // 传了完整区间就按区间出点，否则给近 7 日（mock 不做真实日期聚合）
      const days =
        startDate && endDate && startDate <= endDate ? buildRange(startDate, endDate) : lastDays(7)
      const value = type === 'QUANTITY' ? DEMO.quantity : DEMO.salesAmount
      return ok(days.map((date, i) => ({ date, value: i === days.length - 1 ? value : 0 })))
    },
  },

  /* #59 利润汇总（仅 ADMIN，其它角色 403） */
  {
    url: '/api/reports/profit/summary',
    method: 'get',
    response: ({ query, headers }: { query: Record<string, unknown>; headers: Record<string, unknown> }) => {
      const user = currentUser(headers)
      if (!user) return bizFail.unauthorized()
      if (!user.permissions.includes('report:profit')) {
        // ★ 契约原文：非 ADMIN 返回 403
        return bizFail.forbidden('利润报表仅系统管理员可见')
      }
      if (!String(query?.startDate ?? '').trim()) return bizFail.badRequest('请选择开始日期')
      if (!String(query?.endDate ?? '').trim()) return bizFail.badRequest('请选择结束日期')

      return ok({
        totalSalesAmount: DEMO.salesAmount,
        totalCostAmount: DEMO.costAmount,
        grossProfit: DEMO.grossProfit,
        grossProfitRate: rate(DEMO.grossProfit, DEMO.salesAmount), // 0.2692，除零返回 0
        orderCount: 1,
        productCount: 1,
      })
    },
  },

  /* #60 利润排名分页 + 可选 trend（trendGroupBy=DAY|MONTH 时才返回 trend） */
  {
    url: '/api/reports/profit/list',
    method: 'get',
    response: ({ query, headers }: { query: Record<string, unknown>; headers: Record<string, unknown> }) => {
      const user = currentUser(headers)
      if (!user) return bizFail.unauthorized()
      if (!user.permissions.includes('report:profit')) {
        return bizFail.forbidden('利润报表仅系统管理员可见')
      }

      const groupBy = String(query?.groupBy ?? 'PRODUCT').toUpperCase()
      const records = [
        {
          rank: 1,
          groupKey: groupBy === 'MONTH' ? DEMO.month : DEMO.productName,
          quantity: DEMO.quantity,
          salesAmount: DEMO.salesAmount,
          costAmount: DEMO.costAmount,
          grossProfit: DEMO.grossProfit,
          grossProfitRate: rate(DEMO.grossProfit, DEMO.salesAmount),
        },
      ]

      // ★ D20：`trendGroupBy` **不传时行为与扩展前完全一致**（不返回 trend 字段）
      const trendGroupBy = String(query?.trendGroupBy ?? '').toUpperCase()
      if (!trendGroupBy) return toPage(records, readPage(query))

      const points =
        trendGroupBy === 'MONTH'
          ? lastMonths(6).map((date, i) => ({
              date,
              grossProfit: i === 5 ? DEMO.grossProfit : 0,
              grossProfitRate: i === 5 ? rate(DEMO.grossProfit, DEMO.salesAmount) : 0,
            }))
          : lastDays(7).map((date, i) => ({
              date,
              grossProfit: i === 6 ? DEMO.grossProfit : 0,
              grossProfitRate: i === 6 ? rate(DEMO.grossProfit, DEMO.salesAmount) : 0,
            }))

      return toPage(records, readPage(query), { trend: points })
    },
  },
]

/** 按起止日期生成连续的 yyyy-MM-dd 数组（含两端），供趋势「缺失日期补 0」 */
function buildRange(startDate: string, endDate: string): string[] {
  const out: string[] = []
  const cur = new Date(`${startDate}T00:00:00`)
  const end = new Date(`${endDate}T00:00:00`)
  if (Number.isNaN(cur.getTime()) || Number.isNaN(end.getTime())) return lastDays(7)
  while (cur <= end && out.length < 400) {
    out.push(
      `${cur.getFullYear()}-${String(cur.getMonth() + 1).padStart(2, '0')}-${String(cur.getDate()).padStart(2, '0')}`,
    )
    cur.setDate(cur.getDate() + 1)
  }
  return out.length ? out : lastDays(7)
}

export default reportMock
