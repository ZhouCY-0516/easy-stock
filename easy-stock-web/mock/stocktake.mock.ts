/**
 * mock/stocktake.mock.ts
 * ---------------------------------------------------------------------------
 * 对应契约：docs/site-spec.md §5.11「盘点 /api/stocktakes」
 * 覆盖接口编号：
 *   #45 GET    /api/stocktakes                 分页（列表不含 items）      stocktake:list
 *   #46 POST   /api/stocktakes                 建单，后端按商品生成明细行、自动带出账面快照  stocktake:edit
 *   #47 GET    /api/stocktakes/{id}            详情（含 items）            stocktake:list
 *   #48 PUT    /api/stocktakes/{id}            保存实盘数（仅草稿），后端算 diffQuantity      stocktake:edit
 *   #49 DELETE /api/stocktakes/{id}            仅草稿可删                  stocktake:edit
 *   #50 POST   /api/stocktakes/{id}/submit     0 → 1；未填实盘数 → 409     stocktake:edit
 *   #51 POST   /api/stocktakes/{id}/audit      1 → 2；差异行生成调整流水，库存校正为实盘数    stocktake:audit
 *
 * 明细行规则（契约原文）：**明细不可增删** —— 建单时由后端按商品生成，前端只允许填实盘数。
 * `unitPrice` 取参考进货价，`bookQuantity` 是建单那一刻的账面库存快照。
 *
 * 【D22】列表与详情一律下发 `statusLabel`（0 草稿 / 1 待审核 / 2 已完成 / 3 已冲销）。
 *
 * 【已知缺口 · 主理人已裁定，接口数守 69（D44）】
 *   `remark` **只能在 #46 建单时填写**，#48 的入参只有 `items`、无处改备注，草稿态也没有
 *   「改备注」接口，**不为此新增接口**。
 *   前端处理：编辑盘点单页面**不渲染备注输入框**，或渲染为禁用态并提示「备注仅在建单时填写」。
 * ---------------------------------------------------------------------------
 */

import type { MockMethod } from 'vite-plugin-mock'
import { ok, bizFail, toPage, readPage, csvNumbers, likeKeyword, between, tailId, idOf, now, money, today } from './types'
import { currentUser } from './auth.mock'
import {
  stocktakes,
  stocks,
  transactions,
  categories,
  products,
  stockOf,
  syncProductStock,
  nextId,
  nextOrderNo,
  STATUS_LABEL,
  type OrderRow,
  type OrderItemRow,
} from './db'

/** 实盘数是否已填写：diffQuantity 为 null 表示「这一行还没保存过实盘数」 */
const filled = (item: OrderItemRow): boolean => item.diffQuantity !== null && item.diffQuantity !== undefined

/**
 * 单据头合计：实盘总数 + **差异总额**（可为负）。
 *
 * 契约 §5.11 明确 `totalAmount` 是差异总额，不是「实盘数 × 参考进货价」的实盘金额。
 * 真库口径（主理人已查库确认）：盘亏 2 箱 @ 当前均价 19.0000 → 差异额 **−38.0000**。
 * `unitPrice` 保持「参考进货价」原义，**不参与差异额计算**（M5 已有断言防把它改成均价）。
 */
function recalcHead(order: OrderRow): void {
  order.totalQuantity = order.items.reduce((s, i) => s + (i.quantity ?? 0), 0)
  order.totalAmount = money(
    order.items.reduce((s, i) => {
      const diff = Number(i.diffQuantity ?? 0)
      // 差异额取**当前库存均价**，与真后端 / inv_transaction 同口径
      const avgCost = Number(stockOf(i.productId)?.avgCost ?? 0)
      return s + diff * avgCost
    }, 0),
  )
}

