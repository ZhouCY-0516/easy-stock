/**
 * src/api/types.ts
 * ---------------------------------------------------------------------------
 * 核心 TS 类型（与 docs/api/openapi.yaml components.schemas 一一对应）。
 * 本骨架阶段只落地「骨架必须的四类」：Result / PageResult / UserInfo / LoginVO，
 * 外加工作台 P02 需要的 DashboardSummaryVO（其余 VO 随业务页按同一口径补齐）。
 *
 * 【D47 · 长整型 ID 一律 string】
 *   后端所有 Long（雪花 ID）以**字符串**下发，避免超过 2^53 时 JS Number 丢精度。
 *   本文件里所有 `id` / `xxxId` / `parentId` / `permissionIds` 元素一律 `string`，
 *   **禁止 number**。顶级 parentId 的字符串形态是 `'0'`（不是 0）。
 *   不可串化的例外（仍为 number）：数量 / 金额 / 状态 / 排序 / 分页 / permType / level 等。
 *
 * 【D45 · 无权限字段是 null 不是 0】
 *   被裁剪的字段（monthProfit / stockTotalAmount 等）声明为 `number | null`，
 *   前端靠 `=== null` 判断**整块 UI 消失**，不得用空值合并或短路把 null 兜成数字 0。
 *
 * 【契约口径】
 *   统一响应体 `{ code, message, data }`；分页 `data = { records, total, pageNum, pageSize, pages }`，
 *   数组字段**固定叫 records**（§5.1 全库硬约定，禁止 list / rows / items）。
 * ---------------------------------------------------------------------------
 */

/** 统一响应包装（openapi: Result）。0 = 成功；其余为 400/401/403/404/409/500 */
export interface Result<T = unknown> {
  /** 业务状态码。**HTTP 状态码恒为 200**（D46），分支只看这个字段 */
  code: number
  /** 提示信息。409 场景下是一句可直接展示给用户的人话 */
  message: string
  data: T
}

/** 分页出参（openapi: PageResult）。数组字段固定 records */
export interface PageResult<T = unknown> {
  records: T[]
  total: number
  pageNum: number
  pageSize: number
  pages: number
}

/** 分页入参（§5.1 默认值 pageNum=1 / pageSize=10） */
export interface PageQuery {
  pageNum?: number
  pageSize?: number
}

/* -------------------------------------------------------------------------- */
/* 5.3 认证模块                                                                */
/* -------------------------------------------------------------------------- */

/** 角色码（sys_role.role_code） */
export type RoleCode = 'ADMIN' | 'WAREHOUSE' | 'SALES'

/**
 * 菜单树节点（openapi: MenuTreeVO）。
 * permType：1 目录 / 2 菜单 / 3 按钮。前端**不得硬编码菜单**，以本结构为准（openapi 描述原文）。
 * D47：id / parentId 是 string，顶级 parentId = '0'。
 */
export interface MenuTreeVO {
  id: string
  parentId: string
  permName: string
  /**
   * 目录节点为 `dir:base` / `dir:pur` / `dir:sale` / `dir:inv` / `dir:rpt` / `dir:sys`
   * （真库 sys_permission.perm_code 口径，D62）；菜单节点为业务权限码。
   * ⚠ 目录的 permCode 不参与菜单过滤：目录存活只看子节点是否还有活着的，
   *   否则 WAREHOUSE / SALES 没有 dir:* 就整个侧栏消失（真机实测）。
   * ⚠ 接口不下发 dir:*（库表 ADMIN 40 条 / 接口 34 条），所以 permissions 里查不到它，
   *   任何 hasPerm('dir:xxx') 的写法都是错的。
   */
  permCode: string
  permType: 1 | 2 | 3
  /** 前端路由路径；按钮类权限为空串或 null */
  path: string | null
  /** Element Plus 图标名，可能为 null */
  icon: string | null
  sort: number
  children: MenuTreeVO[]
}

/** 当前登录用户（openapi: UserInfoVO）。#1 用 data.userInfo 返回，#2 直接用 data 返回 */
export interface UserInfo {
  id: string
  username: string
  realName: string
  roleCode: RoleCode
  roleName: string
  /** 权限码集合，供按钮级显隐用 */
  permissions: string[]
  /** 动态菜单树数据源 */
  menus: MenuTreeVO[]
}

