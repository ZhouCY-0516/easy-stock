# easy-stock-server · 存易通 EasyStock 后端

> 小微企业进销存系统「存易通 EasyStock」后端工程。**当前进度：T-B1 骨架期** ——
> 只有工程结构、统一响应/异常体系、横切层（JWT 鉴权 / 权限注解 / 操作日志）与枚举，
> **没有 Controller、Service、Mapper、Entity，也没有任何业务逻辑**。
> 后续按模块往里填即可，骨架已把「怎么响应、怎么鉴权、怎么记日志、ID 怎么序列化」全部收口。

- 包名根：`com.easystock`
- 端口：`8080`，Context Path 无，接口前缀 `/api`
- 接口文档（启动后）：<http://localhost:8080/doc.html>

---

## 一、环境前置（三件套，缺一不可）

| 依赖 | 版本要求 | 说明 |
|---|---|---|
| JDK | **17** | Spring Boot 3.x 强制要求，8/11 起不来 |
| Maven | 3.8+ | 也可用 IDEA 内置的 Maven |
| MySQL | **8.0** | 库名固定 `easy_stock` |

本机若没装 JDK 17 / Maven，**本仓库不包含也不负责安装**，请先自行安装后再执行下面的命令。

---

## 二、跑起来（4 步）

### 第 1 步：建库建表 + 导入引导数据

```bash
mysql -u root -p < ../../docs/sql/schema.sql
mysql -u root -p easy_stock < ../../docs/sql/data.sql
```

- `schema.sql`：14 张表 DDL，**不含任何业务数据**。
- `data.sql`：3 个角色 + 权限码 + 角色权限矩阵。**不插入任何账号**（BCrypt 哈希 SQL 算不出来）。
- 校验：`SHOW TABLES;` 应返回 14 张表。

### 第 2 步：配置数据库口令（不要写进 application.yml）

在 `src/main/resources/` 下新建 **`application-local.yml`**（已被 `.gitignore` 忽略，不会入库）：

```yaml
spring:
  datasource:
    password: 你的本机MySQL口令
```

> 不建这个文件也能启动编译，但连库会报 `Access denied for user 'root'`。

### 第 3 步：编译 / 启动

```bash
# 跳过测试编译
mvn -q clean compile -DskipTests

# 启动（⚠ 必须显式指定端口，原因见下方「端口坑」）
mvn spring-boot:run -Dspring-boot.run.arguments="--server.port=8080"

# 或打包后 java -jar
mvn clean package -DskipTests
java -jar target/easy-stock-server.jar --server.port=8080
```

> **⚠ 端口坑（实测踩过）**：环境变量 `SERVER__PORT` 会**顶掉** `application.yml` 里的
> `server.port: 8080`。某些终端/IDE 环境（如本项目的沙箱）会自动注入这个变量，
> 直接 `mvn spring-boot:run` 会启动在别的端口上，前端代理（`/api` → 8080）随之全部 404。
> **因此启动一律显式带 `--server.port=8080`**，不要偷懒省这一段。

### 第 4 步：验证

| 检查项 | 期望结果 |
|---|---|
| 控制台 | 出现 `[AdminBootstrap] 已创建首个管理员账号 [admin]`（第二次启动变为「已存在…跳过初始化」） |
| `SELECT id, username, role_id, LEFT(password,7) FROM sys_user;` | 1 行，`password` 以 `$2a$` 开头（BCrypt） |
| 浏览器打开 <http://localhost:8080/doc.html> | Knife4j 页面能打开（此时接口列表为空，因为还没有 Controller） |
| 访问 <http://localhost:8080/api/anything> | 返回 **HTTP 200** + `{"code":404,"message":"接口不存在","data":null}` |

> 首次启动必须先看控制台：**口令是否真的取自 `easy-stock.bootstrap.admin-password`**，
> 并用该口令登录（骨架期还没有登录接口，等 AuthController 落地后验证）。

---

## 三、目录结构（当前已落盘的内容）

```
easy-stock-server/
├── pom.xml                      Spring Boot 3.2.5 + JDK 17，依赖版本在 <properties> 收口
├── .gitignore                   target/ 、application-local.yml 、.idea/
├── README.md                    本文件
└── src/main/
    ├── java/com/easystock/
    │   ├── EasyStockApplication.java         启动类（含 @EnableScheduling、@MapperScan）
    │   ├── common/
    │   │   ├── Result.java                   {code, message, data} —— D46/D45
    │   │   ├── PageResult.java               {records,total,pageNum,pageSize,pages}
    │   │   ├── PageQuery.java                pageNum=1 / pageSize=10 / 上限 500
    │   │   ├── BizException.java             业务异常，自带 code（主 409）
    │   │   ├── ErrorCode.java                0/400/401/403/404/409/500 枚举
    │   │   ├── GlobalExceptionHandler.java   @RestControllerAdvice —— D46 落地点
    │   │   └── GlobalErrorController.java    容器级 /error 兜底 —— D46 最后一道防线
    │   ├── config/
    │   │   ├── JacksonConfig.java            Long→String 序列化 —— D47
    │   │   ├── MybatisPlusConfig.java        分页插件 + 元对象自动填充
    │   │   ├── WebMvcConfig.java             CORS + JwtInterceptor 注册
    │   │   └── Knife4jConfig.java            OpenAPI3 分组 + Bearer 安全方案
    │   ├── security/
    │   │   ├── JwtUtil.java                  签发/解析，28800 秒
    │   │   ├── JwtInterceptor.java           校验 token + 实时查权限 → UserContext
    │   │   ├── UserContext.java              ThreadLocal 当前用户
    │   │   ├── RequirePermission.java        方法级权限注解
    │   │   ├── PermissionAspect.java         @Order(1)，无权限抛 403
    │   │   └── PermissionDeniedException.java
    │   ├── aspect/
    │   │   ├── Log.java                      @Log 埋点注解 —— D44
    │   │   └── LogAspect.java                @Order(2)，写 sys_operation_log —— D44
    │   ├── bootstrap/
    │   │   └── AdminBootstrap.java           首个 admin（BCrypt + 幂等）—— D40
    │   └── domain/enums/                     OrderType / OrderStatus / AlertType / BizType / GroupBy
    └── resources/
        ├── application.yml                   13 个配置键 + 少量补充键
        ├── application-dev.yml               dev 叠加（SQL 日志、debug 日志）
        └── mapper/.gitkeep                   后续放手写 SQL 的 XML
```

