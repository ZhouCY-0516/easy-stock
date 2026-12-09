# 小微企业进销存管理系统 · 站点规格卡（site-spec.md）

> 交付对象：前端开发（Vue3）、后端开发（Spring Boot）、UI/交互实现、答辩准备
> 文档版本：v1.4（v1.0 基础上按 **D20** 扩展 §5.1 多值筛选约定与 §5.14 报表接口、**D21** 单价校验 `>=0` + 文案约束、**D22** VO 新增 `statusLabel`、**D23** `unit_cost` 精度统一 `decimal(12,4)` + 防误伤边界、**BR-70-3** `#57` 毛利字段角色约束；**接口条目数始终保持 70**） ｜ 作者：requirement-architect（文构间）｜ 状态：**已冻结，作为前后端并行开发的唯一事实来源**
> 技术栈约束：Vue 3 + Spring Boot + MySQL，前后端分离，RESTful JSON
> 菜单命名与文案规范以 `docs/content-plan.md` 为准；本文档负责**模块划分、路由、数据模型、接口契约**四件事，两者不一致时以本文档为准（涉及文案时以 content-plan.md 为准）。
> 演示数据全部由用户在页面手工 CRUD 录入，**不提供任何种子数据 / 初始化脚本 INSERT**。

---

## 一、系统命名与定位

### 1.1 命名候选（3 个，与 content-plan.md §1.1 对齐）

| 候选名 | 英文副名 | 命名理由（答辩一句话） | 结论 |
|---|---|---|---|
| **存易通** ⭐ | EasyStock | 「存」= 库存，「易」= 简易/交易，「通」= 进销存三环节贯通；三字对应三条主线（采购入库 → 库存管理 → 销售出库） | **采用** |
| 微企智存 | MicroStock | 点名小微用户，「智存」对应预警与利润报表两个智能模块 | 备选 |
| 简仓云 | SimpleWMS | 轻量、上手快；但「云」字与本地部署事实不符，易被追问 | 不采用 |

**定名：存易通（EasyStock）** ｜ slogan：进货、卖货、盘库存，一笔都不糊涂。

### 1.2 站点定位

- **站点类型**：B 端内部管理系统（非对外官网、无 SEO 诉求）。
- **目标访客**：小微企业的**仓管员**（收货入库、盘点、看预警）与**销售员**（开单出库、查客户账款），以及维护组织的**系统管理员**。典型场景：白天开单、下班前盘库存、月底看利润表。
- **核心转化动作（唯一）**：**完成一次完整的「采购入库 → 销售出库 → 库存自动变动 → 报表可见」业务闭环**。所有功能均为这个闭环服务，答不上服务关系的页面一律不建。
- **部署形态**：前后端分离单机/局域网部署，一名用户同时只持一种角色。

---

## 二、角色权限矩阵

### 2.1 角色定义

| 角色码 | 角色名 | 一句话职责 | 默认账号（首次由用户在页面注册/录入，不预置） |
|---|---|---|---|
| `ADMIN` | 系统管理员 | 管账号、管角色权限、审核单据、看全部报表 | 用户在「用户管理」自行录入 |
| `WAREHOUSE` | 仓管员 | 收货入库、发起盘点、处理预警、查库存流水 | 同上 |
| `SALES` | 销售员 | 开销售出库单、维护客户档案、看销量报表（**仅本人单据口径**；**利润报表不可见，D10**） | 同上 |
> ⚠ 旧文「看销量与利润报表」与 §2.2 矩阵（利润报表 ADMIN only）冲突，已按矩阵 + D10 订正。

### 2.2 权限矩阵（✔=允许，✘=禁止，R=只读）

> P0 = 首发必做（答辩演示必须能跑通）；P1 = 首发可做（有余力再做）；P2 = 上线后迭代（明确不做）。

| 功能模块 | 具体能力 | ADMIN | WAREHOUSE | SALES | 优先级 |
|---|---|---|---|---|---|
| 登录认证 | 登录 / 登出 / 改密 | ✔ | ✔ | ✔ | P0 |
| 工作台 | 查看经营看板 | ✔ | ✔ | ✔（仅销售口径） | P0 |
| 商品分类 | 增删改查 | ✔ | R | R | P0 |
| 商品管理 | 增删改查、设置预警阈值 | ✔ | ✔ | R | P0 |
| 供应商管理 | 增删改查 | ✔ | ✔ | ✘ | P0 |
| 客户管理 | 增删改查 | ✔ | ✘ | ✔ | P0 |
| 采购入库 | 新建/编辑/提交审核/删除草稿 | ✔ | ✔ | ✘ | P0 |
| 采购入库 | 审核通过 / 驳回 | ✔ | ✘ | ✘ | P0 |
| 采购入库 | 冲销（已审核单据回滚库存） | ✔ | ✘ | ✘ | P0 |
| 销售出库 | 新建/编辑/提交审核/删除草稿 | ✔ | ✘ | ✔ | P0 |
| 销售出库 | 审核通过（扣库存）/ 驳回 | ✔ | ✔ | ✘ | P0 |
| 实时库存 | 查看 | ✔ | ✔ | ✔（只读） | P0 |
| 库存预警 | 查看 / 处理预警 | ✔ | ✔ | R | P0 |
| 库存盘点 | 建单/保存实盘数/确认调整 | ✔ | ✔ | ✘ | P0 |
| 库存流水 | 查看 | ✔ | ✔ | ✘ | P0 |
| 销量报表 | 查看 + 导出 | ✔ | R | ✔ | P0 |
| 利润报表 | 查看 + 导出 | ✔ | ✘ | ✘ | **P1**（涉及成本价，仓管与销售均不可见） |
| 用户管理 | 增删改查、启停 | ✔ | ✘ | ✘ | P0 |
| 角色权限 | 角色列表、勾选权限 | ✔ | ✘ | ✘ | P1 |
| 操作日志 | 查看 | ✔ | ✘ | ✘ | P1 |
| 数据导出 Excel | 全量导出 | ✔ | ✔ | ✔ | P2 |

**矩阵原则说明**

1. **制单权与审核权必须分离**（销售员开单、仓管员或管理员审核），这是内控要求，也是答辩高频提问点，必须在按钮级控制而非仅菜单级。
2. 仓管员**不能改账单金额类信息**（单价由商品档案带出且可覆盖，仅限 ADMIN 与 SALES 在制单时填写），避免随意改价。
3. 利润报表**默认只对 ADMIN 开放**：涉及进货价，属商业敏感数据。若教师要求三角色都能看，改一处 `sys_role_permission` 数据即可，不需要改代码。

### 2.3 权限实现模型

采用经典 RBAC（用户—角色—权限三级），后端通过自定义注解 `@RequirePermission("sale:outbound:audit")` 在方法级校验，前端用 `v-permission` 指令控制按钮显隐，**后端校验是唯一权威，前端隐藏只是体验优化**。

---

## 三、页面清单（15 页）

> **15 页 = 14 个业务页 + 1 个登录页**（D5 + D41）。刻意把 content-plan.md 菜单中的「入库记录 / 出库记录 / 角色权限」三个叶子节点**合并为 Tab**，避免独立成页导致页码膨胀；**操作日志本期不做页面**（D5/D41，只做接口与数据层），因此不在本清单内，P08 / P10 为 Tab 保留号、不独立成页。

### 3.1 树状站点地图

```
/login                          登录页（非 Layout）
/                               主框架 BasicLayout：侧边菜单 + 顶栏
 ├─ /dashboard                  工作台
 ├─ 基础档案
 │   ├─ /base/product           商品管理
 │   ├─ /base/category          商品分类
 │   ├─ /base/supplier          供应商管理
 │   └─ /base/customer          客户管理
 ├─ 采购管理
 │   └─ /purchase/inbound       采购入库（Tab：待入库 / 入库记录）
 ├─ 销售管理
 │   └─ /sale/outbound          销售出库（Tab：待出库 / 出库记录）
 ├─ 库存管理
 │   ├─ /inventory/stock        实时库存
 │   ├─ /inventory/alert        库存预警
 │   ├─ /inventory/stocktaking  库存盘点
 │   └─ /inventory/transaction  库存流水
 ├─ 报表中心
 │   ├─ /report/sales           销量报表
 │   └─ /report/profit          利润报表
 └─ 系统管理（仅 ADMIN 可见）
     └─ /system/user            用户管理（Tab：用户 / 角色权限）
```

> ⛔ **没有 `/system/log`，也没有 `/api/logs` 接口**：操作日志本期不做页面，**D44 连对外查询接口一并删除**，只保留后端 AOP 写入 `sys_operation_log` 表（D5 / D41 / D44）。验收时**直接查表**（`SELECT * FROM sys_operation_log ORDER BY id DESC LIMIT 20`）证明有留痕，侧边导航**不得出现该入口**（R-9）。

### 3.2 逐页清单

