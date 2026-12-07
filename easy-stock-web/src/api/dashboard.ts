/**
 * src/api/dashboard.ts
 * ---------------------------------------------------------------------------
 * 工作台模块（契约 §5.4 /api/dashboard），骨架阶段只接 P02 需要的一个：
 *   #5 GET /api/dashboard/summary（权限 dashboard:view）
 *
 * 【BR-70-1】summary **严禁前端计算**，必须原样用后端聚合结果 ——
 * 本文件不做任何金额加工，P02 只负责渲染。
 *
 * 【D45】monthProfit / stockTotalAmount 可能是 `null`：
 * 声明为 `number | null`，页面靠 `=== null` **整张卡不渲染**，
 * 禁止用空值合并或短路把 null 兜成数字 0（§13.3 自检 #18）。
 * ---------------------------------------------------------------------------
 */
import { get } from './request'
import type { DashboardSummaryVO } from './types'

/** #5 工作台 KPI 汇总：一次性拿全 KPI / 趋势 / 热销 / 待办 */
export function fetchDashboardSummary(): Promise<DashboardSummaryVO> {
  return get<DashboardSummaryVO>('/dashboard/summary')
}