---

## 四、四条冻结决策分别落在哪

| 决策 | 落地位置 | 一句话 |
|---|---|---|
| **D46** HTTP 恒 200，业务码放 `body.code` | `common/GlobalExceptionHandler.java`（每个 handler 都 `ResponseEntity.status(HttpStatus.OK)`）、`common/GlobalErrorController.java`、`common/Result.java` 注释 | 异常绝不冒泡成真实 4xx/5xx |
| **D47** Long 型 ID 序列化为 String（金额/数量仍是数字） | `config/JacksonConfig.java`（只注册 `Long`/`long` → `ToStringSerializer`，**不注册 BigDecimal**） | 雪花 ID 超 2^53 会丢精度 |
| **D44** 不建 `LogController`、不写 `/api/logs` | `aspect/Log.java` + `aspect/LogAspect.java`（只有写侧 AOP，无任何查询接口） | 接口总数守 69 |
| **D40** 数据三层边界，禁写业务种子数据 | `bootstrap/AdminBootstrap.java`（只建 1 个 admin，幂等、不覆盖已有密码） | 业务数据一律页面录入 |

补充：**D45**（无权限字段返回 `null`，禁 `0`/`""` 兜底）在骨架层的体现是
`JacksonConfig` 里**没有**配 `NON_NULL`，`Result.data` 为 null 时仍会下发 `"data": null`。
后续写 VO 时同理：成本/金额字段无权限就让它保持 `null`。

---

## 五、配置项清单

完整 13 个键见 `docs/architecture-design.md` §4.5.1，本工程已全部落位。
骨架期额外补了 3 个键（都在 `application.yml`，已在交付说明中列出）：

| 键 | 说明 |
|---|---|
| `easy-stock.cors.allowed-origins` | §4.5 表格里 CORS 来源有 dev/prod 差异，§4.5.1 的 13 键清单未含 |
| `easy-stock.bootstrap.admin-username` | 首个管理员账号名，默认 `admin` |
| `easy-stock.bootstrap.admin-real-name` | 首个管理员姓名 |

**必改项**：`spring.datasource.password`（写 `application-local.yml`）、`jwt.secret`（部署前换随机串）。

---

## 六、前后端约定（骨架期不涉及 Controller，先把口径写死，实现时照做）

| # | 约定 | 说明 |
|---|---|---|
| 1 | **认证头 `Authorization: Bearer <token>`** | 前后端统一，不要自定义头名。后端 `JwtInterceptor` 按 `Bearer ` 前缀（带一个空格）剥离后解析；`POST /api/auth/login` 是唯一例外，不需要带 token。`OPTIONS` 预检在拦截器里直接放行。 |
| 2 | **`GET /api/auth/userInfo` 返回必须含 `permissions: string[]` 与 `menus: MenuTreeVO[]`** | 前端路由守卫与侧边导航完全依赖这两个字段，**缺一个登录后就白屏**。`menus` 是 MenuTreeVO 树，含 `path` / `icon` / `permType`；前端不硬编码菜单（§1.4）。 |
| 3 | **`#5 GET /api/dashboard/summary` 对 SALES 按「仅本人单据」过滤** | `todaySalesAmount` / `todayOrderCount` / `monthSalesAmount` 三个字段，SALES 只看自己开的单，与 `#57` 销量报表的 SALES 口径一致（D45）。**前端不加任何查询参数，过滤由后端按角色做。** |
| 4 | **`monthProfit` 非 ADMIN 返回 `null`** | D10 / D45。禁止下发 `0` 或 `0.00`，前端靠 `=== null` 让整块 UI 消失。 |
| 5 | **D46：HTTP 恒 200，业务码只在 `body.code`** | 前端响应拦截器只按 `body.code` 分支，不写第二套 HTTP 状态判断；409 的 `message` 原样弹给用户。 |
| 6 | **D47：ID 下发字符串，金额/数量仍是数字** | 所有 `id / parentId / productId / categoryId / supplierId / customerId / roleId / permissionIds[]` 为 `string`（顶级 `parentId` 是 `'0'`）；数量 / 金额 / 状态 / 排序 / 分页仍是 `number`，不要串化。 |
| 7 | **D44 / D49：不提供 `/api/logs` 及任何操作日志接口，`log:view` 权限码也不存在** | **D49 已裁定删除**：`log:view` 已从 `docs/sql/data.sql` 引导数据中移除（原第 88 行按钮权限），前端无该路由与页面。理由是它没有任何使用点——接口已删、菜单无入口、前端无按钮，属永不生效的权限码；且 P17 角色权限 Tab 会渲染全部 `perm_type=3` 权限供勾选，留一个点了没效果的「查看操作日志」比没有更尴尬。证明有审计留痕靠**查 `sys_operation_log` 表**，不靠权限码。 |
| 8 | **菜单树查询条件：`perm_type = 2 AND path IS NOT NULL`** | R-9 第①条要求「侧边导航不出现『操作日志』」。**D49 之后数据里已无 `log:view`，因此不需要任何排除逻辑**——数据即唯一真源。后端 `AuthService` 建树时照此写，不要为了省事 `SELECT *` 后交给前端筛，也不要加硬编码黑名单（那才是制造两处口径的做法）。 |
| 9 | **若联调时发现 `permissions[]` 里仍有 `log:view`，去查数据，不要写排除逻辑掩掉** | 它不该出现。出现只有一种可能：**`data.sql` 没重跑**（库里是旧数据）。正确动作是重跑引导数据；**错误动作**是在后端查询里加 `perm_code <> 'log:view'`、或在前端过滤——那会把「数据没重跑」这个问题永久藏起来，下次换台机器又冒出来。 |
| 10 | **成本字段必须取快照，禁止联表取当前 `avg_cost`** | 全站仅 **3 处**展示 4 位（BR-STK-03 白名单）：① P11 实时库存均价列 ← `inv_stock.avg_cost`；② P14 库存流水单位成本列 ← `inv_transaction.unit_cost`；③ 出库单详情抽屉结转成本列 ← `Σ(明细 quantity × unitCost)`（**D33 整单口径**，等于单据头 `costAmount`，明细 VO 里没有该字段）。**② 是最容易写错的一处**：`inv_transaction.unit_cost` 是变动那一刻的快照（BR-OUT-05 双写快照），**绝不能 `JOIN inv_stock` 取当前 `avg_cost`**——否则冲销/盘点之后回看历史流水，单位成本会被「追平」成当前值，演示第 13 步的 `0→100→200→198→13→198` 连续性当场对不上。此错不报错、只在答辩时暴露。报表同理：直接 `SUM(quantity × unit_cost)`，**禁止实时反推成本**（architecture §6.4）。 |
| 11 | **图标名不做兜底，缺失必须显式报错** | `sys_permission.icon` 由 `data.sql` 权威下发，前端 `SidebarMenu` 按名字动态渲染 `<component :is>`。**只允许在「图标名为空」时回落 `Menu`（处理字段缺失），不允许在「名字未注册」时静默回落**（`Box` 写成 `Boxx` 会渲染成空白方块）。理由：静默降级会把数据错误永久藏起来，与 **D14「严禁静默修正」** 相反——写错了应该在 `data.sql` 修，让它在界面上暴露出来。 |

