/**
 * 业务常量（frontend-design §8.11 / BR-51-2）。
 * 关联单号前缀 → 单据类型，集中一处，避免各页面各写一套 if。
 */
export type BizOrderKind = 'INBOUND' | 'OUTBOUND' | 'STOCKTAKE'

export function orderKindOf(orderNo: string): BizOrderKind | null {
  if (orderNo.startsWith('RK')) return 'INBOUND'
  if (orderNo.startsWith('CK')) return 'OUTBOUND'
  if (orderNo.startsWith('PD')) return 'STOCKTAKE'
  return null
}

/** 变动类型中文标签（枚举字段，不是后端 statusLabel，不涉及自由文案映射） */
export const BIZ_TYPE_LABEL: Record<string, string> = {
  INBOUND: '采购入库',
  OUTBOUND: '销售出库',
  STOCKTAKE_PROFIT: '盘盈',
  STOCKTAKE_LOSS: '盘亏',
  REVERSE: '单据冲销',
}
