/**
 * src/api/alert.ts
 * ---------------------------------------------------------------------------
 * 库存预警（契约 §5.13 `/api/alerts`，#54–#56）：
 *   #54 GET  /api/alerts              分页                 alert:view
 *   #55 POST /api/alerts/{id}/handle  处理（0 → 1）        alert:handle
 *   #56 POST /api/alerts/scan         手动扫描             alert:scan
 *
 * 【D32】409（重复处理）的 message 由后端拼好，request.ts 原样弹出，调用方不重写文案。
 * 【缺口字段】`diffQuantity` 由后端扫描时算出，前端只渲染、不拿 minStock − currentQuantity 自己算。
 * ---------------------------------------------------------------------------
 */
import { get, post } from './request'
import type { AlertHandleDTO, AlertQuery, AlertScanVO, AlertVO, PageResult } from './types'

/** #54 预警分页 */
export function fetchAlerts(params: AlertQuery): Promise<PageResult<AlertVO>> {
  return get<PageResult<AlertVO>>('/alerts', params)
}

/** #55 处理预警 */
export function handleAlert(id: string, data: AlertHandleDTO): Promise<null> {
  return post<null>(`/alerts/${id}/handle`, data)
}

/** #56 手动扫描，返回扫描数 / 新增预警数 */
export function scanAlerts(): Promise<AlertScanVO> {
  return post<AlertScanVO>('/alerts/scan')
}
