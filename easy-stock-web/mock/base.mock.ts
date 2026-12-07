/**
 * mock/base.mock.ts
 * ---------------------------------------------------------------------------
 * 对应契约：docs/site-spec.md §5.5「商品分类 /api/categories」
 *                              §5.6「商品 /api/products」
 *                              §5.7「供应商 /api/suppliers」
 *                              §5.8「客户 /api/customers」
 * 覆盖接口编号：
 *   #6  GET    /api/categories/tree            分类两级树（category:list）
 *   #7  GET    /api/categories/select          仅启用项（category:list）
 *   #8  POST   /api/categories                 新建（category:edit）
 *   #9  PUT    /api/categories/{id}            编辑（category:edit）
 *   #10 DELETE /api/categories/{id}            删除，有子分类/已关联商品 → 409
 *   #11 GET    /api/products                   分页列表（product:list）
 *   #12 GET    /api/products/select            商品下拉，限 20 条（product:list）
 *   #13 GET    /api/products/{id}              详情（product:list）
 *   #14 POST   /api/products                   新建，编码重复 → 409（product:create）
 *   #15 PUT    /api/products/{id}              编辑，编码重复 → 409（product:update）
 *   #16 DELETE /api/products/{id}              有历史单据明细 → 409（product:delete）
 *   #17–#22 供应商：分页 / 下拉 / 详情 / 新建 / 编辑 / 删除（有入库单引用 → 409）
 *   #23–#28 客户：同上（有出库单引用 → 409）
 *
 * 【多值筛选 D18③/D20】status 支持 `status=1,0` 逗号分隔，单值写法行为不变。
 * 【路由顺序】`/select`、`/tree` 必须排在 `/:id` 之前，否则会被 `:id` 吃掉。
 * ---------------------------------------------------------------------------
 */

import type { MockMethod } from 'vite-plugin-mock'
import {
  ok,
  bizFail,
  toPage,
  readPage,
  csvNumbers,
  likeKeyword,
  tailId,
  idOf,
  now,
} from './types'
import {
  categories,
  buildCategoryTree,
  products,
  stocks,
  suppliers,
  customers,
  CATEGORY_NAME,
  nextId,
  syncProductStock,
  alertFlagOf,
  inboundOrders,
  outboundOrders,
  stocktakes,
  type CategoryRow,
  type ProductRow,
  type PartnerRow,
} from './db'

/** 商品是否已被任何单据明细引用（决定能否删除） */
function productHasOrders(productId: string): boolean {
  const all = [...inboundOrders, ...outboundOrders, ...stocktakes]
  return all.some((o) => o.items.some((it) => it.productId === productId))
}

/* -------------------------------------------------------------------------- */
/* #6–#10 商品分类                                                             */
/* -------------------------------------------------------------------------- */