| # | 页面名 | 路由 URL | 用途（服务哪个转化动作） | 主要组件（含复用通用组件） | 可访问角色 | 需要后端数据 |
|---|---|---|---|---|---|---|
| 1 | 登录页 | `/login` | 进入系统的唯一入口 | `LoginForm`、`BgPanel`、数据字典无需 | 全部（未登录） | `POST /api/auth/login` |
| 2 | 工作台 | `/dashboard` | 让用户 5 秒内判断「今天该处理什么」：待审单据、预警数、今日销售额 | `StatCard`×4、`TrendChart`(ECharts 折线)、`TodoList`、`TopProductBar` | ADMIN / WAREHOUSE / SALES | `GET /api/dashboard/summary` |
| 3 | 商品管理 | `/base/product` | 建档才能开单，是闭环起点 | `SearchBar`、`ProTable`、`ProductFormDrawer`、`ExcelImportDialog` | ADMIN(CRUD) / WAREHOUSE(CRUD) / SALES(R) | `GET/POST/PUT/DELETE /api/products` |
| 4 | 商品分类 | `/base/category` | 组织商品，报表按分类下钻 | `TreeTable`、`CategoryFormDialog` | ADMIN(CRUD) / 其他 R | `/api/categories/*` |
| 5 | 供应商管理 | `/base/supplier` | 采购入库单的往来对象来源 | `SearchBar`、`ProTable`、`SupplierFormDialog` | ADMIN / WAREHOUSE | `/api/suppliers/*` |
| 6 | 客户管理 | `/base/customer` | 销售出库单的往来对象来源 | 同上 | ADMIN / SALES | `/api/customers/*` |
| 7 | 采购入库 | `/purchase/inbound` | **闭环第一段**：货到入库，库存增加 | `Tabs`、`SearchBar`、`ProTable`、`OrderFormDrawer`（主子表）、`OrderDetailDrawer`、`AuditDialog` | ADMIN（含审核）/ WAREHOUSE（制单） | `/api/inbound-orders/*` |
| 8 | 销售出库 | `/sale/outbound` | **闭环第二段**：卖货出库，库存扣减并防超卖 | 同上（往来对象换客户） | ADMIN（含审核）/ SALES（制单） | `/api/outbound-orders/*` |
| 9 | 实时库存 | `/inventory/stock` | 让用户随时知道「还剩多少」 | `SearchBar`、`ProTable`（低于安全库存整行标红）、`ThresholdDialog` | 全部（SALES 只读） | `GET /api/inventory/stocks` |
| 10 | 库存预警 | `/inventory/alert` | 把「系统替我发现异常」变成可见动作 | `Tabs`（未处理/已处理）、`ProTable`、`HandleDialog` | ADMIN / WAREHOUSE（SALES 只读） | `/api/alerts/*` |
| 11 | 库存盘点 | `/inventory/stocktaking` | 账实核对，纠正差异 | `StocktakeFormDrawer`（带账面数快照）、`DiffTable`（差异高亮）、`AuditDialog` | ADMIN / WAREHOUSE | `/api/stocktakes/*` |
| 12 | 库存流水 | `/inventory/transaction` | 每一笔库存变动可追溯，审计与排错 | `SearchBar`、`ProTable`（正负数着色） | ADMIN / WAREHOUSE | `GET /api/inventory/transactions` |
| 13 | 销量报表 | `/report/sales` | 回答「谁卖得多、什么好卖、什么时候好卖」 | `RangePicker`、`GroupByTabs`、`RankTable`、`TrendChart`、`PieChart` | ADMIN / SALES(全) / WAREHOUSE(R) | `/api/reports/sales/*` |
| 14 | 利润报表 | `/report/profit` | 回答「赚了多少」，含毛利与毛利率 | `StatCard`、`ProfitTrendChart`、`ProfitTable`（金额右对齐） | **仅 ADMIN（P1）** | `/api/reports/profit/*` |
| 15 | 用户管理 | `/system/user` | 组织维护，是 RBAC 的落地点 | `Tabs`、`SearchBar`、`ProTable`、`UserFormDialog`、`PermissionTreeTransfer` | 仅 ADMIN | `/api/users/*`、`/api/roles/*` |

**刻意不做的页面（并说明为什么）**

| 不做 | 理由 |
|---|---|
| **操作日志页**（原第 16 页） | **D5 / D41**：小微企业 3 人 5 角色，审计靠「库存流水 + 单据详情的制单人/审核人/时间」已够；再造一个「能看不能处置」的页面只是多一处 17 页口径的争议源。接口 `#70` 与 AOP 落库照做，验收直接查表 |
| 独立的「采购订单」页 | 小微企业采购量小，订单与入库单高度重合；业务上加一张表只带来一次多余的审核动作，是流程摩擦点。入库单本身已承载「草稿→待审→已审→冲销」四态流转，够讲。 |
| 个人中心页 | 改密、登出放进顶栏头像下拉即可，不值得单开路由。 |
| 首页门户 / Landing Page | B 端内部系统，登录后直达工作台即可，落地页零转化价值。 |
| 多仓库管理 | 单仓模型足够，多仓会让库存、预警、盘点的逻辑复杂度翻倍而不得分。 |

---

## 四、数据库设计（14 张表）

- 数据库：`easy_stock`，字符集 `utf8mb4`，排序规则 `utf8mb4_general_ci`，引擎 InnoDB。
- 所有主键统一 `bigint` 雪花/自增 ID；时间字段统一 `datetime`；金额统一 `decimal(12,2)`；**成本类单价（`avg_cost` / `unit_cost`）统一 `decimal(12,4)`（决策 D12，防结转尾差）**；数量统一 `decimal(14,3)`（允许小数单位如 kg）。
- 统一逻辑删除标记 `del_flag tinyint default 0`（0 未删 / 1 已删），**不用**物理删除。
- 每张表必备 `create_time datetime`（除纯流水表外另有 `update_time`），由 MyBatis-Plus 元对象处理器自动填充。

### 4.1 权限域（4 张）

#### 1）`sys_user` 用户表

| 字段 | 类型 | 说明 | 索引 |
|---|---|---|---|
| id | bigint PK | 主键 | PK |
| username | varchar(50) | 登录账号，不可重复 | **UK** |
| password | varchar(100) | BCrypt 加密存储，明文永不返回前端 | - |
| real_name | varchar(50) | 姓名 | - |
| phone | varchar(20) | 手机号 | - |
| email | varchar(100) | 邮箱 | - |
| role_id | bigint | 角色 ID → `sys_role.id`，单选一角色 | IDX |
| status | tinyint | 1 启用 / 0 停用 | - |
| last_login_time | datetime | 最近登录时间 | - |
| last_login_ip | varchar(50) | 最近登录 IP | - |
| create_by | bigint | 创建人 | - |
| create_time / update_time | datetime | 创建/更新时间 | - |
| del_flag | tinyint | 逻辑删除 | - |

#### 2）`sys_role` 角色表

| 字段 | 类型 | 说明 | 索引 |
|---|---|---|---|
| id | bigint PK | 主键 | PK |
| role_code | varchar(30) | 角色码 `ADMIN`/`WAREHOUSE`/`SALES`，代码判断依据 | **UK** |
| role_name | varchar(50) | 系统管理员 / 仓管员 / 销售员 | - |
| description | varchar(200) | 角色描述 | - |
| status | tinyint | 1 启用 / 0 停用 | - |
| create_time | datetime | 创建时间 | - |
| del_flag | tinyint | 逻辑删除 | - |

#### 3）`sys_permission` 权限（菜单+按钮）表

| 字段 | 类型 | 说明 | 索引 |
|---|---|---|---|
| id | bigint PK | 主键 | PK |
| parent_id | bigint | 父级，0 为顶级菜单 | IDX |
| perm_name | varchar(50) | 名称，如「商品管理」「审核出库单」 | - |
| perm_code | varchar(100) | 权限标识，见 §2.3 | **UK** |
| perm_type | tinyint | 1 目录 / 2 菜单 / 3 按钮 | - |
| path | varchar(200) | 前端路由，按钮类为空 | - |
| icon | varchar(50) | Element Plus 图标名 | - |
| sort | int | 同级排序 | - |
| create_time | datetime | 创建时间 | - |

#### 4）`sys_role_permission` 角色权限关联表

| 字段 | 类型 | 说明 | 索引 |
|---|---|---|---|
| id | bigint PK | 主键 | PK |
| role_id | bigint | 角色 ID | **UK(role_id, permission_id)** |
| permission_id | bigint | 权限 ID | 同上联合唯一 |

### 4.2 档案域（4 张）

#### 5）`base_category` 商品分类表

| 字段 | 类型 | 说明 | 索引 |
|---|---|---|---|
| id | bigint PK | 主键 | PK |
| parent_id | bigint | 父分类，0 为一级；支持两级 | IDX |
| category_code | varchar(50) | 分类编码 | **UK** |
| category_name | varchar(100) | 分类名称 | - |
| sort | int | 排序 | - |
| status | tinyint | 1 启用 / 0 停用 | - |
| remark | varchar(255) | 备注 | - |
| del_flag | tinyint | 逻辑删除 | - |

#### 6）`base_product` 商品表（含预警阈值，不单独建预警规则表）

| 字段 | 类型 | 说明 | 索引 |
|---|---|---|---|
| id | bigint PK | 主键 | PK |
| category_id | bigint | 分类 → `base_category.id` | IDX |
| product_code | varchar(50) | 商品编码 | **UK** |
| product_name | varchar(200) | 商品名称 | IDX（模糊查询） |
| spec | varchar(100) | 规格型号 | - |
| unit | varchar(20) | 单位（个/箱/kg） | - |
| barcode | varchar(50) | 条码，可空 | IDX |
| purchase_price | decimal(12,2) | 参考进货价（利润报表成本侧） | - |
| sale_price | decimal(12,2) | 参考销售价（开单默认带出） | - |
| min_stock | decimal(14,3) | **安全库存下限**，低于此值触发低库存预警 | - |
| max_stock | decimal(14,3) | **安全库存上限**，高于此值触发积压预警 | - |
| status | tinyint | 1 在售 / 0 停售；停售不可开单 | - |
| image_url | varchar(255) | 商品图（可选上传） | - |
| remark / del_flag / create_time / update_time | - | 常规字段 | - |

> 阈值放商品表而非独立规则表：小微企业一人一岗，规则表只会让配置入口变两个、答辩时讲不清楚。**定时任务直接扫 `base_product` 的 min/max 与 `inv_stock` 比对即可。**

#### 7）`base_supplier` 供应商表

| 字段 | 类型 | 说明 | 索引 |
|---|---|---|---|
| id / supplier_code(**UK**) / supplier_name(IDX) / contact / phone / address / email / bank_account / status / remark / del_flag / create_time / update_time | 常规 | 往来单位为**供应商**（`partner_type=SUPPLIER`） | - |

#### 8）`base_customer` 客户表

| 字段 | 类型 | 说明 | 索引 |
|---|---|---|---|
| id / customer_code(**UK**) / customer_name(IDX) / contact / phone / address / email / level(tinyint 客户等级 1-5，可选) / status / remark / del_flag / create_time / update_time | 常规 | 往来单位为**客户**（`partner_type=CUSTOMER`） | - |

### 4.3 单据域（3 张，采用统一单据模型）

> **设计说明（答辩要点）**：采购入库单、销售出库单、盘点单三类单据的「单据头」字段重合度超过 80%（单号、往来对象、单据日期、金额、状态、审核人、备注），因此抽象为一张 `biz_order` 主表 + 一张 `biz_order_item` 明细表 + 一张 `biz_order_item_batch` 库存流水表（实际是库存域）。**收益**：状态流转机、编号生成器、审核/冲销逻辑只需写一套，三类单据复用；表数从 8 张压到 3 张。**代价**：通过 `order_type` 区分业务语义，需要字段使用约定表（下表）约束，且外键用「逻辑外键」（不建物理 FK，由业务层校验），避免跨类型外键无法建模。

#### 9）`biz_order` 单据主表

