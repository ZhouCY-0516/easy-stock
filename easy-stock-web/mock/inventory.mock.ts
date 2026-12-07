/**
 * mock/inventory.mock.ts
 * ---------------------------------------------------------------------------
 * 对应契约：docs/site-spec.md §5.12「库存 /api/inventory」
 * 覆盖接口编号：
 *   #52 GET /api/inventory/stocks       实时库存分页（inventory:view）
 *   #53 GET /api/inventory/transactions 库存流水分页（transaction:view）
 *
 * `StockVO.totalAmount` = quantity × avgCost，由后端算好后下发（前端只负责 toFixed(2)）。
 * 流水 `bizType` 支持 D18③/D20 逗号分隔多值：`bizType=INBOUND,REVERSE`。
 *
 * 【D45 · 成本类字段的角色裁剪（主理人 2024 冻结）】
 *   `StockVO.avgCost` / `totalAmount`：**仅 SALES 返回 null**，ADMIN / WAREHOUSE 返回数值。
 *   理由（答辩要能说出来）：D10 保护的是「**利润**」不是「**成本**」；
 *   实时库存是仓管员的核心作业页（§2.2 WAREHOUSE = ✔），盘点与成本核算都要看均价，
 *   一刀切裁掉会让仓管没法干活；销售员只管卖货，成本对他无意义且属敏感数据，故只裁 SALES。
 *   前端纪律：null 时**整列隐藏**，不用 0 / '--' 占位，也不留空白格。
 *
 *   `#53 TransactionVO.unitCost / amount` 同样只裁 SALES，但 SALES 本就没有
 *   `transaction:view` 权限、在 #53 上会被 403 挡在门外，取不到数据，故该分支无法触达、
 *   保持现状即可（见下方 #53 处理器的注释）。
 * ---------------------------------------------------------------------------
 */

import type { MockMethod } from 'vite-plugin-mock'
import { ok, bizFail, toPage, readPage, csvStrings, likeKeyword, between, idOf, money } from './types'
import { currentUser } from './auth.mock'
import { stocks, transactions, syncProductStock } from './db'

const inventoryMock: MockMethod[] = [
  /* #52 实时库存 */
  {
    url: '/api/inventory/stocks',
    method: 'get',
    response: ({ query, headers }: { query: Record<string, unknown>; headers: Record<string, unknown> }) => {
      const user = currentUser(headers)
      if (!user) return bizFail.unauthorized()
      if (!user.permissions.includes('inventory:view')) return bizFail.forbidden()

      syncProductStock()
      const categoryId = idOf(query?.categoryId)
      const alertOnly = String(query?.alertOnly ?? '') === 'true'
      const keyword = query?.keyword ?? ''
      // ★ D45：成本只裁 SALES（ADMIN / WAREHOUSE 正常返回）
      const hideCost = user.roleCode === 'SALES'

      const list = stocks
        .filter((s) => {
          if (categoryId && s.categoryId !== categoryId) return false
          if (alertOnly && s.quantity >= s.minStock && (s.maxStock <= 0 || s.quantity <= s.maxStock)) {
            return false
          }
          if (!likeKeyword(keyword, s.productName, s.productCode, s.categoryName)) return false
          return true
        })
        .map((s) => ({
          productId: s.productId,
          productCode: s.productCode,
          productName: s.productName,
          spec: s.spec,
          unit: s.unit,
          categoryName: s.categoryName,
          quantity: s.quantity,
          // ★ D45：SALES 看不到成本单价与库存总值
          avgCost: hideCost ? null : s.avgCost,
          totalAmount: hideCost ? null : money(s.quantity * s.avgCost),
          minStock: s.minStock,
          maxStock: s.maxStock,
          // 低于下限 LOW / 高于上限 HIGH（maxStock 为 0 时不判上限）
          alertFlag:
            s.quantity < s.minStock
              ? 'LOW'
              : s.maxStock > 0 && s.quantity > s.maxStock
                ? 'HIGH'
                : 'NORMAL',
        }))
      return toPage(list, readPage(query))
    },
  },

  /* #53 库存流水 */
  {
    url: '/api/inventory/transactions',
    method: 'get',
    response: ({ query, headers }: { query: Record<string, unknown>; headers: Record<string, unknown> }) => {
      const user = currentUser(headers)
      if (!user) return bizFail.unauthorized()
      // SALES 没有 transaction:view，在这一步就被 403 挡住，
      // 因此 D45 里「TransactionVO.unitCost / amount 仅 SALES 为 null」的分支实际上不可达。
      if (!user.permissions.includes('transaction:view')) return bizFail.forbidden()

      const productId = idOf(query?.productId)
      const bizTypes = csvStrings(query?.bizType)
      const list = transactions
        .filter((t) => {
          if (productId && t.productId !== productId) return false
          if (bizTypes && !bizTypes.includes(t.bizType)) return false
          if (!between(t.createTime.slice(0, 10), query?.startDate, query?.endDate)) return false
          return true
        })
        .sort((a, b) => (a.createTime < b.createTime ? 1 : -1))
      return toPage(list, readPage(query))
    },
  },
]

export default inventoryMock
