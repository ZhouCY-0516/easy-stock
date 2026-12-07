/**
 * src/api/customer.ts
 * ---------------------------------------------------------------------------
 * 客户（契约 §5.8 `/api/customers`，#23–#28）**六个接口**（与供应商同构，多一个 level）：
 *   #23 GET    /api/customers          分页列表（keyword / status）      customer:list
 *   #24 GET    /api/customers/select   下拉选项（仅启用项）              customer:list
 *   #25 GET    /api/customers/{id}     详情                             customer:list
 *   #26 POST   /api/customers          新增（编码重复 → 409）            customer:edit
 *   #27 PUT    /api/customers/{id}     修改（编码重复 → 409）            customer:edit
 *   #28 DELETE /api/customers/{id}     删除（被出库单引用 → 409，改「停用」）customer:edit
 *
 * 【D46】409 文案（「该客户已存在销售出库单引用，不能删除；如不再合作请改为「停用」」）
 *   由后端下发、request.ts 原样弹出。
 * 【D47】id 一律 string。
 * ---------------------------------------------------------------------------
 */
import { get, post, put, del } from './request'
import type {
  CustomerDTO,
  CustomerOptionVO,
  CustomerQuery,
  CustomerVO,
  PageResult,
} from './types'

/** #23 客户分页列表 */
export function fetchCustomerPage(params: CustomerQuery): Promise<PageResult<CustomerVO>> {
  return get<PageResult<CustomerVO>>('/customers', params)
}

/** #24 客户下拉选项（仅启用项） */
export function fetchCustomerOptions(keyword?: string): Promise<CustomerOptionVO[]> {
  return get<CustomerOptionVO[]>('/customers/select', keyword ? { keyword } : undefined)
}

/** #25 客户详情 */
export function fetchCustomerDetail(id: string): Promise<CustomerVO> {
  return get<CustomerVO>(`/customers/${id}`)
}

/** #26 新增客户。返回新建 id（D47：string） */
export function createCustomer(data: CustomerDTO): Promise<string> {
  return post<string>('/customers', data)
}

/** #27 修改客户 */
export function updateCustomer(id: string, data: CustomerDTO): Promise<null> {
  return put<null>(`/customers/${id}`, data)
}

/** #28 删除客户（逻辑删除）。被出库单引用时后端返回 409 */
export function deleteCustomer(id: string): Promise<null> {
  return del<null>(`/customers/${id}`)
}