| 字段 | 类型 | 说明 | 索引 |
|---|---|---|---|
| id | bigint PK | 主键 | PK |
| order_type | varchar(20) | 单据类型：`INBOUND` 采购入库 / `OUTBOUND` 销售出库 / `STOCKTAKE` 盘点 | **IDX(order_type, status, order_date)** |
| order_no | varchar(32) | 单据编号，规则 `RK20250615000001` / `CK…` / `PD…` | **UK** |
| partner_type | varchar(20) | 往来对象类型：`SUPPLIER` / `CUSTOMER` / `NONE`（盘点单） | - |
| partner_id | bigint | 往来对象 ID，逻辑外键指向 `base_supplier.id` 或 `base_customer.id` | IDX |
| order_date | date | 单据日期 | IDX |
| total_quantity | decimal(14,3) | 明细数量合计（冗余，减少联表聚合） | - |
| total_amount | decimal(12,2) | 明细金额合计（冗余） | - |
| discount_amount | decimal(12,2) | 整单优惠金额，默认 0 | - |
| payable_amount | decimal(12,2) | 应收/应付金额 = total_amount - discount_amount | - |
| cost_amount | decimal(12,2) NULL | **出库成本额** = Σ(quantity × unit_cost)，出库审核过账时写入（D58）；**NULL = 尚未过账**（草稿/待审核/驳回后），**不是 0**。入库单恒为 NULL | - |
| gross_profit | decimal(12,2) NULL | **毛利** = payable_amount - cost_amount，出库审核过账时写入（D58）；NULL 语义同 `cost_amount`。入库单恒为 NULL | - |
| status | tinyint | **0 草稿 / 1 待审核 / 2 已审核 / 3 已冲销**（详见 §4.5 状态机） | IDX |
| source_order_id | bigint | 来源单据 ID（预留：入库/出库单由订单生成时使用，当前可空） | IDX |
| create_by | bigint | 制单人 | - |
| audit_by | bigint | 审核人 | - |
| audit_time | datetime | 审核时间 | - |
| audit_remark | varchar(255) | 审核/驳回意见 | - |
| remark | varchar(255) | 备注 | - |
| create_time / update_time / del_flag | - | 常规 | - |

**字段使用对照表（消除多态歧义，前后端必须遵守）**

| order_type | partner_type | partner_id | total_amount 含义 | status=2 时的副作用 |
|---|---|---|---|---|
| `INBOUND` | `SUPPLIER` | 必填，供应商 ID | 采购总额 | 库存 **增加**，生成入库流水 |
| `OUTBOUND` | `CUSTOMER` | 必填，客户 ID | 销售总额 | 库存 **扣减**（防超卖），生成出库流水，出库成本按移动加权平均价结转折算利润总额 |
| `STOCKTAKE` | `NONE` | 固定为 0 | 差异总额（可为负） | 按盘盈/盘亏**调整**库存，生成两条方向的调整流水 |

#### 10）`biz_order_item` 单据明细表

| 字段 | 类型 | 说明 | 索引 |
|---|---|---|---|
| id | bigint PK | 主键 | PK |
| order_id | bigint | 所属单据 → `biz_order.id` | **IDX** |
| product_id | bigint | 商品 → `base_product.id` | IDX |
| product_name | varchar(200) | 商品名称快照（商品改名不污染历史单据） | - |
| unit_price | decimal(12,2) | 单价 | - |
| quantity | decimal(14,3) | 数量（入库/出库为业务数量；盘点为**实盘数**） | - |
| amount | decimal(12,2) | 金额 = unit_price × quantity | - |
| book_quantity | decimal(14,3) | **账面数，仅盘点单使用**，其余为 0 | - |
| diff_quantity | decimal(14,3) | **差异 = quantity − book_quantity，仅盘点单使用**（正为盘盈，负为盘亏） | - |
| unit_cost | **decimal(12,4)**（D12 / D23） | 出库/盘亏时的结存成本单价（来自移动加权平均价快照） | - |
| remark | varchar(255) | 行备注 | - |
| sort | int | 行序 | - |

### 4.4 库存域（3 张）

#### 11）`inv_stock` 实时库存表

| 字段 | 类型 | 说明 | 索引 |
|---|---|---|---|
| id | bigint PK | 主键 | PK |
| product_id | bigint | 商品 ID，**一对一**，商品建档时同步生成一条库存为 0 的记录 | **UK** |
| quantity | decimal(14,3) | 当前可用库存 | - |
| avg_cost | **decimal(12,4)** | **移动加权平均成本单价**（入库时更新：新均价 = (原库存×原价 + 本次数量×本次单价) / (原库存 + 本次数量)）。精度提到 4 位是 G1 补充决策 D12：出库成本结转时避免四舍五入产生尾差，代码与页面展示均无需改动 | - |
| total_amount | **decimal(14,4)** | 库存总值 = quantity × avg_cost（决策 D15：与 avg_cost 同源存 4 位，**页面展示 2 位**，保证「总值 = 数量 × 均价」可心算核对） | - |
| **version** | int | **乐观锁版本号，防并发超卖核心字段** | - |
| update_time | datetime | 最后更新时间 | IDX |

#### 12）`inv_transaction` 库存流水表（只追加，不修改、不删除）

| 字段 | 类型 | 说明 | 索引 |
|---|---|---|---|
| id | bigint PK | 主键 | PK |
| product_id | bigint | 商品 ID | **IDX(product_id, create_time)** |
| biz_type | varchar(20) | 业务类型：`INBOUND` / `OUTBOUND` / `STOCKTAKE_PROFIT` / `STOCKTAKE_LOSS` / `REVERSE` | - |
| biz_order_id | bigint | 关联单据 ID | IDX |
| biz_order_no | varchar(32) | 关联单据编号快照 | - |
| quantity | decimal(14,3) | **变动量，入库为正，出库为负**（与会计借贷一致） | - |
| before_quantity | decimal(14,3) | 变动前库存 | - |
| after_quantity | decimal(14,3) | 变动后库存 | - |
| unit_cost | **decimal(12,4)**（D12 / D23） | 本次变动的结存单价 | - |
| amount | decimal(12,2) | 本次变动金额 | - |
| create_by | bigint | 操作人 | - |
| create_time | datetime | 变动时间 | IDX |

> 流水表是**库存台账的唯一真相**：只要 `inv_stock` 与流水对不上，用流水重放即可定位问题。这也是答辩时对「数据一致性」质询的标准回答。

#### 13）`stock_alert_record` 库存预警记录表（由定时任务写入）

| 字段 | 类型 | 说明 | 索引 |
|---|---|---|---|
| id | bigint PK | 主键 | PK |
| product_id | bigint | 商品 ID | **IDX(status, create_time)** |
| product_name | varchar(200) | 商品名称快照 | - |
| alert_type | varchar(10) | `LOW` 低于安全库存 / `HIGH` 超过上限积压 | - |
| current_quantity | decimal(14,3) | 触发时的库存 | - |
| min_stock / max_stock | decimal(14,3) | 触发时的阈值快照 | - |
| diff_quantity | decimal(14,3) | 缺口量（缺多少 / 超多少） | - |
| status | tinyint | 0 未处理 / 1 已处理 | - |
| handle_remark | varchar(255) | 处理说明 | - |
| handle_by / handle_time | bigint / datetime | 处理人/时间 | - |
| create_time | datetime | 触发时间 | IDX |

### 4.5 日志域（1 张）

#### 14）`sys_operation_log` 操作日志表

| 字段 | 类型 | 说明 | 索引 |
|---|---|---|---|
| id | bigint PK | 主键 | PK |
| user_id | bigint | 操作人 ID | IDX |
| username | varchar(50) | 操作人账号快照 | - |
| real_name | varchar(50) | 操作人姓名快照 | - |
| module | varchar(50) | 模块名（如「销售出库」），由注解 `@Log(module="销售出库")` 写入 | - |
| operation | varchar(200) | 操作描述（如「审核出库单 CK20250615000001」） | - |
| request_method | varchar(10) | GET/POST/PUT/DELETE | - |
| request_url | varchar(255) | 请求路径 | - |
| method_signature | varchar(255) | Java 方法全限定签名 | - |
| params | varchar(2000) | 请求参数 JSON（脱敏：password 字段替换为 `******`） | - |
| ip / user_agent | varchar(50)/varchar(500) | 来源 IP 与浏览器 | - |
| cost_ms | int | 耗时（毫秒） | - |
| success | tinyint | 1 成功 / 0 失败 | - |
| error_msg | varchar(2000) | 异常堆栈摘要 | - |
| create_time | datetime | 操作时间 | **IDX** |

### 4.6 单据状态机（统一四类单据）

```
        ┌──────── 草稿(0) ─────────┐
        │  新建/保存               │ 提交审核
        ▼                          ▼
   [可编辑、可删除]          待审核(1) ——驳回(仅 ADMIN/授权角色，状态回退为 0)
                                 │ 审核通过
                                 ▼
                           已审核(2) ——库存发生变动，生成 inv_transaction
                                 │ 冲销（仅 ADMIN）
                                 ▼
                           已冲销(3) ——反向生成一笔 REVERSE 流水，库存回滚到审核前数值
```

**规则（后端强校验，前端必须同步置灰）**

1. 只有 `status=0` 草稿态允许编辑与删除。
2. `status=1` 待审核态仅允许「审核通过 / 驳回」两个动作。
3. `status=2` 已审核态**不可编辑不可删除**，只允许「冲销」。
4. `status=3` 已冲销态为终态，只读。
5. 出库单审核时的库存扣减必须在**同一事务**内完成校验与写入（见 §6.4 防超卖方案）。

### 4.7 文字版 ER 关系描述

```
【权限域】
sys_role  ──1:N──▶  sys_role_permission  ◀──N:1──  sys_permission
   角色与权限是多对多，由 sys_role_permission 拆解成两个一对多；
   三个默认角色 ADMIN / WAREHOUSE / SALES 在用户首次录入时决定是否预置（本系统不预置数据）。
sys_user  ──N:1──▶  sys_role
   一个用户只持一种角色（sys_user.role_id）；多角色的场景在答辩时可说明为「预留升级点」。

【档案域】
base_category  ──1:N（自关联 parent_id）──▶  base_category     分类两级树
base_category  ──1:N──▶  base_product                          一个分类下多个商品
base_product   ──1:1──▶  inv_stock                            一个商品唯一一条库存记录
base_product   ──1:N──▶  biz_order_item                       一个商品可出现在多条单据明细
base_supplier  ──1:N──▶  biz_order（order_type=INBOUND）      逻辑外键 biz_order.partner_id
base_customer  ──1:N──▶  biz_order（order_type=OUTBOUND）     同上，由 partner_type 决定指向哪张表

【单据域】
biz_order      ──1:N──▶  biz_order_item                       单据头与明细，明细须 ≥1 条
biz_order      ──1:N（自关联 source_order_id）──▶  biz_order   预留：订单生成出入库单的追溯链
biz_order（status=2 审核通过） ──1:N──▶  inv_transaction       一次审核为每种商品各写一条流水

【库存域】
base_product   ──1:N──▶  inv_transaction                      同一商品的多次变动构成流水账簿
inv_stock.quantity  =  SUM(inv_transaction.quantity) over product  ←─ 期末余额恒定等式（一致性校验口径）
inv_stock      ──1:N（逻辑）──▶  stock_alert_record           定时任务按 min/max 扫描后落库的预警记录

【日志域】
sys_user       ──1:N──▶  sys_operation_log                    用户删除后日志按 user_id 保留，做快照审计
```