/** 登录响应（openapi: LoginVO） */
export interface LoginVO {
  token: string
  /** 固定 'Bearer'，拼 Authorization 头时用 */
  tokenType: string
  /** 有效期（秒），固定 28800 = 8 小时 */
  expiresIn: number
  userInfo: UserInfo
}

/** #1 登录入参（openapi: LoginDTO） */
export interface LoginDTO {
  username: string
  password: string
}

/** #4 修改密码入参（openapi: ChangePasswordDTO） */
export interface ChangePasswordDTO {
  oldPassword: string
  newPassword: string
}

/* -------------------------------------------------------------------------- */
/* 5.4 工作台（P02 骨架需要）                                                   */
/* -------------------------------------------------------------------------- */

/** 近 7 日销售趋势点（缺失日期补 0） */
export interface DashboardTrendVO {
  /** yyyy-MM-dd */
  date: string
  amount: number
}

/** 近 30 日热销商品 */
export interface DashboardTopProductVO {
  productName: string
  quantity: number
  amount: number
}

/** 待办卡片 */
export interface DashboardTodoVO {
  /** AUDIT 待审核单据 / ALERT 待处理预警 */
  type: 'AUDIT' | 'ALERT'
  title: string
  count: number
  /** 点击后跳转的前端路由 */
  url: string
}

/**
 * 工作台 KPI 汇总（openapi: DashboardSummaryVO / #5）。
 * D45：monthProfit 非 ADMIN 为 null；stockTotalAmount 仅 SALES 为 null。
 * 两者为 null 时**整张卡不渲染**，不用 ¥0.00 / 破折号占位。
 */
export interface DashboardSummaryVO {
  todaySalesAmount: number
  todayOrderCount: number
  monthSalesAmount: number
  /** 本月毛利；非 ADMIN 返回 null → 整卡隐藏 */
  monthProfit: number | null
  /** 库存总值；仅 SALES 返回 null → 整卡隐藏（D45：只裁 SALES） */
  stockTotalAmount: number | null
  alertPendingCount: number
  pendingAuditCount: number
  trend: DashboardTrendVO[]
  topProducts: DashboardTopProductVO[]
  todoList: DashboardTodoVO[]
}

/* -------------------------------------------------------------------------- */
/* 5.15 用户与角色（P17 用户管理 /api/users、/api/roles、/api/permissions）      */
/* -------------------------------------------------------------------------- */

/** #61 用户分页列表入参。openapi 里四个可选筛选全部是 query 参数 */
export interface UserQuery extends PageQuery {
  /** 登录账号（模糊） */
  username?: string
  /** 姓名（模糊） */
  realName?: string
  /** 角色 id。D47：string，不传表示不筛选 */
  roleId?: string
  /** 状态，**支持逗号分隔多值**（§5.1 / D18③）；1 启用 / 0 停用 */
  status?: string
}

/**
 * 用户 VO（openapi: UserVO，#61 的 records 元素）。
 * ⛔ **不含 password**（§4.1 明文永不返回前端）——本类型也没有这个字段，
 *   任何页面都不要去读 row.password。
 */
export interface UserVO {
  id: string
  username: string
  realName: string
  phone: string | null
  email: string | null
  /** 角色 id（单一角色）。D47：string */
  roleId: string
  roleName: string | null
  /** 1 启用 / 0 停用 */
  status: 0 | 1
  /** 最近登录时间 yyyy-MM-dd HH:mm:ss；从未登录为 null */
  lastLoginTime: string | null
  createTime: string
}

/** #62 新增 / #63 修改用户入参（openapi: UserDTO） */
export interface UserDTO {
  username: string
  /**
   * 登录密码 6-20 位。
   * **新增必填**；**修改时留空（空串）表示不改密码** —— 这是契约 §5.15 的明文约定，
   * 前端不要把空串替成旧密码，也不要自己发明一个默认密码
   * （契约没有独立的重置密码接口，接口数守 69（D44），详见 api/user.ts 的说明）。
   */
  password: string | null
  realName: string
  phone: string | null
  email: string | null
  roleId: string
  /** 1 启用 / 0 停用 */
  status: 0 | 1
}

/** #65 启停用户入参（openapi: UserStatusDTO） */
export interface UserStatusDTO {
  /** 1 启用 / 0 停用 */
  status: 0 | 1
}