const categoryMock: MockMethod[] = [
  /* #6 分类树 */
  {
    url: '/api/categories/tree',
    method: 'get',
    response: ({ query }: { query: Record<string, unknown> }) => {
      const kw = String(query?.q ?? '').trim().toLowerCase()
      const list = kw
        ? categories.filter(
            (c) =>
              c.categoryName.toLowerCase().includes(kw) ||
              c.categoryCode.toLowerCase().includes(kw),
          )
        : categories
      // 关键字命中子级时把父级一并带出来，否则树会缺根
      const keep = new Set<string>()
      list.forEach((c) => {
        keep.add(c.id)
        if (c.parentId !== '0') keep.add(c.parentId)
      })
      return ok(buildCategoryTree(categories.filter((c) => keep.has(c.id))))
    },
  },

  /* #7 分类下拉（仅启用项） */
  {
    url: '/api/categories/select',
    method: 'get',
    response: () =>
      ok(
        categories
          .filter((c) => c.status === 1 && c.parentId !== '0')
          .map((c) => ({ id: c.id, categoryName: c.categoryName })),
      ),
  },

  /* #8 新建分类 */
  {
    url: '/api/categories',
    method: 'post',
    response: ({ body }: { body: Partial<CategoryRow> }) => {
      const name = String(body?.categoryName ?? '').trim()
      const code = String(body?.categoryCode ?? '').trim()
      if (!name) return bizFail.badRequest('分类名称不能为空')
      if (!code) return bizFail.badRequest('分类编码不能为空')
      if (categories.some((c) => c.categoryCode === code)) {
        return bizFail.conflict(`分类编码「${code}」已存在，请更换`)
      }
      const row: CategoryRow = {
        id: nextId.category(),
        parentId: idOf(body?.parentId) || '0',
        categoryCode: code,
        categoryName: name,
        sort: Number(body?.sort ?? 99),
        status: body?.status === undefined ? 1 : Number(body.status),
        remark: String(body?.remark ?? ''),
        createTime: now(),
      }
      categories.push(row)
      return ok(row.id)
    },
  },

  /* #9 编辑分类 */
  {
    url: '/api/categories/:id',
    method: 'put',
    response: ({ url, body }: { url: Record<string, any>; body: Partial<CategoryRow> }) => {
      const id = tailId(url)
      const row = categories.find((c) => c.id === id)
      if (!row) return bizFail.notFound('分类不存在或已被删除')

      const code = String(body?.categoryCode ?? row.categoryCode).trim()
      if (!String(body?.categoryName ?? '').trim()) return bizFail.badRequest('分类名称不能为空')
      if (categories.some((c) => c.categoryCode === code && c.id !== id)) {
        return bizFail.conflict(`分类编码「${code}」已存在，请更换`)
      }
      row.categoryName = String(body?.categoryName ?? row.categoryName).trim()
      row.categoryCode = code
      row.sort = Number(body?.sort ?? row.sort)
      row.status = body?.status === undefined ? row.status : Number(body.status)
      row.remark = String(body?.remark ?? row.remark)
      return ok(null)
    },
  },

  /* #10 删除分类（有子分类 / 已关联商品 → 409） */
  {
    url: '/api/categories/:id',
    method: 'delete',
    response: ({ url }: { url: Record<string, any> }) => {
      const id = tailId(url)
      const idx = categories.findIndex((c) => c.id === id)
      if (idx < 0) return bizFail.notFound('分类不存在或已被删除')

      const childCount = categories.filter((c) => c.parentId === id).length
      if (childCount > 0) {
        return bizFail.conflict(`该分类下还有 ${childCount} 个子分类，请先删除子分类`)
      }
      const usedCount = products.filter((p) => p.categoryId === id).length
      if (usedCount > 0) {
        return bizFail.conflict(`该分类已关联 ${usedCount} 个商品，不能删除`)
      }
      categories.splice(idx, 1)
      return ok(null)
    },
  },
]

/* -------------------------------------------------------------------------- */
/* #11–#16 商品                                                                */
/* -------------------------------------------------------------------------- */

