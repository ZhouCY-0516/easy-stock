/**
 * src/api/inbound.ts
 * ---------------------------------------------------------------------------
 * 采购入库单（契约 §5.9 `/api/inbound-orders`，#29–#36）**八个接口**：
 *   #29 GET    /api/inbound-orders                 分页列表（items 恒为 null）  inbound:list
 *   #30 GET    /api/inbound-orders/{id}            详情（含 items）              inbound:list
 *   #31 POST   /api/inbound-orders                 新建，落库为 0 草稿            inbound:edit
 *   #32 PUT    /api/inbound-orders/{id}            修改（仅草稿，否则 409）        inbound:edit
 *   #33 DELETE /api/inbound-orders/{id}            删除（仅草稿，否则 409）        inbound:edit
 *   #34 POST   /api/inbound-orders/{id}/submit     提交审核 0 → 1                  inbound:edit
 *   #35 POST   /api/inbound-orders/{id}/audit      审核 1 → 2 / 驳回 1 → 0        inbound:audit
 *   #36 POST   /api/inbound-orders/{id}/reverse    冲销 2 → 3，反向流水回滚库存    inbound:reverse
 *
 * 【D46】409 / 403 的 message 由后端下发、request.ts 原样弹出，本文件不拼一句话、
 *        也不在前端预判「是不是我自己制的单」或「库存够不够回滚」——
 *        那会变成第二套策略，且并发下不可靠（#36 的 409 尤其如此）。
 * 【D47】id 一律 string，不 Number()。
 * ---------------------------------------------------------------------------
 */
import { get, post, put, del } from './request'
import type { AuditDTO, InboundDTO, InboundQuery, InboundVO, PageResult, ReverseDTO } from './types'

/** #29 入库单分页列表。数组字段固定叫 records；`items` 恒为 null */
export function fetchInboundPage(params: InboundQuery): Promise<PageResult<InboundVO>> {
  return get<PageResult<InboundVO>>('/inbound-orders', params)
}

/** #30 入库单详情。含 items 明细，列表行里拿不到的东西都在这里 */
export function fetchInboundDetail(id: string): Promise<InboundVO> {
  return get<InboundVO>(`/inbound-orders/${id}`)
}

/** #31 新建入库单（落库为草稿）。返回新建 id（D47：string） */
export function createInboundOrder(data: InboundDTO): Promise<string> {
  return post<string>('/inbound-orders', data)
}

/** #32 修改入库单。仅草稿可改，非草稿由后端返回 409 */
export function updateInboundOrder(id: string, data: InboundDTO): Promise<null> {
  return put<null>(`/inbound-orders/${id}`, data)
}

/** #33 删除入库单。仅草稿可删，非草稿由后端返回 409 */
export function deleteInboundOrder(id: string): Promise<null> {
  return del<null>(`/inbound-orders/${id}`)
}

/** #34 提交审核（0 → 1）。非草稿由后端返回 409（草稿重复提交） */
export function submitInboundOrder(id: string): Promise<null> {
  return post<null>(`/inbound-orders/${id}/submit`)
}

/**
 * #35 审核 / 驳回。
 *   pass = true  → 1 → 2，库存立即增加且不可修改
 *   pass = false → 1 → 0，`remark` 必填
 * 「自己审自己的单」由后端返回 409，前端**不预先拦截**（D29）。
 */
export function auditInboundOrder(id: string, data: AuditDTO): Promise<null> {
  return post<null>(`/inbound-orders/${id}/audit`, data)
}

/**
 * #36 冲销入库单（2 → 3）。
 * 仅已完成单可冲销，否则 409；账面库存已被后续出库吃掉（回滚会变负）或期间数据被
 * 其它单据改动时，后端返回 409（message 为整句，原样弹）。`reason` 必填、≤255 字，
 * 写入 `audit_remark`。前端**不预判**库存够不够回滚（D29 / D32）。
 */
export function reverseInboundOrder(id: string, data: ReverseDTO): Promise<null> {
  return post<null>(`/inbound-orders/${id}/reverse`, data)
}
