# 存易通 EasyStock · 数据库设计说明（database-design.md）

> 本文件是 `site-spec.md` 第四节的**展开说明**，负责把 14 张表讲成一张能贴在答辩 PPT 上的图。
> 字段级定义以 `site-spec.md` §4 为准，本文不重复字段表，只讲关系、索引、建表顺序与一致性口径。
> **可执行版本**：`docs/sql/schema.sql`（14 张表 DDL）+ `docs/sql/data.sql`（角色 / 权限 / 角色权限），与本文逐项对应，可直接 `mysql <` 执行。

## 一、库与命名约定

| 项 | 约定 |
|---|---|
| 库名 | `easy_stock` |
| 字符集 | `utf8mb4` / `utf8mb4_general_ci` |
| 引擎 | InnoDB（需要事务与行级锁） |
| 主键 | `bigint` 自增（或雪花 ID），统一字段名 `id` |
| 金额 | `decimal(12,2)` |
| 成本类单价（`inv_stock.avg_cost`、`biz_order_item.unit_cost`） | `decimal(12,4)`（决策 D12：避免出库成本结转尾差） |
| 数量 | `decimal(14,3)`（支持 kg、L 等小数单位） |
| 时间 | `datetime`，由 MyBatis-Plus 自动填充 |
| 逻辑删除 | `del_flag tinyint default 0`，全表不做物理删除 |
| 表名前缀 | `sys_` 系统域 / `base_` 档案域 / `biz_` 单据域 / `inv_` 库存域 |

## 二、ER 图

```mermaid
erDiagram
    sys_role ||--o{ sys_user : "授予角色"
    sys_role ||--o{ sys_role_permission : "角色持有权限"
    sys_permission ||--o{ sys_role_permission : "权限分配给角色"
    sys_user ||--o{ sys_operation_log : "操作留痕"
    sys_user ||--o{ biz_order : "制单/审核"

    base_category ||--o{ base_category : "自关联 parent_id 两级树"
    base_category ||--o{ base_product : "分类下挂商品"
    base_supplier ||--o{ biz_order : "INBOUND 往来对象 partner_id"
    base_customer ||--o{ biz_order : "OUTBOUND 往来对象 partner_id"

    base_product ||--|| inv_stock : "一对一 库存余额"
    base_product ||--o{ biz_order_item : "出现在单据明细"
    base_product ||--o{ inv_transaction : "多次变动构成台账"
    base_product ||--o{ stock_alert_record : "阈值触发预警"

    biz_order ||--o{ biz_order_item : "单据头 - 明细 一对多"
    biz_order ||--o{ biz_order : "自关联 source_order_id 溯源链"
    biz_order ||--o{ inv_transaction : "审核过账生成流水"

    sys_user {
        bigint id PK
        varchar username UK "登录账号"
        varchar password "BCrypt 加密"
        bigint role_id FK "单选一角色"
        tinyint status "1启用 0停用"
    }
    sys_role {
        bigint id PK
        varchar role_code UK "ADMIN/WAREHOUSE/SALES"
        varchar role_name "角色显示名"
    }
    sys_permission {
        bigint id PK
        bigint parent_id "0 为顶级"
        varchar perm_code UK "权限标识"
        tinyint perm_type "1目录 2菜单 3按钮"
        varchar path "前端路由"
    }
    sys_role_permission {
        bigint id PK
        bigint role_id FK
        bigint permission_id FK
    }
    base_category {
        bigint id PK
        bigint parent_id "两级分类"
        varchar category_name
        int sort
    }
    base_product {
        bigint id PK
        bigint category_id FK
        varchar product_code UK
        varchar product_name
        varchar unit
        decimal purchase_price "参考采购价"
        decimal sale_price "参考销售价"
        decimal min_stock "预警下限"
        decimal max_stock "预警上限"
        tinyint status
    }
    base_supplier {
        bigint id PK
        varchar supplier_name
        varchar contact_name
        varchar phone
    }
    base_customer {
        bigint id PK
        varchar customer_name
        varchar contact_name
        varchar phone
    }
    biz_order {
        bigint id PK
        varchar order_type "INBOUND/OUTBOUND/STOCKTAKE"
        varchar order_no UK "RK/CK/PD 前缀"
        varchar partner_type "SUPPLIER/CUSTOMER/NONE"
        bigint partner_id "逻辑外键"
        date order_date
        decimal total_amount
        tinyint status "0草稿 1待审核 2已审核 3已冲销"
        bigint create_by
        bigint audit_by
    }
    biz_order_item {
        bigint id PK
        bigint order_id FK
        bigint product_id FK
        decimal unit_price
        decimal quantity "盘点单存实盘数"
        decimal amount
        decimal book_quantity "仅盘点 账面数"
        decimal diff_quantity "仅盘点 差异"
        decimal unit_cost "移动加权成本快照"
    }
    inv_stock {
        bigint id PK
        bigint product_id UK "一对一"
        decimal quantity "当前可用库存"
        decimal avg_cost "移动加权平均成本"
        decimal total_amount "库存总值"
        int version "乐观锁版本号"
    }
    inv_transaction {
        bigint id PK
        bigint product_id FK
        varchar biz_type "INBOUND/OUTBOUND/STOCKTAKE_*/REVERSE"
        bigint biz_order_id
        decimal quantity "入库为正 出库为负"
        decimal before_quantity
        decimal after_quantity
        decimal unit_cost
    }
    stock_alert_record {
        bigint id PK
        bigint product_id
        varchar alert_type "LOW/HIGH"
        decimal current_quantity
        decimal diff_quantity "缺口量"
        tinyint status "0未处理 1已处理"
    }
    sys_operation_log {
        bigint id PK
        bigint user_id
        varchar module "模块名"
        varchar operation "操作描述"
        varchar request_url
        int cost_ms
        tinyint success
    }
```