const productMock: MockMethod[] = [
  /* #12 商品下拉（限 20 条，必须在 /:id 之前） */
  {
    url: '/api/products/select',
    method: 'get',
    response: ({ query }: { query: Record<string, unknown> }) => {
      const kw = String(query?.keyword ?? '').trim()
      const list = products
        .filter(
          (p) =>
            p.status === 1 &&
            (!kw ||
              p.productName.toLowerCase().includes(kw.toLowerCase()) ||
              p.productCode.toLowerCase().includes(kw.toLowerCase())),
        )
        .slice(0, 20)
        .map((p) => ({
          id: p.id,
          productName: p.productName,
          productCode: p.productCode,
          spec: p.spec,
          unit: p.unit,
          salePrice: p.salePrice,
          purchasePrice: p.purchasePrice,
          quantity: p.quantity,
        }))
      return ok(list)
    },
  },

  /* #11 商品分页列表 */
  {
    url: '/api/products',
    method: 'get',
    response: ({ query }: { query: Record<string, unknown> }) => {
      syncProductStock()
      const categoryId = idOf(query?.categoryId)
      const statuses = csvNumbers(query?.status)
      const alertOnly = String(query?.alertOnly ?? '') === 'true'
      const kw = query?.keyword ?? ''

      const list = products.filter((p) => {
        if (categoryId && p.categoryId !== categoryId) return false
        if (statuses && !statuses.includes(p.status)) return false
        if (alertOnly && p.alertFlag === 'NORMAL') return false
        if (!likeKeyword(kw, p.productName, p.productCode)) return false
        return true
      })
      return toPage(list, readPage(query))
    },
  },

  /* #13 商品详情 */
  {
    url: '/api/products/:id',
    method: 'get',
    response: ({ url }: { url: Record<string, any> }) => {
      syncProductStock()
      const id = tailId(url)
      const row = products.find((p) => p.id === id)
      if (!row) return bizFail.notFound('商品不存在或已被删除')
      return ok(row)
    },
  },

  /* #14 新建商品（编码重复 → 409，并同步插入 inv_stock quantity=0） */
  {
    url: '/api/products',
    method: 'post',
    response: ({ body }: { body: Partial<ProductRow> }) => {
      const productCode = String(body?.productCode ?? '').trim()
      const productName = String(body?.productName ?? '').trim()
      const categoryId = idOf(body?.categoryId)
      const unit = String(body?.unit ?? '').trim()
      const purchasePrice = Number(body?.purchasePrice)
      const salePrice = Number(body?.salePrice)
      const minStock = Number(body?.minStock)

      if (!productCode) return bizFail.badRequest('商品编码不能为空')
      if (!productName) return bizFail.badRequest('商品名称不能为空')
      if (!categoryId) return bizFail.badRequest('请选择商品分类')
      if (!unit) return bizFail.badRequest('请选择计量单位')
      if (!Number.isFinite(purchasePrice) || purchasePrice < 0) {
        return bizFail.badRequest('进货价不能为负数')
      }
      if (!Number.isFinite(salePrice) || salePrice < 0) {
        return bizFail.badRequest('销售价不能为负数')
      }
      if (!Number.isFinite(minStock) || minStock < 0) {
        return bizFail.badRequest('安全库存下限不能为负数')
      }
      if (products.some((p) => p.productCode === productCode)) {
        return bizFail.conflict(`商品编码「${productCode}」已存在，请更换`)
      }

      const maxStock = Number(body?.maxStock ?? 0) || 0
      const id = nextId.product()
      products.push({
        id,
        categoryId,
        categoryName: CATEGORY_NAME[categoryId] ?? '未分类',
        productCode,
        productName,
        spec: String(body?.spec ?? ''),
        unit,
        purchasePrice,
        salePrice,
        minStock,
        maxStock,
        quantity: 0,
        alertFlag: alertFlagOf(0, minStock, maxStock),
        barcode: String(body?.barcode ?? ''),
        imageUrl: String(body?.imageUrl ?? ''),
        status: body?.status === undefined ? 1 : Number(body.status),
        remark: String(body?.remark ?? ''),
        createTime: now(),
      })
      // 同步插入一条 inv_stock，quantity = 0
      stocks.push({
        productId: id,
        productCode,
        productName,
        spec: String(body?.spec ?? ''),
        unit,
        categoryId,
        categoryName: CATEGORY_NAME[categoryId] ?? '未分类',
        quantity: 0,
        avgCost: 0,
        minStock,
        maxStock,
      })
      return ok(id)
    },
  },

  /* #15 编辑商品（编码重复 → 409） */
  {
    url: '/api/products/:id',
    method: 'put',
    response: ({ url, body }: { url: Record<string, any>; body: Partial<ProductRow> }) => {
      const id = tailId(url)
      const row = products.find((p) => p.id === id)
      if (!row) return bizFail.notFound('商品不存在或已被删除')

      const productCode = String(body?.productCode ?? row.productCode).trim()
      if (!String(body?.productName ?? '').trim()) return bizFail.badRequest('商品名称不能为空')
      if (products.some((p) => p.productCode === productCode && p.id !== id)) {
        return bizFail.conflict(`商品编码「${productCode}」已存在，请更换`)
      }

      const purchasePrice = Number(body?.purchasePrice ?? row.purchasePrice)
      const salePrice = Number(body?.salePrice ?? row.salePrice)
      const minStock = Number(body?.minStock ?? row.minStock)
      if (purchasePrice < 0) return bizFail.badRequest('进货价不能为负数')
      if (salePrice < 0) return bizFail.badRequest('销售价不能为负数')
      if (minStock < 0) return bizFail.badRequest('安全库存下限不能为负数')

      row.productCode = productCode
      row.productName = String(body?.productName ?? row.productName).trim()
      row.categoryId = idOf(body?.categoryId ?? row.categoryId)
      row.categoryName = CATEGORY_NAME[row.categoryId] ?? row.categoryName
      row.spec = String(body?.spec ?? row.spec)
      row.unit = String(body?.unit ?? row.unit)
      row.purchasePrice = purchasePrice
      row.salePrice = salePrice
      row.minStock = minStock
      row.maxStock = Number(body?.maxStock ?? row.maxStock) || 0
      row.barcode = String(body?.barcode ?? row.barcode)
      row.imageUrl = String(body?.imageUrl ?? row.imageUrl)
      row.status = body?.status === undefined ? row.status : Number(body.status)
      row.remark = String(body?.remark ?? row.remark)

      // 阈值改动同步到 inv_stock，并即时重算预警标记
      const stock = stocks.find((s) => s.productId === id)
      if (stock) {
        stock.minStock = row.minStock
        stock.maxStock = row.maxStock
        stock.categoryId = row.categoryId
        stock.categoryName = row.categoryName
      }
      syncProductStock()
      return ok(null)
    },
  },

  /* #16 删除商品（有历史单据明细 → 409，改用「停售」） */
  {
    url: '/api/products/:id',
    method: 'delete',
    response: ({ url }: { url: Record<string, any> }) => {
      const id = tailId(url)
      const idx = products.findIndex((p) => p.id === id)
      if (idx < 0) return bizFail.notFound('商品不存在或已被删除')
      if (productHasOrders(id)) {
        return bizFail.conflict('该商品已产生单据明细，不能删除；如不再销售请改为「停售」')
      }
      products.splice(idx, 1)
      const si = stocks.findIndex((s) => s.productId === id)
      if (si >= 0) stocks.splice(si, 1)
      return ok(null)
    },
  },
]