/** 角色 VO（openapi: RoleVO，#66 的数组元素） */
export interface RoleVO {
  id: string
  roleCode: RoleCode
  roleName: string
  description: string | null
  /** 1 启用 / 0 停用 */
  status: 0 | 1
  createTime: string
}

/**
 * 权限树节点（openapi: PermissionTreeVO，#67 的 data 元素）。
 *
 * 【D50】`permCode` 可能是**空串**：目录型节点（permType=1）是导航分组标识，
 * 不是可授予的能力。勾选保存时**只有 permCode 非空的节点才会被提交**，
 * 目录 id 混进 permissionIds 会在后端（或 mock 的 index 映射）里被静默丢弃，
 * 即「管理员保存后权限悄悄变少且无任何报错」——这正是本项目点名要避开的事故。
 */
export interface PermissionTreeVO {
  id: string
  /** 父级权限 id，顶级为 '0'。D47：string */
  parentId: string
  permName: string
  permCode: string
  /** 1 目录 / 2 菜单 / 3 按钮 */
  permType: 1 | 2 | 3
  path: string | null
  icon: string | null
  sort: number
  /** 叶子为 []（§5.1：集合为空返回 []，禁止 null） */
  children: PermissionTreeVO[]
}

/** 角色已授权权限 id 集合（openapi: RolePermissionIdsVO，#68 出参 / #69 入参同构） */
export interface RolePermissionIdsVO {
  /** 权限 id 列表；无授权返回 []。D47：元素是 string */
  permissionIds: string[]
}

/* -------------------------------------------------------------------------- */
/* 5.5 商品分类（P04 /api/categories）                                          */
/* -------------------------------------------------------------------------- */

/** 分类树节点（openapi: CategoryTreeVO，两级；一级叶子 children 为 []） */
export interface CategoryTreeVO {
  id: string
  /** 父分类 id，'0' 表示一级。D47：string */
  parentId: string
  categoryCode: string
  categoryName: string
  sort: number
  /** 1 启用 / 0 停用 */
  status: 0 | 1
  children: CategoryTreeVO[]
}

/** 分类下拉选项（#7，仅启用项且不含一级目录） */
export interface CategoryOptionVO {
  id: string
  categoryName: string
}

/** #8 新增 / #9 修改分类入参（openapi: CategoryDTO） */
export interface CategoryDTO {
  /** 父分类 id，顶级传 '0'。新增必填；修改时不变动父级可不传 */
  parentId?: string
  categoryCode: string
  categoryName: string
  sort?: number
  status?: 0 | 1
  remark?: string | null
}

/* -------------------------------------------------------------------------- */
/* 5.6 商品（P03 /api/products）                                                */
/* -------------------------------------------------------------------------- */

/** #11 商品分页入参 */
export interface ProductQuery extends PageQuery {
  /** 分类 id。D47：string */
  categoryId?: string
  /** 编码或名称关键字 */
  keyword?: string
  /** 状态，支持逗号分隔多值；1 在售 / 0 停售 */
  status?: string
  /**
   * 只返回有库存预警的商品（alertFlag ≠ NORMAL）。
   * 契约本来就定义了它：openapi 的 `components/parameters/AlertOnly`（以 `$ref` 形式被
   * #11 与 #52 引用，容易在内联参数里漏看）。传 true 即服务端过滤，
   * `total` 可直接当「预警商品数」用，不必拉全量本地计数。
   */
  alertOnly?: boolean
}

/** 'NORMAL 正常 / LOW 低于下限 / HIGH 高于上限'（openapi: ProductVO.alertFlag） */
export type AlertFlag = 'NORMAL' | 'LOW' | 'HIGH'

/** 商品 VO（openapi: ProductVO，含 nullable 的 barcode / imageUrl） */
export interface ProductVO {
  id: string
  categoryId: string
  categoryName: string
  productCode: string
  productName: string
  spec: string | null
  unit: string | null
  /**
   * 【D53】商品条码，nullable。
   * 这个字段**必须回传**，否则「建单时填了条码 → 列表拿不到 → 二次编辑保存」会把它洗成空，
   * 形成一个填了就丢的数据黑洞（这正是当初漏掉它时的实际后果）。
   */
  barcode: string | null
  /** 【D53】图片地址，nullable。只存 URL，不做上传控件 */
  imageUrl: string | null
  /**
   * 参考进货价（元），**展示 2 位**。
   * 【D54】进价属商业敏感数据：后端对 SALES 角色下发 **null**（字段存在、值为 null），
   * 页面必须按 `=== null` 隐藏该列/该项，不要用 `=== undefined`，也不要当成 0 展示。
   */
  purchasePrice: number | null
  /** 参考销售价（元），展示 2 位 */
  salePrice: number
  /** 安全库存下限 */
  minStock: number
  /** 安全库存上限；0 或空表示不做上限预警 */
  maxStock: number | null
  /** 当前可用库存（联 inv_stock）；无库存行时为 null */
  quantity: number | null
  alertFlag: AlertFlag
  /** 1 在售 / 0 停售 */
  status: 0 | 1
  remark: string | null
  createTime: string
}

