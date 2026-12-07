/**
 * mock/db.ts
 * ---------------------------------------------------------------------------
 * 对应契约：docs/site-spec.md §4（14 张表）、§5.9–§5.14（单据 / 库存 / 预警 / 报表 VO）
 *
 * 职责：**唯一一份内存数据源**。所有 *.mock.ts 只从这里读写，不在各自文件里另造一份
 * 商品 / 库存 / 单据，避免「商品管理页改了价格，库存页还是旧价」这类自相矛盾。
 *
 * 【数据口径 · D24 / D25】
 *   演示数字链：入库 100@18.00 → 入库 100@20.00（加权均价重算为 19.0000，总值 3800.00）
 *   → 盘点实盘 198（盘亏 2，总值 3762.00）→ 出库 185 @26.00（库存 198→13，
 *   触发 LOW 预警、缺口 7）→ 销售 4810.00 / 成本 185×19.0000=3515.00 / 毛利 1295.00
 *   / 毛利率 26.92%。
 *   本文件的示例值是「这套链路跑完之后」的快照，不是凭空编的。
 *
 * 【D43 硬约束 · 不得伪造库存凭空变化】
 *   写接口（审核 / 冲销 / 保存实盘数）在内存里**真实走一遍状态机并真实改 inv_stock**，
 *   出库数量超过账面库存时返回 409 且**不扣库存**——不提供「点了就成功」的假象。
 *   内存状态随 dev server 重启重置，不做持久化（mock 绝不入库）。
 *
 * 【D44】操作日志接口已删除：本目录不含它的任何数据，权限码清单里也没有对应权限码。
 *
 * 【D47 · Long 型 ID 一律字符串】
 *   主键 / 外键（`id` / `parentId` / `productId` / `categoryId` / `supplierId` / `customerId` /
 *   `roleId` / `permissionIds` 元素）全部声明为 `string`、下发字符串，
 *   避免雪花 ID 超 2^53 时 JS `Number` 丢精度。顶级 `parentId` 的字符串形态是 `'0'`。
 *   ⚠ 例外且不可串化：数量 / 金额 / 状态 / 排序 / 分页
 *   （`quantity` / `minStock` / `maxStock` / `avgCost` / `unitPrice` / `unitCost` /
 *    `amount` / `totalAmount` / `costAmount` / `grossProfit` / `grossProfitRate` /
 *    `avgPrice` / `diffQuantity` / `bookQuantity` / `beforeQuantity` / `afterQuantity` /
 *    `currentQuantity` / `sort` / `status` / `permType` / `level` / `rank` / `orderCount`）。
 * ---------------------------------------------------------------------------
 */

/* -------------------------------------------------------------------------- */
/* 通用实体类型                                                                */
/* -------------------------------------------------------------------------- */

/* D47：所有 id / xxxId 均为 string；顶级 parentId = '0' */
export interface MenuNode {
  id: string
  parentId: string
  permName: string
  /**
   * 目录节点为 `dir:xxx`（真库 sys_permission.perm_code 口径），菜单节点为业务权限码。
   * ⚠ 目录的 permCode **不参与** filterMenu 的过滤——目录存活只看「子节点是否还有活着的」，
   *   否则 WAREHOUSE / SALES 没有 dir:* 就整个侧栏消失（真机实测如此）。
   */
  permCode: string
  permType: 1 | 2 | 3
  /** 目录节点为 null（真库 path 列为 NULL），菜单节点为前端路由路径 */
  path: string | null
  icon: string
  sort: number
  children: MenuNode[]
}

export interface UserRow {
  id: string
  username: string
  password: string
  realName: string
  phone: string
  email: string
  roleId: string
  roleCode: 'ADMIN' | 'WAREHOUSE' | 'SALES'
  roleName: string
  permissions: string[]
  menus: MenuNode[]
  status: number
  lastLoginTime: string
  createTime: string
}

export interface RoleRow {
  id: string
  roleCode: 'ADMIN' | 'WAREHOUSE' | 'SALES'
  roleName: string
  description: string
  status: number
  createTime: string
}

export interface CategoryRow {
  id: string
  parentId: string
  categoryCode: string
  categoryName: string
  sort: number
  status: number
  remark: string
  createTime: string
}

export interface ProductRow {
  id: string
  categoryId: string
  categoryName: string
  productCode: string
  productName: string
  spec: string
  unit: string
  purchasePrice: number
  salePrice: number
  minStock: number
  maxStock: number
  quantity: number
  alertFlag: 'NORMAL' | 'LOW' | 'HIGH'
  barcode: string
  imageUrl: string
  status: number
  remark: string
  createTime: string
}

export interface StockRow {
  productId: string
  productCode: string
  productName: string
  spec: string
  unit: string
  categoryId: string
  categoryName: string
  quantity: number
  avgCost: number
  minStock: number
  maxStock: number
}

export interface TransactionRow {
  id: string
  productId: string
  productName: string
  bizType: 'INBOUND' | 'OUTBOUND' | 'REVERSE' | 'STOCKTAKE_PROFIT' | 'STOCKTAKE_LOSS'
  bizOrderNo: string
  quantity: number
  beforeQuantity: number
  afterQuantity: number
  unitCost: number
  amount: number
  createByName: string
  createTime: string
}

export interface AlertRow {
  id: string
  productId: string
  productName: string
  alertType: 'LOW' | 'HIGH'
  currentQuantity: number
  minStock: number
  maxStock: number
  diffQuantity: number
  status: 0 | 1
  createTime: string
  handleRemark: string | null
  handleByName: string | null
  handleTime: string | null
}

export interface PartnerRow {
  id: string
  supplierCode?: string
  customerCode?: string
  supplierName?: string
  customerName?: string
  contact: string
  phone: string
  address: string
  email: string
  bankAccount?: string
  level?: number
  status: number
  remark: string
  createTime: string
}

export interface OrderItemRow {
  id: string
  productId: string
  productName: string
  spec: string
  unit: string
  unitPrice: number
  quantity: number
  amount: number
  unitCost?: number | null
  bookQuantity?: number | null
  diffQuantity?: number | null
  remark: string
}

export interface OrderRow {
  id: string
  orderNo: string
  supplierId?: string
  supplierName?: string
  customerId?: string
  customerName?: string
  categoryId?: string | null
  orderDate: string
  totalQuantity: number
  totalAmount: number
  discountAmount: number
  payableAmount: number
  status: 0 | 1 | 2 | 3
  statusLabel: string
  costAmount: number | null
  grossProfit: number | null
  /**
   * 制单人**用户 id**（对应真库 `biz_*_order.create_by`，可空）。
   * 审核时的「不能审自己制单的单据」按这个字段比对登录用户 id——
   * 与真后端 `order.getCreateBy().equals(UserContext.getUserId())` 同构。
   * 【为什么不能按 createByName 比】同名不同人会误拦；用户改名后失效。
   * 【可空语义】真后端 `createBy == null` 时**跳过**该条校验，这里保持一致（不要用 ?? 兜成 ''）。
   * ⚠ `OrderVO` 只下发 `createByName`、不下发 `createBy`（契约如此），所以这个字段是 mock 内部用的。
   */
  createBy: string | null
  /**
   * 审核备注（对应真库 `biz_order.audit_remark`）。#36 / #44 冲销时把 `reason`
   * 原样写到这里——**不是** `remark`（那是单据备注，冲销不允许覆盖它）。
   * ⚠ 契约 `OrderVO` 没有 `audit_remark` 字段，VO 必须把它摘掉（与 `createBy` 同一处理）。
   */
  auditRemark: string | null
  createByName: string
  createTime: string
  auditByName: string | null
  auditTime: string | null
  remark: string
  items: OrderItemRow[]
}

