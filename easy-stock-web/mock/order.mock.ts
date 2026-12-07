/**
 * mock/order.mock.ts
 * ---------------------------------------------------------------------------
 * 对应契约：docs/site-spec.md §5.9「采购入库单 /api/inbound-orders」
 *                              §5.10「销售出库单 /api/outbound-orders」
 *                              §4.6 单据状态机（草稿0 / 待审核1 / 已完成2 / 已冲销3）
 *                              §6.3 防超卖方案
 * 覆盖接口编号：
 *   #29 GET    /api/inbound-orders                 分页（列表不含 items）
 *   #30 GET    /api/inbound-orders/{id}            详情（含 items）
 *   #31 POST   /api/inbound-orders                 新建，落库为 0 草稿
 *   #32 PUT    /api/inbound-orders/{id}            仅草稿可改（inbound:edit）
 *   #33 DELETE /api/inbound-orders/{id}            仅草稿可删
 *   #34 POST   /api/inbound-orders/{id}/submit     0 → 1
 *   #35 POST   /api/inbound-orders/{id}/audit      1 → 2 加库存并重算均价 / 驳回回 0
 *   #36 POST   /api/inbound-orders/{id}/reverse    2 → 3，反向流水回滚库存
 *   #37 GET    /api/outbound-orders                分页（costAmount / grossProfit 仅 ADMIN）
 *   #38 GET    /api/outbound-orders/{id}           详情（含 items）
 *   #39 POST   /api/outbound-orders                新建草稿，单价默认取 salePrice
 *   #40 PUT    /api/outbound-orders/{id}           仅草稿可改
 *   #41 DELETE /api/outbound-orders/{id}           仅草稿可删
 *   #42 POST   /api/outbound-orders/{id}/submit    0 → 1
 *   #43 POST   /api/outbound-orders/{id}/audit     1 → 2 扣库存（**防超卖**）/ 驳回回 0
 *   #44 POST   /api/outbound-orders/{id}/reverse   2 → 3，反向流水回滚库存
 *
 * 【D43 硬约束 · 不伪造库存凭空变化】
 *   #43 出库审核会**真的**校验账面库存：数量超过账面库存时返回 409、库存**一分不动**，
 *   message 点名具体商品并给出缺口（后端原文风格，前端 ElMessage.warning 原样展示）。
 *   预置的 `CK20241110000001`（50 箱 vs 账面 13 箱）就是拿来验收这条的：
 *   审核它必然返回「商品【A4复印纸 70g】当前账面库存 13 箱，本次出库 50 箱，缺口 37 箱」。
 *
 * 【D22】所有单据 VO 一律随接口下发 `statusLabel`，前端优先渲染该字段。
 *
 * 【D58-4 · 成本类字段的角色裁剪】
 *   `OutboundVO.items[].unitCost`：**非 ADMIN 一律 null**（与真实后端一致，be-dev M4 实测）。
 *   这条此前按 D45 写成「仅 SALES 为 null、WAREHOUSE 返回数值」，已按后端实际行为订正。
 *   `costAmount` / `grossProfit`：**仅 ADMIN**（利润口径，D10）。
 *   ⚠ 契约 `InboundVO.items` 里**没有** unitCost 字段，因此入库审核只重算 `inv_stock.avgCost`、
 *   不把均价写回明细行，避免多返回契约外字段。
 * 【D21】明细 `unitPrice` 校验 `>= 0`（允许 0 元赠品），提示文案必须写「单价不能为负数」；
 *        `quantity` 校验 `> 0`，提示写「数量必须大于 0」。两者约束不同，不要写反。
 *
 * 【⚠ mock 跨文件状态隔离（重要，撞上时先看这条）】
 *   `vite-plugin-mock` 用 esbuild **逐文件**打包各个 `*.mock.ts`，于是 `mock/db.ts` 被复制进
 *   每一个 bundle，**每个 mock 文件各有一份自己的内存数据**。后果：
 *     - 本文件 `#35` 入库审核会把库存从 13 加到 33，但这只改到「order.mock.ts 这一份」；
 *     - `GET /api/products/{id}`（base.mock.ts）与 P11 实时库存（inventory.mock.ts）
 *       读的是**另外两份**，仍显示 13。
 *   这不是 bug，也不是本次改动引入的；`vite-plugin-mock` 层面无法共享模块状态
 *   （早先 `auth.mock.ts` 的 `tokenMap` 全 401 就是同一个根因，那里已改成无状态 token 绕开）。
 *   **要验跨模块的库存联动，请用真后端联调，不要拿 dev 的 mock 当证据。**
 *   同 bundle 内的联动是真实的（M4 出库单就在本文件里，能看到这里加过的库存）。
 * ---------------------------------------------------------------------------
 */

import type { MockMethod } from 'vite-plugin-mock'
import {
  ok,
  bizFail,
  toPage,
  readPage,
  csvNumbers,
  likeKeyword,
  between,
  tailId,
  idOf,
  now,
  money,
  rate,
  type Result,
} from './types'
import { currentUser } from './auth.mock'
import {
  inboundOrders,
  outboundOrders,
  products,
  stocks,
  transactions,
  suppliers,
  customers,
  stockOf,
  applyInboundCost,
  syncProductStock,
  nextId,
  nextOrderNo,
  STATUS_LABEL,
  type OrderRow,
  type OrderItemRow,
} from './db'

/**
 * 审核时刻的库存快照（orderId → productId → {qtyAfter, avgAfter}），冲销（#36/#44）用它做两件事：
 *  ① 期间一致性校验（BR-RV-07）：当前数量 ≠ qtyAfter → 审核后又有其它单据动过该商品
 *     （继续入库 / 出库 / 盘点），成本无法精确回滚 → 409「单据数据异常，冲销已终止，
 *     请联系管理员核查（差异 X.XXXX）」，差异 = 数量差，4 位小数
 *  ② 值回滚（BR-RV-06，入库冲销）：newValue = qtyAfter × avgAfter − Σ行金额，
 *     均价 = round4(newValue / newQty)，与 be-dev `m5-reverse-selftest.py` 场景②
 *     「回到期初 avg 7.9999」逐位同口径
 * 只有**本次进程内**审核过的单据才有快照；种子单没有 → ① 无从比较（跳过），② 退化为纯数量逆运算。
 */