/**
 * #14 新增 / #15 修改商品入参（openapi: ProductDTO）。
 *
 * 【D53】`barcode` / `imageUrl` 是 DTO 与 VO 共有的字段，表单要回填现值并原样提交。
 * 早先只因为「VO 里没有」就把这两项从表单摘掉，结果是用户填的条码永远存不住 ——
 * 契约补齐 ProductVO 之后这类「数据黑洞」不存在了，**不要再把它们排除在提交之外**。
 */
export interface ProductDTO {
  productCode: string
  productName: string
  categoryId: string
  spec?: string | null
  unit: string
  /** 条码，nullable；不填传 null */
  barcode?: string | null
  /** 图片地址，nullable；不填传 null */
  imageUrl?: string | null
  purchasePrice: number
  salePrice: number
  minStock: number
  /** 可选；> 0 才做上限预警 */
  maxStock?: number | null
  status?: 0 | 1
  remark?: string | null
}

/** 商品下拉选项（#12，限 20 条） */
export interface ProductOptionVO {
  id: string
  productName: string
  productCode: string
  spec: string | null
  unit: string | null
  salePrice: number
  purchasePrice: number
  quantity: number
}

/* -------------------------------------------------------------------------- */
/* 5.7 供应商（P05 /api/suppliers）                                             */
/* -------------------------------------------------------------------------- */

/** #17 供应商分页入参 */
export interface SupplierQuery extends PageQuery {
  keyword?: string
  /** 状态，支持逗号分隔多值 */
  status?: string
}

/** 供应商 VO（openapi: SupplierVO） */
export interface SupplierVO {
  id: string
  supplierCode: string
  supplierName: string
  contact: string | null
  phone: string | null
  address: string | null
  email: string | null
  /** 银行账号，用于付款备注核对 */
  bankAccount: string | null
  status: 0 | 1
  remark: string | null
  createTime: string
}

/** #20 新增 / #21 修改供应商入参（openapi: SupplierDTO） */
export interface SupplierDTO {
  supplierCode: string
  supplierName: string
  contact?: string | null
  phone?: string | null
  address?: string | null
  email?: string | null
  bankAccount?: string | null
  status?: 0 | 1
  remark?: string | null
}

/** 供应商下拉选项（#18） */
export interface SupplierOptionVO {
  id: string
  supplierName: string
}

/* -------------------------------------------------------------------------- */
/* 5.8 客户（P06 /api/customers，字段与供应商同构，多一个 level）                 */
/* -------------------------------------------------------------------------- */

/** #23 客户分页入参 */
export interface CustomerQuery extends PageQuery {
  keyword?: string
  /** 状态，支持逗号分隔多值 */
  status?: string
}

/** 客户 VO（openapi: CustomerVO） */
export interface CustomerVO {
  id: string
  customerCode: string
  customerName: string
  contact: string | null
  phone: string | null
  address: string | null
  email: string | null
  /** 客户等级 1-5（可选） */
  level: number | null
  status: 0 | 1
  remark: string | null
  createTime: string
}

/** #26 新增 / #27 修改客户入参（openapi: CustomerDTO） */
export interface CustomerDTO {
  customerCode: string
  customerName: string
  contact?: string | null
  phone?: string | null
  address?: string | null
  email?: string | null
  /** 等级 1-5，可选 */
  level?: number | null
  status?: 0 | 1
  remark?: string | null
}

/** 客户下拉选项（#24） */
export interface CustomerOptionVO {
  id: string
  customerName: string
}

/* -------------------------------------------------------------------------- */
/* 5.10 采购入库单（P07 /api/inbound-orders，#29–#35）                          */
/* -------------------------------------------------------------------------- */

