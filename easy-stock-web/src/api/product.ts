/**
 * src/api/product.ts
 * ---------------------------------------------------------------------------
 * 商品（契约 §5.6 `/api/products`，#11–#16）**六个接口**：
 *   #11 GET    /api/products         分页列表（categoryId / keyword / status）  product:list
 *   #12 GET    /api/products/select  下拉选项（限 20 条）                       product:list
 *   #13 GET    /api/products/{id}    商品详情                                  product:list
 *   #14 POST   /api/products         新增（编码重复 → 409，同时插 inventory 行） product:create
 *   #15 PUT    /api/products/{id}    修改（编码重复 → 409）                     product:update
 *   #16 DELETE /api/products/{id}    删除（已产生单据明细 → 409，改用「停售」）  product:delete
 *
 * 【D46】409 文案由后端下发、request.ts 原样弹出，本文件不拼。
 * 【D47】id 一律 string，不 Number()。
 * 【D53】barcode / imageUrl 在 VO 与 DTO 里都有（nullable），表单回填现值并原样提交。
 * 【D54】purchasePrice 对 SALES 下发 null，展示层按 !== null 隐藏，不兜成 0。
 * ---------------------------------------------------------------------------
 */
import { get, post, put, del } from './request'
import type { PageResult, ProductDTO, ProductOptionVO, ProductQuery, ProductVO } from './types'

/** #11 商品分页列表。数组字段固定叫 records */
export function fetchProductPage(params: ProductQuery): Promise<PageResult<ProductVO>> {
  return get<PageResult<ProductVO>>('/products', params)
}

/** #12 商品下拉选项（开单快速选择用；本页暂未用，留给单据页） */
export function fetchProductOptions(keyword?: string): Promise<ProductOptionVO[]> {
  return get<ProductOptionVO[]>('/products/select', keyword ? { keyword } : undefined)
}

/** #13 商品详情 */
export function fetchProductDetail(id: string): Promise<ProductVO> {
  return get<ProductVO>(`/products/${id}`)
}

/** #14 新增商品。返回新建 id（D47：string） */
export function createProduct(data: ProductDTO): Promise<string> {
  return post<string>('/products', data)
}

/** #15 修改商品 */
export function updateProduct(id: string, data: ProductDTO): Promise<null> {
  return put<null>(`/products/${id}`, data)
}

/** #16 删除商品（逻辑删除）。已被单据引用时后端返回 409 */
export function deleteProduct(id: string): Promise<null> {
  return del<null>(`/products/${id}`)
}