interface AuditStockSnap {
  /** 审核后数量 */
  qtyAfter: number
  /** 审核后均价（入库审核会变，出库审核不变） */
  avgAfter: number
}
const costSnapshot = new Map<string, Record<string, AuditStockSnap>>()

/**
 * 角色裁剪（§5.10 + D58-4，**以 be-dev M4 实测为准**）：
 *   - `costAmount` / `grossProfit`：仅 ADMIN（利润口径，D10）
 *   - `items[].unitCost`：**非 ADMIN 一律 null**（字段 key 在、值为 null，不是 0 也不是缺键）
 *
 * ⚠ 这里曾经写成「仅 SALES 为 null、WAREHOUSE 返回数值」（依据是 D45 的旧解释）。
 *   be-dev 交付 #37–#43 时实测确认真实后端是「非 ADMIN 全部 null」（openapi 原文也是
 *   「仅 ADMIN 可见，其余角色返回 null」），mock 已按**后端实际行为**对齐，
 *   免得联调时库里 WAREHOUSE 有数、联调后没有，白排查一轮。
 *
 *   前端纪律：非 ADMIN 整块不渲染（看角色，不看值真假）；ADMIN 下真遇到 null 渲染 —。
 */
function maskByRole(order: OrderRow, roleCode: string) {
  const isAdmin = roleCode === 'ADMIN'
  const hideCost = roleCode !== 'ADMIN'
  // `createBy` / `auditRemark` 是 mock 内部字段（契约 OrderVO 里**没有**这两个键，真后端也不下发），
  // 前者供自审拦截按 id 比对、后者是冲销原因的落点（真库 audit_remark）。
  // VO 必须把它们摘掉，否则前端会拿到契约外字段，联调时对不上。
  const { createBy, auditRemark, ...head } = order
  return {
    ...head,
    costAmount: isAdmin ? order.costAmount : null,
    grossProfit: isAdmin ? order.grossProfit : null,
    items: order.items.map((it) => {
      // 入库明细（`InboundVO.items`）契约里本就没有 unitCost 字段：
      // 明细行上没这个值时**整键不返回**，不要塞一个 undefined 进去污染 VO。
      if (it.unitCost === undefined) {
        const { unitCost, ...rest } = it
        return rest as OrderItemRow
      }
      return { ...it, unitCost: hideCost ? null : it.unitCost }
    }),
  }
}

/**
 * `OutboundVO.grossProfitRate`（#37/#38，0–1 小数，后端补下发字段）的 mock 仿真：
 * 非 ADMIN / 已冲销单按真机口径下发 null；前端只做 percent() 格式化，不再自己除。
 * 只在出库 VO 上追加，入库 VO 契约没有这个字段，不能顺手塞进去。
 */
function outboundGrossRate(order: OrderRow, roleCode: string): number | null {
  if (roleCode !== 'ADMIN' || order.status === 3) return null
  return rate(Number(order.grossProfit ?? 0), Number(order.payableAmount ?? 0))
}

/**
 * 列表 VO：`items` **显式置为 null**（契约 #29 `items: null`，不是「键缺失」）。
 * 这样前端若写成 `row.items ?? []` 之类的兜底，在 dev 下就会立刻露出来，
 * 而不是等接真后端才发现「列表里根本读不到明细」。
 */
function toListVO(order: OrderRow, roleCode: string) {
  const { items, ...head } = maskByRole(order, roleCode)
  return { ...head, items: null }
}

/** 详情 VO：保留 items（#30 / #38 契约要求详情含明细），只裁成本字段 */
function toDetailVO(order: OrderRow, roleCode: string) {
  return maskByRole(order, roleCode)
}

/** 单据头合计：数量、金额、应付 */
function recalcHead(order: OrderRow, discountAmount?: number): void {
  order.totalQuantity = order.items.reduce((s, i) => s + i.quantity, 0)
  order.totalAmount = money(order.items.reduce((s, i) => s + i.amount, 0))
  if (discountAmount !== undefined) order.discountAmount = discountAmount
  order.payableAmount = money(order.totalAmount - (order.discountAmount ?? 0))
}

/** 明细校验结果：error 非空时把它原样 return 给前端（400） */
interface ItemCheckResult {
  list: OrderItemRow[]
  error: Result<null> | null
}

/** 明细校验：quantity > 0、unitPrice >= 0（D21） */
function validateItems(items: unknown[]): ItemCheckResult {
  const bad = (message: string): ItemCheckResult => ({ list: [], error: bizFail.badRequest(message) })
  if (!Array.isArray(items) || items.length === 0) {
    return bad('单据明细至少需要 1 条')
  }
  const list: OrderItemRow[] = []
  for (const raw of items) {
    const it = raw as Partial<OrderItemRow>
    const productId = idOf(it?.productId)
    const quantity = Number(it?.quantity)
    const unitPrice = Number(it?.unitPrice)
    if (!productId) return bad('请选择明细商品')
    if (!Number.isFinite(quantity) || quantity <= 0) return bad('数量必须大于 0')
    if (!Number.isFinite(unitPrice) || unitPrice < 0) {
      // ⚠ D21：不能写成「单价必须大于 0」，那会把合法的 0 元赠品挡掉
      return bad('单价不能为负数')
    }
    const p = products.find((x) => x.id === productId)
    if (!p) return bad('明细商品不存在或已停售')
    list.push({
      id: nextId.item(),
      productId,
      productName: p.productName,
      spec: p.spec,
      unit: p.unit,
      unitPrice,
      quantity,
      amount: money(quantity * unitPrice),
      unitCost: it?.unitCost ?? null,
      remark: String(it?.remark ?? ''),
    })
  }
  return { list, error: null }
}