/**
 * 单据状态。0 草稿 / 1 待审核 / 2 已完成 / 3 已冲销。
 *
 * ⚠ 2 的**展示文案**是「已完成」不是「已审核」——但前端不要自己写这张映射表，
 *   一律渲染后端下发的 `statusLabel`（D22）。此类型只用于 `status === 0` 这类**行为**判断
 *   （例如「只有草稿才有编辑按钮」），不用于拼文案。
 */
export type OrderStatus = 0 | 1 | 2 | 3

/** #29 入库单分页入参 */
export interface InboundQuery extends PageQuery {
  /** 单据状态，支持逗号分隔多值；0 / 1 / 2 / 3 */
  status?: string
  /** 供应商 id。D47：string */
  supplierId?: string
  /** 关键字：单据编号或商品名称模糊 */
  keyword?: string
  /** 日期区间，yyyy-MM-dd */
  startDate?: string
  endDate?: string
}

/** 入库明细行 VO（openapi: InboundItemVO）。⛔ 没有 unitCost 字段 */
export interface InboundItemVO {
  id: string
  productId: string
  /** 商品名称快照：商品改名不污染历史单据 */
  productName: string
  spec: string | null
  unit: string | null
  /** 入库单价（元） */
  unitPrice: number
  quantity: number
  /** 金额 = unitPrice × quantity */
  amount: number
  remark: string | null
}

/**
 * 入库单 VO（openapi: InboundVO）。
 *
 * 【关键】`items` 在**列表**接口（#29）里恒为 `null`，只有详情接口（#30）返回数组。
 * 因此详情必须单独调 #30，不要指望从列表行里读明细。
 */
export interface InboundVO {
  id: string
  /** 单据编号，规则 RK + yyyyMMdd + 6 位流水 */
  orderNo: string
  supplierId: string
  supplierName?: string
  /** 单据日期 yyyy-MM-dd */
  orderDate: string
  /** 明细数量合计（冗余字段） */
  totalQuantity: number
  /** 明细金额合计（冗余字段） */
  totalAmount: number
  /**
   * 明细的**商品种类数**（按 productId 去重），**不是明细行数**。
   *
   * 为什么需要它：#29 列表的 `items` 恒为 null，前端算不出「这张单进了几种货」。
   * **口径必须与开单页底部「合计 N 种商品」一致**——同一商品分两行不同单价入库是允许的，
   * 那种场景下两处必须都显示 1，否则用户会以为其中一边有 bug。
   */
  itemCount: number
  discountAmount: number
  /** 应付 = totalAmount − discountAmount */
  payableAmount: number
  status: OrderStatus
  /** D22 后端统一下发的文案：草稿 / 待审核 / 已完成 / 已冲销 */
  statusLabel: string
  createByName: string | null
  createTime: string
  auditByName: string | null
  auditTime: string | null
  remark: string | null
  /** 列表为 null，详情为数组 */
  items: InboundItemVO[] | null
}

/** 入库明细行入参（openapi: InboundItemDTO） */
export interface InboundItemDTO {
  productId: string
  /** 必须 > 0（D21） */
  quantity: number
  /** 必须 >= 0（D21：允许 0 元赠品，不允许负数） */
  unitPrice: number
  remark?: string | null
}

/**
 * 【D61】整单优惠金额**必填**（无优惠传 0）。
 *
 * 早先是 `discountAmount?: number`（非必填、后端默认 0）。改成必填是因为那个「默认 0」
 * 会造成**静默的数据损坏**：编辑草稿时漏传 → 后端把已有优惠覆盖成 0，接口还返回 200，
 * 只有当用户对账时才发现「50 元优惠没了」。
 * 现在是 `@NotNull`：漏传当场 400「discountAmount 请填写整单优惠金额（无优惠请填 0）」。
 *
 * TS 里也改成**必填**（去掉 `?`），让漏传在编译期就报错，而不是等接口 400。
 */
export interface InboundDTO {
  /** yyyy-MM-dd */
  orderDate: string
  supplierId: string
  remark?: string | null
  /** 整单优惠金额（元），**必填**；无优惠传 0（D61） */
  discountAmount: number
  items: InboundItemDTO[]
}

/**
 * 审核入参（openapi: AuditDTO，#35 / #43 / #51 共用）。
 * `pass = true` 通过（1 → 2）；`pass = false` 驳回（1 → 0），此时 `remark` **必填**。
 */
