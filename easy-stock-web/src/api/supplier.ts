/**
 * src/api/supplier.ts
 * ---------------------------------------------------------------------------
 * 供应商（契约 §5.7 `/api/suppliers`，#17–#22）**六个接口**：
 *   #17 GET    /api/suppliers          分页列表（keyword / status）      supplier:list
 *   #18 GET    /api/suppliers/select   下拉选项（仅启用项）              supplier:list
 *   #19 GET    /api/suppliers/{id}     详情                             supplier:list
 *   #20 POST   /api/suppliers          新增（编码重复 → 409）            supplier:edit
 *   #21 PUT    /api/suppliers/{id}     修改（编码重复 → 409）            supplier:edit
 *   #22 DELETE /api/suppliers/{id}     删除（被入库单引用 → 409，改「停用」）supplier:edit
 *
 * 【D46】409 文案（「该供应商已存在采购入库单引用，不能删除；如不再合作请改为「停用」」）
 *   由后端下发、request.ts 原样弹出，本文件不改写不兜底。
 * 【D47】id 一律 string。
 * ---------------------------------------------------------------------------
 */
import { get, post, put, del } from './request'
import type {
  PageResult,
  SupplierDTO,
  SupplierOptionVO,
  SupplierQuery,
  SupplierVO,
} from './types'

/** #17 供应商分页列表 */
export function fetchSupplierPage(params: SupplierQuery): Promise<PageResult<SupplierVO>> {
  return get<PageResult<SupplierVO>>('/suppliers', params)
}

/** #18 供应商下拉选项（仅启用项） */
export function fetchSupplierOptions(keyword?: string): Promise<SupplierOptionVO[]> {
  return get<SupplierOptionVO[]>('/suppliers/select', keyword ? { keyword } : undefined)
}

/** #19 供应商详情 */
export function fetchSupplierDetail(id: string): Promise<SupplierVO> {
  return get<SupplierVO>(`/suppliers/${id}`)
}

/** #20 新增供应商。返回新建 id（D47：string） */
export function createSupplier(data: SupplierDTO): Promise<string> {
  return post<string>('/suppliers', data)
}

/** #21 修改供应商 */
export function updateSupplier(id: string, data: SupplierDTO): Promise<null> {
  return put<null>(`/suppliers/${id}`, data)
}

/** #22 删除供应商（逻辑删除）。被入库单引用时后端返回 409 */
export function deleteSupplier(id: string): Promise<null> {
  return del<null>(`/suppliers/${id}`)
}