/* -------------------------------------------------------------------------- */
/* 状态文案（D22：statusLabel 后端下发，前端优先渲染该字段）                     */
/* -------------------------------------------------------------------------- */

export const STATUS_LABEL: Record<number, string> = {
  0: '草稿',
  1: '待审核',
  2: '已完成',
  3: '已冲销',
}

/* -------------------------------------------------------------------------- */
/* 权限与菜单                                                                  */
/* -------------------------------------------------------------------------- */

/**
 * §5.2 权限码清单（34 个）。
 * D44：操作日志权限码已随操作日志接口一并删除，**本数组不得再出现它**。
 */
export const ALL_PERMISSIONS: string[] = [
  'dashboard:view',
  'product:list',
  'product:create',
  'product:update',
  'product:delete',
  'category:list',
  'category:edit',
  'supplier:list',
  'supplier:edit',
  'customer:list',
  'customer:edit',
  'inbound:list',
  'inbound:edit',
  'inbound:submit',
  'inbound:audit',
  'inbound:reverse',
  'outbound:list',
  'outbound:edit',
  'outbound:submit',
  'outbound:audit',
  'outbound:reverse',
  'stocktake:list',
  'stocktake:edit',
  'stocktake:audit',
  'inventory:view',
  'transaction:view',
  'alert:view',
  'alert:handle',
  'alert:scan',
  'report:sales',
  'report:profit',
  'user:list',
  'user:edit',
  'role:edit',
]

/** 按 §2.2 权限矩阵落到每个角色（制单权与审核权分离） */
export const ROLE_PERMISSIONS: Record<string, string[]> = {
  ADMIN: ALL_PERMISSIONS,
  WAREHOUSE: [
    'dashboard:view',
    'category:list',
    'product:list',
    'product:create',
    'product:update',
    'product:delete',
    'supplier:list',
    'supplier:edit',
    'inbound:list',
    'inbound:edit',
    'inbound:submit',
    'outbound:list',
    'outbound:audit',
    'stocktake:list',
    'stocktake:edit',
    'inventory:view',
    'transaction:view',
    'alert:view',
    // ⚠ 主理人裁定（D50）：`alert:scan`（手动扫描）不授予 WAREHOUSE。
    //    site-spec §2.2 矩阵给仓管的是「查看 / 处理预警」，手动扫描不在授权内。
    // D62 补充：`stocktake:audit`（盘点审核）同样不授予 WAREHOUSE ——
    //    真库 sys_role_permission 实测为 20 条且不含它，此处曾多出这一条（21 条），已删。
    'alert:handle',
    'report:sales',
  ],
  SALES: [
    'dashboard:view',
    'category:list',
    'product:list',
    'customer:list',
    'customer:edit',
    'outbound:list',
    'outbound:edit',
    'outbound:submit',
    'inventory:view',
    'alert:view',
    'report:sales',
  ],
}

/**
 * 全量菜单树（对应 §4.3 sys_permission，permType 1 目录 / 2 菜单 / 3 按钮）。
 * ⛔ 不含「操作日志」节点 —— D5 / D41 不做页面，D44 已删接口，导航不得出现该入口。
 */
export const MENU_TREE: MenuNode[] = [
  {
    id: '10',
    parentId: '0',
    permName: '工作台',
    permCode: 'dashboard:view',
    permType: 2,
    path: '/dashboard',
    icon: 'Odometer',
    sort: 1,
    children: [],
  },
  {
    id: '1',
    parentId: '0',
    permName: '基础档案',
    permCode: 'dir:base',
    permType: 1,
    path: null,
    icon: 'Files',
    sort: 10,
    children: [
      {
        id: '21',
        parentId: '1',
        permName: '商品管理',
        permCode: 'product:list',
        permType: 2,
        path: '/base/product',
        icon: 'Goods',
        sort: 11,
        children: [],
      },
      {
        id: '22',
        parentId: '1',
        permName: '商品分类',
        permCode: 'category:list',
        permType: 2,
        path: '/base/category',
        icon: 'Grid',
        sort: 12,
        children: [],
      },
      {
        id: '23',
        parentId: '1',
        permName: '供应商管理',
        permCode: 'supplier:list',
        permType: 2,
        path: '/base/supplier',
        icon: 'Van',
        sort: 13,
        children: [],
      },
      {
        id: '24',
        parentId: '1',
        permName: '客户管理',
        permCode: 'customer:list',
        permType: 2,
        path: '/base/customer',
        icon: 'User',
        sort: 14,
        children: [],
      },
    ],
  },
  {
    id: '2',
    parentId: '0',
    permName: '采购管理',
    permCode: 'dir:pur',
    permType: 1,
    path: null,
    icon: 'ShoppingCartFull',
    sort: 20,
    children: [
      {
        id: '31',
        parentId: '2',
        permName: '采购入库',
        permCode: 'inbound:list',
        permType: 2,
        path: '/purchase/inbound',
        icon: 'ShoppingCart',
        sort: 21,
        children: [],
      },
    ],
  },
  {
    id: '3',
    parentId: '0',
    permName: '销售管理',
    permCode: 'dir:sale',
    permType: 1,
    path: null,
    icon: 'SoldOut',
    sort: 30,
    children: [
      {
        id: '41',
        parentId: '3',
        permName: '销售出库',
        permCode: 'outbound:list',
        permType: 2,
        path: '/sale/outbound',
        icon: 'Sell',
        sort: 31,
        children: [],
      },
    ],
  },
  {
    id: '4',
    parentId: '0',
    permName: '库存管理',
    permCode: 'dir:inv',
    permType: 1,
    path: null,
    icon: 'Box',
    sort: 40,
    children: [
      {
        id: '51',
        parentId: '4',
        permName: '实时库存',
        permCode: 'inventory:view',
        permType: 2,
        path: '/inventory/stock',
        icon: 'Box',
        sort: 41,
        children: [],
      },
      {
        id: '52',
        parentId: '4',
        permName: '库存预警',
        permCode: 'alert:view',
        permType: 2,
        path: '/inventory/alert',
        icon: 'WarningFilled',
        sort: 42,
        children: [],
      },
      {
        id: '53',
        parentId: '4',
        permName: '库存盘点',
        permCode: 'stocktake:list',
        permType: 2,
        path: '/inventory/stocktaking',
        icon: 'Finished',
        sort: 43,
        children: [],
      },
      {
        id: '54',
        parentId: '4',
        permName: '库存流水',
        permCode: 'transaction:view',
        permType: 2,
        path: '/inventory/transaction',
        icon: 'Tickets',
        sort: 44,
        children: [],
      },
    ],
  },
  {
    id: '5',
    parentId: '0',
    permName: '报表中心',
    permCode: 'dir:rpt',
    permType: 1,
    path: null,
    icon: 'DataAnalysis',
    sort: 50,
    children: [
      {
        id: '61',
        parentId: '5',
        permName: '销量报表',
        permCode: 'report:sales',
        permType: 2,
        path: '/report/sales',
        icon: 'Histogram',
        sort: 51,
        children: [],
      },
      {
        id: '62',
        parentId: '5',
        permName: '利润报表',
        permCode: 'report:profit',
        permType: 2,
        path: '/report/profit',
        icon: 'TrendCharts',
        sort: 52,
        children: [],
      },
    ],
  },
  {
    id: '6',
    parentId: '0',
    permName: '系统管理',
    permCode: 'dir:sys',
    permType: 1,
    path: null,
    icon: 'Setting',
    sort: 60,
    children: [
      {
        id: '71',
        parentId: '6',
        permName: '用户管理',
        permCode: 'user:list',
        permType: 2,
        path: '/system/user',
        icon: 'UserFilled',
        sort: 61,
        children: [],
      },
    ],
  },
]

