/**
 * src/api/stocktake.ts
 * ---------------------------------------------------------------------------
 * 库存盘点（契约 §5.11 `/api/stocktakes`，#45–#51）：
 *   #45 GET    /api/stocktakes              分页（列表 items 恒为 null）  stocktake:list
 *   #46 POST   /api/stocktakes              建单，后端按商品生成明细      stocktake:edit
 *   #47 GET    /api/stocktakes/{id}         详情（含明细）                stocktake:list
 *   #48 PUT    /api/stocktakes/{id}         保存实盘数（仅草稿）          stocktake:edit
 *   #49 DELETE /api/stocktakes/{id}         删除草稿                     stocktake:edit
 *   #50 POST   /api/stocktakes/{id}/submit  提交审核 0 → 1                stocktake:edit
 *   #51 POST   /api/stocktakes/{id}/audit   审核 1 → 2 / 驳回 1 → 0       stocktake:audit
 *
 * 【D48】建单 DTO 不传 orderDate（后端取当天）。
 * 【D19】审核权仅 ADMIN；前端按 `stocktake:audit` 隐藏按钮（不是置灰）。
 * 【D22】状态文案读后端 statusLabel；明细不可增删，差异由后端算，前端不造字段。
 * ---------------------------------------------------------------------------
 */
import { get, post, put, del } from './request'
import type {
  PageResult,
  StocktakeCreateDTO,
  StocktakeQuery,
  StocktakeSaveDTO,
  StocktakeVO,
  AuditDTO,
} from './types'

/** #45 盘点单分页 */
export function fetchStocktakes(params: StocktakeQuery): Promise<PageResult<StocktakeVO>> {
  return get<PageResult<StocktakeVO>>('/stocktakes', params)
}

/** #46 建单，返回新建 id（D47：string） */
export function createStocktake(data: StocktakeCreateDTO): Promise<string> {
  return post<string>('/stocktakes', data)
}

/** #47 详情（含 items） */
export function fetchStocktakeDetail(id: string): Promise<StocktakeVO> {
  return get<StocktakeVO>(`/stocktakes/${id}`)
}

/** #48 保存实盘数，仅草稿 */
export function saveStocktakeResult(id: string, data: StocktakeSaveDTO): Promise<null> {
  return put<null>(`/stocktakes/${id}`, data)
}

/** #49 删除草稿 */
export function deleteStocktake(id: string): Promise<null> {
  return del<null>(`/stocktakes/${id}`)
}

/** #50 提交审核（0 → 1） */
export function submitStocktake(id: string): Promise<null> {
  return post<null>(`/stocktakes/${id}/submit`)
}

/** #51 审核 / 驳回（1 → 2 / 1 → 0） */
export function auditStocktake(id: string, data: AuditDTO): Promise<null> {
  return post<null>(`/stocktakes/${id}/audit`, data)
}
