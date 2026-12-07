/**
 * src/api/report.ts
 * ---------------------------------------------------------------------------
 * 报表域（契约 §5.14 `/api/reports`，#57–#60）：
 *   #57 GET /api/reports/sales/summary   销量排名分页 + summary 汇总（report:sales）
 *   #58 GET /api/reports/sales/trend     销量趋势 [{date,value}]（report:sales）
 *   #59 GET /api/reports/profit/summary  利润汇总（仅 ADMIN）
 *   #60 GET /api/reports/profit/list     利润排名 + 可选 trend（仅 ADMIN）
 *
 * 【BR-70-1】KPI 汇总只能读 #57 的 data.summary / #59 的整包结果，
 * 严禁拉分页明细在浏览器里累加（分页只给得到当前页，累加必然偏小）。
 * 【BR-70-4】金额字段可能为 null（非 ADMIN / WAREHOUSE），类型一律 number | null，
 * 调用方必须整块不渲染，不许 ?? 0 兜底。
 * 【D20】`groupBy`（排名维度）与 `trendGroupBy`（趋势时间粒度）是两个独立参数，不混用。
 * ---------------------------------------------------------------------------
 */
import { get } from './request'
import type {
  ProfitPageResult,
  ProfitSummaryVO,
  SalesSummaryExtendVO,
  SalesSummaryPageResult,
  SalesTrendVO,
} from './types'

export interface ReportDateQuery {
  startDate: string
  endDate: string
}

export interface SalesSummaryQuery extends ReportDateQuery {
  pageNum?: number
  pageSize?: number
  groupBy?: 'PRODUCT' | 'CATEGORY' | 'CUSTOMER' | 'MONTH'
}

export interface SalesTrendQuery extends ReportDateQuery {
  type?: 'AMOUNT' | 'QUANTITY'
}

export interface ProfitListQuery extends Partial<ReportDateQuery> {
  pageNum?: number
  pageSize?: number
  groupBy?: 'PRODUCT' | 'MONTH'
  /** DAY / MONTH；不传时后端不返回 trend，保持扩展前行为 */
  trendGroupBy?: 'DAY' | 'MONTH'
}

/** #57 销量排名 + summary */
export function fetchSalesSummary(params: SalesSummaryQuery): Promise<SalesSummaryPageResult> {
  return get<SalesSummaryPageResult>('/reports/sales/summary', params)
}

/** #58 销量趋势，后端已补 0，前端不二次补点 */
export function fetchSalesTrend(params: SalesTrendQuery): Promise<SalesTrendVO[]> {
  return get<SalesTrendVO[]>('/reports/sales/trend', params)
}

/**
 * 已定（D26）：KPI 汇总由 #57 `/api/reports/sales/summary` 响应的 `data.summary` 扩展提供，
 * 不新增端点。保留适配器的唯一目的：把取数位置收口到一处，字段名不变则页面零改动。
 * 这不是"两案并行"，不要再改回二选一。
 */
export function getSalesKpi(res: SalesSummaryPageResult): SalesSummaryExtendVO | null {
  return res?.summary ?? null
}

/** #59 利润汇总（非 ADMIN 由后端 403） */
export function fetchProfitSummary(params: ReportDateQuery): Promise<ProfitSummaryVO> {
  return get<ProfitSummaryVO>('/reports/profit/summary', params)
}

/** #60 利润排名 + 可选趋势 */
export function fetchProfitList(params: ProfitListQuery): Promise<ProfitPageResult> {
  return get<ProfitPageResult>('/reports/profit/list', params)
}