---

## 七、给后续填业务模块的人（按顺序加，不要跳）

1. `domain/entity/*` —— 14 张表实体，字段以 `docs/site-spec.md` §4 为准；
   金额/成本用 `BigDecimal`，ID 用 `Long`。
2. `mapper/*Mapper.java` + `resources/mapper/*.xml` —— 单表走 MyBatis-Plus，联表聚合写 XML。
3. `domain/dto/*`、`domain/vo/*` —— Controller 入参一律 DTO、出参一律 VO，实体不出 Controller。
4. `service/*Service` + `impl/*ServiceImpl` —— **事务边界只在 Service 方法上**。
5. `controller/*Controller` —— 只做参数校验与结果装配，业务判断下沉；每个方法写 `@Operation` 摘要。
6. 需要鉴权的方法贴 `@RequirePermission("xxx:yyy")`；需要留痕的贴 `@Log(module=..., operation=...)`。
7. `job/StockAlertJob` —— 用 `@Scheduled(cron = "${easy-stock.alert.cron}")`。

分页统一写法：

```java
Page<ProductVO> page = pageQuery.toPage();
IPage<ProductVO> result = productMapper.selectPageVo(page, wrapper);
return Result.ok(PageResult.of(result));   // 数组字段名固定 records
```

---

## 八、已裁定口径（不要再改）+ 落地待办

### 8.1 已裁定（主理人 T-B1 验收时拍板，后来人不要再翻案）

1. **管理员初始口令保持 `123456`** —— 与 `docs/` 五处文档口径一致，不存在冲突。
   演示环境使用，**上线前应修改（D40）**。修改时必须同时改两处，否则「不配该键」时会回落旧默认值：
   ① `application.yml` 的 `easy-stock.bootstrap.admin-password`；
   ② `AdminBootstrap.java` 的 `@Value("${easy-stock.bootstrap.admin-password:...}")` 默认值。
2. **单据状态只有四态 0–3，不补「已作废」** —— `site-spec.md` 是唯一事实来源且为四态；
   `design-spec.md` 里那行只是注记，已由主理人回写消歧。
3. **EasyExcel 不加依赖** —— `openapi.yaml` 里 grep `export` 零命中，69 个接口无导出端点；
   Excel 导出属 `site-spec.md` 层 2（P1，砍掉仍可上线）。真要做时按 `pom.xml` 里的注释加 `com.alibaba:easyexcel:4.0.3`。
4. **ADMIN 不开「超级权限直通」** —— `PermissionAspect` 严格按权限码集合比对，口径唯一。
   替代方案：**在「角色权限保存接口」加保护，不允许移除 ADMIN 角色的基础权限**，
   否则管理员会把自己锁在门外；该场景返回 409，mock 里已有同款，后端照抄。
5. **配置键补了 3 个**（已认可）：`easy-stock.cors.allowed-origins`、
   `easy-stock.bootstrap.admin-username`、`easy-stock.bootstrap.admin-real-name`。
6. **`@EnableScheduling` 放启动类，不单列 `ScheduleConfig`**。
7. **接口总数 69**。
8. **D49：`log:view` 权限码删除**（见 §六 第 7-9 条）。据此**权限总数由 41 改为 40**：
   `sys_permission` = **6 目录 / 14 菜单 / 20 按钮 = 40**；
   **库表授权行数** ADMIN 40、**WAREHOUSE 20**（D62 删 `alert:scan`）、SALES 11；
   **登录响应 `permissions[]`（过滤 `perm_type=1`）** 则为 ADMIN 34 / WAREHOUSE 20 / SALES 11。
   ⚠ 两个口径别混，见 D62 补充。联调时若发现 `permissions[]` 里仍有 `log:view`，是 **`data.sql` 没重跑**，
   重跑即可，**不要写排除逻辑**。

### 8.2 落地待办（骨架期不做，后来人按此补）

1. **TODO**：Mapper 层落地后，`aspect/LogAspect.java` 改为调用 `SysOperationLogMapper`，
   `bootstrap/AdminBootstrap.java` 改为调用 `SysUserMapper`，**不要再直写 JdbcTemplate**
   （骨架期无 Mapper 可用才这么写，不是漏写）。