**外键落地策略**：除 `biz_order_item.order_id`、`sys_role_permission` 这两处**强内聚关系**建议保留物理外键（级联仅用于删改临时数据），其余跨业务域一律采用「**逻辑外键 + 业务层校验 + 普通索引**」。理由：物理外键会让删 LIST 数据时出现难以定位的约束报错，且 MySQL 外键无法表达多态关联（`partner_id`）。

---

## 五、接口契约表（唯一事实来源，共 69 个接口）

> **冻结声明**：本节字段名、类型、必填、错误码一旦双方开发开始，任何修改必须同时更新本文档并通过消息同步给对方。禁止出现「字段开发时再定」。

> **机器可读镜像**：本节为唯一事实来源；机器可读镜像见 **`docs/api/openapi.yaml`**（OpenAPI 3.1，按同样口径转写）。两者不一致时**以本节为准**，并回报主理人裁定后再改 openapi.yaml。

### 5.1 通用约定

| 项 | 约定 |
|---|---|
| Base Path | `/api`（前端 Vite proxy 代理到 `http://localhost:8080`，不改端口则后端默认 8080） |
| 统一响应体 | `{ "code": 0, "message": "操作成功", "data": <T> }`，**所有接口一律包装**，包括登录 |
| 认证方式 | 除 `/api/auth/login` 外，全部请求需 Header：`Authorization: Bearer <token>` |
| 分页入参 | `pageNum`(int, 默认 1) + `pageSize`(int, 默认 10)，GET 用 query、POST 用 body 均可 |
| 分页出参 | `data = { records: [], total: 128, pageNum: 1, pageSize: 10, pages: 13 }`；**数组字段固定叫 `records`**（对齐 MyBatis-Plus `IPage`，前端 `ProTable` 只认这一个名字） |
| **多值筛选**（D18③ / D20） | 列表接口的**枚举型筛选参数**支持**逗号分隔多值**：`status=1,2` 表示查询状态为 1 **或** 2 的记录；`bizType=INBOUND,OUTBOUND`、`alertType=LOW,HIGH` 同理。**单值写法 `status=1` 保持不变、行为向后兼容**；不传则不做该条件过滤。后端用 MyBatis `<foreach>` 生成 `IN` 占位符，**禁止 `${}` 拼接**（见 §6 安全约定） |
| 报表汇总字段 | 仅 `GET /api/reports/sales/summary` 与 `GET /api/reports/profit/list` 两个接口在 `PageResult` 之外追加字段（分别为 `summary` 与 `trend`，D20），其余分页接口不追加 |
| 命名规范 | 全部 `lowerCamelCase`；时间 `yyyy-MM-dd HH:mm:ss`；日期 `yyyy-MM-dd`；金额单位「元」返回数字（前端 `toFixed(2)` 展示）；数量返回数字 |
| 空值 | 对象为空返回 `null`，集合为空返回 `[]`，禁止返回 `null` 数组 |
| 删除 | 全部为逻辑删除（`del_flag=1`） |
| 幂等 | 写操作不做幂等 Token；用「单据状态前置校验 + `UPDATE ... WHERE status = 1` 影响行数」保证不重复过账 |

| **错误码传输方式（D46）** | **HTTP 状态码恒为 200**，业务码一律放在**响应体 `code`**；前后端**只按 `body.code` 分支**，不写第二套。后端用 `@RestControllerAdvice` 统一包装，不让异常冒泡到 Servlet 容器产生真实 4xx/5xx |
| **ID 序列化（D47）** | 所有 `Long` 型 ID（含雪花 ID）**一律序列化为 String** 下发，避免超过 2^53 时 JS 丢精度；前端 ID 按 `string` 处理 |
| **盘点单日期（D48）** | `#46` 新建盘点单**不传 `orderDate`**，由后端取系统当天（盘点为当日作业，无补录历史盘点单场景） |

**错误码表（前后端共用一份，前端按 code 分支处理）**

| code | 含义 | 前端处理 |
|---|---|---|
| `0` | 成功 | 正常渲染 |
| `400` | 参数校验失败 | `ElMessage.error(message)`，`message` 内含首个错误字段描述 |
| `401` | 未登录 / Token 过期 | 清空 token → `router.replace('/login')` |
| `403` | 无权限 | `ElMessage.error('你没有该操作权限')` |
| `404` | 资源不存在 | `ElMessage.error(message)` |
| `409` | **业务冲突**（库存不足 / 单据状态不允许 / 编码重复 / 存在关联数据不可删） | `ElMessage.warning(message)`，**直接把后端 message 展示给用户**（后端 message 必须写成一句人话） |
| `500` | 系统异常 | `ElMessage.error('系统繁忙，请稍后再试')`，同时 `console.error` |

### 5.2 权限码清单（前端指令与后端注解共用）

```
product:list  product:create  product:update  product:delete
category:list  category:edit
supplier:list  supplier:edit
customer:list  customer:edit
inbound:list  inbound:edit  inbound:submit  inbound:audit  inbound:reverse
outbound:list  outbound:edit  outbound:submit  outbound:audit  outbound:reverse
stocktake:list  stocktake:edit  stocktake:audit
inventory:view  transaction:view
alert:view  alert:handle  alert:scan
report:sales  report:profit
user:list  user:edit  role:edit
dashboard:view
```

### 5.3 认证模块 `/api/auth`（4 个）

| # | 方法 + 路径 | 请求参数 | 响应 `data` | 权限 |
|---|---|---|---|---|
| 1 | `POST /api/auth/login` | `{ username:String(必填), password:String(必填) }` | `{ token:String, tokenType:"Bearer", expiresIn:28800, userInfo:{ id, username, realName, roleCode, roleName, permissions:[String], menus:[MenuTreeVO] } }` | 匿名 |
| 2 | `GET /api/auth/userInfo` | 无 | 同上 `userInfo` | 登录即可 |
| 3 | `POST /api/auth/logout` | 无 | `null` | 登录即可 |
| 4 | `PUT /api/auth/password` | `{ oldPassword:String(必填), newPassword:String(必填,6-20) }` | `null`；旧密码错误返回 `409` | 登录即可 |

> `menus` 为前端动态路由数据源，结构与 §4.3 `sys_permission` 对应；前端**不得**硬编码菜单，必须以该字段为准。

### 5.4 工作台 `/api/dashboard`（1 个）

| # | 方法 + 路径 | 请求参数 | 响应 `data` | 权限 |
|---|---|---|---|---|
| 5 | `GET /api/dashboard/summary` | 无 | `{ todaySalesAmount:Number, todayOrderCount:Int, monthSalesAmount:Number, monthProfit:Number, stockTotalAmount:Number, alertPendingCount:Int, pendingAuditCount:Int, trend:[{ date:'yyyy-MM-dd', amount:Number }] (近7日), topProducts:[{ productName, quantity, amount }] (近30日 TOP5), todoList:[{ type:'AUDIT'\|'ALERT', title, count, url }] }` | `dashboard:view`；**`monthProfit` 非 ADMIN 返回 `null`（D10）；`stockTotalAmount` 仅 SALES 返回 `null`（D45，ADMIN / WAREHOUSE 可见）** |

### 5.5 商品分类 `/api/categories`（5 个）

| # | 方法 + 路径 | 请求参数 | 响应 `data` | 权限 |
|---|---|---|---|---|
| 6 | `GET /api/categories/tree` | `q: keyword(可选)` | `[{ id, parentId, categoryCode, categoryName, sort, status, children:[...] }]`（两级树） | `category:list` |
| 7 | `GET /api/categories/select` | 无 | `[{ id, categoryName }]` 仅启用项 | `category:list` |
| 8 | `POST /api/categories` | `{ parentId:Long(必填,顶级传0), categoryName:String(必填), categoryCode:String(必填), sort:Int, status:Int, remark:String }` | 新建对象 id | `category:edit` |
| 9 | `PUT /api/categories/{id}` | 同上（不含 parentId 变更时可不传） | `null` | `category:edit` |
| 10 | `DELETE /api/categories/{id}` | path: id | `null`；**存在子分类或已关联商品返回 `409`** | `category:edit` |

### 5.6 商品 `/api/products`（6 个）

| # | 方法 + 路径 | 请求参数 | 响应 `data` | 权限 |
|---|---|---|---|---|
| 11 | `GET /api/products` | `q: pageNum,pageSize,categoryId:Long, keyword:String(名称或编码模糊), status:Int, alertOnly:Boolean(true=仅返回低于/高于安全库存的商品)` | `PageResult<ProductVO>`，`ProductVO = { id, categoryId, categoryName, productCode, productName, spec, unit, purchasePrice, salePrice, minStock, maxStock, quantity(联 inv_stock 冗余返回), alertFlag:'NORMAL'\|'LOW'\|'HIGH', status, remark, createTime }` | `product:list` |
| 12 | `GET /api/products/select` | `q: keyword` | `[{ id, productName, productCode, spec, unit, salePrice, purchasePrice, quantity }]`，限 20 条 | `product:list` |
| 13 | `GET /api/products/{id}` | path: id | `ProductVO` | `product:list` |
| 14 | `POST /api/products` | `{ productCode(必填), productName(必填), categoryId(必填), spec, unit(必填), purchasePrice(必填,>=0), salePrice(必填,>=0), minStock(必填,>=0), maxStock(可选,>0 才做上限预警), barcode, imageUrl, status, remark }` | 新建 id；**编码重复返回 `409`**，并同步 `inv_stock` 插入一条 quantity=0 记录 | `product:create` |
| 15 | `PUT /api/products/{id}` | 同上 | `null`；编码重复 `409` | `product:update` |
| 16 | `DELETE /api/products/{id}` | path: id | `null`；**存在历史单据明细返回 `409`（改「停售」代替删除）** | `product:delete` |

### 5.7 供应商 `/api/suppliers`（6 个）