export interface AuditDTO {
  pass: boolean
  remark?: string | null
}

/**
 * 冲销入参（openapi: ReverseDTO，#36 入库冲销 / #44 出库冲销共用，M5）。
 * `reason` **必填**、≤ 255 字，后端原样写入 `biz_order.audit_remark`（不是单据备注 remark）。
 * 只有 status = 2（已完成）可以冲销，否则 409；409 的 message 后端拼好整句，前端原样弹（D32）。
 */
export interface ReverseDTO {
  reason: string
}

/* -------------------------------------------------------------------------- */
/* 5.10b 销售出库单（P09 /api/outbound-orders，#37–#43）                        */
/* -------------------------------------------------------------------------- */

/** #37 出库单分页入参（与 InboundQuery 同构，往来对象换成客户） */
export interface OutboundQuery extends PageQuery {
  /** 单据状态，支持逗号分隔多值；0 / 1 / 2 / 3 */
  status?: string
  /** 客户 id。D47：string */
  customerId?: string
  /** 关键字：单据编号或商品名称模糊 */
  keyword?: string
  /** 日期区间，yyyy-MM-dd */
  startDate?: string
  endDate?: string
}

/**
 * 出库明细行 VO（openapi: OutboundItemVO）。
 *
 * 【D58-1】`unitCost` 是**审核那一刻**从 `inv_stock.avg_cost` 取的移动加权平均成本快照
 * （decimal(12,4)），入库价波动不污染历史利润。
 * 非 ADMIN 下**不渲染**这一列（值可能为 null，也可能是 0 → 不能靠真假值判断，要看角色）。
 */
export interface OutboundItemVO {
  id: string
  productId: string
  /** 商品名称快照 */
  productName: string
  spec: string | null
  unit: string | null
  /** 销售单价（元），展示 2 位 */
  unitPrice: number
  quantity: number
  /** 金额 = unitPrice × quantity */
  amount: number
  /** 结转成本单价，**展示 4 位**；非 ADMIN 为 null（D58-6） */
  unitCost: number | null
  remark: string | null
}

/**
 * 出库单 VO（openapi: OutboundVO）。
 *
 * 【D58-5】记录表只用 9 列，**不含 costAmount / grossProfit**——再加两列必然溢出
 * 1440 视口下 1118 的真实容器。想看成/利请点详情。
 * 【关键】`items` 在列表接口（#37）里恒为 `null`，只有详情接口（#38）返回数组。
 */
export interface OutboundVO {
  id: string
  /** 单据编号，规则 CK + yyyyMMdd + 6 位流水 */
  orderNo: string
  customerId: string
  customerName?: string
  /** 单据日期 yyyy-MM-dd */
  orderDate: string
  /** 明细数量合计（冗余字段） */
  totalQuantity: number
  /**
   * 明细的**商品种类数**（按 productId 去重），**不是明细行数**。
   * 与 `InboundVO.itemCount` 同一口径（D57-4），与开单页底部「N 种商品」一致。
   */
  itemCount: number
  /** 销售总额（元） */
  totalAmount: number
  discountAmount: number
  /** 应收 = totalAmount − discountAmount */
  payableAmount: number
  status: OrderStatus
  /** D22 后端统一下发的文案：草稿 / 待审核 / 已完成 / 已冲销 */
  statusLabel: string
  /** 出库成本额，**仅 ADMIN 返回数值**，其余 null（D58-6） */
  costAmount: number | null
  /** 毛利 = payableAmount − costAmount，**仅 ADMIN**，其余 null */
  grossProfit: number | null
  /**
   * 毛利率，0–1 小数（0.2692 → 26.92%），由后端 #38 下发。
   * 非 ADMIN / status=3 可能为 null；前端只做 percent() 格式化，**不自己除**（开发约定第 7 条）。
   */
  grossProfitRate?: number | null
  createByName: string | null
  createTime: string
  auditByName: string | null
  auditTime: string | null
  remark: string | null
  /** 列表为 null，详情为数组 */
  items: OutboundItemVO[] | null
}

/** 出库明细行入参（openapi: OutboundItemDTO） */
export interface OutboundItemDTO {
  productId: string
  /** 必须 > 0（D21） */
  quantity: number
  /** 必须 >= 0（D21：允许 0 元赠品，提示写「单价不能为负数」） */
  unitPrice: number
  remark?: string | null
}