/** 明细的**商品种类数**（按 productId 去重）。契约 `InboundVO.itemCount` 的口径，与开单页「N 种商品」一致 */
function countProductKinds(items: OrderItemRow[]): number {
  return new Set(items.map((i) => i.productId)).size
}

/**
 * 【D61】整单优惠金额：**必填**（#31 / #32 / #39 / #40 四个接口都是）。
 * 真后端给 DTO 的 `discountAmount` 加了 `@NotNull`：
 *   省略 / null → 400「discountAmount 请填写整单优惠金额（无优惠请填 0）」，显式传 0 正常通过。
 *
 * 【文案对齐 be-dev 实测（真后端原文，2024-11）】各层的文案形态**不同**，这是有意的：
 *   - Jackson 反序列化层（HttpMessageNotReadableException，GlobalExceptionHandler:149-155）：
 *       非数字（"abc"、""、布尔）→ 400「请求体格式不正确，无法解析」；
 *       数字字符串（"50"）**被宽松接受**（Jackson 转 BigDecimal）。
 *   - @Valid 层（GlobalExceptionHandler#firstFieldError = `field + " " + defaultMessage`）：
 *       负数 → 400「discountAmount 优惠金额不能为负数」（**带字段前缀**）。
 *   - Service 层（不带前缀）：
 *       精度 > 2 位 → 400「优惠金额最多支持 2 位小数」
 *         （normalizePrice 按 stripTrailingZeros().scale() > 2 判，RoundingMode.UNNECESSARY 明确报错、不静默进位）；
 *       超限 → 400「优惠金额不能大于明细合计 52.00」（toPlainString，恒两位小数）。
 *   分支顺序：必填 → 非数字 → 负数 → 精度 → 超限。
 *
 * ⚠ 这里**绝对不能写 `?? 0` 兜底**：那样 mock 下漏传照样 200，而真后端 400，
 *   前端就会在「mock 全绿、联调炸」之间反复横跳。D61 的整个动机就是让漏传当场暴露
 *   （旧的「默认 0」会在编辑草稿时把已有优惠静默洗成 0，接口还返回 200）。
 */
function decimalScale(v: number): number {
  const s = String(v)
  const dot = s.indexOf('.')
  if (dot < 0) return 0
  // BigDecimal.stripTrailingZeros().scale() 的 JS 等价：去掉末尾 0 后数小数位
  return s.slice(dot + 1).replace(/0+$/, '').length
}

function parseDiscount(
  raw: unknown,
  totalAmount: number,
): { value: number | null; error: Result<null> | null } {
  const missing = (): { value: null; error: Result<null> } => ({
    value: null,
    error: bizFail.badRequest('discountAmount 请填写整单优惠金额（无优惠请填 0）'),
  })
  if (raw === undefined || raw === null) return missing()
  // 反序列化层：空串 / 纯空白 / 布尔 / 非数字在真后端根本进不了 Controller（Jackson 先炸）
  if (typeof raw === 'string' ? raw.trim() === '' : typeof raw === 'boolean') {
    return { value: null, error: bizFail.badRequest('请求体格式不正确，无法解析') }
  }
  const value = Number(raw)
  if (!Number.isFinite(value)) {
    return { value: null, error: bizFail.badRequest('请求体格式不正确，无法解析') }
  }
  // @Valid 层：带字段前缀（firstFieldError = field + " " + message）
  if (value < 0) return { value: null, error: bizFail.badRequest('discountAmount 优惠金额不能为负数') }
  // Service 层：不带前缀。精度校验在超限之前（先验格式再验范围）。
  if (decimalScale(value) > 2) {
    return { value: null, error: bizFail.badRequest('优惠金额最多支持 2 位小数') }
  }
  if (value > totalAmount) {
    return {
      value: null,
      // 真后端 totalAmount 已 setScale(2)，toPlainString 恒两位（52 → 「52.00」）
      error: bizFail.badRequest(`优惠金额不能大于明细合计 ${totalAmount.toFixed(2)}`),
    }
  }
  return { value, error: null }
}

/** 明细金额合计（先逐行 2 位取整再求和，与 recalcHead 同口径），供优惠金额上限校验用 */
function sumItemAmount(items: OrderItemRow[]): number {
  return money(items.reduce((s, i) => s + i.amount, 0))
}

/** 单据列表通用筛选：状态（多值）/ 往来对象 / 关键字（单号或商品名）/ 日期区间 */
function filterOrders(
  list: OrderRow[],
  query: Record<string, unknown>,
  partnerField: 'supplierId' | 'customerId',
): OrderRow[] {
  const statuses = csvNumbers(query?.status)
  const partnerId = idOf(query?.[partnerField])
  const keyword = query?.keyword ?? ''
  const startDate = query?.startDate
  const endDate = query?.endDate

  return list.filter((o) => {
    if (statuses && !statuses.includes(o.status)) return false
    if (partnerId && String(o[partnerField] ?? '') !== partnerId) return false
    if (!between(o.orderDate, startDate, endDate)) return false
    if (!likeKeyword(keyword, o.orderNo, ...o.items.map((i) => i.productName))) return false
    return true
  })
}

/* -------------------------------------------------------------------------- */
/* #29–#36 采购入库单                                                          */
/* -------------------------------------------------------------------------- */