| # | 方法 + 路径 | 请求参数 | 响应 `data` | 权限 |
|---|---|---|---|---|
| 17 | `GET /api/suppliers` | `q: pageNum,pageSize,keyword,status` | `PageResult<SupplierVO>`：`{ id, supplierCode, supplierName, contact, phone, address, email, bankAccount, status, remark, createTime }` | `supplier:list` |
| 18 | `GET /api/suppliers/select` | `q: keyword` | `[{ id, supplierName }]` | `supplier:list` |
| 19 | `GET /api/suppliers/{id}` | path: id | `SupplierVO` | `supplier:list` |
| 20 | `POST /api/suppliers` | `{ supplierCode(必填), supplierName(必填), contact, phone, address, email, bankAccount, status, remark }` | id；编码重复 `409` | `supplier:edit` |
| 21 | `PUT /api/suppliers/{id}` | 同上 | `null` | `supplier:edit` |
| 22 | `DELETE /api/suppliers/{id}` | path: id | `null`；**存在入库单引用返回 `409`** | `supplier:edit` |

### 5.8 客户 `/api/customers`（6 个）

字段把 `supplier → customer` 替换即可，接口与错误码完全同 §5.7。

| # | 方法 + 路径 | 请求参数 | 响应 `data` | 权限 |
|---|---|---|---|---|
| 23 | `GET /api/customers` | 同 17 | `PageResult<CustomerVO>`：`{ id, customerCode, customerName, contact, phone, address, email, level, status, remark, createTime }` | `customer:list` |
| 24 | `GET /api/customers/select` | `q: keyword` | `[{ id, customerName }]` | `customer:list` |
| 25 | `GET /api/customers/{id}` | path: id | `CustomerVO` | `customer:list` |
| 26 | `POST /api/customers` | `{ customerCode(必填), customerName(必填), contact, phone, address, email, level:Int(1-5), status, remark }` | id；编码重复 `409` | `customer:edit` |
| 27 | `PUT /api/customers/{id}` | 同上 | `null` | `customer:edit` |
| 28 | `DELETE /api/customers/{id}` | path: id | `null`；存在出库单引用 `409` | `customer:edit` |

### 5.9 采购入库单 `/api/inbound-orders`（8 个）

`InboundDTO = { orderDate:Date(必填), supplierId:Long(必填), remark:String, discountAmount:Number(默认0), items:[ InboundItemDTO ](至少1条) }`
`InboundItemDTO = { productId:Long(必填), quantity:Number(必填,>0), unitPrice:Number(必填,>=0), remark:String }`
`InboundVO = { id, orderNo, supplierId, supplierName, orderDate, totalQuantity, totalAmount, discountAmount, payableAmount, status:0/1/2/3, **statusLabel:String(D22)**, createByName, createTime, auditByName, auditTime, remark, items:[{ id, productId, productName, spec, unit, unitPrice, quantity, amount, remark }] }`

| # | 方法 + 路径 | 请求参数 | 响应 `data` | 权限 |
|---|---|---|---|---|
| 29 | `GET /api/inbound-orders` | `q: pageNum,pageSize,status,supplierId,keyword(单号或商品名),startDate,endDate` | `PageResult<InboundVO>`（列表不含 items，减体积） | `inbound:list` |
| 30 | `GET /api/inbound-orders/{id}` | path: id | `InboundVO`（**含 items 明细**） | `inbound:list` |
| 31 | `POST /api/inbound-orders` | `InboundDTO` | 新建 id，状态落库为 `0 草稿` | `inbound:edit` |
| 32 | `PUT /api/inbound-orders/{id}` | `InboundDTO` | `null`；**仅 status=0 可改，否则 `409`** | `inbound:edit` |
| 33 | `DELETE /api/inbound-orders/{id}` | path: id | `null`；**仅 status=0 可删，否则 `409`** | `inbound:edit` |
| 34 | `POST /api/inbound-orders/{id}/submit` | 无 | `null`；状态 `0→1`；非草稿返回 `409` | `inbound:edit` |
| 35 | `POST /api/inbound-orders/{id}/audit` | `{ pass:Boolean(必填), remark:String(驳回时必填) }` | `null`；`pass=true` → 状态 `1→2`，**事务内**逐条：`inv_stock.quantity += q`，按移动加权平均更新 `avg_cost`，生成 `inv_transaction`(biz_type=INBOUND, quantity=+q)；`pass=false` → 状态回 `0`；库存不足或非待审核态 `409` | `inbound:audit` |
| 36 | `POST /api/inbound-orders/{id}/reverse` | `{ reason:String(必填) }` | `null`；状态 `2→3`，**反向生成** `inv_transaction`(biz_type=REVERSE, quantity=-q)，库存回退到审核前数值 | `inbound:reverse` |

### 5.10 销售出库单 `/api/outbound-orders`（8 个）

`OutboundDTO = { orderDate, customerId:Long(必填), remark, discountAmount, items:[{ productId:Long(必填), quantity:Number(必填,>0), unitPrice:Number(必填,**>=0**), remark:String }] }`
`OutboundVO = { id, orderNo, customerId, customerName, orderDate, totalQuantity, totalAmount, discountAmount, payableAmount, status:0/1/2/3, **statusLabel:String(D22)**, costAmount(仅 ADMIN), grossProfit(仅 ADMIN), createByName, createTime, auditByName, auditTime, remark, items:[{ id, productId, productName, spec, unit, unitPrice, quantity, amount, unitCost, remark }] }`
> **D21 单价校验口径**：单据明细的 `unitPrice` / `unit_cost` 校验为 **`>= 0`**（允许 **0 元赠品 / 0 成本样品**），**不允许负数与空值**；而 `quantity`（业务数量）校验为 **`> 0`**——两者约束不同，不要写反。
>
> ⚠ **配套文案约束（BR-33-4）**：校验提示文案必须写成「**单价不能为负数**」，**不得写成「单价必须大于 0」**——后者会把合法的 0 元赠品一并挡掉，属文案与校验规则不一致。`quantity` 的提示则必须写「数量必须大于 0」。

| # | 方法 + 路径 | 请求参数 | 响应 `data` | 权限 |
|---|---|---|---|---|
| 37 | `GET /api/outbound-orders` | `q: pageNum,pageSize,status,customerId,keyword,startDate,endDate` | `PageResult<OutboundVO>`（含 `costAmount` 成本额与 `grossProfit` 毛利，仅 ADMIN 返回，其余为 `null`） | `outbound:list` |
| 38 | `GET /api/outbound-orders/{id}` | path: id | `OutboundVO`（含 items） | `outbound:list` |
| 39 | `POST /api/outbound-orders` | `OutboundDTO` | id（草稿）；单价默认取商品 `salePrice` | `outbound:edit` |
| 40 | `PUT /api/outbound-orders/{id}` | `OutboundDTO` | `null`；仅草稿可改 | `outbound:edit` |
| 41 | `DELETE /api/outbound-orders/{id}` | path: id | `null`；仅草稿可删 | `outbound:edit` |
| 42 | `POST /api/outbound-orders/{id}/submit` | 无 | `null`；`0→1` | `outbound:edit` |
| 43 | `POST /api/outbound-orders/{id}/audit` | `{ pass, remark }` | `null`；`pass=true` → **`1→2` 并扣库存，走 §6.3 防超卖 CAS 方案**；生成 `inv_transaction`(biz_type=OUTBOUND, quantity=-q, unit_cost 取当时的移动加权平均价)；`pass=false` → `0`；**库存不足返回 `409`，message 必须点名具体商品** | `outbound:audit` |
| 44 | `POST /api/outbound-orders/{id}/reverse` | `{ reason }` | `null`；`2→3`，生成反向 REVERSE 流水回滚库存 | `outbound:reverse` |

### 5.11 盘点 `/api/stocktakes`（7 个）

`StocktakeVO = { id, orderNo, orderDate, totalQuantity, totalAmount, status:0/1/2/3, **statusLabel:String(D22)**, createByName, createTime, auditByName, auditTime, remark }`
`StocktakeVO.item = { id, productId, productName, spec, unit, unitPrice(取参考进货价), bookQuantity(账面数,建单时快照), quantity(实盘数), diffQuantity(差异=quantity-bookQuantity), remark }`

> **D22 · 单据状态文案字段 `statusLabel`（全项目统一口径）**
>
> 所有单据类 VO（**`InboundVO` / `OutboundVO` / `StocktakeVO`**，含列表与详情）一律随接口下发字符串字段 **`statusLabel`**，后端按 `sys` 枚举映射，前端**优先渲染该字段，取不到时才回落本地映射**。
>
> | `status` | `statusLabel` | 说明 |
> |---|---|---|
> | `0` | `草稿` | |
> | `1` | `待审核` | |
> | `2` | **`已完成`** | ⚠ **不是「已审核」**——status=2 审核通过即库存变动生效、业务闭环，UI 用「已完成」更符合使用者直觉（D7）。技术态「已审核」仅保留在后端枚举与接口文档 |
> | `3` | `已冲销` | |
>
> **为什么由后端下发而不是前端自己映射**：状态文案属**业务语义**，不由表现层决定。若前端各自维护一份映射，列表页、详情页、Excel 导出、操作日志**四处说法迟早不一致**——尤其是 status=2 的「已完成 / 已审核」这种容易写错的文案。由后端统一下发，改文案只改一处。
>
> 配套：`components/StatusTag` 组件直接消费 `statusLabel` 取文案、按 `status` 取色值（色值表见 `decisions-g1.md` 与 `design-spec.md`）。

| # | 方法 + 路径 | 请求参数 | 响应 `data` | 权限 |
|---|---|---|---|---|
| 45 | `GET /api/stocktakes` | `q: pageNum,pageSize,status,keyword,startDate,endDate` | `PageResult<StocktakeVO>`（列表不含 items） | `stocktake:list` |
| 46 | `POST /api/stocktakes` | `{ categoryId:Long(可选,为空=全盘), remark:String }`（**不传 `orderDate`，后端取系统当天，D48**；`remark` 仅此处可填，`#48` 改不了） | 新建 id；**后端按商品生成明细行，自动带出 `bookQuantity` 账面库存快照**，明细不可增删 | `stocktake:edit` |
| 47 | `GET /api/stocktakes/{id}` | path: id | `StocktakeVO`（含 items；**VO 含 `categoryId`，建单按分类生成，详情需回显分类**） | `stocktake:list` |
| 48 | `PUT /api/stocktakes/{id}` | `{ items:[{ id, quantity(实盘数), remark }] }` | `null`；**仅草稿可保存**，后端计算 `diffQuantity`；非草稿 `409` | `stocktake:edit` |
| 49 | `DELETE /api/stocktakes/{id}` | path: id | `null`；仅草稿可删 | `stocktake:edit` |
| 50 | `POST /api/stocktakes/{id}/submit` | 无 | `null`；`0→1`；未填实盘数返回 `409` | `stocktake:edit` |
| 51 | `POST /api/stocktakes/{id}/audit` | `{ pass, remark }` | `null`；`pass=true` → `1→2`，对 `diffQuantity≠0` 的行生成调整流水（`STOCKTAKE_PROFIT` 正 / `STOCKTAKE_LOSS` 负），并把 `inv_stock.quantity` 校正为实盘数；盘亏不得为负，冲突 `409` | `stocktake:audit` |