## 三、表分组与职责

| 域 | 表 | 数量 | 职责 |
|---|---|---|---|
| 权限域 | `sys_user`、`sys_role`、`sys_permission`、`sys_role_permission` | 4 | 登录、RBAC、菜单与按钮权限 |
| 档案域 | `base_category`、`base_product`、`base_supplier`、`base_customer` | 4 | 主数据，单据的数据来源 |
| 单据域 | `biz_order`、`biz_order_item`、`biz_order_item_batch`（归入库存流水） | 2 | 采购入库 / 销售出库 / 盘点三类单据统一承载 |
| 库存域 | `inv_stock`、`inv_transaction`、`stock_alert_record` | 3 | 余额、台账、预警 |
| 日志域 | `sys_operation_log` | 1 | 审计留痕 |

> **为什么是 14 张**：`biz_order_item_batch` 的职能已并入 `inv_transaction`，故单据域实际落 2 张 + 库存域 3 张，加上权限 4 + 档案 4 + 日志 1 = 14。

## 四、关系落地策略

| 关系 | 落地方式 | 说明 |
|---|---|---|
| `biz_order_item.order_id` → `biz_order.id` | **物理外键** | 强内聚，明细不能脱离单据存在 |
| `sys_role_permission` 两列 | **物理外键** | 关联表强约束 |
| `biz_order.partner_id` → 供应商/客户 | **逻辑外键 + 业务校验** | 多态关联，MySQL 物理外键无法表达，由 `partner_type` 决定指向 |
| 其余跨域引用（如 `inv_transaction.product_id`） | **逻辑外键 + 普通索引** | 避免删除数据时出现难定位的约束报错 |

## 五、索引清单（建表时必须创建）

| 表 | 索引 | 类型 | 服务于 |
|---|---|---|---|
| `sys_user` | `uk_username` | 唯一 | 登录查重 |
| `sys_role` | `uk_role_code` | 唯一 | 代码判断 |
| `sys_permission` | `uk_perm_code` | 唯一 | 权限标识 |
| `biz_order` | `uk_order_no` | 唯一 | 单号防重 |
| `biz_order` | `idx_type_status_date (order_type, status, order_date)` | 联合 | 列表页按类型+状态+日期筛选，最高频查询 |
| `biz_order` | `idx_partner (partner_id)` | 普通 | 按往来对象查历史单据 |
| `biz_order_item` | `idx_order (order_id)` | 普通 | 单据详情查明细 |
| `biz_order_item` | `idx_product (product_id)` | 普通 | 商品被引用查询 |
| `inv_stock` | `uk_product_id` | 唯一 | 保证一商品一库存行 |
| `inv_transaction` | `idx_product_time (product_id, create_time)` | 联合 | 商品流水反查，台账核心查询 |
| `stock_alert_record` | `idx_status_time (status, create_time)` | 联合 | 预警列表按未处理优先 |
| `sys_operation_log` | `idx_create_time` | 普通 | 日志按时间倒序 |

## 六、建表顺序（按依赖，避免外键报错）

```
1. sys_role → sys_permission → sys_role_permission → sys_user → sys_operation_log
2. base_category → base_product
3. base_supplier → base_customer
4. biz_order → biz_order_item
5. inv_stock → inv_transaction → stock_alert_record
```

## 七、数据一致性校验口径

> 这三条是全项目的"数据正确性"验收标准，答辩前必跑一遍，也是对"库存会不会算错"这个质询的标准答案。

1. **余额恒等式**：对每个商品，`inv_stock.quantity` 必须等于该商品在 `inv_transaction` 中所有 `quantity` 之和；`inv_stock.avg_cost` 必须等于最后一次入库后按移动加权公式重算的结果。
2. **流水连续性**：同一商品的相邻两条流水，`前一条的 after_quantity` 必须等于 `后一条的 before_quantity`，不允许出现断档。
3. **单据与流水对应**：每张 `status=2` 的 `biz_order`，其在 `inv_transaction` 中的流水条数必须等于该单据明细的商品种类数；`status=3`（已冲销）的单据必须存在等量的 `REVERSE` 反向流水。