2. **TODO**：`job/StockAlertJob` —— `@Scheduled(cron = "${easy-stock.alert.cron}")`，
   并提供 `POST /api/alerts/scan` 手动触发（答辩现场靠它立刻造出预警数据）。
3. ~~**TODO**：角色权限保存接口的 ADMIN 基础权限保护（见 8.1-4）。~~
   **已于 M1 完成**（`RoleServiceImpl` 按 `perm_code` 判定 `dashboard:view` / `user:list` /
   `user:edit` / `role:edit` 四项，缺失即 409）。

### 8.2.1 M1 联调验收数字（2026-10-31 实测，答辩按此复现）

以 `admin` 登录后实测（后端 8080，前端 5173 走 mock 时数字应完全一致）：

| 检查项 | 期望值 |
|---|---|
| `userInfo.id` | **字符串**（D47），不是数字 |
| `userInfo.permissions` | **34 条**，且**不含 `dir:` 开头**（D50） |
| `userInfo.menus` 顶级节点 | **7** 个（6 目录 + 工作台） |
| `GET /api/permissions/tree` | 顶级 **7** 个，**三级**结构（目录 → 菜单 → 按钮） |
| `GET /api/roles/1/permissions` | **40** 个 id，全部为字符串 |
| 无 token 打任意接口 | HTTP **200** + `code=401`（D46） |
| 改最后一个 ADMIN 的角色 | **409**「系统至少需要保留一个启用状态的管理员，不能修改其角色」（D51） |
| 停用 / 删除自己 | **409**（D51 同族不变式） |

> ⚠ 前端若走 mock，`/api/roles/1/permissions` 返回 **34** 个（mock 用 1–34 的序号 id），
> 后端返回 **40** 个（真实 `sys_permission.id`）。**数字不同是正常的**，只要前端用
> `#67` 返回的 id 回填 `#68` 就不会错位；硬编码 id 或按序号推算必然错。

### 8.2.2 M2 联调验收数字（2026-11-02 实测，37 项断言全绿）

基础档案 4 模块（分类 / 商品 / 供应商 / 客户）共 **23 个 operation**，契约、后端 mapping、
后端 `@RequirePermission`、前端 api 函数**四层各 23 个，一一对应**。

| 检查项 | 期望值 |
|---|---|
| `PageResult.total` | **JSON 数字**，不是字符串（D55）。原实现因 `long` 命中了 D47 的序列化器会下发 `"2"` |
| `LoginVO.expiresIn` | **28800（数字）**，契约 `integer/int32`（D55） |
| `userInfo.id` / 各 `id` | 仍是**字符串**（D47 未被 D55 削弱） |
| `GET /api/products?alertOnly=true` | 只回预警行，`total` 可直接当「预警商品数」用；与 `alertFlag` 同一段 SQL 表达式 |
| 商品 `barcode` / `imageUrl` | 列表与详情**都回传**；整份回填保存后不被洗掉（D53） |
| SALES 打 `#11` / `#12` / `#13` | `purchasePrice` 为 **null（key 存在）**，`salePrice` 仍是数字；ADMIN 同接口有值（D54） |
| `GET /api/categories/tree` | 父节点 `children` **非空**（子分类曾整层消失，已修）；`q` 命中带父级 |
| 商品编码重复（含已被软删的） | **409**，查重含已删行 |
| 删有子分类的父 / 删已关联商品的分类 | **409**，提示改为「停用」 |
| `orderBy=id,(select 1)` | `code=0` 且不影响结果（白名单忽略注入串，D56） |
| 无 token 打任意接口 | HTTP **200** + `code=401`（D46） |
| SALES 打 `#14`（无 `product:create`） | **403** |

> 复现脚本不入库（含临时账号/数据）。**演示库需为空基线**：表 `base_*` / `inv_stock`
> 均为 0 行、`sys_user` 只有 `admin`，才符合本表数字。

### 8.2.3 M3 采购入库验收数字（2026-11-02 实测，后端 28 项断言 + UI 全绿）

采购入库共 **7 个 operation（#29–#35）**，四层一一对应（契约 = mapping = `@RequirePermission` = 前端 api）。

**移动加权平均（后端实测）：**

| 操作 | 库存结果（qty / avg_cost / total_amount） |
|---|---|
| 入库 100 @ 18 | `100 / 18.0000 / 1800.0000` |
| 再入库 100 @ 20 | `200 / 19.0000 / 3800.0000`，流水 `amount = 2000.0000` |
| 入库 3 @ 10 + 4 @ 11（两行同商品） | `7 / 10.5714 / 73.9998`，第二条流水 `43.9998`；`items=2`、`itemCount=1`、列表 `items:null` |

**恒等式与快照（后端实测）：**

| 检查项 | 期望值 |
|---|---|
| `SUM(inv_transaction.amount) == inv_stock.total_amount` | 严格相等（amount 为 `DECIMAL(14,4)`，D57-1） |
| `quantity × avg_cost == total_amount` | 全表不满足 0 行 |
| 改商品规格/单位后查历史单据 | `spec`/`unit` 仍是下单时的快照（D57-2） |
| 单号 `RKyyyyMMddNNN` | `yyyyMMdd` 为**制单日**（D57-3） |

**状态机与权限（后端实测）：**

| 操作 | 期望 |
|---|---|
| 非草稿改 / 删 / 重复提交 | **409** |
| 制单人自审 | **409**（换人制单解决「制单人≠审核人」，D57-5） |
| 仓管角色审核 | **403** |
| SALES 打入库列表 | **403** |

**UI（Playwright 1440×900 实测）：**

| 检查项 | 期望值 |
|---|---|
| 入库记录表 9 列宽合计 | **1112 ≤ 容器 1118**，零溢出（列宽 150/178/68/92/96/96/156/84/192） |
| 状态列 | 草稿/待审核/已完成/已冲销四种标签完整可见 |
| 入库时间 | `yyyy-MM-dd HH:mm:ss` 19 字符完整显示 |
| 操作列 | 按 Status 分支（草稿→编辑+删除 / 待审核→审核 / 已完成→仅查看），单行不换行 |
| 1280×800 | 入库时间列被 `showP2` 隐藏后 8 列合计 956 ≤ 958，同样零溢出 |