### 5.12 库存 `/api/inventory`（2 个）

| # | 方法 + 路径 | 请求参数 | 响应 `data` | 权限 |
|---|---|---|---|---|
| 52 | `GET /api/inventory/stocks` | `q: pageNum,pageSize,categoryId,keyword,alertOnly:Boolean` | `PageResult<StockVO>`：`{ productId, productCode, productName, spec, unit, categoryName, quantity, avgCost, totalAmount, minStock, maxStock, alertFlag }`；**`avgCost` / `totalAmount` 仅 SALES 返回 `null`（D45：ADMIN / WAREHOUSE 可见——实时库存是仓管核心作业页，D10 保护的是利润不是成本）** | `inventory:view` |
| 53 | `GET /api/inventory/transactions` | `q: pageNum,pageSize,productId,bizType,startDate,endDate` | `PageResult<TransactionVO>`：`{ id, productName, bizType, bizOrderNo, quantity(+入 -出), beforeQuantity, afterQuantity, unitCost, amount, createByName, createTime }` | `transaction:view` |

### 5.13 库存预警 `/api/alerts`（3 个）

| # | 方法 + 路径 | 请求参数 | 响应 `data` | 权限 |
|---|---|---|---|---|
| 54 | `GET /api/alerts` | `q: pageNum,pageSize,status(0未处理/1已处理),alertType(LOW/HIGH),keyword(商品名)` | `PageResult<AlertVO>`：`{ id, productId, productName, alertType, currentQuantity, minStock, maxStock, diffQuantity, status, createTime, handleRemark, handleByName, handleTime }` | `alert:view` |
| 55 | `POST /api/alerts/{id}/handle` | `{ handleRemark:String(必填) }` | `null`；`status 0→1`，写处理人与时间；重复处理返回 `409` | `alert:handle` |
| 56 | `POST /api/alerts/scan` | 无 | `{ scanned:Int, added:Int }` 扫描结果；手动触发一次 §6.4 的定时任务逻辑（**答辩现场用它立刻造出预警数据**） | `alert:scan` |

### 5.14 报表 `/api/reports`（4 个）

| # | 方法 + 路径 | 请求参数 | 响应 `data` | 权限 |
|---|---|---|---|---|
| 57 | `GET /api/reports/sales/summary` | `q: startDate(必填), endDate(必填), groupBy:'PRODUCT'\|'CATEGORY'\|'CUSTOMER'\|'MONTH'(默认 PRODUCT)` | `PageResult<SalesSummaryVO>`：`{ records:[{ rank, groupKey(名称), quantity, amount, orderCount, avgPrice }], total, pageNum, pageSize, pages }`（按 amount 降序）；**`WAREHOUSE` 的 `amount` / `avgPrice` 与 `summary.salesAmount` 一律返回 `null`（D20 / D45，隐藏金额列）**<br>**＋ D20 扩展字段 `summary`**：`{ salesAmount, orderCount, totalQuantity, grossProfit }`，见下方说明 | `report:sales` |
| 58 | `GET /api/reports/sales/trend` | `q: startDate, endDate, type:'AMOUNT'\|'QUANTITY'` | `[{ date, value }]`（按天，缺失日期补 0） | `report:sales` |
| 59 | `GET /api/reports/profit/summary` | `q: startDate, endDate` | `{ totalSalesAmount, totalCostAmount, grossProfit, grossProfitRate:Number(0-1), orderCount, productCount }` | `report:profit`（仅 ADMIN） |
| 60 | `GET /api/reports/profit/list` | `q: pageNum,pageSize,startDate,endDate,groupBy:'PRODUCT'\|'MONTH'`, **`trendGroupBy:'DAY'\|'MONTH'(可选, D20 新增)** | `PageResult<ProfitVO>`：`{ records:[{ rank, groupKey, quantity, salesAmount, costAmount, grossProfit, grossProfitRate }], total, pageNum, pageSize, pages }`<br>**＋ D20 扩展字段 `trend`**（**仅当传入 `trendGroupBy` 时返回**）：`[{ date, grossProfit, grossProfitRate }]`，按天/按月聚合，**缺失日期补 0，`grossProfitRate` 除零返回 0** | `report:profit`（仅 ADMIN，**非 ADMIN 返回 `403`**） |

> **D20 说明（主理人拍定：不新增接口，走参数扩展，接口总数仍为 69，D44 后）**
>
> **① 毛利趋势（#60 扩展）**：新增可选查询参数 **`trendGroupBy`**（`DAY` / `MONTH`）。**不传时行为与扩展前完全一致**（不返回 `trend` 字段），向后兼容。
> ⚠ **参数命名偏离说明（主理人已确认采纳，勿"修正"回 `groupBy`）**：决策 D20 原文写的是 `groupBy`，但 #60 的 `groupBy` **已被排名表分组维度占用**（`PRODUCT` / `MONTH`，语义是「排名表按什么维度分组」）。趋势的**时间粒度**与之**正交**——挤进同一个字段后，「按商品排名 + 按天看趋势」这个组合将无法表达，且会改变现有参数的取值域、破坏向后兼容。
> **因此采用 `trendGroupBy` 独立命名**：不传即不返回 `trend` 字段，行为与扩展前完全一致，满足 D20 要求的「默认不分组」。**后来者若以为此处写错而改回 `groupBy`，会同时破坏排名表分组与向后兼容性。**
>
> **② 销量报表 KPI 汇总（#57 扩展）**：在分页响应外扩展 **`summary` 汇总对象**（销售总额 / 订单数 / 销售数量 / 毛利 4 个指标），与明细表**共用同一套筛选参数**（`startDate` / `endDate` / `groupBy`），**两处数字必须一致**。
> - **`summary` 由后端聚合返回。严禁前端拉取明细后在浏览器里计算**（BR-70-1）。三条硬理由，任一即不可违反：
>   1. **分页**（最硬的一条，无需任何权限假设）：明细表是**分页返回**的，前端只拿得到当前这一页（10 / 20 行），在其上累加得到的总额**必然偏小**。
>   2. **列级过滤**：`WAREHOUSE` 的金额列本就是 `null`，前端**无数据可算**。
>   3. **行级过滤与越权**：若把他人单据下发到浏览器再筛，等于数据泄露；且前端一旦漏筛，就会把他人销售额算进 SALES 的总额。
>   > ⚠ **勿用「SALES 的明细是本人子集、前端会算错」作为理由**——该说法不成立：若后端行级过滤正确，子集本身是对的，前端在其上累加反而是对的。答辩时老师若追问「为什么不在前端算」，**用分页那条一击即中**。
>
> - **⚠ `grossProfit` 的角色约束（BR-70-3 / AC-3.12.12，D20 引入的权限漏洞，必守）**
>
>   | 角色 | `summary.grossProfit` |
>   |---|---|
>   | **ADMIN** | 返回实际毛利数值 |
>   | **WAREHOUSE / SALES** | **返回 `null`** |
>
>   理由：销量报表对 `SALES` 与 `WAREHOUSE` **都可见**（D18②），若 `summary` 无条件返回 `grossProfit`，这两个角色直接读接口就能拿到经营毛利，**构成对 D10（利润报表仅 ADMIN 可见）的越权**。
>   **不得返回 `0` 占位**——前端会渲染出「毛利 ¥0.00」，同样是泄露，且比 `null` 更难发现。
>   **前端处理纪律**：`grossProfit` 为 `null` 时**不渲染毛利卡片**；不得用破折号、`--` 或 `0` 占位，也不得因字段缺失导致布局塌陷（卡片容器整体隐藏，而非留空白格）。
> - **其余字段的可见性按 D10 处理**：`WAREHOUSE` 的 `salesAmount` 同样返回 `null`（隐藏金额列）；`SALES` 按「仅本人单据」口径聚合。
> - **分页结构说明（D44 后修订）**：全契约**只有 #57 与 #60 两个**接口允许在 `PageResult` 之外追加字段（分别为 `summary` 与 `trend`，与 §5.1 报表汇总字段那条一致）；**#60 的 `trend` 仅在传入 `trendGroupBy` 时返回**，不传则不出现该键。
>   其余 **12 个**分页接口（#11 / #17 / #23 / #29 / #37 / #45 / #52 / #53 / #54 / #57 / #60 / #61 中除 #57、#60 之外的 10 个，加上 #57、#60 在不追加时的基础结构）的 `data` 结构一律保持 `{ records, total, pageNum, pageSize, pages }` 不变。
>   ⚠ 旧文曾写「`summary` 是**唯一**追加字段、其余 13 个分页接口」——「唯一」与 #60 的 `trend` 直接冲突，「13 个」是把已删除的 `#70 /api/logs` 算进去了，两条均已按 D44 作废。

> 利润口径（答辩标准答案）：`salesAmount = Σ 出库单明细 amount`；`costAmount = Σ (明细 quantity × unit_cost)`，`unit_cost` 为出库审核那一刻从 `inv_stock.avg_cost` 取到的快照，因此**入库价波动不会污染历史利润**。

### 5.15 用户与角色 `/api/users`、`/api/roles`（9 个）

| # | 方法 + 路径 | 请求参数 | 响应 `data` | 权限 |
|---|---|---|---|---|
| 61 | `GET /api/users` | `q: pageNum,pageSize,username,realName,roleId,status` | `PageResult<UserVO>`：`{ id, username, realName, phone, email, roleId, roleName, status, lastLoginTime, createTime }`（**不含 password**） | `user:list` |
| 62 | `POST /api/users` | `{ username(必填,4-20), password(必填,6-20), realName(必填), phone, email, roleId(必填), status }` | id；账号重复 `409`；密码 BCrypt 加密存储 | `user:edit` |
| 63 | `PUT /api/users/{id}` | 同上（`password` 为空表示不改密码） | `null` | `user:edit` |
| 64 | `DELETE /api/users/{id}` | path: id | `null`；**禁止删除自己与唯一管理员，返回 `409`** | `user:edit` |
| 65 | `PUT /api/users/{id}/status` | `{ status:Int }` | `null`；停用自己返回 `409` | `user:edit` |
| 66 | `GET /api/roles` | 无 | `[{ id, roleCode, roleName, description, status, createTime }]` | `role:edit` |
| 67 | `GET /api/permissions/tree` | 无 | `[{ id, parentId, permName, permCode, permType, path, icon, sort, children:[] }]` | `role:edit` |
| 68 | `GET /api/roles/{id}/permissions` | path: id | `{ permissionIds:[Long] }` | `role:edit` |
| 69 | `PUT /api/roles/{id}/permissions` | `{ permissionIds:[Long] }` | `null`；全量覆盖（先删旧关系再插）；不允许清空 ADMIN 的基础权限 | `role:edit` |