/** #39 新增 / #40 修改出库单入参（openapi: OutboundDTO）。明细至少 1 条 */
export interface OutboundDTO {
  /** yyyy-MM-dd */
  orderDate: string
  customerId: string
  remark?: string | null
  /** 整单优惠金额（元），**必填**；无优惠传 0（D61，理由见 InboundDTO 上方的注释） */
  discountAmount: number
  items: OutboundItemDTO[]
}

/* -------------------------------------------------------------------------- */
/* 5.11 盘点（P13 /api/stocktakes，#45–#51）                                   */
/* -------------------------------------------------------------------------- */

/** #45 盘点单分页入参。status 支持逗号分隔多值（§5.1） */
export interface StocktakeQuery extends PageQuery {
  status?: string
  keyword?: string
  startDate?: string
  endDate?: string
}

/**
 * 盘点明细行（openapi: StocktakeItemVO）。
 * 【关键】明细由后端按商品生成，**前端不可增删**；`diffQuantity` 也由后端算
 * （= quantity − bookQuantity），前端只录 `quantity`，不自己算差异（D13 同族口径）。
 */
export interface StocktakeItemVO {
  id: string
  productId: string
  productName: string
  spec: string | null
  unit: string | null
  /** 参考进价快照（4 位） */
  unitPrice: number
  /** 建单那一刻的账面库存快照 */
  bookQuantity: number
  /** 实盘数 */
  quantity: number
  /** 差异；正为盘盈、负为盘亏 */
  diffQuantity: number
  remark: string | null
}

/** #45 / #47 盘点单 VO。列表不含 items（null），详情含完整明细 */
export interface StocktakeVO {
  id: string
  categoryId: string | null
  orderNo: string
  /** 后端取当天，前端 DTO 不传 orderDate（D48） */
  orderDate: string
  totalQuantity: number
  /** 差异总额，可为负 */
  totalAmount: number
  status: OrderStatus
  /** D22：后端下发的状态文案，前端不写映射表 */
  statusLabel: string
  createByName: string | null
  createTime: string
  auditByName: string | null
  auditTime: string | null
  remark: string | null
  items: StocktakeItemVO[] | null
}

/** #46 建单入参 */
export interface StocktakeCreateDTO {
  /** 不传 = 全盘 */
  categoryId?: string | null
  remark?: string | null
}

/** #48 保存实盘数的单行入参 */
export interface StocktakeSaveItemDTO {
  id: string
  quantity: number
  remark?: string | null
}

/** #48 保存实盘数入参（仅草稿） */
export interface StocktakeSaveDTO {
  items: StocktakeSaveItemDTO[]
}

/* -------------------------------------------------------------------------- */
/* 5.12 库存（P11 / P14 /api/inventory，#52–#53）                              */
/* -------------------------------------------------------------------------- */

/** #52 分页入参 */
export interface StockQuery extends PageQuery {
  categoryId?: string
  keyword?: string
  /** true = 仅低于下限 / 高于上限 */
  alertOnly?: boolean
}

/**
 * 实时库存行（openapi: StockVO / InventoryVO）。
 * 【D45】`avgCost` / `totalAmount` **只对 SALES 为 null**；ADMIN 与 WAREHOUSE 可见，
 * 前端按 null 整列隐藏（不能 0 / '—' 兜底）。
 */
export interface StockVO {
  productId: string
  productCode: string
  productName: string
  spec: string | null
  unit: string | null
  categoryName: string | null
  quantity: number
  avgCost: number | null
  totalAmount: number | null
  minStock: number
  maxStock: number | null
  alertFlag: AlertFlag
}

/** #53 库存流水行（openapi: TransactionVO，只追加不可改） */
export interface TransactionVO {
  id: string
  productId: string
  productName: string
  /** INBOUND / OUTBOUND / STOCKTAKE_PROFIT / STOCKTAKE_LOSS / REVERSE */
  bizType: string
  bizOrderNo: string
  /** 有符号（D37）：入库正 / 出库负 / 冲销反向 */
  quantity: number
  beforeQuantity: number
  afterQuantity: number
  /** 4 位小数；与同行的 amount 同屏，按 BR-STK-03 展示 4 位 */
  unitCost: number | null
  amount: number | null
  /** 操作人 = 触发变动的审核人，不是制单人（BR-51-4） */
  createByName: string | null
  createTime: string
}