/** 按角色权限过滤菜单树：目录在其所有子菜单都被过滤掉时一并隐藏 */
export function filterMenu(tree: MenuNode[], permissions: string[]): MenuNode[] {
  const walk = (nodes: MenuNode[]): MenuNode[] =>
    nodes
      .map((n) => ({ ...n, children: walk(n.children ?? []) }))
      .filter((n) => {
        if (n.permType === 1) return n.children.length > 0
        return permissions.includes(n.permCode)
      })
  return walk(tree)
}

/* -------------------------------------------------------------------------- */
/* 用户 / 角色                                                                 */
/* -------------------------------------------------------------------------- */

export const roles: RoleRow[] = [
  {
    id: '1',
    roleCode: 'ADMIN',
    roleName: '系统管理员',
    description: '管账号、管角色权限、审核单据、看全部报表',
    status: 1,
    createTime: '2024-10-01 08:00:00',
  },
  {
    id: '2',
    roleCode: 'WAREHOUSE',
    roleName: '仓管员',
    description: '收货入库、发起盘点、处理预警、查库存流水',
    status: 1,
    createTime: '2024-10-01 08:00:00',
  },
  {
    id: '3',
    roleCode: 'SALES',
    roleName: '销售员',
    description: '开销售出库单、维护客户档案、看销量报表',
    status: 1,
    createTime: '2024-10-01 08:00:00',
  },
]

const mkUser = (
  id: string,
  username: string,
  realName: string,
  roleId: string,
  roleCode: 'ADMIN' | 'WAREHOUSE' | 'SALES',
  roleName: string,
  status = 1,
): UserRow => ({
  id,
  username,
  // mock 明文口令仅供 dev 登录用，真实后端为 BCrypt，明文永不返回前端
  password: '123456',
  realName,
  // 手机号只是为了演示数据有辨识度，用数字主键拼一个固定号码；这里只是造号不是 ID
  phone: `138${String(10000000 + Number(id) * 1111111).slice(0, 8)}`,
  email: `${username}@easystock.demo`,
  roleId,
  roleCode,
  roleName,
  permissions: ROLE_PERMISSIONS[roleCode],
  menus: filterMenu(MENU_TREE, ROLE_PERMISSIONS[roleCode]),
  status,
  lastLoginTime: '2024-11-10 09:00:00',
  createTime: '2024-10-01 08:00:00',
})

export const users: UserRow[] = [
  mkUser('1', 'admin', '系统管理员', '1', 'ADMIN', '系统管理员'),
  mkUser('2', 'store', '陈仓管', '2', 'WAREHOUSE', '仓管员'),
  mkUser('3', 'sale', '刘销售', '3', 'SALES', '销售员'),
  mkUser('4', 'store2', '周仓管', '2', 'WAREHOUSE', '仓管员'),
  mkUser('5', 'sale2', '孙销售', '3', 'SALES', '销售员', 0),
]

/**
 * 角色 → 已勾选权限 id（#68 GET /api/roles/{id}/permissions）
 * D47：`permissionIds` 是**字符串数组**（供 el-tree 的 checked-keys 直接回填，避免 Number 比较踩坑）。
 */
export const rolePermissionIds: Record<string, string[]> = {
  '1': ALL_PERMISSIONS.map((_, i) => String(i + 1)),
  '2': ALL_PERMISSIONS.map((c, i) => (ROLE_PERMISSIONS.WAREHOUSE.includes(c) ? i + 1 : -1))
    .filter((i) => i > 0)
    .map(String),
  '3': ALL_PERMISSIONS.map((c, i) => (ROLE_PERMISSIONS.SALES.includes(c) ? i + 1 : -1))
    .filter((i) => i > 0)
    .map(String),
}

/** 权限树（#67 GET /api/permissions/tree）：按模块折叠成两级 */
export const permissionTree: MenuNode[] = [
  {
    id: '1000',
    parentId: '0',
    permName: '工作台',
    // ⚠ permCode 必须留空：它下面会由 ALL_PERMISSIONS 循环挂上子节点 { id: '1', permCode: 'dashboard:view' }。
    //   如果这一个目录节点自己也带 permCode，树上就会出现两个 dashboard:view 勾选框（详见 mock-guide.md §十）。
    permCode: '',
    permType: 1 as const,
    path: '/dashboard',
    icon: 'Odometer',
    sort: 1,
    children: [],
  },
  ...['商品', '分类', '供应商', '客户', '采购入库', '销售出库', '盘点', '库存', '预警', '报表', '系统'].map(
    (name, i) => ({
      id: String(1100 + i * 10),
      parentId: '0',
      permName: name,
      permCode: '',
      permType: 1 as const,
      path: '',
      icon: 'Menu',
      sort: 10 + i,
      children: [] as MenuNode[],
    }),
  ),
]