---

## 六、技术选型结论

### 6.1 前端 UI 库：Element Plus 2.x **（明确胜出，不采用 Bootstrap 5）**

| 对比维度 | Element Plus 2.x ✅ | Bootstrap 5 ✗ |
|---|---|---|
| 组件完备度 | Table（固定列/多选/排序/树形/展开）、Form（rules 校验）、TreeSelect、DatePicker（区间+快捷选项）、Upload、Drawer、Tabs、Transfer（角色权限勾选）**全部内置** | 只提供栅格 CSS + Modal/Toast/Dropdown 等少量 JS；表格、树、日期选择、穿梭框需手写或拼第三方，15 页至少多写 3–4 周 |
| 与 Vue3 亲缘 | Vue3 原生组件库，支持 `<script setup>`、按需引入、暗色模式、中文文案默认 | 基于操作 DOM 的原生 JS 插件，与 Vue 响应式混写必须手动 `destroy/re-init`，容易出幽灵 bug |
| 表单校验 | 本项目有**主子表单据录入**（单据头 + N 条明细），`el-form rules` 支持嵌套与动态校验 | 需自建校验体系 |
| 答辩观感 | 国内 Java 中后台事实标准，第一印象就是「正经管理系统」 | 偏官网/C 端风格，做后台容易被认为「不像业务系统」 |

**四条硬约束**

1. **不允许混用第二套 CSS 框架**（禁止再引 Bootstrap / Tailwind），否则样式优先级打架且排查成本极高。
2. Element Plus 按 「完整引入」起步（省去按需引入的 unplugin 配置踩坑），首屏体积可接受；若追求技术深度，再补 `unplugin-vue-components` 自动按需（P2）。
3. 主色建议 `#2C6BED`，圆角 8px，卡片阴影；最终视觉规范以 `content-plan.md` §2 为准。
4. 图标只用 `@element-plus/icons-vue`，不混第三方图标库。

**其余前端依赖**：Vue 3.4 + Vite 5 + Element Plus 2.7 + Pinia 2 + Vue Router 4 + Axios 1（请求拦截器注入 token、401 统一跳登录、统一解包 `data`）+ ECharts 5（图表）+ dayjs（时间）+ nprogress（路由进度条）。

### 6.2 后端选型表

| 项 | 结论 | 理由 |
|---|---|---|
| JDK | **17**（开发机若无 JDK17 → 回退 JDK8 + Spring Boot 2.7.18） | Boot 3 强制 JDK17；**开工第一天必须 `java -version` 确认并锁定**，中途换版本成本极高 |
| 框架 | Spring Boot **3.2.5** | 稳定版，Jakarta EE 迁移完成，与 MyBatis-Plus 3.5.6、Knife4j 4.x 兼容 |
| ORM | **MyBatis-Plus 3.5.6** | 单表 CRUD 零 XML、分页插件一行配好、逻辑删除与 `create_time` 自动填充内置；报表类复杂 SQL 仍写 XML，**保留手写 SQL 作为技术深度证据** |
| 数据库 | MySQL **8.0**（utf8mb4 / utf8mb4_general_ci） | 报表分组统计写起来顺；若为 5.7 版本需避免窗口函数 |
| 鉴权 | **自定义 JWT + `HandlerInterceptor` + `@RequirePermission` 注解 + AOP**（**不启用 Spring Security 过滤器链**） | ① 依赖只有 jjwt，链路短，答辩能把「登录→拦截→权限校验」完整讲通；② Security 全量配置成本高、出错难查；③ 密码哈希仍用 `spring-security-crypto` 的 `BCryptPasswordEncoder`（**只引 crypto 模块，不引 Security starter**） |
| JWT | jjwt **0.12.6**（Boot3；若回退 Boot2 用 0.11.5） | 有效期 8 小时；密钥写在 `application.yml`，不硬编码 |
| 定时任务 | Spring `@Scheduled` + `@EnableScheduling`，cron `0 0 9 * * ?`，并提供手动触发接口 | 不引 Quartz，作业级够用且好讲 |
| 缓存 | **不引 Redis** | 单实例部署；引入 Redis 增加部署复杂度与答辩解释成本。热点字典用本地 `ConcurrentHashMap`（P2）即可 |
| 接口文档 | **Knife4j 4.x（OpenAPI3）** | 自动生成 `/doc.html`，答辩可现场演示接口清单，直接加分 |
| 工具库 | Lombok、Hutool 5.x、**EasyExcel 4.x**（导出 Excel） | EasyExcel 比 Apache POI 写起来短一半 |
| 校验与异常 | `spring-boot-starter-validation` + 全局 `@RestControllerAdvice` | 统一响应包装与错误码下发的前提 |
| 跨域 | `WebMvcConfig` 配 CORS，允许 `http://localhost:5173` | 或直接用 Vite proxy（推荐 proxy，本地零跨域问题） |

### 6.3 防超卖并发方案（技术深度点 · 必须落地）

**结论：乐观锁 CAS 条件更新 + 数据库事务 + 失败即中断，不使用分布式锁。**

```java
@Transactional(rollbackFor = Exception.class)
public void auditOutbound(Long orderId, boolean pass, Long auditorId) {
    BizOrder order = getAndCheck(orderId, OrderStatusEnum.PENDING);   // ① 幂等：必须是待审核态
    for (BizOrderItem item : order.getItems()) {
        InvStock stock = stockMapper.selectByProductId(item.getProductId());
        int rows = stockMapper.deduct(item.getProductId(),
                                      item.getQuantity(),
                                      stock.getVersion());
        // ② UPDATE inv_stock
        //      SET quantity = quantity - #{q}, version = version + 1
        //    WHERE product_id = #{productId}
        //      AND version   = #{version}
        //      AND quantity >= #{q}          ← 防超卖的最后一道闸门
        if (rows == 0) {
            throw new BizException(409, "商品【" + item.getProductName() + "】库存不足或已被他人修改，请刷新后重试");
        }
        // ③ 写库存流水（变动前后快照 + unit_cost 取当时移动加权平均价）
        insertTransaction(item, stock);
    }
    // ④ 单据状态 1→2（UPDATE ... WHERE status = 1，影响行数为 0 即抛异常，防重复过账）
    updateStatusCas(orderId, OrderStatusEnum.PENDING, OrderStatusEnum.AUDITED, auditorId);
}
```

四层保障缺一不可：

1. `quantity >= #{q}` — 即使乐观锁被绕过，也**不可能把库存扣成负数**；
2. `version` 乐观锁 — 防止两人同时改同一商品库存导致的丢失更新；
3. `@Transactional` — 保证「库存 + 流水 + 单据状态」原子一致，任一环节抛异常全回滚；
4. 前端「审核通过」按钮加 `loading` + 防抖，禁止双击。

> 答辩对比话术（体现权衡）：也评估过 `SELECT ... FOR UPDATE` 悲观行锁方案，但写锁会显著抬高锁等待、且必须严格保证锁顺序否则可能死锁；CAS 方案无锁等待、实现短、可验证，因此选它。**验收方式**：写一段 10 线程并发审核同一出库单的测试，结果必须且只能成功 1 条、其余返回 409。

### 6.4 库存预警定时任务

```
@Scheduled(cron = "0 0 9 * * ?")   // 每天 09:00；同时开放 POST /api/alerts/scan 手动触发
public void scanStockAlert() {
    遍历 base_product（del_flag=0 且 status=1）
        quantity = inv_stock.quantity
        if (quantity <  min_stock)                       → alert_type = LOW
        if (max_stock > 0 && quantity > max_stock)       → alert_type = HIGH
        同一商品若已存在"未处理"的同类型预警 → 跳过（防止每天刷同一条）
        命中 → 插入 stock_alert_record（含阈值与库存快照、缺口量 diffQuantity）
}
```

`@EnableScheduling` 开在 `ScheduleConfig`；任务执行结果写 `sys_operation_log`（module=「定时任务」），便于在系统里留痕。

---

## 七、目录结构约定

### 7.1 前端 `easy-stock-web/`

```
easy-stock-web/
├─ index.html
├─ vite.config.js                 # @ 别名、proxy: '/api' → http://localhost:8080
├─ public/
└─ src/
   ├─ main.js                     # 挂载 Pinia / Router / ElementPlus / 图标全局注册
   ├─ App.vue
   ├─ api/                        # 与后端 Controller 一一对应，一个模块一个文件
   │  ├─ auth.js  dashboard.js  category.js  product.js
   │  ├─ supplier.js  customer.js
   │  ├─ inbound.js  outbound.js  stocktake.js
   │  ├─ inventory.js  alert.js  report.js  user.js  role.js  log.js
   ├─ assets/                     # 登录页插画、Logo、全局图片
   ├─ components/                 # 跨页面复用组件（放这里的必须被 ≥2 个页面用到）
   │  ├─ ProTable/                # 表格 + 分页 + 工具栏统一封装
   │  ├─ SearchBar/               # 自适应换行搜索区
   │  ├─ StatCard/                # 工作台数字卡片
   │  ├─ charts/TrendChart.vue  charts/PieChart.vue   # ECharts 二次封装
   │  ├─ OrderFormDrawer/         # 主子表单据抽屉（采购/销售/盘点共用）
   │  ├─ OrderDetailDrawer/
   │  ├─ ProductSelect/           # 明细行的商品选择器
   │  ├─ StatusTag/               # 单据状态 / 预警状态着色标签
   │  └─ SvgIcon/
   ├─ directives/permission.js    # v-permission 按钮级权限指令
   ├─ hooks/                      # useTable、useFormDialog、useDownload
   ├─ layouts/
   │  ├─ BasicLayout/             # 侧边菜单 + 顶栏 + 面包屑 + 头像下拉（改密/登出）
   │  └─ BlankLayout/
   ├─ router/index.js             # 静态路由 + 动态路由（按 menus/permissions 过滤）
   ├─ stores/                     # user.js（token/userInfo/permissions）、app.js（菜单折叠）
   ├─ styles/                     # index.scss、variables.scss、element-override.scss
   ├─ utils/
   │  ├─ request.js               # Axios 封装：注入 token / 统一解包 / 401 / 错误码提示
   │  ├─ auth.js  dict.js  excel.js  validate.js  format.js
   └─ views/
      ├─ login/index.vue
      ├─ dashboard/index.vue
      ├─ base/product/index.vue  base/category/index.vue
      ├─ base/supplier/index.vue  base/customer/index.vue
      ├─ purchase/inbound/index.vue          # Tab：待入库 / 入库记录
      ├─ sale/outbound/index.vue             # Tab：待出库 / 出库记录
      ├─ inventory/stock/index.vue  inventory/alert/index.vue
      ├─ inventory/stocktaking/index.vue  inventory/transaction/index.vue
      ├─ report/sales/index.vue  report/profit/index.vue
      ├─ system/user/index.vue               # Tab：用户 / 角色权限（无 system/log，D5 / D41）
      └─ error/404.vue  error/403.vue
```