const inboundMock: MockMethod[] = [
  /* #29 分页列表 */
  {
    url: '/api/inbound-orders',
    method: 'get',
    response: ({ query, headers }: { query: Record<string, unknown>; headers: Record<string, unknown> }) => {
      const user = currentUser(headers)
      if (!user) return bizFail.unauthorized()
      const list = filterOrders(inboundOrders, query, 'supplierId').sort((a, b) =>
        a.orderNo < b.orderNo ? 1 : -1,
      )
      return toPage(
        list.map((o) => ({
          ...toListVO(o, user.roleCode),
          // #29 的 items 恒为 null，前端算不出「几种货」，故由 VO 下发种类数（openapi: itemCount）
          itemCount: countProductKinds(o.items),
        })),
        readPage(query),
      )
    },
  },

  /* #30 详情（含 items） */
  {
    url: '/api/inbound-orders/:id',
    method: 'get',
    response: ({ url, headers }: { url: Record<string, any>; headers: Record<string, unknown> }) => {
      const user = currentUser(headers)
      if (!user) return bizFail.unauthorized()
      const id = tailId(url)
      const order = inboundOrders.find((o) => o.id === id)
      if (!order) return bizFail.notFound('入库单不存在或已被删除')
      return ok({
        ...toDetailVO({ ...order }, user.roleCode),
        itemCount: countProductKinds(order.items),
      })
    },
  },

  /* #31 新建（落库为 0 草稿） */
  {
    url: '/api/inbound-orders',
    method: 'post',
    response: ({ body, headers }: { body: Record<string, unknown>; headers: Record<string, unknown> }) => {
      const user = currentUser(headers)
      if (!user) return bizFail.unauthorized()

      const supplierId = idOf(body?.supplierId)
      const supplier = suppliers.find((s) => s.id === supplierId)
      if (!supplier) return bizFail.badRequest('请选择供应商')
      if (!String(body?.orderDate ?? '').trim()) return bizFail.badRequest('请选择单据日期')

      const checked = validateItems((body?.items as unknown[]) ?? [])
      if (checked.error) return checked.error

      // 【D61】优惠金额必填；上限校验要用明细合计，所以放在 validateItems 之后
      const discount = parseDiscount(body?.discountAmount, sumItemAmount(checked.list))
      if (discount.error) return discount.error

      const id = nextId.inbound()
      const order: OrderRow = {
        id,
        orderNo: nextOrderNo('IN', inboundOrders),
        supplierId,
        supplierName: supplier.supplierName ?? '',
        orderDate: String(body?.orderDate).slice(0, 10),
        totalQuantity: 0,
        totalAmount: 0,
        discountAmount: discount.value!,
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
        items: checked.list,
      }
      recalcHead(order)
      inboundOrders.unshift(order)
      return ok(id)
    },
  },

  /* #32 编辑（仅草稿） */
  {
    url: '/api/inbound-orders/:id',
    method: 'put',
    response: ({ url, body, headers }: { url: Record<string, any>; body: Record<string, unknown>; headers: Record<string, unknown> }) => {
      const user = currentUser(headers)
      if (!user) return bizFail.unauthorized()
      const id = tailId(url)
      const order = inboundOrders.find((o) => o.id === id)
      if (!order) return bizFail.notFound('入库单不存在或已被删除')
      if (order.status !== 0) {
        return bizFail.conflict(`单据当前状态为「${order.statusLabel}」，只有草稿可以修改`)
      }

      const supplierId = idOf(body?.supplierId ?? order.supplierId)
      const supplier = suppliers.find((s) => s.id === supplierId)
      if (!supplier) return bizFail.badRequest('请选择供应商')

      const checked = validateItems((body?.items as unknown[]) ?? [])
      if (checked.error) return checked.error

      // 【D61】PUT 是全量替换语义：漏传优惠 → 400，**且原单丝毫不动**（真后端在 @Valid 就拦下了，
      // Service 根本没进）。这里同样先校验再赋值，避免「校验失败但字段已被改了一半」。
      const discount = parseDiscount(body?.discountAmount, sumItemAmount(checked.list))
      if (discount.error) return discount.error

      order.supplierId = supplierId
      order.supplierName = supplier.supplierName ?? order.supplierName
      order.orderDate = String(body?.orderDate ?? order.orderDate).slice(0, 10)
      order.remark = String(body?.remark ?? order.remark)
      order.items = checked.list
      recalcHead(order, discount.value!)
      return ok(null)
    },
  },

  /* #33 删除（仅草稿） */
  {
    url: '/api/inbound-orders/:id',
    method: 'delete',
    response: ({ url, headers }: { url: Record<string, any>; headers: Record<string, unknown> }) => {
      if (!currentUser(headers)) return bizFail.unauthorized()
      const id = tailId(url)
      const idx = inboundOrders.findIndex((o) => o.id === id)
      if (idx < 0) return bizFail.notFound('入库单不存在或已被删除')
      if (inboundOrders[idx].status !== 0) {
        return bizFail.conflict(
          `单据当前状态为「${inboundOrders[idx].statusLabel}」，只有草稿可以删除`,
        )
      }
      inboundOrders.splice(idx, 1)
      return ok(null)
    },
  },

  /* #34 提交审核 0 → 1 */
  {
    url: '/api/inbound-orders/:id/submit',
    method: 'post',
    response: ({ url, headers }: { url: Record<string, any>; headers: Record<string, unknown> }) => {
      if (!currentUser(headers)) return bizFail.unauthorized()
      const id = tailId(url)
      const order = inboundOrders.find((o) => o.id === id)
      if (!order) return bizFail.notFound('入库单不存在或已被删除')
      if (order.status !== 0) {
        return bizFail.conflict(`单据当前状态为「${order.statusLabel}」，不能重复提交`)
      }
      if (!order.items.length) return bizFail.badRequest('单据明细不能为空')
      order.status = 1
      order.statusLabel = STATUS_LABEL[1]
      return ok(null)
    },
  },

  /* #35 审核：pass=true → 1→2 加库存并重算移动加权均价；pass=false → 回 0 */
  {
    url: '/api/inbound-orders/:id/audit',
    method: 'post',
    response: ({ url, body, headers }: { url: Record<string, any>; body: { pass?: boolean; remark?: string }; headers: Record<string, unknown> }) => {
      const user = currentUser(headers)
      if (!user) return bizFail.unauthorized()
      const id = tailId(url)
      const order = inboundOrders.find((o) => o.id === id)
      if (!order) return bizFail.notFound('入库单不存在或已被删除')
      if (order.status !== 1) {
        return bizFail.conflict(`单据当前状态为「${order.statusLabel}」，不在待审核状态`)
      }
      // 【自审拦截】制单人不能审自己的单。
      // 判据是**用户 id**（order.createBy vs 登录用户 id），与真后端
      // `order.getCreateBy().equals(UserContext.getUserId())` 同构。
      // 早先按 `createByName === user.realName` 比姓名，有两个坑：同名不同人会误拦、
      // 用户改名后拦截直接失效 —— 已按 id 改写（team-lead 裁定）。
      // `createBy` 为 null 时**跳过**这条校验（真后端 `getCreateBy() != null` 才判），
      // 不要用 `?? ''` 兜成空串，否则 null 单会被误判成「自己制的」。
      // 通过、驳回都拦：拦的是「审核动作」本身，与审核结果无关。
      if (order.createBy != null && order.createBy === user.id) {
        return bizFail.conflict('不能审核自己制单的单据，请由其他管理员审核')
      }

      const pass = body?.pass === true
      if (!pass) {
        if (!String(body?.remark ?? '').trim()) return bizFail.badRequest('驳回时必须填写驳回原因')
        order.status = 0
        order.statusLabel = STATUS_LABEL[0]
        order.remark = `驳回原因：${body?.remark}`
        return ok(null)
      }

      // 先整体校验，全部通过再落库存（模拟同一事务）
      for (const item of order.items) {
        if (!stockOf(item.productId)) {
          return bizFail.conflict(`「${item.productName}」尚未初始化库存记录，请联系管理员`)
        }
      }

      const snapshot: Record<string, AuditStockSnap> = {}
      order.items.forEach((item) => {
        const stock = stockOf(item.productId)!
        const before = stock.quantity
        // 注意：契约 InboundVO.items 里**没有** unitCost 字段，这里只重算 inv_stock.avgCost，
        // 不把均价写回明细行，避免多返回一个契约外字段。
        applyInboundCost(stock, item.quantity, item.unitPrice)
        transactions.unshift({
          id: nextId.transaction(),
          productId: item.productId,
          productName: item.productName,
          bizType: 'INBOUND',
          bizOrderNo: order.orderNo,
          quantity: item.quantity,
          beforeQuantity: before,
          afterQuantity: stock.quantity,
          unitCost: item.unitPrice,
          amount: item.amount,
          createByName: user.realName,
          createTime: now(),
        })
        // 「审核后」快照（#36 冲销回滚用）：期间一致性校验 + 值回滚
        snapshot[item.productId] = { qtyAfter: stock.quantity, avgAfter: stock.avgCost }
      })
      costSnapshot.set(order.id, snapshot)

      order.status = 2
      order.statusLabel = STATUS_LABEL[2]
      order.auditByName = user.realName
      order.auditTime = now()
      syncProductStock()
      return ok(null)
    },
  },

  /* #36 冲销 2 → 3，反向流水回滚库存（M5） */
  {
    url: '/api/inbound-orders/:id/reverse',
    method: 'post',
    response: ({ url, body, headers }: { url: Record<string, any>; body: { reason?: string }; headers: Record<string, unknown> }) => {
      const user = currentUser(headers)
      if (!user) return bizFail.unauthorized()
      // 仅 ADMIN 有 inbound:reverse（权限矩阵 §2.2：审核与冲销仅 ADMIN）
      if (!user.permissions.includes('inbound:reverse')) return bizFail.forbidden()
      // 400 文案与真后端**逐字一致**（含字段名前缀）：
      //   后端 ReverseDTO 上是 @NotBlank(message="请填写冲销原因") / @Size(max=255, message="长度不能超过 255")，
      //   GlobalExceptionHandler#firstFieldError（L218-224）返回 `getField() + " " + 描述`，
      //   真实报文即「reason 请填写冲销原因」「reason 长度不能超过 255」（8080 已实测）。
      //   前缀不能删：M2 已裁定「字段级精准定位有价值，不为观感改全局 handler」；
      //   前端也不截前缀（D32：message 原样弹）—— mock 与真机必须是同一句话。
      //
      // ⚠ 位置也有讲究：后端 `@Valid` 在进入 Service **之前**执行，所以「参数校验」先于
      //   「404 单据不存在」「409 状态不允许」。这里因此把 400 挪到 403 之后、404 之前，
      //   否则「非已完成单 + 空 reason」在 mock 弹 409、在真机弹 400。
      const reason = String(body?.reason ?? '').trim()
      if (!reason) return bizFail.badRequest('reason 请填写冲销原因')
      if (reason.length > 255) return bizFail.badRequest('reason 长度不能超过 255')
      const id = tailId(url)
      const order = inboundOrders.find((o) => o.id === id)
      if (!order) return bizFail.notFound('入库单不存在或已被删除')
      if (order.status !== 2) {
        return bizFail.conflict(`单据当前状态为「${order.statusLabel}」，只有已完成的单据可以冲销`)
      }

      const snap = costSnapshot.get(order.id)

      // ★ 第一遍：整体校验，任何一行不通过都直接 409，库存一分不动（同一事务语义，D43 同款）。
      //   顺序有讲究：先 BR-RV-03（负库存）再 BR-RV-07（期间被改动）——
      //   「账面已不够扣」对用户更有行动指向；be-dev m5-reverse-selftest 场景⑤′也是先撞 03。
      for (const item of order.items) {
        const stock = stockOf(item.productId)
        if (!stock) {
          // 与后端一致（InboundOrderServiceImpl L405 / L419）：缺库存行报「库存记录缺失」，
          // **不是**「数据异常（差异 X）」——后者会让用户以为是自己单据的数字有问题。
          return bizFail.conflict('商品库存记录缺失，请联系管理员')
        }
        if (stock.quantity - item.quantity < 0) {
          return bizFail.conflict('冲销将导致库存为负，请先处理相关出库单据')
        }
        const s = snap?.[item.productId]
        // BR-RV-07 容差：**与后端同一条公式** `0.0001 × 回退数量 + 0.01`（D12/D15）。
        // 这里原来写的是 1e-9 —— 那让 mock 比真后端严格几个数量级：只要有一次 4 位小数舍入
        // （9.3333 → 7.9999 这种），就会被误判成「数据异常」，
        // 联调时表现为「mock 报 409、真后端成功」，白排查一轮。
        const tol = Math.abs(item.quantity) * 0.0001 + 0.01
        if (s && Math.abs(stock.quantity - s.qtyAfter) > tol) {
          const diff = Math.abs(stock.quantity - s.qtyAfter)
          return bizFail.conflict(`单据数据异常，冲销已终止，请联系管理员核查（差异 ${diff.toFixed(4)}）`)
        }
      }

      // ★ 第二遍：回滚库存 + 生成 REVERSE 流水
      order.items.forEach((item) => {
        const stock = stockOf(item.productId)!
        const before = stock.quantity
        const s = snap?.[item.productId]
        if (s) {
          // 值回滚（BR-RV-06）：newValue = 审核后总值 − 行金额；均价 4 位 HALF_UP、数量 3 位。
          // 不直接把均价设回「审核前」的旧值——期间发生过除不尽的入库时两者不等
          // （selftest 场景②：审核后 9.3333，冲销回滚到 7.9999 而不是 8.0000，就是这个口径）。
          const newQty = Math.round((s.qtyAfter - item.quantity) * 1000) / 1000
          const newValue = s.qtyAfter * s.avgAfter - item.amount
          stock.quantity = newQty
          stock.avgCost = newQty > 0 ? Math.round((newValue / newQty) * 10000) / 10000 : 0
        } else {
          // 种子单没有运行时快照：只做数量逆运算，均价保持（无从精确复原，且不伪造）
          stock.quantity = Math.round((stock.quantity - item.quantity) * 1000) / 1000
        }
        transactions.unshift({
          id: nextId.transaction(),
          productId: item.productId,
          productName: item.productName,
          bizType: 'REVERSE',
          bizOrderNo: order.orderNo,
          quantity: -item.quantity,
          beforeQuantity: before,
          afterQuantity: stock.quantity,
          // 结存单价记「**变动后**的均价」，与真后端 `tx.setUnitCost(newCost)` 同口径
          // （InboundOrderServiceImpl#reverseItem：newCost 是冲销后重算出来的新均价）。
          // 这里曾经取 `s.avgAfter`（冲销**前**的均价）——那会在「入库 100@10 后整单冲销、
          // 库存归 0」这类场景与后端对不上：后端记 0.0000，mock 记 10.0000。
          unitCost: stock.avgCost,
          // 与真后端一致：入库冲销的流水金额为**负**（selftest 场景①断言 -1000.0000）
          amount: -item.amount,
          createByName: user.realName,
          createTime: now(),
        })
      })
      costSnapshot.delete(order.id)

      order.status = 3
      order.statusLabel = STATUS_LABEL[3]
      // reason 写审核备注（真库 biz_order.audit_remark），**不碰 remark**——
      // 单据备注是业务数据，冲销没有覆盖它的权力（旧实现写 remark 是错的，已改）
      order.auditRemark = reason
      syncProductStock()
      return ok(null)
    },
  },
]