/* -------------------------------------------------------------------------- */
/* #17–#28 供应商 / 客户（两者结构同构，用工厂函数生成，避免复制粘贴走样）        */
/* -------------------------------------------------------------------------- */

function partnerMockFactory(kind: 'supplier' | 'customer'): MockMethod[] {
  const base = kind === 'supplier' ? '/api/suppliers' : '/api/customers'
  const list = kind === 'supplier' ? suppliers : customers
  const codeField = kind === 'supplier' ? 'supplierCode' : 'customerCode'
  const nameField = kind === 'supplier' ? 'supplierName' : 'customerName'
  const usedByOrders = (id: string) =>
    kind === 'supplier'
      ? inboundOrders.some((o) => o.supplierId === id)
      : outboundOrders.some((o) => o.customerId === id)

  return [
    /* #18 / #24 下拉 */
    {
      url: `${base}/select`,
      method: 'get',
      response: ({ query }: { query: Record<string, unknown> }) => {
        const kw = String(query?.keyword ?? '').trim()
        return ok(
          list
            .filter(
              (r) =>
                r.status === 1 &&
                (!kw ||
                  String(r[nameField] ?? '')
                    .toLowerCase()
                    .includes(kw.toLowerCase()) ||
                  String(r[codeField] ?? '')
                    .toLowerCase()
                    .includes(kw.toLowerCase())),
            )
            .map((r) => ({ id: r.id, [nameField]: r[nameField] })),
        )
      },
    },

    /* #17 / #23 分页列表 */
    {
      url: base,
      method: 'get',
      response: ({ query }: { query: Record<string, unknown> }) => {
        const statuses = csvNumbers(query?.status)
        const kw = query?.keyword ?? ''
        const filtered = list.filter((r) => {
          if (statuses && !statuses.includes(r.status)) return false
          if (!likeKeyword(kw, r[nameField], r[codeField], r.contact, r.phone)) return false
          return true
        })
        return toPage(filtered, readPage(query))
      },
    },

    /* #19 / #25 详情 */
    {
      url: `${base}/:id`,
      method: 'get',
      response: ({ url }: { url: Record<string, any> }) => {
        const id = tailId(url)
        const row = list.find((r) => r.id === id)
        if (!row) return bizFail.notFound('记录不存在或已被删除')
        return ok(row)
      },
    },

    /* #20 / #26 新建（编码重复 → 409） */
    {
      url: base,
      method: 'post',
      response: ({ body }: { body: Record<string, unknown> }) => {
        const code = String(body?.[codeField] ?? '').trim()
        const name = String(body?.[nameField] ?? '').trim()
        if (!code) return bizFail.badRequest('编码不能为空')
        if (!name) return bizFail.badRequest('名称不能为空')
        if (list.some((r) => String(r[codeField]) === code)) {
          return bizFail.conflict(`编码「${code}」已存在，请更换`)
        }
        const row: PartnerRow = {
          id: kind === 'supplier' ? nextId.supplier() : nextId.customer(),
          [codeField]: code,
          [nameField]: name,
          contact: String(body?.contact ?? ''),
          phone: String(body?.phone ?? ''),
          address: String(body?.address ?? ''),
          email: String(body?.email ?? ''),
          ...(kind === 'supplier'
            ? { bankAccount: String(body?.bankAccount ?? '') }
            : { level: Number(body?.level ?? 3) }),
          status: body?.status === undefined ? 1 : Number(body.status),
          remark: String(body?.remark ?? ''),
          createTime: now(),
        } as PartnerRow
        list.push(row)
        return ok(row.id)
      },
    },

    /* #21 / #27 编辑 */
    {
      url: `${base}/:id`,
      method: 'put',
      response: ({ url, body }: { url: Record<string, any>; body: Record<string, unknown> }) => {
        const id = tailId(url)
        const row = list.find((r) => r.id === id)
        if (!row) return bizFail.notFound('记录不存在或已被删除')

        const code = String(body?.[codeField] ?? row[codeField] ?? '').trim()
        const name = String(body?.[nameField] ?? row[nameField] ?? '').trim()
        if (!name) return bizFail.badRequest('名称不能为空')
        if (list.some((r) => String(r[codeField]) === code && r.id !== id)) {
          return bizFail.conflict(`编码「${code}」已存在，请更换`)
        }
        const target = row as unknown as Record<string, unknown>
        target[codeField] = code
        target[nameField] = name
        row.contact = String(body?.contact ?? row.contact)
        row.phone = String(body?.phone ?? row.phone)
        row.address = String(body?.address ?? row.address)
        row.email = String(body?.email ?? row.email)
        if (kind === 'supplier') row.bankAccount = String(body?.bankAccount ?? row.bankAccount)
        else row.level = Number(body?.level ?? row.level ?? 3)
        row.status = body?.status === undefined ? row.status : Number(body.status)
        row.remark = String(body?.remark ?? row.remark)
        return ok(null)
      },
    },

    /* #22 / #28 删除（被单据引用 → 409） */
    {
      url: `${base}/:id`,
      method: 'delete',
      response: ({ url }: { url: Record<string, any> }) => {
        const id = tailId(url)
        const idx = list.findIndex((r) => r.id === id)
        if (idx < 0) return bizFail.notFound('记录不存在或已被删除')
        if (usedByOrders(id)) {
          return bizFail.conflict(
            kind === 'supplier'
              ? '该供应商已存在采购入库单引用，不能删除；如不再合作请改为「停用」'
              : '该客户已存在销售出库单引用，不能删除；如不再合作请改为「停用」',
          )
        }
        list.splice(idx, 1)
        return ok(null)
      },
    },
  ]
}

const baseMock: MockMethod[] = [
  ...categoryMock,
  ...productMock,
  ...partnerMockFactory('supplier'),
  ...partnerMockFactory('customer'),
]

export default baseMock