/** #53 分页入参 */
export interface TransactionQuery extends PageQuery {
  productId?: string
  /** 支持逗号分隔多值 */
  bizType?: string
  startDate?: string
  endDate?: string
}

/* -------------------------------------------------------------------------- */
/* 5.13 预警（P12 /api/alerts，#54–#56）                                       */
/* -------------------------------------------------------------------------- */

/** #54 分页入参 */
export interface AlertQuery extends PageQuery {
  /** 0 未处理 / 1 已处理，支持逗号分隔多值 */
  status?: string
  /** LOW / HIGH，支持逗号分隔多值 */
  alertType?: string
  keyword?: string
}

/** 预警记录（openapi: AlertVO）—— 扫描那一刻的快照，不是实时库存镜像 */
export interface AlertVO {
  id: string
  productId: string
  productName: string
  alertType: 'LOW' | 'HIGH'
  currentQuantity: number
  minStock: number
  maxStock: number | null
  /** 缺口量（缺多少 / 超多少），**后端下发**，前端不自己算 */
  diffQuantity: number
  status: 0 | 1
  createTime: string
  handleRemark: string | null
  handleByName: string | null
  handleTime: string | null
}

/** #55 处理预警入参 */
export interface AlertHandleDTO {
  handleRemark: string
}

/** #56 手动扫描结果 */
export interface AlertScanVO {
  scanned: number
  added: number
}

/* -------------------------------------------------------------------------- */
/* 5.14 报表（P15 / P16 /api/reports，#57–#60）                                */
/* -------------------------------------------------------------------------- */

/** #57 销量排名行（openapi: SalesSummaryRowVO） */
export interface SalesSummaryRowVO {
  rank: number
  groupKey: string
  quantity: number
  /** WAREHOUSE 为 null（D20），前端整列隐藏，不显示 ¥0.00 */
  amount: number | null
  orderCount: number
  /** WAREHOUSE 为 null */
  avgPrice: number | null
}

/** #57 响应里的 KPI 汇总节点（openapi: SalesSummaryExtendVO，BR-70-1 唯一取数点） */
export interface SalesSummaryExtendVO {
  /** WAREHOUSE 为 null → 金额 KPI 整卡不渲染 */
  salesAmount: number | null
  orderCount: number
  totalQuantity: number
  /** 非 ADMIN 为 null → 毛利卡整块不渲染（BR-70-3，禁止 ?? 0） */
  grossProfit: number | null
}

/** #57 data = 分页排名 + summary 扩展 */
export interface SalesSummaryPageResult extends PageResult<SalesSummaryRowVO> {
  summary: SalesSummaryExtendVO
}

/** #58 销量趋势点（缺失日期后端已补 0） */
export interface SalesTrendVO {
  date: string
  value: number
}

/** #59 利润汇总（仅 ADMIN） */
export interface ProfitSummaryVO {
  totalSalesAmount: number
  totalCostAmount: number
  grossProfit: number
  /** 0–1 小数，如 0.2692 → 26.92% */
  grossProfitRate: number
  orderCount: number
  productCount: number
}

/** #60 利润排名行 */
export interface ProfitRowVO {
  rank: number
  groupKey: string
  quantity: number
  salesAmount: number
  costAmount: number
  grossProfit: number
  grossProfitRate: number
}

/** #60 毛利趋势点（传 trendGroupBy 时才返回） */
export interface ProfitTrendVO {
  date: string
  grossProfit: number
  grossProfitRate: number
}

/** #60 data = 分页排名 + 可选 trend */
export interface ProfitPageResult extends PageResult<ProfitRowVO> {
  trend?: ProfitTrendVO[] | null
}

/* -------------------------------------------------------------------------- */
/* 错误类型                                                                    */
/* -------------------------------------------------------------------------- */

/**
 * 业务错误（HTTP 200 但 body.code ≠ 0）。
 * D46：这是**唯一**的错误分支来源，前端不按 HTTP 状态码走第二套逻辑。
 */
export class BizError extends Error {
  readonly code: number

  constructor(code: number, message: string) {
    super(message)
    this.name = 'BizError'
    this.code = code
  }
}

/** 网络层错误（HTTP 非 200 / 超时 / 断网），与业务错误区分开 */
export class NetworkError extends Error {
  constructor(message: string) {
    super(message)
    this.name = 'NetworkError'
  }
}