## 八、初始化说明（决策 D40）

> **一句话**：结构走 `schema.sql`，系统级引导数据走 `data.sql` + 启动初始化器，**业务数据一律页面录入**（D9）。

### 8.1 三类数据的边界（这张表就是 D40 的正文）

| 类别 | 具体内容 | 由谁创建 | 依据 |
|---|---|---|---|
| 表结构 | 14 张表 + 索引 + 外键 | **`docs/sql/schema.sql`**（可直接 `mysql <` 执行） | §五 / §六 |
| 系统级引导数据 | 3 条角色、41 条权限（6 目录 + 14 菜单 + 21 按钮）、角色 × 权限映射 | **`docs/sql/data.sql`** | site-spec §2.2 / §5.2 |
| 首个管理员账号 | `admin` / 默认口令 `123456`（BCrypt 存储） | **后端启动初始化器 `AdminBootstrap`** | 见 8.2 |
| 业务数据 | 商品、分类、供应商、客户、三类单据 | **页面 CRUD 手工录入** | G1 决策 D9 |

**为什么前两类不能靠页面**：`sys_user` 里没有 admin 就登录不了，而新增用户又必须先登录——**这是一个死循环**；另外 3 个角色码（`ADMIN`/`WAREHOUSE`/`SALES`）与 41 条 `perm_code` 必须与后端 `@RequirePermission` 的字面量严格一致，手工在页面勾选漏一条就是一个 403。

### 8.2 首个 admin 从哪来（`AdminBootstrap`，幂等）

| 项 | 约定 |
|---|---|
| 触发条件 | 启动时 `SELECT COUNT(*) FROM sys_user u JOIN sys_role r ON r.id=u.role_id WHERE r.role_code='ADMIN' AND u.del_flag=0` 结果为 **0** |
| 写入内容 | `username='admin'`、`password=BCrypt(配置值)`、`real_name='岳上线'`、`role_id` 取 ADMIN 角色 id、`status=1` |
| 口令来源 | `easy-stock.bootstrap.admin-password`（`application.yml`，**默认 `123456`**）；生产环境改这里，**不要改代码** |
| 幂等 | 已存在 ADMIN 账号则**整段跳过**，绝不覆盖已有密码——否则演示前改过的密码会被下一次重启悄悄重置 |
| 日志 | 创建成功打一行 INFO：`已初始化管理员账号 admin，请首次登录后立即修改密码` |
| 密码存储 | 只存 BCrypt 哈希（`varchar(100)`），明文**永不落库、永不返回前端**（site-spec §4.1） |

> **为什么不在 `data.sql` 里直接插一条带哈希的 admin**：BCrypt 哈希带随机 salt，**在 SQL 里算不出来**，写死一个来源不明的哈希串等于埋一个「登录永远失败」的雷。启动初始化器是这类问题的标准解法，也让「改初始密码」变成一个配置项而不是一次数据订正。

### 8.3 执行顺序（4 步，`README.md` §五 同步）

```bash
# 1. 建库建表（14 张）
mysql -u root -p < docs/sql/schema.sql

# 2. 引导数据（角色 / 权限 / 角色权限，可重复执行）
mysql -u root -p easy_stock < docs/sql/data.sql

# 3. 启动后端 → AdminBootstrap 自动创建 admin（控制台会打一行 INFO）

# 4. 用 admin 登录，在页面上录业务数据
```

**第 4 步的录入顺序与数量见 `content-plan.md` 第六章**：入库 100@18.00 → 入库 100@20.00（**均价重算 19.0000**）→ 盘亏 2（余 198）→ 出库 185@26.00（余 13，阈值 20 触发 LOW，缺口 7），每一步的减法都能现场心算核对。

### 8.4 初始化后的校验（3 条，跑完才开演示）

| 校验 | SQL 要点 | 期望 |
|---|---|---|
| 角色权限条数 | 见 `data.sql` 末尾的分组统计 | ADMIN **41** / WAREHOUSE **21** / SALES **11** |
| 导航无操作日志入口（R-9） | `SELECT * FROM sys_permission WHERE perm_type=2 AND perm_code='log:view'` | **0 行** |
| admin 可登录且只有一个 | `SELECT COUNT(*) FROM sys_user WHERE del_flag=0` | 首次为 **1**（重复重启不应增加） |


## 九、答辩时讲数据库的三句话

1. **为什么用统一单据模型**：三类单据头字段重合度超 80%，抽象后状态机、编号生成、审核冲销逻辑只写一套，8 张表压到 2 张，代价是用 `order_type` + 字段使用约定表约束多态。
2. **为什么流水表只追加不修改**：`inv_transaction` 是库存台账的唯一真相，余额算错时用流水重放就能定位，这是回答"数据一致性"质询的底气。
3. **为什么库存表要有 version 字段**：出库扣减走「乐观锁 + 原子条件更新」双层防护，防止并发下超卖——这是本项目最主要的技术深度点。