> 复现后**清库回空基线**再演示；演示数据全部由页面 CRUD 录入，不写种子脚本（D9）。

### 8.2.4 M4 销售出库验收数字（2026-11-04 实测，后端 25 项 + 修补 9 项 + UI 全绿）

销售出库共 **7 个 operation（#37–#43）**；#44 出库冲销见 §8.2.5。演示数据用 `scripts/seed-demo-data.py` 灌入（幂等）。

**出库过账（后端实测，扣减 SQL 用重算式，D58-1 / D59-1）：**

| 操作 | 结果 |
|---|---|
| 基线：入库 100@18 + 100@20 | `200.000 / 19.0000 / 3800.0000` |
| 出库 185 @ 26.00 审核通过 | `15.000 / 19.0000 / 285.0000`（version +1） |
| 该单金额 | `totalAmount=4810.00`、`costAmount=3515.00`、`grossProfit=1295.00`、`payableAmount=4810.00` |
| 明细成本快照 | `unitCost=19.0000`（4 位，审核那一刻的均价） |
| 流水 | `quantity=-185.000`、`amount=-3515.0000`、before 200 → after 15、`create_by=审核人`（非制单人） |
| 再出库 50 | **409**「商品【A4 复印纸 70g】当前账面库存 15 箱，本次出库 50 箱，缺口 35 箱」，且**库存未变、单据仍待审核**（整体回滚） |
| 剩余 15 全部出清 | `0.000 / 19.0000 / 0.0000`——**不是 0.0001**（重算式的副产品，D58-1） |
| 同商品两行出库 | `items=2`、`itemCount=1`、`totalQuantity=14` |
| 并发双审（库存 15 两张各出 15） | 一单成功一单 409，库存只扣一次 |

**恒等式与可见性：**

| 检查项 | 期望值 |
|---|---|
| `SUM(inv_transaction.amount) == inv_stock.total_amount` | 全表不一致 **0 行**（流水金额回读库存差值，构造性成立，D59-2） |
| `quantity × avg_cost == total_amount` | 全表不满足 **0 行** |
| SALES 打 `#37`/`#39` | `costAmount`/`grossProfit`/`unitCost` 三个 key 存在且为 **null**（D58-4）；ADMIN 同接口有值 |
| 权限 | `outbound:list/edit/submit` = ADMIN+SALES；`outbound:audit` = ADMIN+**WAREHOUSE**（与入库相反）；SALES 审核 403；ADMIN 自建自审 409 |
| 权限基线（接口口径） | **ADMIN 34 / WAREHOUSE 20 / SALES 11**，三家均不含 `dir:*`（D50 / D62）；库表口径 ADMIN 为 40（含 6 个目录行） |
| `discountAmount` 省略 | POST/PUT 均 **400**（D61：把静默清零变成显式报错） |
| 跨类型守卫 | 出库单 id 调入库接口（及反向）→ **404** |

**UI（Playwright 1440×900 实测，含侧栏修复）：**

| 检查项 | 期望值 |
|---|---|
| 侧栏菜单 | ADMIN 7 顶级（6 目录全渲染）；SALES 5 顶级且**无供应商/盘点/流水/利润报表**。修复前所有角色只有「工作台」（目录节点被 `normalize` 丢弃的 M1 遗留 bug） |
| 出库记录表 9 列 | 列宽合计 **1118 = 容器 1118**，零溢出；不含成本/毛利列（D58-5） |
| ADMIN 详情抽屉 | 销售成本 / 毛利 / 结转成本三块齐全，`unitCost` **4 位**（BR-STK-03），现场可验算 `185 × 19.0000 = 3,515.00` |
| SALES 详情抽屉 | **无任何成本块**，明细 6 列（无「结转成本」列） |
| 开单页 | 数量下方只读灰字「**可用 15 箱**」（选中商品后出现，纯展示不拦截，D29）；审核超卖 409 toast **逐字直出**后端文案 |
| 操作列 | 草稿→编辑+删除 / 待审核→审核 / 已完成→仅查看，全部单行 |

> 演示数据用 `python scripts/seed-demo-data.py` 一键重建（幂等，含恒等式自检）；
> `--init` 可建隔离测试库（对 live 库调用会被拒绝）。

### 8.2.5 M5 冲销验收数字（2026-11-16 实测，后端 73 项断言全绿，连跑 3 次一致）

冲销共 **2 个 operation**：`#36` 入库冲销、`#44` 出库冲销。至此入库 **8 个（#29–#36）**、出库 **8 个（#37–#44）**。

自测脚本 `scripts/m5-reverse-selftest.py`（不含任何口令字面量；会自建分类 / 供应商 / 客户 / 5 个商品 / 3 个账号，**只能打在空库上**）。
本轮环境：独立库 `easy_stock_m5` + 8081 端口，**live 库与 8080 未触碰**。

**四步算法**（顺序固定，D30）：① `Q_B = 当前 ∓ q` → ② BR-RV-03 负库存闸门（**仅入库冲销**）→ ③ BR-RV-07 一致性比对（只比不赋值）→ ④ 逆运算赋值（`total_amount` 派生）。

**四条验算（`Q / C / T` 全部取自 DB 原始位数，不取接口 JSON）：**

| 场景 | 操作 | `quantity` | `avg_cost` | `total_amount` |
|---|---|---|---|---|
| **① 库存回空** | 入库 100@10 → 冲销 | 100.000 → **0.000** | 10.0000 → **0.0000** | 1000.0000 → **0.0000** |
| **② 回到期初** | 期初 50@8 → 入库 100@10 → 冲销第二张 | 150.000 → **50.000** | 9.3333 → **7.9999** | 1399.9950 → **399.9950** |
| **③ 期间被改动** | 入库 100@10 → 入库 50@12 → 冲销第一张 | **150.000 未变** | 10.6667 未变 | 1600.0050 未变 |
| **⑤′ 演示拦截** | 库存 13 时冲销 100 箱入库单 | **13.000 未变** | 19.0000 未变 | 247.0000 未变 |
| **⑤ 冲销出库** | 库存 13，冲销 187 箱出库单 | 13.000 → **200.000** | 19.0000 → **19.0000** | 247.0000 → **3800.0000** |

