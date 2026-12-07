/**
 * src/api/outbound.ts
 * ---------------------------------------------------------------------------
 * 销售出库单（契约 §5.10 `/api/outbound-orders`，#37–#44）**八个接口**：
 *   #37 GET    /api/outbound-orders                 分页列表（items 恒为 null）  outbound:list
 *   #38 GET    /api/outbound-orders/{id}            详情（含 items）              outbound:list
 *   #39 POST   /api/outbound-orders                 新建，落库为 0 草稿            outbound:edit
 *   #40 PUT    /api/outbound-orders/{id}            修改（仅草稿，否则 409）        outbound:edit
 *   #41 DELETE /api/outbound-orders/{id}            删除（仅草稿，否则 409）        outbound:edit
 *   #42 POST   /api/outbound-orders/{id}/submit     提交审核 0 → 1                  outbound:edit
 *   #43 POST   /api/outbound-orders/{id}/audit      审核 1 → 2 / 驳回 1 → 0        outbound:audit
 *   #44 POST   /api/outbound-orders/{id}/reverse    冲销 2 → 3，反向流水回滚库存    outbound:reverse
 *
 * 【D29 / D32】#43 通过可能返回 409「库存不足」；#44 冲销可能返回 409「库存为负」或
 *   「单据数据异常」。message 都是后端拼好的**整句**（点名商品、给出缺口/差异），
 *   本文件的调用方**不得**自己算缺口、不得套文案模板、不得弹第二遍 toast——
 *   `request.ts` 收到 code=409 时已经把后端 message 原样 `ElMessage.warning` 出来了。
 *
 * 【D47】id 一律 string，不 Number()。
 * ---------------------------------------------------------------------------
 */
import { get, post, put, del } from './request'
import type { AuditDTO, OutboundDTO, OutboundQuery, OutboundVO, PageResult, ReverseDTO } from './types'

/** #37 出库单分页列表。数组字段固定叫 records；`items` 恒为 null */
export function fetchOutboundPage(params: OutboundQuery): Promise<PageResult<OutboundVO>> {
  return get<PageResult<OutboundVO>>('/outbound-orders', params)
}

/** #38 出库单详情。含 items 明细与（仅 ADMIN 的）unitCost 快照 */
export function fetchOutboundDetail(id: string): Promise<OutboundVO> {
  return get<OutboundVO>(`/outbound-orders/${id}`)
}

/** #39 新建出库单（落库为草稿）。返回新建 id（D47：string） */
export function createOutboundOrder(data: OutboundDTO): Promise<string> {
  return post<string>('/outbound-orders', data)
}

/** #40 修改出库单。仅草稿可改，非草稿由后端返回 409 */
export function updateOutboundOrder(id: string, data: OutboundDTO): Promise<null> {
  return put<null>(`/outbound-orders/${id}`, data)
}

/** #41 删除出库单。仅草稿可删，非草稿由后端返回 409 */
export function deleteOutboundOrder(id: string): Promise<null> {
  return del<null>(`/outbound-orders/${id}`)
}

/** #42 提交审核（0 → 1）。非草稿由后端返回 409 */
export function submitOutboundOrder(id: string): Promise<null> {
  return post<null>(`/outbound-orders/${id}/submit`)
}

/**
 * #43 审核 / 驳回。
 *   pass = true  → 1 → 2，后端走防超卖 CAS 扣库存；库存不足返回 409（message 原样弹）
 *   pass = false → 1 → 0，`remark` 必填
 * 前端**不预判**库存、也不预判「是不是自己制的单」（D29 / D58-3）。
 */
export function auditOutboundOrder(id: string, data: AuditDTO): Promise<null> {
  return post<null>(`/outbound-orders/${id}/audit`, data)
}

/**
 * #44 冲销出库单（2 → 3）。
 * 仅已完成单可冲销，否则 409；期间库存被其它单据动过、或冲销会导致数据对不上时，
 * 后端返回 409（message 为整句，原样弹）。`reason` 必填、≤255 字，写入 `audit_remark`。
 * 前端**不预判**「库存是否够回滚」，一切以后端 409 为准（D29 / D32）。
 */
export function reverseOutboundOrder(id: string, data: ReverseDTO): Promise<null> {
  return post<null>(`/outbound-orders/${id}/reverse`, data)
}