### 7.2 后端 `easy-stock-server/`

```
easy-stock-server/
├─ pom.xml                          # 版本全部写死，不使用 RELEASE
└─ src/main/
   ├─ java/com/easystock/
   │  ├─ EasyStockApplication.java
   │  ├─ common/                    # Result、PageResult、PageQuery、BizException、ErrorCode、GlobalExceptionHandler
   │  ├─ config/                    # WebMvcConfig(CORS+拦截器)、MybatisPlusConfig(分页插件+元对象填充)、ScheduleConfig、Knife4jConfig
   │  ├─ security/
   │  │  ├─ JwtUtil.java            # 生成 / 解析 token
   │  │  ├─ JwtInterceptor.java     # 校验 token → 写入 UserContext(ThreadLocal)
   │  │  ├─ RequirePermission.java  # 方法级注解，值为权限码
   │  │  ├─ PermissionAspect.java   # 环绕通知：读 UserContext 校验权限码，失败抛 403
   │  │  └─ UserContext.java
   │  ├─ annotation/Log.java        # @Log(module="销售出库", operation="审核出库单")
   │  ├─ aspect/LogAspect.java      # 环绕通知落 sys_operation_log，password 字段脱敏
   │  ├─ controller/
   │  │  ├─ AuthController  DashboardController
   │  │  ├─ CategoryController  ProductController  SupplierController  CustomerController
   │  │  ├─ InboundOrderController  OutboundOrderController  StocktakeController
   │  │  ├─ InventoryController  AlertController
   │  │  └─ ReportController  UserController  RoleController  LogController
   │  ├─ service/  与  service/impl/        # 每模块一个接口 + 实现，业务规则只写在 service
   │  ├─ mapper/                            # 接口，复杂查询走 XML
   │  ├─ domain/
   │  │  ├─ entity/                        # 与 14 张表一一对应（14 个类）
   │  │  ├─ dto/                           # 请求体（OrderDTO 含 List<OrderItemDTO>）
   │  │  ├─ vo/                            # 响应体（OrderVO / DashboardVO / ReportVO …）
   │  │  └─ enums/                         # OrderTypeEnum、OrderStatusEnum、AlertTypeEnum、BizTypeEnum、GroupByEnum
   │  └─ job/StockAlertJob.java
   └─ resources/
      ├─ application.yml  application-dev.yml
      ├─ mapper/*.xml                      # 报表 SQL 与联表查询集中在此
      └─ db/schema.sql                     # 建表 DDL（只含表结构，不含任何 INSERT 演示数据）
```

### 7.3 版本管理约定

- 前端路由的 `path` 与后端 `sys_permission.path` 必须一字不差，否则动态路由渲染失败。
- `api/*.js` 的每个方法必须写 JSDoc 注释（说明对应 §5 的接口编号），便于答辩时快速定位。
- Git 提交粒度：一个模块一个提交；`master` 分支只接受能编译通过的代码。

---

## 八、核心转化路径与摩擦点削减

**最短闭环（11 步）**：登录 → 建商品分类 → 建商品（含安全库存阈值）→ 建供应商 → 录采购入库单并保存 → 提交审核 → ADMIN 审核通过（库存 ↑）→ 建客户 → 录销售出库单并提交 → ADMIN 审核通过（库存 ↓，防超卖生效）→ 工作台 / 实时库存 / 利润报表看到结果。

| 摩擦点 | 削减办法 |
|---|---|
| 建档步骤多，开单前要跑三个页面 | 商品表单内联「快速新建分类」；单据抽屉里客户/供应商支持「＋ 新建」即时弹窗，不打断开单流程 |
| 主子表明细录入慢 | 明细行支持商品搜索多选批量加行、单价自动带出、Enter 跳下一行、自动算金额与合计 |
| 审核需要换账号登录 | 单据列表首屏 Tab 固定为「待审核」，登录 ADMIN 后一步直达；演示顺序固定为「制单 → 换 ADMIN → 审核」 |
| 报表要选日期才出数 | 默认「近 30 天」，首屏必须有图有数，不出现空图表 |
| 操作按钮藏在折叠菜单里 | 表格操作列**固定右侧**，禁用按钮必须写清原因（`title="请先选择客户后再出库"`） |
| 演示时全系统无数据 | 不做种子数据，改为按 `content-plan.md` 的「3 分钟录入路线图」手工录入；是否需要「一键生成演示数据」按钮见 §十 待拍板事项 |

---

## 九、风险与缓解

| # | 风险 | 影响 | 缓解措施 |
|---|---|---|---|
| 1 | **统一单据模型被误用**：入库单写成了客户 ID，或 JSON 多态字段语义混乱 | 数据脏、报表算错 | ① DTO 按单据类型拆分（`InboundDTO` 只有 `supplierId`，`OutboundDTO` 只有 `customerId`），Controller 强制填充 `orderType/partnerType`；② 严格遵守 §4.3 字段对照表；③ 提供数据自检 SQL放置在文档附录，开发中期跑一次 |
| 2 | **并发超卖**：演示时库存扣成负数 | 答辩直接崩、核心加分变扣分 | §6.3 的 CAS + 事务 + 幂等四层保障；必须写 10 线程并发测试并保留截图进 PPT |
| 3 | **重复过账**：双击「审核通过」导致重复入库/出库 | 库存与单据对不上 | `UPDATE biz_order SET status=2 WHERE id=? AND status=1` 影响行数为 0 即中断 + 按钮 loading 防抖 |
| 4 | **环境搭不起来**：JDK/Boot/MyBatis-Plus 版本不匹配 | 第一天就卡死 | 开工第一步只做「Hello World + 连通 MySQL」；`pom.xml` 版本写死，禁止 `RELEASE`；团队统一一份 JDK 版本并在群里确认 |
| 5 | **前后端权限口径不一致**：前端隐藏了但后端放行，或反过来 403 满天飞 | 演示中断 | 以后端返回的 `permissions[]` 为**唯一数据源**；权限码命名统一 `模块:资源:动作`；联调第一天先跑通「SALES 看不到用户管理」这一个用例 |
| 6 | **利润算不出来或很慢**：成本价需反推 | 报表页空白，丢分 | 出库/盘亏审核时在 `biz_order_item.unit_cost` 与 `inv_transaction.unit_cost+amount` **双写成本快照**，报表直接 SUM，不做实时反推 |
| 7 | **界面观感不足**：表格堆砌像教程 demo | 丢「界面美观交互好」整项分 | 统一主色 / 圆角 / 阴影；金额列等宽右对齐 `tabular-nums`；表格 zebra + hover；空态必须配 Empty 插画与引导按钮；危险操作二次确认；loading 态文案按 content-plan.md §2.2 |
| 8 | **时间不够做完 15 页** | 上线不齐 | 按 §十 范围分层砍到层 1 即可不影响核心闭环演示 |
| 9 | **演示现场无数据**（因强制不做种子数据） | 老师看到空列表 | 严格按 content-plan.md 的演示脚本，答辩前用任意账号手工走一遍全流程；同时在 dashboard 与每个空列表提供指向「新增」的空态引导 |

---

## 十、范围分层

| 层级 | 内容 | 说明 |
|---|---|---|
| **层 1 · 首发必做（P0）** | 登录 + JWT RBAC、工作台、商品/分类/供应商/客户四个档案 CRUD、采购入库单（四态流转 + 库存↑）、销售出库单（四态流转 + 库存↓ + 防超卖）、实时库存、库存预警（含定时任务 + 手动扫描）、库存盘点、库存流水、销量报表、用户管理 | **缺任何一项，核心闭环跑不通，不可上线** |
| **层 2 · 首发可做（P1）** | 利润报表、角色权限 Tab（勾选配置）、Excel 导出、Knife4j 接口文档（**操作日志已由 D41 / D44 彻底删除，不再列入**） | 有余力就做；砍掉仍可上线，但评分上的「技术深度 / 文档规范」会掉分 |
| **层 3 · 上线后迭代（P2）** | 登录验证码、对象导入、暗色模式、数据字典本地缓存、多商品图上传 | 明确不做，答辩 PPT 上写成「后续规划」即可（反而是加分项） |

> **D63 变更（2026-12-09）**：「单据打印」原列本层「明确不做」，经负责人裁定改为**本期补实现**（采购入库单 / 销售出库单详情抽屉各加「打印单据」按钮，走浏览器 `window.print()` + 打印样式），已从本层移出。理由是 SRS §1.2 范围外表与 §8.13 反向验收均未禁止打印，`content-plan.md` / `design-spec.md` 反而把「打印单据」写成了标准按钮文案，本句属分层表述误归。完整裁定与实现边界见 `docs/decisions-g1.md` **D63**。**Excel 导出仍按 SRS FR-66 / R-8 不做**，不随之放开。

---

## 结尾三行

- **范围建议（砍到哪层能上线）**：层 1 是硬底线，全部做完即可跑通「采购入库 → 销售出库 → 库存变动 → 报表可见」完整演示；预算或时间不足时，**先砍层 3，再砍层 2 中的「角色权限 Tab 与操作日志」**（改用后端硬编码角色权限），**利润报表尽量保住**——它是「能回答赚了多少钱」这一业务价值与技术深度的主要证据，只是可延到最后一周做。
- **最大风险（一句话）**：销售出库审核时的并发扣减若不加 CAS 条件更新，演示现场一旦出现负数库存，整套系统的可信度会在 10 秒内归零。
- **需要用户拍板的 1–3 个决策**：
  1. **JDK 版本**：开发机是 JDK 17（用 Spring Boot 3.2.5）还是只能 JDK 8（必须回退 2.7.18）——这决定所有依赖版本号，一周内必须定，不能中途改。
  2. **是否允许加一个「一键生成演示数据」按钮**（仅管理员可见、仅 demo 环境）：用户已要求不做种子数据，但答辩现场从零手录有 10 分钟空窗风险，请在「坚持纯手录」与「加一个显式按钮，答辩时由老师看着点」之间选一个。
  3. **利润报表可见范围**：当前设计仅 ADMIN 可见（仓管/销售看不到进货价）。若希望三角色都能看，只需改 `sys_role_permission` 一行数据，但涉及业务口径，请确认采用哪种。