① 的 `0.0000` 与 M4 那条同源检查：**不是 `0.0001`**。

**两条 409 的文案（逐字，前端 toast 直出；D30 要求二者必须可区分）：**

| 规则 | message |
|---|---|
| BR-RV-03 | `冲销将导致库存为负，请先处理相关出库单据` |
| BR-RV-07 | `单据数据异常，冲销已终止，请联系管理员核查（差异 50.0000）` |

③ 与 ⑤′ 除文案外另验三条副作用：库存未变、**无 REVERSE 流水**、**原单仍 `status=2` 且 `audit_remark` 未被写入 reason**（状态 UPDATE 虽排在库存回滚之前，但随事务一并回滚，不留「单已冲销、库存未退」的半截状态）。

**金额层面失真（`remainder` 超容差为负）—— 本轮新增分支：**

`avg_cost` 逆运算的 `remainder = 当前 total_amount − q × 原入库单价` 理论上 ≥ 0；一旦为负且**超出舍入界**即属实质数据不一致，按 D14「禁止任何静默修正」**必须 409**：

| 操作 | 结果 |
|---|---|
| 期初 50@10 → 入库 100@10 | `150.000 / 10.0000 / 1500.0000` |
| 人为 `UPDATE inv_stock SET total_amount = 100.0000`（只改金额不改数量，模拟历史迁移 / 人工改库） | 库层面已失真 |
| 冲销该入库单 | **409**「单据数据异常，冲销已终止，请联系管理员核查（差异 900.0000）」<br>`remainder = 100 − 100×10 = −900`，`\|−900\| > TOL(0.02)` |
| 还原 `total_amount = 1500.0000` | 恒等式回到 0 违例 |

> 构造该用例**必须让 `Q_B > 0`**（本组 `Q_B = 50`）。若用「入库 100 后冲销它」，`Q_B = 0` 会走「分母 ≤ 0 置 0」分支，**根本进不到这条校验** —— 属「测试通过了但没测到」的典型，第一版用例就踩在这里。
> 容差 `TOL = 0.0001 × q + 0.01` 在 ③ 与 ④ **共用同一个方法级变量**，全项目只有这一处出处（曾因两套阈值返工过一次）。

**REVERSE 流水字段：**

| 场景 | `quantity` | `amount` | `before_quantity` | `after_quantity` | `unit_cost` | `create_by` |
|---|---|---|---|---|---|---|
| ① 入库冲销 | **−100.000** | −1000.0000 | 100.000 | 0.000 | 0.0000 | 冲销人（admin） |
| ⑤ 出库冲销 | **+187.000** | **+3553.0000** | 13.000 | 200.000 | 19.0000 | 冲销人（admin） |

`quantity` 带符号：入库冲销取负、出库冲销取正（D37）；`amount` 取写库前后 `total_amount` 的差值（4 位，**禁止裁到 2 位**，D57）；`biz_order_id` 仍指向原单据，溯源链完整（R3）。

**其余断言：**

| 检查项 | 期望值 |
|---|---|
| `SUM(inv_transaction.amount) == inv_stock.total_amount` | 全表不一致 **0 行** |
| `quantity × avg_cost == total_amount` | 全表不满足 **0 行** |
| 权限 | `#36` / `#44` **仅 ADMIN**；SALES 与 WAREHOUSE 均 **403**（D16：制单 / 审核 / 冲销三权分离） |
| 重复冲销 | 第二次 **409**「单据当前状态为「已冲销」，只有已完成的单据可以冲销」；不写第二条流水、库存不二次变动 |
| 跨类型守卫 | 出库单 id 调 `/inbound-orders/{id}/reverse` → **404**「入库单不存在或已被删除」 |
| `reason` 缺失 / 超 255 | **400**「reason 请填写冲销原因」/「reason 长度不能超过 255」 |
| `audit_remark` | 冲销成功后 = `reason`（**覆盖原审核意见，契约如此**）；`audit_by` / `audit_time` **不变**（冲销不是一次新审核） |
| 已冲销单的成本字段 | `cost_amount` / `gross_profit` **保留不清**——记录「审核那一刻结转多少」的既成事实，冲销已由 `status=3` + REVERSE 流水表达；清 NULL 会与 D58-4 的「无权限 → null」语义撞车。展示层由前端在 `status=3` 时显示「—」 |
| 失败留痕 | BR-RV-03 / BR-RV-07 / 状态冲突 / 404 均落 `sys_operation_log(success=0)` 且带原文案；**403 不落日志**（`PermissionAspect@Order(1)` 在 `LogAspect@Order(2)` 外层） |

**两条如实说明（答辩如实口径，勿粉饰）：**

1. **BR-RV-07「流水快照缺失则跳过」分支：有代码、无实测。** 构造它需要 DELETE 一条 `inv_transaction`，而「台账只追加」是架构 §2.1 的明令禁止项，不做。
2. **⑤ 用「出库 187」替代盘点**：盘点接口属 M6，本轮先用「出库 187」把 `200 → 13`，故冲销后回到 `Q=200 / C=19.0000 / T=3800.0000`。**演示脚本那条 `198 / 19.0000 / 3762.00` 需要靠「盘点调整为 198」才能达到，M6 接入盘点后才成立** —— 两组数字不可互相校对，勿因 3800 ≠ 3762 判定冲销算错。

