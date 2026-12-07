/**
 * mock/dashboard.mock.ts
 * ---------------------------------------------------------------------------
 * 对应契约：docs/site-spec.md §5.4「工作台 /api/dashboard」
 * 覆盖接口编号：#5 GET /api/dashboard/summary（权限 dashboard:view）
 *
 * 字段裁撤口径（§5.4 + D10 + D20 + **D45**）：
 *   - `monthProfit`：仅 ADMIN 返回数值，WAREHOUSE / SALES 返回 **null**
 *     （前端靠 null 判断整张卡片消失，不得用 0 / '--' 占位，也不得留空白格）
 *   - `stockTotalAmount`：**仅 SALES 返回 null**，ADMIN / WAREHOUSE 返回数值
 *     （D45：D10 保护的是「利润」不是「成本」；实时库存与库存总值是仓管员的核心作业数据）
 *
 * ⚠ 数字来源说明：工作台的销售额 / 利润是 **D24/D25 演示链路的定格值**
 * （185 × 26.00 = 4810.00，成本 185 × 19.0000 = 3515.00，毛利 1295.00，毛利率 26.92%），
 * 不是从 orders 数组实时聚合出来的。理由：**BR-70-1 明确规定 summary 严禁前端计算、
 * 必须由后端聚合返回**，mock 阶段再写一个聚合引擎没有意义，联调后由后端返回真值。
 * 因此这里不要出现「两张表数字对不上」的疑问——把它当成后端返回的一坨现成结果即可。
 * ---------------------------------------------------------------------------
 */

import type { MockMethod } from 'vite-plugin-mock'
import { ok, bizFail, lastDays } from './types'
import { currentUser } from './auth.mock'
import { stocks, alerts, inboundOrders, outboundOrders, stocktakes } from './db'

/** 演示链路定格值（D24 / D25） */
const DEMO = {
  salesAmount: 4810.0, // 185 × 26.00
  costAmount: 3515.0, // 185 × 19.0000（移动加权平均价，不是首次进价）
  grossProfit: 1295.0, // 4810.00 - 3515.00
  quantity: 185, // 出库 185 箱，库存 198 → 13
  salePrice: 26.0,
}

const dashboardMock: MockMethod[] = [
  {
    url: '/api/dashboard/summary',
    method: 'get',
    response: ({ headers }: { headers: Record<string, unknown> }) => {
      const user = currentUser(headers)
      if (!user) return bizFail.unauthorized()
      if (!user.permissions.includes('dashboard:view')) return bizFail.forbidden()

      const isAdmin = user.roleCode === 'ADMIN'
      // ★ D45：成本类字段只裁 SALES。仓管员的核心作业页要看均价与库存总值（§2.2 WAREHOUSE = ✔），
      //   D10 保护的是「利润」不是「成本」，一刀切裁掉会让仓管没法干活。
      const hideCost = user.roleCode === 'SALES'

      // 待审核 = 三类单据里 status=1 的合计
      const pendingAuditCount =
        inboundOrders.filter((o) => o.status === 1).length +
        outboundOrders.filter((o) => o.status === 1).length +
        stocktakes.filter((o) => o.status === 1).length

      // 未处理预警
      const alertPendingCount = alerts.filter((a) => a.status === 0).length

      // 库存总金额 = Σ 数量 × 移动加权均价（成本口径）
      const stockTotalAmount =
        Math.round(stocks.reduce((sum, s) => sum + s.quantity * s.avgCost, 0) * 100) / 100

      // 近 7 日趋势：mock 只造了 1 笔已完成出库单，故只有当日有值，其余补 0（缺失日期补 0）
      const days = lastDays(7)
      const trend = days.map((date, i) => ({
        date,
        amount: i === days.length - 1 ? DEMO.salesAmount : 0,
      }))

      return ok({
        todaySalesAmount: DEMO.salesAmount,
        todayOrderCount: 1,
        monthSalesAmount: DEMO.salesAmount,
        // ★ 非 ADMIN 返回 null，前端整卡隐藏
        monthProfit: isAdmin ? DEMO.grossProfit : null,
        // ★ D45：ADMIN / WAREHOUSE 返回数值，SALES 返回 null（前端整卡隐藏，不用 0 / '--' 占位）
        stockTotalAmount: hideCost ? null : stockTotalAmount,
        alertPendingCount,
        pendingAuditCount,
        trend,
        topProducts: [
          { productName: 'A4复印纸 70g', quantity: DEMO.quantity, amount: DEMO.salesAmount },
          { productName: '人体工学办公椅', quantity: 12, amount: 5760.0 },
          { productName: '中性笔 0.5mm 黑色', quantity: 240, amount: 1560.0 },
        ],
        todoList: [
          {
            type: 'AUDIT',
            title: '待我审核的单据',
            count: pendingAuditCount,
            url: '/purchase/inbound',
          },
          {
            type: 'ALERT',
            title: '待处理的库存预警',
            count: alertPendingCount,
            url: '/inventory/alert',
          },
        ],
      })
    },
  },
]

export default dashboardMock