// 把权限码挂到上面对应的模块目录下，供「角色权限」穿梭框使用。
// ⚠ 必须覆盖 ALL_PERMISSIONS 的**每一条**（当前 34 条）：漏一条，该权限就永远不会生成叶子节点，
//   rolePermissionIds 里的 id 在树上找不到对应节点 → el-tree setCheckedKeys 静默忽略 →
//   管理员重新保存角色权限时**悄悄丢掉**这个权限，且**不报任何错**。自检判据见 mock-guide.md §十。
const PERM_MODULE: Record<string, string> = {
  'dashboard:view': '工作台',
  'product:list': '商品',
  'product:create': '商品',
  'product:update': '商品',
  'product:delete': '商品',
  'category:list': '分类',
  'category:edit': '分类',
  'supplier:list': '供应商',
  'supplier:edit': '供应商',
  'customer:list': '客户',
  'customer:edit': '客户',
  'inbound:list': '采购入库',
  'inbound:edit': '采购入库',
  'inbound:submit': '采购入库',
  'inbound:audit': '采购入库',
  'inbound:reverse': '采购入库',
  'outbound:list': '销售出库',
  'outbound:edit': '销售出库',
  'outbound:submit': '销售出库',
  'outbound:audit': '销售出库',
  'outbound:reverse': '销售出库',
  'stocktake:list': '盘点',
  'stocktake:edit': '盘点',
  'stocktake:audit': '盘点',
  'inventory:view': '库存',
  'transaction:view': '库存',
  'alert:view': '预警',
  'alert:handle': '预警',
  'alert:scan': '预警',
  'report:sales': '报表',
  'report:profit': '报表',
  'user:list': '系统',
  'user:edit': '系统',
  'role:edit': '系统',
}

ALL_PERMISSIONS.forEach((code, i) => {
  const moduleName = PERM_MODULE[code]
  const dir = permissionTree.find((n) => n.permName === moduleName)
  if (!dir) return
  dir.children.push({
    id: String(i + 1),
    parentId: dir.id,
    permName: code,
    permCode: code,
    permType: 3,
    path: '',
    icon: '',
    sort: dir.children.length + 1,
    children: [],
  })
})

/* -------------------------------------------------------------------------- */
/* 商品分类（§5.5，两级树）                                                    */
/* -------------------------------------------------------------------------- */

export const categories: CategoryRow[] = [
  { id: '1', parentId: '0', categoryCode: 'C01', categoryName: '办公耗材', sort: 1, status: 1, remark: '', createTime: '2024-10-01 08:00:00' },
  { id: '2', parentId: '0', categoryCode: 'C02', categoryName: '办公家具', sort: 2, status: 1, remark: '', createTime: '2024-10-01 08:00:00' },
  { id: '3', parentId: '0', categoryCode: 'C03', categoryName: '电子设备', sort: 3, status: 1, remark: '', createTime: '2024-10-01 08:00:00' },
  { id: '11', parentId: '1', categoryCode: 'C0101', categoryName: '纸品', sort: 1, status: 1, remark: '', createTime: '2024-10-01 08:00:00' },
  { id: '12', parentId: '1', categoryCode: 'C0102', categoryName: '笔类', sort: 2, status: 1, remark: '', createTime: '2024-10-01 08:00:00' },
  { id: '13', parentId: '1', categoryCode: 'C0103', categoryName: '桌面文具', sort: 3, status: 0, remark: '本期未启用', createTime: '2024-10-01 08:00:00' },
  { id: '21', parentId: '2', categoryCode: 'C0201', categoryName: '桌椅', sort: 1, status: 1, remark: '', createTime: '2024-10-01 08:00:00' },
  { id: '22', parentId: '2', categoryCode: 'C0202', categoryName: '存储柜', sort: 2, status: 1, remark: '', createTime: '2024-10-01 08:00:00' },
]

/** 平铺列表 → 两级树（#6 响应结构 children 递归）。D47：顶级 parentId 是字符串 '0' */
export function buildCategoryTree(list: CategoryRow[]): Array<CategoryRow & { children: unknown[] }> {
  return list
    .filter((c) => c.parentId === '0')
    .sort((a, b) => a.sort - b.sort)
    .map((parent) => ({
      ...parent,
      children: list
        .filter((c) => c.parentId === parent.id)
        .sort((a, b) => a.sort - b.sort)
        .map((child) => ({ ...child, children: [] })),
    }))
}

/* -------------------------------------------------------------------------- */
/* 商品（§5.6 ProductVO）                                                      */
/* -------------------------------------------------------------------------- */

/** D47：键按字符串索引（各 *.mock.ts 里的 CATEGORY_NAME 取值一律写成 CATEGORY_NAME['11']） */
export const CATEGORY_NAME: Record<string, string> = {
  '1': '办公耗材',
  '2': '办公家具',
  '3': '电子设备',
  '11': '纸品',
  '12': '笔类',
  '13': '桌面文具',
  '21': '桌椅',
  '22': '存储柜',
}

export const products: ProductRow[] = [
  {
    id: '1001',
    categoryId: '11',
    categoryName: CATEGORY_NAME['11'],
    productCode: 'P0001',
    productName: 'A4复印纸 70g',
    spec: '500张/包',
    unit: '箱',
    purchasePrice: 18.0,
    salePrice: 26.0,
    minStock: 20,
    maxStock: 500,
    quantity: 13,
    alertFlag: 'LOW',
    barcode: '6901001001001',
    imageUrl: '',
    status: 1,
    remark: '演示主商品：100@18.00 与 100@20.00 两次入库后加权均价 19.0000',
    createTime: '2024-10-02 09:00:00',
  },
  {
    id: '1002',
    categoryId: '21',
    categoryName: CATEGORY_NAME['21'],
    productCode: 'P0002',
    productName: '人体工学办公椅',
    spec: '标准款 黑色',
    unit: '把',
    purchasePrice: 380.0,
    salePrice: 480.0,
    minStock: 30,
    maxStock: 200,
    quantity: 205,
    alertFlag: 'HIGH',
    barcode: '6901001001002',
    imageUrl: '',
    status: 1,
    remark: '冲销演示：出库 185 后冲销回滚，库存回到 205',
    createTime: '2024-10-02 09:05:00',
  },
  {
    id: '1003',
    categoryId: '12',
    categoryName: CATEGORY_NAME['12'],
    productCode: 'P0003',
    productName: '中性笔 0.5mm 黑色',
    spec: '12支/盒',
    unit: '盒',
    purchasePrice: 3.5,
    salePrice: 6.5,
    minStock: 50,
    maxStock: 500,
    quantity: 320,
    alertFlag: 'NORMAL',
    barcode: '6901001001003',
    imageUrl: '',
    status: 1,
    remark: '',
    createTime: '2024-10-02 09:10:00',
  },
  {
    id: '1004',
    categoryId: '21',
    categoryName: CATEGORY_NAME['21'],
    productCode: 'P0004',
    productName: '会议桌 1.8m',
    spec: '胡桃色',
    unit: '张',
    purchasePrice: 860.0,
    salePrice: 1080.0,
    minStock: 8,
    maxStock: 100,
    quantity: 45,
    alertFlag: 'NORMAL',
    barcode: '6901001001004',
    imageUrl: '',
    status: 1,
    remark: '',
    createTime: '2024-10-03 09:00:00',
  },
  {
    id: '1005',
    categoryId: '11',
    categoryName: CATEGORY_NAME['11'],
    productCode: 'P0005',
    productName: '打印纸 A3 80g',
    spec: '500张/包',
    unit: '箱',
    purchasePrice: 96.0,
    salePrice: 135.0,
    minStock: 15,
    maxStock: 200,
    quantity: 76,
    alertFlag: 'NORMAL',
    barcode: '6901001001005',
    imageUrl: '',
    status: 1,
    remark: '',
    createTime: '2024-10-03 09:05:00',
  },
  {
    id: '1006',
    categoryId: '22',
    categoryName: CATEGORY_NAME['22'],
    productCode: 'P0006',
    productName: '文件柜 三门钢制',
    spec: '1850mm',
    unit: '个',
    purchasePrice: 450.0,
    salePrice: 620.0,
    minStock: 5,
    maxStock: 60,
    quantity: 52,
    alertFlag: 'NORMAL',
    barcode: '6901001001006',
    imageUrl: '',
    status: 1,
    remark: '',
    createTime: '2024-10-03 09:10:00',
  },
]