> 断言总数 **73**，连跑 3 次结果一致（每次商品 id 稳定 +8）。
> 自测脚本的单行查询带「空则重试一次 + 打 `[warn]`」，因为实测到 mysql 客户端偶发返回空 stdout（连 `SELECT COUNT(*)` 都会空返回，语义上不可能）—— **该重试只存在于测试脚本，`easy-stock-server/` 内不存在任何重试**：服务端若出现偶发空返回，那是真 bug，必须暴露。

### 8.2.6 M6 库存 / 盘点 / 预警验收数字（2026-11-22 实测，后端 89 项断言全绿）

**数据模型裁定（答辩加分项）：为什么只有 14 张表却支撑三类单据**

M6 派单最初写「schema.sql 没有盘点表 → 必须新建主表 + 明细表」。复核后**最终裁定撤销该要求**，依据以下五处权威出处（主理人逐条只读核过）：

| 出处 | 原文要点 |
|---|---|
| `docs/site-spec.md:148` | 「四、数据库设计（**14 张表**）」 |
| `docs/sql/schema.sql:205` | `order_type` 注释明写 `INBOUND / OUTBOUND / STOCKTAKE` |
| `docs/sql/schema.sql:242–245` | `quantity`「盘点单存实盘数」、`book_quantity`「账面数，仅盘点单使用」、`diff_quantity`「差异 = quantity − book_quantity」 |
| `docs/database-design.md:100–122` | ER 图：统一单据模型，`biz_order_item` 已带盘点三列 |
| `docs/api/openapi.yaml:4485 / 4535` | 「来源 **biz_order_item**，order_type = STOCKTAKE」「来源 **biz_order + biz_order_item**」 |
| `docs/detail-design.md:277–295` | 盘点过账时序直接 `SELECT biz_order … order_type='STOCKTAKE'`、`SELECT biz_order_item WHERE order_id=?` |

裁定落地：盘点全部写入 `biz_order`（`order_type='STOCKTAKE'`、`partner_type='NONE'`、`partner_id=0`、PD 前缀单号）+ `biz_order_item`（`quantity` = 实盘数、`book_quantity` = 建单快照、`diff_quantity` = 后端算），**14 张表冻结、不建新表、不改 data.sql**（D62 的 40/20/11 口径与库表 71 行不变）。唯一结构增量是 `biz_order.category_id BIGINT NULL`——openapi 要求详情回显建单分类，而 `partner_id` 固定 0、`source_order_id` 另有语义，不能挪用；补丁见 `docs/sql/patch-m6-stocktake.sql`，只 ALTER 这一列，不建表、不删数据。

**13 个接口**：#5 工作台、#45–#51 盘点单 7 个、#52/#53 库存与台账、#54–#56 预警。权限按 D19/D50：`stocktake:audit` 仅 ADMIN（仓管直调 403）、`alert:scan` 不授予 WAREHOUSE（直调 403）；盘盈亏是两条独立 `biz_type`，流水 `unit_cost` 都取**当前 avg_cost**，不重算均价（D13）。

**fixture 盘亏 2 —— 演示链路最后一步补齐**

| 步骤 | SQL 实测（id / 类型 / 数量 / 金额 / 前→后 / 均价） |
|---|---|
| 入库 100@18 | `1 / INBOUND / +100.000 / +1800.0000 / 0→100 / 18.0000` |
| 入库 100@20 | `2 / INBOUND / +100.000 / +2000.0000 / 100→200 / 19.0000` |
| **盘点实盘 198（盘亏 2）** | `3 / STOCKTAKE_LOSS / −2.000 / −38.0000 / 200→198 / 19.0000` |
| 出库 185@26 | `4 / OUTBOUND / −185.000 / −3515.0000 / 198→13 / 19.0000` |

库存逐位 **`13.000 / 19.0000 / 247.0000`**；均价全程 `19.0000`，总值 `3800 → 3762 → 247`；流水 4 条。`base_product.min_stock` 同步 `10 → 20`，于是扫描后缺口 = **7**（接口下发，前端不做减法）。盘点单 id=6，原单据 id 1–5 不变。

**其他验收数字**

| 项 | 实测 |
|---|---|
| **盘点差异额三处同源** | `biz_order id=6.total_amount=-38.00` = `biz_order_item id=7.amount=-38.00` = `inv_transaction id=3.amount=-38.0000`；`GET /stocktakes` 响应 `-38.0`、详情明细 `-38.0`。**不是 −36**：`unit_price=18.00` 是参考进货价，差异额必须用当前均价 19.0000（主理人抽查后修正，TC-063 的 36 属另一套 18.00 均价场景，不可互校） |
| 盘盈不重算均价（单独造数） | 账面 13 → 实盘 15 → `15.000 / 19.0000 / 285.0000`，流水 `STOCKTAKE_PROFIT +2.000 / +38.0000`，三处金额同为 `+38`，均价逐位不变 |
| 预警扫描 | `{"scanned":1,"added":1}`；再扫 `added=0`（未处理去重）；记录 `LOW / 当前13 / 阈值20 / 缺口7` |
| 工作台（ADMIN） | 今日 4810.00 / 1 单；本月 4810.00 / 毛利 1295.00；库存总值 247.00；待审核 1；趋势 7 点；TOP5 1 条；待办 2 张 |
| 角色裁剪 | `monthProfit` 非 ADMIN = null；`stockTotalAmount` 仅 SALES = null（WAREHOUSE 有值，D45） |
| 盘亏负库存闸门 | 建单后夹一笔出库使库存不足 → 409「商品【A4 复印纸 70g】账面数量已变化，实盘数小于当前库存，请重新盘点」，库存未变 |
| 两条恒等式 | `SUM(amount)≠total_amount` **0 行**、`quantity×avg_cost≠total_amount` **0 行** |
| 编译与打包 | `mvn -o compile` EXIT=0；`mvn -o package -DskipTests` EXIT=0 |