/* -------------------------------------------------------------------------- */
/* #37–#44 销售出库单                                                          */
/* -------------------------------------------------------------------------- */

const outboundMock: MockMethod[] = [
  /* #37 分页列表 */
  {
    url: '/api/outbound-orders',
    method: 'get',
    response: ({ query, headers }: { query: Record<string, unknown>; headers: Record<string, unknown> }) => {
      const user = currentUser(headers)
      if (!user) return bizFail.unauthorized()
      const list = filterOrders(outboundOrders, query, 'customerId').sort((a, b) =>
        a.orderNo < b.orderNo ? 1 : -1,
      )
      return toPage(
        list.map((o) => ({
          ...toListVO(o, user.roleCode),
          // #37 的 items 恒为 null，前端算不出「几种货」，故由 VO 下发去重种类数（openapi: itemCount，D57-4）
          itemCount: countProductKinds(o.items),
          grossProfitRate: outboundGrossRate(o, user.roleCode),
        })),
        readPage(query),
      )
    },
  },

  /* #38 详情（含 items） */
  {
    url: '/api/outbound-orders/:id',
    method: 'get',
    response: ({ url, headers }: { url: Record<string, any>; headers: Record<string, unknown> }) => {
      const user = currentUser(headers)
      if (!user) return bizFail.unauthorized()
      const id = tailId(url)
      const order = outboundOrders.find((o) => o.id === id)
      if (!order) return bizFail.notFound('出库单不存在或已被删除')
      return ok({
        ...toDetailVO({ ...order }, user.roleCode),
        itemCount: countProductKinds(order.items),
        grossProfitRate: outboundGrossRate(order, user.roleCode),
      })
    },
  },

  /* #39 新建草稿（单价默认取商品 salePrice） */
  {
    url: '/api/outbound-orders',
    method: 'post',
    response: ({ body, headers }: { body: Record<string, unknown>; headers: Record<string, unknown> }) => {
      const user = currentUser(headers)
      if (!user) return bizFail.unauthorized()
      const customerId = idOf(body?.customerId)
      const customer = customers.find((c) => c.id === customerId)
      if (!customer) return bizFail.badRequest('请选择客户')
      if (!String(body?.orderDate ?? '').trim()) return bizFail.badRequest('请选择单据日期')

      const rawItems = (body?.items as Array<Partial<OrderItemRow> & { unitPrice?: number }>) ?? []
      if (!rawItems.length) return bizFail.badRequest('单据明细至少需要 1 条')
      // 未传单价时按商品档案的 salePrice 带出（契约：单价默认取商品 salePrice）
      const filled = rawItems.map((it) => {
        const p = products.find((x) => x.id === idOf(it?.productId))
        return { ...it, unitPrice: it?.unitPrice ?? p?.salePrice ?? 0 }
      })

      const checked = validateItems(filled)
      if (checked.error) return checked.error

      // 【D61】优惠金额必填；上限校验要用明细合计，所以放在 validateItems 之后
      const discount = parseDiscount(body?.discountAmount, sumItemAmount(checked.list))
      if (discount.error) return discount.error

      const id = nextId.outbound()
      const order: OrderRow = {
        id,
        orderNo: nextOrderNo('OUT', outboundOrders),
        customerId,
        customerName: customer.customerName ?? '',
        orderDate: String(body?.orderDate).slice(0, 10),
        totalQuantity: 0,
        totalAmount: 0,
        discountAmount: discount.value!,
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
        items: checked.list,
      }
      recalcHead(order)
      outboundOrders.unshift(order)
      return ok(id)
    },
  },

  /* #40 编辑（仅草稿） */
  {
    url: '/api/outbound-orders/:id',
    method: 'put',
    response: ({ url, body, headers }: { url: Record<string, any>; body: Record<string, unknown>; headers: Record<string, unknown> }) => {
      const user = currentUser(headers)
      if (!user) return bizFail.unauthorized()
      const id = tailId(url)
      const order = outboundOrders.find((o) => o.id === id)
      if (!order) return bizFail.notFound('出库单不存在或已被删除')
      if (order.status !== 0) {
        return bizFail.conflict(`单据当前状态为「${order.statusLabel}」，只有草稿可以修改`)
      }

      const customerId = idOf(body?.customerId ?? order.customerId)
      const customer = customers.find((c) => c.id === customerId)
      if (!customer) return bizFail.badRequest('请选择客户')

      const checked = validateItems((body?.items as unknown[]) ?? [])
      if (checked.error) return checked.error

      // 【D61】PUT 全量替换：漏传优惠 → 400 且原单不动（真后端在 @Valid 就拦下，Service 没进）
      const discount = parseDiscount(body?.discountAmount, sumItemAmount(checked.list))
      if (discount.error) return discount.error

      order.customerId = customerId
      order.customerName = customer.customerName ?? order.customerName
      order.orderDate = String(body?.orderDate ?? order.orderDate).slice(0, 10)
      order.remark = String(body?.remark ?? order.remark)
      order.items = checked.list
      recalcHead(order, discount.value!)
      return ok(null)
    },
  },

  /* #41 删除（仅草稿） */
  {
    url: '/api/outbound-orders/:id',
    method: 'delete',
    response: ({ url, headers }: { url: Record<string, any>; headers: Record<string, unknown> }) => {
      if (!currentUser(headers)) return bizFail.unauthorized()
      const id = tailId(url)
      const idx = outboundOrders.findIndex((o) => o.id === id)
      if (idx < 0) return bizFail.notFound('出库单不存在或已被删除')
      if (outboundOrders[idx].status !== 0) {
        return bizFail.conflict(
          `单据当前状态为「${outboundOrders[idx].statusLabel}」，只有草稿可以删除`,
        )
      }
      outboundOrders.splice(idx, 1)
      return ok(null)
    },
  },

  /* #42 提交审核 0 → 1 */
  {
    url: '/api/outbound-orders/:id/submit',
    method: 'post',
    response: ({ url, headers }: { url: Record<string, any>; headers: Record<string, unknown> }) => {
      if (!currentUser(headers)) return bizFail.unauthorized()
      const id = tailId(url)
      const order = outboundOrders.find((o) => o.id === id)
      if (!order) return bizFail.notFound('出库单不存在或已被删除')
      if (order.status !== 0) {
        return bizFail.conflict(`单据当前状态为「${order.statusLabel}」，不能重复提交`)
      }
      if (!order.items.length) return bizFail.badRequest('单据明细不能为空')
      order.status = 1
      order.statusLabel = STATUS_LABEL[1]
      return ok(null)
    },
  },

  /**
   * #43 审核：pass=true → 1→2 扣库存（防超卖 CAS 的 mock 版：先全部校验再一次性扣减）
   *      库存不足返回 409，message 点名具体商品并给出缺口；pass=false → 回 0。
   */
  {
    url: '/api/outbound-orders/:id/audit',
    method: 'post',
    response: ({ url, body, headers }: { url: Record<string, any>; body: { pass?: boolean; remark?: string }; headers: Record<string, unknown> }) => {
      const user = currentUser(headers)
      if (!user) return bizFail.unauthorized()
      const id = tailId(url)
      const order = outboundOrders.find((o) => o.id === id)
      if (!order) return bizFail.notFound('出库单不存在或已被删除')
      if (order.status !== 1) {
        return bizFail.conflict(`单据当前状态为「${order.statusLabel}」，不在待审核状态`)
      }

      // 【自审拦截】与 #35 入库对齐（D16）：制单人不能审自己的单，通过、驳回都拦。
      // 判据是**用户 id**（order.createBy vs 登录用户 id），与真后端同构；
      // `createBy` 为 null 时跳过（真后端 null 不判）。理由与 #35 处注释一致，不再重复。
      // 拦的是「审核动作」本身，与审核结果无关；前端不做预判（D58-3 只管按钮渲染）。
      if (order.createBy != null && order.createBy === user.id) {
        return bizFail.conflict('不能审核自己制单的单据，请由其他管理员审核')
      }

      const pass = body?.pass === true
      if (!pass) {
        if (!String(body?.remark ?? '').trim()) return bizFail.badRequest('驳回时必须填写驳回原因')
        order.status = 0
        order.statusLabel = STATUS_LABEL[0]
        order.remark = `驳回原因：${body?.remark}`
        return ok(null)
      }

      // ★ 防超卖第一遍：整单校验，任何一行不足都直接 409，库存一分不动
      for (const item of order.items) {
        const stock = stockOf(item.productId)
        if (!stock) {
          return bizFail.conflict(`「${item.productName}」尚未初始化库存记录，无法出库`)
        }
        if (stock.quantity < item.quantity) {
          const gap = Math.round((item.quantity - stock.quantity) * 1000) / 1000
          // 文案与真实后端逐字对齐（be-dev M4 实测原文）：商品名在前是因为一张单可能多行，
          // 要让用户知道是哪一行。前端不做任何再加工，原样 ElMessage 弹出（D32）。
          return bizFail.conflict(
            `商品【${item.productName}】当前账面库存 ${stock.quantity} ${stock.unit}，本次出库 ${item.quantity} ${stock.unit}，缺口 ${gap} ${stock.unit}`,
          )
        }
      }

      // ★ 第二遍：逐条扣减 + 记流水，unitCost 取「审核那一刻」的移动加权均价快照
      const snapshot: Record<string, AuditStockSnap> = {}
      let costAmount = 0
      order.items.forEach((item) => {
        const stock = stockOf(item.productId)!
        const before = stock.quantity
        stock.quantity = Math.round((stock.quantity - item.quantity) * 1000) / 1000
        item.unitCost = stock.avgCost
        costAmount += item.quantity * stock.avgCost
        transactions.unshift({
          id: nextId.transaction(),
          productId: item.productId,
          productName: item.productName,
          bizType: 'OUTBOUND',
          bizOrderNo: order.orderNo,
          quantity: -item.quantity,
          beforeQuantity: before,
          afterQuantity: stock.quantity,
          unitCost: stock.avgCost,
          amount: money(item.quantity * stock.avgCost),
          createByName: user.realName,
          createTime: now(),
        })
        // 「审核后」快照（#44 冲销回滚用）：出库不动均价，avgAfter == 审核时的均价
        snapshot[item.productId] = { qtyAfter: stock.quantity, avgAfter: stock.avgCost }
      })
      costSnapshot.set(order.id, snapshot)

      order.status = 2
      order.statusLabel = STATUS_LABEL[2]
      order.auditByName = user.realName
      order.auditTime = now()
      // 成本额与毛利按整单结转（D33：Σ 明细 quantity × unitCost === 单据头 costAmount）
      order.costAmount = money(costAmount)
      order.grossProfit = money(order.totalAmount - order.costAmount)
      syncProductStock()
      return ok(null)
    },
  },

  /* #44 冲销 2 → 3，反向 REVERSE 流水回滚库存（M5） */
  {
    url: '/api/outbound-orders/:id/reverse',
    method: 'post',
    response: ({ url, body, headers }: { url: Record<string, any>; body: { reason?: string }; headers: Record<string, unknown> }) => {
      const user = currentUser(headers)
      if (!user) return bizFail.unauthorized()
      // 审核与冲销仅 ADMIN（§2.2）；SALES / WAREHOUSE 无 outbound:reverse
      if (!user.permissions.includes('outbound:reverse')) return bizFail.forbidden()
      // 400 文案与位置同 #36（含字段名前缀 + 校验先于 404/409，理由见入库侧注释）
      const reason = String(body?.reason ?? '').trim()
      if (!reason) return bizFail.badRequest('reason 请填写冲销原因')
      if (reason.length > 255) return bizFail.badRequest('reason 长度不能超过 255')
      const id = tailId(url)
      const order = outboundOrders.find((o) => o.id === id)
      if (!order) return bizFail.notFound('出库单不存在或已被删除')
      if (order.status !== 2) {
        return bizFail.conflict(`单据当前状态为「${order.statusLabel}」，只有已完成的单据可以冲销`)
      }

      const snap = costSnapshot.get(order.id)

      // ★ 第一遍：出库冲销是「把数量加回来」，不会导致负库存，只做期间一致性校验（BR-RV-07）。
      //   期间被改过（又入过库 / 盘过点）时，加回来的货该按哪个均价入账说不清 → 409 终止。
      for (const item of order.items) {
        const stock = stockOf(item.productId)
        if (!stock) {
          // 与后端一致（OutboundOrderServiceImpl L420）：缺库存行报「库存记录缺失」
          return bizFail.conflict('商品库存记录缺失，请联系管理员')
        }
        const s = snap?.[item.productId]
        // BR-RV-07 容差：**与后端同一条公式** `0.0001 × 回退数量 + 0.01`（D12/D15），
        // 与 #36 入库冲销、与真后端 OutboundOrderServiceImpl.TOL 保持同一个出处。
        const tol = Math.abs(item.quantity) * 0.0001 + 0.01
        if (s && Math.abs(stock.quantity - s.qtyAfter) > tol) {
          const diff = Math.abs(stock.quantity - s.qtyAfter)
          return bizFail.conflict(`单据数据异常，冲销已终止，请联系管理员核查（差异 ${diff.toFixed(4)}）`)
        }
      }

      // ★ 第二遍：数量加回 + REVERSE 流水。均价**不重算**（BR-RV-02/05：审核扣减时没动过均价，
      //   回滚也不动）。
      //   流水的 unit_cost = **当前库存均价**（冲销前后同一个值），
      //   来源：后端 OutboundOrderServiceImpl#reverseItem —— L450 `newCost = curCost`、
      //   L466 `tx.setUnitCost(newCost)`。**不是**「审核时的快照 avgAfter」：
      //   无快照的历史单（种子单）里快照根本不存在，硬取 item.unitCost 会写进一个
      //   与当前均价不同的数（后端在那种情况下写的是 curCost）。
      //   （selftest 场景⑤：unit_cost = 19.0000、amount = +3515.0000。）
      order.items.forEach((item) => {
        const stock = stockOf(item.productId)!
        const before = stock.quantity
        const unitCost = stock.avgCost
        stock.quantity = Math.round((stock.quantity + item.quantity) * 1000) / 1000
        transactions.unshift({
          id: nextId.transaction(),
          productId: item.productId,
          productName: item.productName,
          bizType: 'REVERSE',
          bizOrderNo: order.orderNo,
          quantity: item.quantity,
          beforeQuantity: before,
          afterQuantity: stock.quantity,
          unitCost,
          amount: money(item.quantity * unitCost),
          createByName: user.realName,
          createTime: now(),
        })
      })
      costSnapshot.delete(order.id)

      order.status = 3
      order.statusLabel = STATUS_LABEL[3]
      // reason 写审核备注（真库 biz_order.audit_remark），不碰 remark（与 #36 同一口径）
      order.auditRemark = reason
      syncProductStock()
      return ok(null)
    },
  },
]

const orderMock: MockMethod[] = [...inboundMock, ...outboundMock]

export default orderMock