/* -------------------------------------------------------------------------- */
/* 库存（§5.12 StockVO，对应 inv_stock）                                       */
/* -------------------------------------------------------------------------- */

export const stocks: StockRow[] = [
  {
    productId: '1001',
    productCode: 'P0001',
    productName: 'A4复印纸 70g',
    spec: '500张/包',
    unit: '箱',
    categoryId: '11',
    categoryName: CATEGORY_NAME['11'],
    quantity: 13,
    avgCost: 19.0,
    minStock: 20,
    maxStock: 500,
  },
  {
    productId: '1002',
    productCode: 'P0002',
    productName: '人体工学办公椅',
    spec: '标准款 黑色',
    unit: '把',
    categoryId: '21',
    categoryName: CATEGORY_NAME['21'],
    quantity: 205,
    avgCost: 380.0,
    minStock: 30,
    maxStock: 200,
  },
  {
    productId: '1003',
    productCode: 'P0003',
    productName: '中性笔 0.5mm 黑色',
    spec: '12支/盒',
    unit: '盒',
    categoryId: '12',
    categoryName: CATEGORY_NAME['12'],
    quantity: 320,
    avgCost: 3.5,
    minStock: 50,
    maxStock: 500,
  },
  {
    productId: '1004',
    productCode: 'P0004',
    productName: '会议桌 1.8m',
    spec: '胡桃色',
    unit: '张',
    categoryId: '21',
    categoryName: CATEGORY_NAME['21'],
    quantity: 45,
    avgCost: 860.0,
    minStock: 8,
    maxStock: 100,
  },
  {
    productId: '1005',
    productCode: 'P0005',
    productName: '打印纸 A3 80g',
    spec: '500张/包',
    unit: '箱',
    categoryId: '11',
    categoryName: CATEGORY_NAME['11'],
    quantity: 76,
    avgCost: 96.0,
    minStock: 15,
    maxStock: 200,
  },
  {
    productId: '1006',
    productCode: 'P0006',
    productName: '文件柜 三门钢制',
    spec: '1850mm',
    unit: '个',
    categoryId: '22',
    categoryName: CATEGORY_NAME['22'],
    quantity: 52,
    avgCost: 450.0,
    minStock: 5,
    maxStock: 60,
  },
]

/** 预警标记：低于 minStock → LOW；高于 maxStock（且 maxStock>0）→ HIGH；否则 NORMAL */
export function alertFlagOf(quantity: number, minStock: number, maxStock: number): 'NORMAL' | 'LOW' | 'HIGH' {
  if (quantity < minStock) return 'LOW'
  if (maxStock && maxStock > 0 && quantity > maxStock) return 'HIGH'
  return 'NORMAL'
}

/** 商品主档的 quantity / alertFlag 是 inv_stock 的冗余字段，改库存后必须同步 */
export function syncProductStock(): void {
  products.forEach((p) => {
    const s = stocks.find((x) => x.productId === p.id)
    if (!s) return
    p.quantity = s.quantity
    p.alertFlag = alertFlagOf(s.quantity, s.minStock, s.maxStock)
  })
}

export const stockOf = (productId: string): StockRow | undefined =>
  stocks.find((s) => s.productId === productId)

/**
 * 移动加权平均（§6.3 / D12）：入库时重算均价。
 *  新均价 = (原库存 × 原均价 + 本次数量 × 本次单价) / (原库存 + 本次数量)
 * 返回 4 位精度，与 decimal(12,4) 对齐。
 */
export function applyInboundCost(stock: StockRow, quantity: number, unitPrice: number): number {
  const beforeQty = stock.quantity
  const beforeAmount = beforeQty * stock.avgCost
  const afterQty = beforeQty + quantity
  const afterAvg = afterQty === 0 ? unitPrice : (beforeAmount + quantity * unitPrice) / afterQty
  stock.avgCost = Math.round(afterAvg * 10000) / 10000
  stock.quantity = afterQty
  return stock.avgCost
}

/* -------------------------------------------------------------------------- */
/* 库存流水（§5.12 TransactionVO）                                             */
/* -------------------------------------------------------------------------- */

/**
 * 5 条流水，覆盖演示链路：+100 → +100 → -2（盘亏）→ -185（出库）→ +185（冲销回滚）。
 * 前 4 条都属于演示主商品 1001（0 → 100 → 200 → 198 → 13，与实时库存 13 完全对得上）；
 * 第 5 条是 1002 的出库单冲销回滚（20 → 205），这样 bizType 五种里能覆盖到 REVERSE。
 * ⚠ mock 只造「演示窗口内」的流水，不追求账套完整闭合，联调后以数据库为准。
 */
export const transactions: TransactionRow[] = [
  {
    id: '5001',
    productId: '1001',
    productName: 'A4复印纸 70g',
    bizType: 'INBOUND',
    bizOrderNo: 'RK20241101000001',
    quantity: 100,
    beforeQuantity: 0,
    afterQuantity: 100,
    unitCost: 18.0,
    amount: 1800.0,
    createByName: '陈仓管',
    createTime: '2024-11-01 09:30:00',
  },
  {
    id: '5002',
    productId: '1001',
    productName: 'A4复印纸 70g',
    bizType: 'INBOUND',
    bizOrderNo: 'RK20241103000001',
    quantity: 100,
    beforeQuantity: 100,
    afterQuantity: 200,
    unitCost: 20.0,
    amount: 2000.0,
    createByName: '陈仓管',
    createTime: '2024-11-03 10:30:00',
  },
  {
    id: '5003',
    productId: '1001',
    productName: 'A4复印纸 70g',
    bizType: 'STOCKTAKE_LOSS',
    bizOrderNo: 'PD20241106000001',
    quantity: -2,
    beforeQuantity: 200,
    afterQuantity: 198,
    unitCost: 19.0,
    amount: 38.0,
    createByName: '陈仓管',
    createTime: '2024-11-06 16:40:02',
  },
  {
    id: '5004',
    productId: '1001',
    productName: 'A4复印纸 70g',
    bizType: 'OUTBOUND',
    bizOrderNo: 'CK20241108000001',
    quantity: -185,
    beforeQuantity: 198,
    afterQuantity: 13,
    unitCost: 19.0,
    amount: 3515.0,
    createByName: '系统管理员',
    createTime: '2024-11-08 14:22:47',
  },
  {
    id: '5005',
    productId: '1002',
    productName: '人体工学办公椅',
    bizType: 'REVERSE',
    bizOrderNo: 'CK20241107000001',
    quantity: 185,
    beforeQuantity: 20,
    afterQuantity: 205,
    unitCost: 380.0,
    amount: 70300.0,
    createByName: '系统管理员',
    createTime: '2024-11-09 11:08:55',
  },
]

