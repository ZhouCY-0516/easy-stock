/**
 * src/api/category.ts
 * ---------------------------------------------------------------------------
 * 商品分类（契约 §5.5 `/api/categories`，#6–#10）**五个接口**：
 *   #6  GET    /api/categories/tree    分类两级树（支持 q 关键字）   category:list
 *   #7  GET    /api/categories/select  分类下拉（仅启用项）          category:list
 *   #8  POST   /api/categories         新增分类（编码重复 → 409）    category:edit
 *   #9  PUT    /api/categories/{id}    修改分类                     category:edit
 *   #10 DELETE /api/categories/{id}    删除分类（有子分类/被商品引用 → 409）category:edit
 *
 * 【D46】409 的文案（「该分类下还有 N 个子分类，请先删除子分类」
 *   「该分类已关联 N 个商品，不能删除」）由 request.ts 原样展示，本文件不改写。
 * 【D47】id 一律 string，#8 返回的新建 id 也是 string。
 * 【D43】本文件不 import mock，也不含示例值。
 * ---------------------------------------------------------------------------
 */
import { get, post, put, del } from './request'
import type { CategoryDTO, CategoryOptionVO, CategoryTreeVO } from './types'

/** #6 分类两级树。`q` 为空时不筛选 */
export function fetchCategoryTree(q?: string): Promise<CategoryTreeVO[]> {
  return get<CategoryTreeVO[]>('/categories/tree', q ? { q } : undefined)
}

/** #7 分类下拉选项（仅启用项，供商品表单使用） */
export function fetchCategoryOptions(): Promise<CategoryOptionVO[]> {
  return get<CategoryOptionVO[]>('/categories/select')
}

/** #8 新增分类。返回新建 id（D47：string） */
export function createCategory(data: CategoryDTO): Promise<string> {
  return post<string>('/categories', data)
}

/** #9 修改分类 */
export function updateCategory(id: string, data: CategoryDTO): Promise<null> {
  return put<null>(`/categories/${id}`, data)
}

/** #10 删除分类（逻辑删除）。有子分类或被商品引用时后端返回 409 */
export function deleteCategory(id: string): Promise<null> {
  return del<null>(`/categories/${id}`)
}