/** 按分类生成明细行；categoryId 为空 = 全盘 */
function buildItems(categoryId: string): OrderItemRow[] {
  const targets = stocks.filter((s) => !categoryId || s.categoryId === categoryId)
  return targets.map((s) => ({
    id: nextId.item(),
    productId: s.productId,
    productName: s.productName,
    spec: s.spec,
    unit: s.unit,
    // ★ `unitPrice` 是**参考进货价**（base_product.purchase_price），不是移动加权均价。
    //   真库 A4 的 purchase_price = 18.00、avg_cost = 19.0000，两者不是一回事；
    //   曾直接取 s.avgCost，等于拿均价冒充参考价（M5 有断言防这种凑数）。
    unitPrice: Number(products.find((p) => p.id === s.productId)?.purchasePrice ?? 0),
    quantity: s.quantity, // 建单时默认带账面数，盘点员再逐行改
    // 建单时 diff = 0，故明细金额也是 0（不是实盘总额）
    amount: 0,
    bookQuantity: s.quantity, // ★ 账面库存快照
    diffQuantity: 0,
    remark: '',
  }))
}

const stocktakeMock: MockMethod[] = [
  /* #45 分页列表（不含 items） */
  {
    url: '/api/stocktakes',
    method: 'get',
    response: ({ query, headers }: { query: Record<string, unknown>; headers: Record<string, unknown> }) => {
      const user = currentUser(headers)
      if (!user) return bizFail.unauthorized()
      // 与真后端 @RequirePermission("stocktake:list") 对齐
      if (!user.permissions.includes('stocktake:list')) return bizFail.forbidden()
      const statuses = csvNumbers(query?.status)
      const keyword = query?.keyword ?? ''
      const list = stocktakes
        .filter((o) => {
          if (statuses && !statuses.includes(o.status)) return false
          if (!between(o.orderDate, query?.startDate, query?.endDate)) return false
          if (!likeKeyword(keyword, o.orderNo)) return false
          return true
        })
        .sort((a, b) => (a.orderNo < b.orderNo ? 1 : -1))
        .map((o) => {
          // `createBy` / `auditRemark` 是 mock 内部字段（契约 StocktakeVO 没有），不能漏进 VO
          const { createBy, auditRemark, items, ...head } = o
          return head
        })
      return toPage(list, readPage(query))
    },
  },

  /* #46 建单：后端按商品生成明细行并带出账面库存快照 */
  {
    url: '/api/stocktakes',
    method: 'post',
    response: ({ url, body, headers }: { url: Record<string, any>; body: { categoryId?: string; remark?: string }; headers: Record<string, unknown> }) => {
      const user = currentUser(headers)
      if (!user) return bizFail.unauthorized()
      // 与真后端 @RequirePermission("stocktake:edit") 对齐（WAREHOUSE 可建单）
      if (!user.permissions.includes('stocktake:edit')) return bizFail.forbidden()

      const categoryId = idOf(body?.categoryId)
      if (categoryId && !categories.some((c) => c.id === categoryId)) {
        return bizFail.badRequest('盘点分类不存在')
      }
      const items = buildItems(categoryId)
      if (!items.length) return bizFail.conflict('该分类下没有可盘点的商品，请更换分类或改为全盘')

      const id = nextId.stocktake()
      const order: OrderRow = {
        id,
        orderNo: nextOrderNo('ST', stocktakes),
        categoryId: categoryId || null,
        orderDate: today(),
        totalQuantity: 0,
        totalAmount: 0,
        discountAmount: 0,
        payableAmount: 0,
        status: 0,
        statusLabel: STATUS_LABEL[0],
        costAmount: null,
        grossProfit: null,
        createBy: user.id,
        auditRemark: null,
        createByName: user.realName,
        createTime: now(),
        auditByName: null,
        auditTime: null,
        remark: String(body?.remark ?? ''),
        items,
      }
      recalcHead(order)
      stocktakes.unshift(order)
      return ok(id)
    },
  },

  /* #47 详情（含 items） */
  {
    url: '/api/stocktakes/:id',
    method: 'get',
    response: ({ url, headers }: { url: Record<string, any>; headers: Record<string, unknown> }) => {
      const user = currentUser(headers)
      if (!user) return bizFail.unauthorized()
      if (!user.permissions.includes('stocktake:list')) return bizFail.forbidden()
      const id = tailId(url)
      const order = stocktakes.find((o) => o.id === id)
      if (!order) return bizFail.notFound('盘点单不存在或已被删除')
      // 同上：详情 VO 也不带 createBy / auditRemark
      const { createBy, auditRemark, ...vo } = order
      return ok(vo)
    },
  },

  /* #48 保存实盘数（仅草稿），后端计算 diffQuantity */
  {
    url: '/api/stocktakes/:id',
    method: 'put',
    response: ({ url, body, headers }: { url: Record<string, any>; body: { items?: Array<{ id?: string; quantity?: number; remark?: string }> }; headers: Record<string, unknown> }) => {
      const user = currentUser(headers)
      if (!user) return bizFail.unauthorized()
      if (!user.permissions.includes('stocktake:edit')) return bizFail.forbidden()
      const id = tailId(url)
      const order = stocktakes.find((o) => o.id === id)
      if (!order) return bizFail.notFound('盘点单不存在或已被删除')
      if (order.status !== 0) {
        return bizFail.conflict(`单据当前状态为「${order.statusLabel}」，只有草稿可以保存实盘数`)
      }
      const incoming = body?.items ?? []
      if (!incoming.length) return bizFail.badRequest('实盘明细不能为空')

      for (const row of incoming) {
        const item = order.items.find((i) => i.id === idOf(row?.id))
        if (!item) continue
        const qty = Number(row?.quantity)
        if (!Number.isFinite(qty)) return bizFail.badRequest(`「${item.productName}」实盘数不是有效数字`)
        if (qty < 0) return bizFail.badRequest(`「${item.productName}」实盘数不能为负数`)
        item.quantity = qty
        item.remark = String(row?.remark ?? item.remark ?? '')
        // ★ 差异 = 实盘数 - 账面数，由后端算，前端不要自己算
        const diff = Math.round((qty - Number(item.bookQuantity ?? 0)) * 1000) / 1000
        item.diffQuantity = diff
        // ★ 明细金额 = 差异额（不是实盘金额）：diff × **当前库存均价**，盘亏为负。
        //   `unitPrice` 是参考进货价，保持原值、不参与本计算（真后端同口径）。
        item.amount = money(diff * Number(stockOf(item.productId)?.avgCost ?? 0))
      }
      recalcHead(order)
      return ok(null)
    },
  },

  /* #49 删除（仅草稿） */
  {
    url: '/api/stocktakes/:id',
    method: 'delete',
    response: ({ url, headers }: { url: Record<string, any>; headers: Record<string, unknown> }) => {
      const user = currentUser(headers)
      if (!user) return bizFail.unauthorized()
      if (!user.permissions.includes('stocktake:edit')) return bizFail.forbidden()
      const id = tailId(url)
      const idx = stocktakes.findIndex((o) => o.id === id)
      if (idx < 0) return bizFail.notFound('盘点单不存在或已被删除')
      if (stocktakes[idx].status !== 0) {
        return bizFail.conflict(
          `单据当前状态为「${stocktakes[idx].statusLabel}」，只有草稿可以删除`,
        )
      }
      stocktakes.splice(idx, 1)
      return ok(null)
    },
  },

  /* #50 提交审核 0 → 1；未填实盘数 → 409 */
  {
    url: '/api/stocktakes/:id/submit',
    method: 'post',
    response: ({ url, headers }: { url: Record<string, any>; headers: Record<string, unknown> }) => {
      const user = currentUser(headers)
      if (!user) return bizFail.unauthorized()
      if (!user.permissions.includes('stocktake:edit')) return bizFail.forbidden()
      const id = tailId(url)
      const order = stocktakes.find((o) => o.id === id)
      if (!order) return bizFail.notFound('盘点单不存在或已被删除')
      if (order.status !== 0) {
        return bizFail.conflict(`单据当前状态为「${order.statusLabel}」，不能重复提交`)
      }
      const blankIndex = order.items.findIndex((i) => !filled(i))
      if (blankIndex >= 0) {
        return bizFail.conflict(
          `第 ${blankIndex + 1} 行「${order.items[blankIndex].productName}」尚未填写实盘数，请先保存实盘数再提交`,
        )
      }
      order.status = 1
      order.statusLabel = STATUS_LABEL[1]
      return ok(null)
    },
  },

  /* #51 审核：差异行生成调整流水，库存校正为实盘数；盘亏导致负库存 → 409 */
  {
    url: '/api/stocktakes/:id/audit',
    method: 'post',
    response: ({ url, body, headers }: { url: Record<string, any>; body: { pass?: boolean; remark?: string }; headers: Record<string, unknown> }) => {
      const user = currentUser(headers)
      if (!user) return bizFail.unauthorized()
      // D19：确认调整仅 ADMIN（真后端 @RequirePermission("stocktake:audit")）。
      // WAREHOUSE 直连这里必须 403，而不是靠前端隐藏按钮来挡。
      if (!user.permissions.includes('stocktake:audit')) return bizFail.forbidden()
      const id = tailId(url)
      const order = stocktakes.find((o) => o.id === id)
      if (!order) return bizFail.notFound('盘点单不存在或已被删除')
      if (order.status !== 1) {
        return bizFail.conflict(`单据当前状态为「${order.statusLabel}」，不在待审核状态`)
      }

      const pass = body?.pass === true
      if (!pass) {
        if (!String(body?.remark ?? '').trim()) return bizFail.badRequest('驳回时必须填写驳回原因')
        order.status = 0
        order.statusLabel = STATUS_LABEL[0]
        order.remark = `驳回原因：${body?.remark}`
        return ok(null)
      }

      // 先校验，全部通过再动库存
      for (const item of order.items) {
        if (Number(item.quantity ?? 0) < 0) {
          return bizFail.conflict(`「${item.productName}」实盘数为负数，不能审核`)
        }
        if (!stockOf(item.productId)) {
          return bizFail.conflict(`「${item.productName}」尚未初始化库存记录，请联系管理员`)
        }
      }

      order.items.forEach((item) => {
        const stock = stockOf(item.productId)!
        const diff = Number(item.diffQuantity ?? 0)
        const before = stock.quantity
        // ★ 增量式：after = **审核那一刻的当前库存** + diff，不是建单时的实盘数绝对值。
        //   与 D17 冲销「禁止快照赋值、必须逆运算」同类：绝对值会静默抹掉「建单到审核之间
        //   夹进来的其它出库/入库」。流水 afterQuantity 与库存校正值必须用同一个 after。
        const after = Math.round((before + diff) * 1000) / 1000
        if (diff !== 0) {
          transactions.unshift({
            id: nextId.transaction(),
            productId: item.productId,
            productName: item.productName,
            bizType: diff > 0 ? 'STOCKTAKE_PROFIT' : 'STOCKTAKE_LOSS',
            bizOrderNo: order.orderNo,
            quantity: diff, // 盘盈为正、盘亏为负
            beforeQuantity: before,
            afterQuantity: after,
            unitCost: stock.avgCost, // 盘点不重算均价（D25：盘亏 2 箱后均价仍为 19.0000）
            // ★ 金额跟 quantity 的符号走（真库实测：盘亏 2 箱 @19.0000 → −38.0000）。
            //   这里曾写 Math.abs(diff)，会把盘亏写成 +38，与真库相反。
            amount: money(diff * stock.avgCost),
            createByName: user.realName,
            createTime: now(),
          })
        }
        // ★ 库存按增量校正（与流水 afterQuantity 同一个 after），不用实盘绝对值
        stock.quantity = after
      })

      order.status = 2
      order.statusLabel = STATUS_LABEL[2]
      order.auditByName = user.realName
      order.auditTime = now()
      syncProductStock()
      return ok(null)
    },
  },
]

export default stocktakeMock