/* -------------------------------------------------------------------------- */
/* 库存预警（§5.13 AlertVO）                                                   */
/* -------------------------------------------------------------------------- */

/**
 * 预警是「扫描那一刻的快照」，不是实时库存的镜像：
 *   - 6001 = 出库 185 之后扫出来的 LOW，账面 13 / 下限 20 / 缺口 7（D25 演示口径）
 *   - 6002 = 冲销回滚后 1002 涨到 205，超出上限 200
 *   - 6003 = 一条已处理的历史预警（status=1），用于「已处理」Tab 有数据可看
 */
export const alerts: AlertRow[] = [
  {
    id: '6001',
    productId: '1001',
    productName: 'A4复印纸 70g',
    alertType: 'LOW',
    currentQuantity: 13,
    minStock: 20,
    maxStock: 500,
    diffQuantity: 7,
    status: 0,
    createTime: '2024-11-08 14:22:50',
    handleRemark: null,
    handleByName: null,
    handleTime: null,
  },
  {
    id: '6002',
    productId: '1002',
    productName: '人体工学办公椅',
    alertType: 'HIGH',
    currentQuantity: 205,
    minStock: 30,
    maxStock: 200,
    diffQuantity: 5,
    status: 0,
    createTime: '2024-11-09 11:09:00',
    handleRemark: null,
    handleByName: null,
    handleTime: null,
  },
  {
    id: '6003',
    productId: '1003',
    productName: '中性笔 0.5mm 黑色',
    alertType: 'LOW',
    currentQuantity: 46,
    minStock: 50,
    maxStock: 500,
    diffQuantity: 4,
    status: 1,
    createTime: '2024-10-28 08:00:00',
    handleRemark: '已下补货单，下周一到货',
    handleByName: '陈仓管',
    handleTime: '2024-10-29 15:12:00',
  },
]

/* -------------------------------------------------------------------------- */
/* 供应商 / 客户（§5.7 / §5.8）                                                */
/* -------------------------------------------------------------------------- */

export const suppliers: PartnerRow[] = [
  {
    id: '2001',
    supplierCode: 'S0001',
    supplierName: '华东办公用品有限公司',
    contact: '张伟',
    phone: '13900000001',
    address: '上海市闵行区申长路 100 号',
    email: 'zhangwei@huadong.demo',
    bankAccount: '6222 0001 0001 0001',
    status: 1,
    remark: '演示主供应商：A4复印纸两次入库都从这家进',
    createTime: '2024-10-05 09:00:00',
  },
  {
    id: '2002',
    supplierCode: 'S0002',
    supplierName: '恒信家具制造有限公司',
    contact: '李娜',
    phone: '13900000002',
    address: '苏州市吴江区汾湖大道 88 号',
    email: 'lina@hengxin.demo',
    bankAccount: '6222 0002 0002 0002',
    status: 1,
    remark: '',
    createTime: '2024-10-05 09:10:00',
  },
  {
    id: '2003',
    supplierCode: 'S0003',
    supplierName: '南方纸业供应链有限公司',
    contact: '王强',
    phone: '13900000003',
    address: '广州市白云区人和镇 66 号',
    email: 'wangqiang@nanfang.demo',
    bankAccount: '6222 0003 0003 0003',
    status: 0,
    remark: '账期谈崩，暂时停用',
    createTime: '2024-10-06 09:00:00',
  },
]

export const customers: PartnerRow[] = [
  {
    id: '3001',
    customerCode: 'C0001',
    customerName: '启明科技有限公司',
    contact: '赵敏',
    phone: '13700000001',
    address: '杭州市西湖区文三路 200 号',
    email: 'zhaomin@qiming.demo',
    level: 5,
    status: 1,
    remark: '演示主客户：185 箱出库单开给这家',
    createTime: '2024-10-07 09:00:00',
  },
  {
    id: '3002',
    customerCode: 'C0002',
    customerName: '博远贸易有限公司',
    contact: '孙倩',
    phone: '13700000002',
    address: '南京市鼓楼区中山北路 55 号',
    email: 'sunqian@boyuan.demo',
    level: 3,
    status: 1,
    remark: '',
    createTime: '2024-10-07 09:10:00',
  },
  {
    id: '3003',
    customerCode: 'C0003',
    customerName: '万联信息技术有限公司',
    contact: '周涛',
    phone: '13700000003',
    address: '合肥市高新区望江西路 900 号',
    email: 'zhoutao@wanlian.demo',
    level: 2,
    status: 0,
    remark: '合同到期未续，停用',
    createTime: '2024-10-08 09:00:00',
  },
]

/* -------------------------------------------------------------------------- */
/* 单据（§5.9 采购入库 / §5.10 销售出库 / §5.11 盘点）                          */
/* -------------------------------------------------------------------------- */

