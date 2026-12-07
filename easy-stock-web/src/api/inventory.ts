/**
 * src/api/inventory.ts
 * ---------------------------------------------------------------------------
 * 库存域（契约 §5.12 `/api/inventory`，#52–#53）：
 *   #52 GET /api/inventory/stocks        实时库存分页（inventory:view）
 *   #53 GET /api/inventory/transactions  库存流水分页（transaction:view）
 *
 * 【D45】`StockVO.avgCost / totalAmount` 对 SALES 为 null，ADMIN / WAREHOUSE 有值。
 * 【D47】商品 id 一律 string，不 Number()。
 * 【D31 / BR-51-5】#53 的查询入参**没有 createBy**——流水里的操作人是审核人，
 * 「操作人」下拉筛不出销售员，那个控件已撤销，本文件不提供参数也不给页面借口。
 * ---------------------------------------------------------------------------
 */
import { get } from './request'
import type {
  PageResult,
  StockQuery,
  StockVO,
  TransactionQuery,
  TransactionVO,
} from './types'

/** #52 实时库存分页 */
export function fetchStocks(params: StockQuery): Promise<PageResult<StockVO>> {
  return get<PageResult<StockVO>>('/inventory/stocks', params)
}

/** #53 库存流水分页。`bizType` 支持逗号分隔多值（如 `INBOUND,REVERSE`） */
export function fetchTransactions(params: TransactionQuery): Promise<PageResult<TransactionVO>> {
  return get<PageResult<TransactionVO>>('/inventory/transactions', params)
}