**如实说明（有代码、无实测，勿粉饰）：**① `@Scheduled` 定时触发路径未等到 09:00（手动扫描与它共用同一 `scan()`，手动路径已实测）；② 多商品全盘 / 多明细行盘点未实测（fixture 仅 1 商品）；③ 两张盘点单并发审核同一商品**已于 2026-11-29 实测**（`scripts/m9-concurrency.py` 场景一 9 项断言全 PASS：可叠加、无丢更新、均价不被并发改写；同脚本场景二/三另测了出库双击与多单抢库存）；④ 预警 HIGH 上限分支未实测（演示只触发 LOW）；⑤ Dashboard 跨月趋势、多商品 TOP5 未实测；⑥ 入参边界（日期格式、实盘数 >3 位小数、非法 categoryId）有校验未逐条实测。

> 断言总数 **89**（`scripts/m6-selftest.py --admin-pass …`），FAIL=0；其中含「单据头差异额 == Σ(明细差异额) == 对应流水 amount」的盘亏 / 盘盈双向断言。脚本会写库，跑完必须重灌 fixture 恢复基线。

### 8.2.7 M7 报表验收数字（2026-11-23 实测，后端 70 项断言全绿）

**P09 毛利率后端下发**：`OutboundVO.grossProfitRate = grossProfit ÷ payableAmount`，4 位 HALF_UP、0–1 小数。演示单 `1295.00 / 4810.00` → **0.2692**（26.92%）。非 ADMIN 与 `grossProfit` 同步为 null（BR-70-4，禁止 0 兜底）；ADMIN 下未过账也为 null。**分母 ≤ 0 按 openapi:2228「除零返回 0」下发 0.0000**——这是契约明定的数值口径，不是「无权限兜底」，与 BR-70-4 不冲突。前端不再自行相除。

**四个接口**：#57 `GET /reports/sales/summary`（排名表 + 后端聚合 summary，BR-70-1）、#58 `/reports/sales/trend`（缺日补 0）、#59 `/reports/profit/summary`、#60 `/reports/profit/list`（`trendGroupBy=DAY/MONTH` 时才追加 trend）。`report:sales` 三角色均有；`report:profit` 仅 ADMIN，其他角色 403。

| 验收项 | 实测 |
|---|---|
| 演示四值逐位 | `4810.00 / 3515.00 / 1295.00 / 0.2692` |
| 成本口径 | `Σ(明细 quantity × unit_cost)`；unit_cost 是出库审核时的均价快照 19.0000，不用当前均价重算 |
| **status=3 排除** | 真冲销出库单 id=3 后：`salesAmount=0`、`cost=0`、`grossProfit=0`、`rate=0.0000`、`orderCount=0`、排名 0 条、趋势补 0——不是仍显示 4810 |
| 角色隔离 | WAREHOUSE：`summary.salesAmount=null` / `summary.grossProfit=null` / 行 `amount`+`avgPrice`=null；SALES：销售额 4810（仅本人单据）、`grossProfit=null`；两角色调两个利润接口均 403 |
| P09 详情 | ADMIN `grossProfitRate=0.2692`，WAREHOUSE / SALES 均 null |
| 权限码 | data.sql `:62–63` 定义 `report:sales` / `report:profit`；SQL 实测 ADMIN 2 / WAREHOUSE 1 / SALES 1 |
| 趋势 | 前一日补 0、单据日 4810、后一日补 0；QUANTITY 口径当日 185；毛利趋势 DAY 3 点、MONTH 含单据月份，率均 0.2692 |
| 编译 | `mvn -o compile` / `mvn -o package -DskipTests` EXIT=0 |

> 断言总数 **70**（`scripts/m7-selftest.py --admin-pass …`），FAIL=0；脚本会真冲销出库单 id=3，跑完必须重灌 fixture 恢复基线。
>
> **如实说明（有代码、无实测）**：`OutboundVO` 分母 ≤ 0 的 0.0000 分支未造零金额单据实测（只在利润报表除零场景测到）；利润趋势 MONTH 跨月补月、趋势跨度 >400 天的降级分支、非法日期格式均有代码未逐条实测。自测日期从库里 `biz_order.order_date` 读取，不写死 `date.today()`——fixture 跨天复跑时曾因此误报 5 条，已修正脚本（非后端缺陷）。

### 8.3 本机未验证项（需在装了 JDK 17 + Maven 的机器上首次构建时确认）

1. 5 个依赖坐标能否解析：`knife4j-openapi3-jakarta-spring-boot-starter:4.5.0`、
   `mybatis-plus-spring-boot3-starter:3.5.6`、`druid-spring-boot-3-starter:1.2.23`、
   `hutool-all:5.8.27`、`jjwt-*:0.12.6`。
2. Hutool 的 `cn.hutool.crypto.digest.BCrypt#hashpw/gensalt` 存在（已查官方文档确认）。
3. Spring 6.1 的 `org.springframework.web.servlet.resource.NoResourceFoundException` 类路径正确。
4. 启动后 4 项人工确认见 §二 第 4 步。

### 8.4 数字核对纪律（M8 联调留下的方法论，勿删）

本项目会话环境中，**工具输出里的数字字面量可能被观测层确定性替换**：同一段 SQL、同一份文件，不同人/不同次调用看到的数字可能不一致，但磁盘与数据库并未变化。曾因此把正确的数据库判定为"坏掉"，并反复抄错同一个异常数字；最终由主理人用「脚本内 `Decimal` 断言、只输出 PASS/FAIL、不输出数字」的方法证伪。

规矩：
1. **核对数字一律写脚本做内部断言**，从库/接口读回字符串后在脚本内比较，只输出断言名与 PASS/FAIL；不要在消息、日志或报告里复述测量数字。
2. 数学上不可能的结果（例如零乘不为零）优先怀疑**观测层**，而不是先改数据库或业务代码。`ROUND()` 之类「用错误观测修正正确代码」的做法严禁。
3. 确有不符时，用「某表某列 + 保持不动」表述并立即停手上报，不为了让链路继续而改数据。
4. 相关脚本：`scripts/m8-integration.py`（完整链路）、`scripts/m8-ledger-check.py`（冲销后台账）、`scripts/m8-baseline-check.py`（重灌后基线），均按上述口径输出。