export const inboundOrders: OrderRow[] = [
  {
    id: '9001',
    orderNo: 'RK20241101000001',
    supplierId: '2001',
    supplierName: '华东办公用品有限公司',
    orderDate: '2024-11-01',
    totalQuantity: 100,
    totalAmount: 1800.0,
    discountAmount: 0,
    payableAmount: 1800.0,
    status: 2,
    statusLabel: STATUS_LABEL[2],
    costAmount: null,
    grossProfit: null,
    createByName: '陈仓管',
    createBy: '2',
    createTime: '2024-11-01 09:10:00',
    auditByName: '系统管理员',
    auditTime: '2024-11-01 09:30:00',
    auditRemark: null,
    remark: '第一批进货 100 箱 @18.00',
    items: [
      {
        id: '9101',
        productId: '1001',
        productName: 'A4复印纸 70g',
        spec: '500张/包',
        unit: '箱',
        unitPrice: 18.0,
        quantity: 100,
        amount: 1800.0,
        remark: '',
      },
    ],
  },
  {
    id: '9002',
    orderNo: 'RK20241103000001',
    supplierId: '2001',
    supplierName: '华东办公用品有限公司',
    orderDate: '2024-11-03',
    totalQuantity: 100,
    totalAmount: 2000.0,
    discountAmount: 0,
    payableAmount: 2000.0,
    status: 2,
    statusLabel: STATUS_LABEL[2],
    costAmount: null,
    grossProfit: null,
    createByName: '陈仓管',
    createBy: '2',
    createTime: '2024-11-03 10:10:00',
    auditByName: '系统管理员',
    auditTime: '2024-11-03 10:30:00',
    auditRemark: null,
    remark: '第二批进货 100 箱 @20.00，均价重算为 19.0000',
    items: [
      {
        id: '9102',
        productId: '1001',
        productName: 'A4复印纸 70g',
        spec: '500张/包',
        unit: '箱',
        unitPrice: 20.0,
        quantity: 100,
        amount: 2000.0,
        remark: '',
      },
    ],
  },
  {
    id: '9003',
    orderNo: 'RK20241105000001',
    supplierId: '2003',
    supplierName: '南方纸业供应链有限公司',
    orderDate: '2024-11-05',
    totalQuantity: 30,
    totalAmount: 2880.0,
    discountAmount: 0,
    payableAmount: 2880.0,
    status: 1,
    statusLabel: STATUS_LABEL[1],
    costAmount: null,
    grossProfit: null,
    createByName: '陈仓管',
    createBy: '2',
    createTime: '2024-11-05 11:00:00',
    auditByName: null,
    auditTime: null,
    auditRemark: null,
    remark: '待审演示：管理员登录后可在「待审核」里通过或驳回',
    items: [
      {
        id: '9103',
        productId: '1005',
        productName: '打印纸 A3 80g',
        spec: '500张/包',
        unit: '箱',
        unitPrice: 96.0,
        quantity: 30,
        amount: 2880.0,
        remark: '',
      },
    ],
  },
  {
    id: '9004',
    orderNo: 'RK20241107000001',
    supplierId: '2002',
    supplierName: '恒信家具制造有限公司',
    orderDate: '2024-11-07',
    totalQuantity: 6,
    totalAmount: 5160.0,
    discountAmount: 0,
    payableAmount: 5160.0,
    status: 0,
    statusLabel: STATUS_LABEL[0],
    costAmount: null,
    grossProfit: null,
    createByName: '陈仓管',
    createBy: '2',
    createTime: '2024-11-07 15:20:00',
    auditByName: null,
    auditTime: null,
    auditRemark: null,
    remark: '草稿演示：可编辑、可删除、可提交',
    items: [
      {
        id: '9104',
        productId: '1004',
        productName: '会议桌 1.8m',
        spec: '胡桃色',
        unit: '张',
        unitPrice: 860.0,
        quantity: 6,
        amount: 5160.0,
        remark: '',
      },
    ],
  },
  {
    id: '9005',
    orderNo: 'RK20241102000001',
    supplierId: '2002',
    supplierName: '恒信家具制造有限公司',
    orderDate: '2024-11-02',
    totalQuantity: 20,
    totalAmount: 9000.0,
    discountAmount: 0,
    payableAmount: 9000.0,
    status: 3,
    statusLabel: STATUS_LABEL[3],
    costAmount: null,
    grossProfit: null,
    createByName: '陈仓管',
    createBy: '2',
    createTime: '2024-11-02 09:00:00',
    auditByName: '系统管理员',
    auditTime: '2024-11-02 09:40:00',
    auditRemark: null,
    remark: '客户退订，整单冲销',
    items: [
      {
        id: '9105',
        productId: '1006',
        productName: '文件柜 三门钢制',
        spec: '1850mm',
        unit: '个',
        unitPrice: 450.0,
        quantity: 20,
        amount: 9000.0,
        remark: '',
      },
    ],
  },
]

export const outboundOrders: OrderRow[] = [
  {
    id: '8001',
    orderNo: 'CK20241108000001',
    customerId: '3001',
    customerName: '启明科技有限公司',
    orderDate: '2024-11-08',
    totalQuantity: 185,
    totalAmount: 4810.0,
    discountAmount: 0,
    payableAmount: 4810.0,
    status: 2,
    statusLabel: STATUS_LABEL[2],
    costAmount: 3515.0,
    grossProfit: 1295.0,
    createByName: '刘销售',
    createBy: '3',
    createTime: '2024-11-08 11:00:00',
    auditByName: '系统管理员',
    auditTime: '2024-11-08 14:22:47',
    auditRemark: null,
    remark: '演示主单：185 × 26.00 = 4810.00，成本 185 × 19.0000 = 3515.00，毛利 1295.00（26.92%）',
    items: [
      {
        id: '8101',
        productId: '1001',
        productName: 'A4复印纸 70g',
        spec: '500张/包',
        unit: '箱',
        unitPrice: 26.0,
        quantity: 185,
        amount: 4810.0,
        unitCost: 19.0,
        remark: '',
      },
    ],
  },
  {
    id: '8002',
    orderNo: 'CK20241107000001',
    customerId: '3002',
    customerName: '博远贸易有限公司',
    orderDate: '2024-11-07',
    totalQuantity: 185,
    totalAmount: 88800.0,
    discountAmount: 0,
    payableAmount: 88800.0,
    status: 3,
    statusLabel: STATUS_LABEL[3],
    costAmount: 70300.0,
    grossProfit: 18500.0,
    createByName: '刘销售',
    createBy: '3',
    createTime: '2024-11-07 10:00:00',
    auditByName: '系统管理员',
    auditTime: '2024-11-07 10:30:00',
    auditRemark: null,
    remark: '客户临时取消，审核后冲销，库存回滚到 205',
    items: [
      {
        id: '8102',
        productId: '1002',
        productName: '人体工学办公椅',
        spec: '标准款 黑色',
        unit: '把',
        unitPrice: 480.0,
        quantity: 185,
        amount: 88800.0,
        unitCost: 380.0,
        remark: '',
      },
    ],
  },
  {
    id: '8003',
    orderNo: 'CK20241109000001',
    customerId: '3001',
    customerName: '启明科技有限公司',
    orderDate: '2024-11-09',
    totalQuantity: 60,
    totalAmount: 390.0,
    discountAmount: 0,
    payableAmount: 390.0,
    status: 1,
    statusLabel: STATUS_LABEL[1],
    costAmount: null,
    grossProfit: null,
    createByName: '刘销售',
    createBy: '3',
    createTime: '2024-11-09 09:30:00',
    auditByName: null,
    auditTime: null,
    auditRemark: null,
    remark: '待审演示：库存 320 充足，审核应成功',
    items: [
      {
        id: '8103',
        productId: '1003',
        productName: '中性笔 0.5mm 黑色',
        spec: '12支/盒',
        unit: '盒',
        unitPrice: 6.5,
        quantity: 60,
        amount: 390.0,
        unitCost: 3.5,
        remark: '',
      },
    ],
  },
  {
    id: '8004',
    orderNo: 'CK20241109000002',
    customerId: '3003',
    customerName: '万联信息技术有限公司',
    orderDate: '2024-11-09',
    totalQuantity: 15,
    totalAmount: 2025.0,
    discountAmount: 0,
    payableAmount: 2025.0,
    status: 0,
    statusLabel: STATUS_LABEL[0],
    costAmount: null,
    grossProfit: null,
    createByName: '刘销售',
    createBy: '3',
    createTime: '2024-11-09 16:00:00',
    auditByName: null,
    auditTime: null,
    auditRemark: null,
    remark: '草稿演示：未审核，costAmount / grossProfit 均为 null',
    items: [
      {
        id: '8104',
        productId: '1005',
        productName: '打印纸 A3 80g',
        spec: '500张/包',
        unit: '箱',
        unitPrice: 135.0,
        quantity: 15,
        amount: 2025.0,
        unitCost: null,
        remark: '',
      },
    ],
  },
  {
    id: '8005',
    orderNo: 'CK20241110000001',
    customerId: '3002',
    customerName: '博远贸易有限公司',
    orderDate: '2024-11-10',
    totalQuantity: 50,
    totalAmount: 1300.0,
    discountAmount: 0,
    payableAmount: 1300.0,
    status: 1,
    statusLabel: STATUS_LABEL[1],
    costAmount: null,
    grossProfit: null,
    createByName: '刘销售',
    createBy: '3',
    createTime: '2024-11-10 09:00:00',
    auditByName: null,
    auditTime: null,
    auditRemark: null,
    remark: '⚠ 超卖演示单：账面仅 13 箱，审核必须返回 409 且库存不变',
    items: [
      {
        id: '8105',
        productId: '1001',
        productName: 'A4复印纸 70g',
        spec: '500张/包',
        unit: '箱',
        unitPrice: 26.0,
        quantity: 50,
        amount: 1300.0,
        unitCost: null,
        remark: '',
      },
    ],
  },
]

export const stocktakes: OrderRow[] = [
  {
    id: '7001',
    orderNo: 'PD20241106000001',
    orderDate: '2024-11-06',
    totalQuantity: 198,
    totalAmount: 3762.0,
    discountAmount: 0,
    payableAmount: 0,
    status: 2,
    statusLabel: STATUS_LABEL[2],
    costAmount: null,
    grossProfit: null,
    createByName: '陈仓管',
    createBy: '2',
    createTime: '2024-11-06 16:30:00',
    auditByName: '系统管理员',
    auditTime: '2024-11-06 16:40:02',
    auditRemark: null,
    remark: '月度全盘：账面 200，实盘 198，盘亏 2 箱',
    items: [
      {
        id: '7101',
        productId: '1001',
        productName: 'A4复印纸 70g',
        spec: '500张/包',
        unit: '箱',
        unitPrice: 19.0,
        quantity: 198,
        amount: 3762.0,
        bookQuantity: 200,
        diffQuantity: -2,
        remark: '破损 2 箱，报损处理',
      },
    ],
  },
  {
    id: '7002',
    orderNo: 'PD20241110000001',
    orderDate: '2024-11-10',
    totalQuantity: 0,
    totalAmount: 0,
    discountAmount: 0,
    payableAmount: 0,
    status: 0,
    statusLabel: STATUS_LABEL[0],
    costAmount: null,
    grossProfit: null,
    createByName: '陈仓管',
    createBy: '2',
    createTime: '2024-11-10 08:30:00',
    auditByName: null,
    auditTime: null,
    auditRemark: null,
    remark: '草稿演示：未填实盘数，直接提交必须返回 409',
    items: [
      {
        id: '7102',
        productId: '1001',
        productName: 'A4复印纸 70g',
        spec: '500张/包',
        unit: '箱',
        unitPrice: 19.0,
        quantity: 0,
        amount: 0,
        bookQuantity: 13,
        diffQuantity: null,
        remark: '',
      },
      {
        id: '7103',
        productId: '1003',
        productName: '中性笔 0.5mm 黑色',
        spec: '12支/盒',
        unit: '盒',
        unitPrice: 3.5,
        quantity: 0,
        amount: 0,
        bookQuantity: 320,
        diffQuantity: null,
        remark: '',
      },
    ],
  },
  {
    id: '7003',
    orderNo: 'PD20241104000001',
    orderDate: '2024-11-04',
    totalQuantity: 300,
    totalAmount: 1050.0,
    discountAmount: 0,
    payableAmount: 0,
    status: 3,
    statusLabel: STATUS_LABEL[3],
    costAmount: null,
    grossProfit: null,
    createByName: '陈仓管',
    createBy: '2',
    createTime: '2024-11-04 09:00:00',
    auditByName: '系统管理员',
    auditTime: '2024-11-04 09:30:00',
    auditRemark: null,
    remark: '盘点结果作废，整单冲销',
    items: [
      {
        id: '7104',
        productId: '1003',
        productName: '中性笔 0.5mm 黑色',
        spec: '12支/盒',
        unit: '盒',
        unitPrice: 3.5,
        quantity: 300,
        amount: 1050.0,
        bookQuantity: 300,
        diffQuantity: 0,
        remark: '无差异',
      },
    ],
  },
]

/**
 * id 自增（内存态，重启归零；真实后端为雪花/自增主键）。
 * D47：内部计数器仍是 number（只为了 ++ 方便），但 `nextId.*()` **一律返回字符串**，
 * 与 openapi.yaml「Long 一律以字符串下发」对齐。
 */
const seq = {
  product: 1006,
  category: 22,
  supplier: 2003,
  customer: 3003,
  inbound: 9005,
  outbound: 8005,
  stocktake: 7003,
  item: 9105,
  transaction: 5005,
  alert: 6003,
  user: 5,
}

/** D47：新建记录的返回值也是字符串形态的 Long */
export const nextId: Record<keyof typeof seq, () => string> = {
  product: () => String(++seq.product),
  category: () => String(++seq.category),
  supplier: () => String(++seq.supplier),
  customer: () => String(++seq.customer),
  inbound: () => String(++seq.inbound),
  outbound: () => String(++seq.outbound),
  stocktake: () => String(++seq.stocktake),
  item: () => String(++seq.item),
  transaction: () => String(++seq.transaction),
  alert: () => String(++seq.alert),
  user: () => String(++seq.user),
}

/**
 * 单号前缀：内部枚举 → 契约里的**实际前缀**。
 * 契约：入库 `RK`（openapi 4025）、出库 `CK`（4290）、盘点 `PD`（4529），全部 `+ yyyyMMdd + 6 位流水`。
 * 早期 mock 用的是 IN/OUT/ST + 3 位，与契约不符 —— 那样 dev 下永远测不出
 * 「按前缀判断单据类型」的代码，演示截图里也会和真实后端对不上。
 */
const ORDER_NO_CODE: Record<'IN' | 'OUT' | 'ST', string> = {
  IN: 'RK',
  OUT: 'CK',
  ST: 'PD',
}

/** 单号生成：RK/CK/PD + yyyyMMdd + 6 位序号（同一天内自增） */
export function nextOrderNo(prefix: 'IN' | 'OUT' | 'ST', exists: OrderRow[]): string {
  const d = new Date()
  const p = (n: number) => String(n).padStart(2, '0')
  const day = `${d.getFullYear()}${p(d.getMonth() + 1)}${p(d.getDate())}`
  const code = ORDER_NO_CODE[prefix]
  const sameDay = exists.filter((o) => o.orderNo.startsWith(`${code}${day}`)).length
  return `${code}${day}${String(sameDay + 1).padStart(6, '0')}`
}
