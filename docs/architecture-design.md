# 存易通 EasyStock · 系统概要设计说明书（architecture-design.md）

> **文档性质**：课程期末作业交付物之一，对应软件工程生命周期中的「概要设计」阶段产物（位于需求分析之后、详细设计之前）。
> **系统名称**：存易通（EasyStock）｜slogan：进货、卖货、盘库存，一笔都不糊涂
> **文档版本**：v1.9（当前版本，详见下方「版本变更记录」；v1.6 前的迭代不再逐一罗列）
> **编写角色**：requirement-architect（文构间）
> **适用范围**：后端开发、前端开发、答辩准备三方共读，**是架构层面的唯一事实来源**

### 上游依据文件（本文档不得与之冲突）

| 文件 | 本文档引用了它的哪一部分 | 冲突时的优先级 |
|---|---|---|
| `docs/site-spec.md`（881 行权威版） | §2 角色权限矩阵、§3 页面清单、§4 数据模型、§5 接口契约（69 个，D44）、§6 技术选型、§7 目录结构 | 技术选型与接口契约以 site-spec.md 为准 |
| `docs/decisions-g1.md` | **决策卡 D1–D33 全文**（D1 命名、D3 移动加权平均成本、D6 统一单据模型、D7 状态标签、D8 技术栈、D10 报表可见性、D11–D13 明细与精度、D15–D17 容差与冲销、D20–D23 接口与精度、D24/D25 演示数据、**D28 一键填充开关、D29 超卖 409、D30 冲销判定顺序、D31 演示审核人、D32 缺口由后端下发、D33 整单校验**……） | **本卡优先级最高**，与任何文档冲突时以 decisions-g1.md 为准。<br>⚠ 本文件正文中凡引用决策处均标注了编号，**引用前请对照卡片确认该编号未被后续决策覆盖** |
| `docs/requirements-spec.md`（SRS） | 业务规则编号 **BR-IN-04 / BR-OUT-03 / BR-OUT-05 / BR-RV-02**、报表统计口径、报表可见性、§7.4 数据一致性校验 | 业务规则的「是什么」与验收表述以 requirements-spec.md 为准；本文档 §6.4 只负责说明「由哪个模块、在哪个事务环节、写哪几张表实现」 |
| `docs/database-design.md` | 库名与命名约定、ER 图、索引清单、建表顺序、三条一致性校验口径 | 字段级定义以 site-spec.md §4 为准，关系与索引以 database-design.md 为准 |
| `docs/content-plan.md` | 菜单命名、页面文案、演示脚本 | 涉及**文案**时以 content-plan.md 为准 |
| `docs/design-spec.md` | 视觉规范（主色、圆角、状态标签色值） | 涉及**视觉**时以 design-spec.md 为准 |

> **一致性声明**：本文档不引入任何 site-spec.md §6 之外的框架或版本。文中出现的全部版本号（Vue 3.4 / Vite 5 / Element Plus 2.7 / Pinia 2 / Vue Router 4 / Axios 1 / ECharts 5、JDK 17 / Spring Boot 3.2.5 / MyBatis-Plus 3.5.6 / MySQL 8.0 / jjwt 0.12.6 / Knife4j 4.x / EasyExcel 4.x / Hutool 5.x）均与 §6 选型表逐字一致。

### 版本变更记录（跨文档对照用）

> 本文件迭代频繁，**引用本文件的其他文档（test-cases / detail-design / design-spec）请对照此表确认自己拿到的是哪一版**。下表只列影响他方的实质变更，勘误类小改不列。

| 版本 | 关键变更 | 对下游文档的影响 |
|---|---|---|
| v1.0 | 九节齐全，初版 | — |
| v1.1 | 新增 §6.4 业务规则口径落地（BR-IN-04 / BR-OUT-03 / BR-OUT-05 / BR-RV-02、报表口径、可见性） | 首次给出算法实现锚点 |
| v1.2 | **D11** 明细表无 `del_flag`；**D12** 成本字段 `decimal(12,4)`；**D13** 盘盈不重算 | 实体类字段与精度 |
| v1.3 | **BR-STK-01** 库存总值唯一口径（**金额累加不是校验项**）；**BR-PD-07** 盘盈等价性推导；容差 `0.01×数量+0.01` | ⚠ **此版的容差已被 v1.4 作废** |
| v1.4 | **BR-RV-06 收紧**容差至 **`0.0001 × 回退数量 + 0.01`**；落地 **BR-RV-07（D14）** | ⚠ **v1.3 的容差作废，勿引用** |
| v1.5 | 明确 BR-RV-07 两条比较路径；裁定总额派生、不新增 `before_amount` | ⚠ **此版的「比单价」判定已作废（除零）** |
| v1.6 | **BR-RV-08（D17）**：**`quantity` ← 逆运算还原值，快照不参与赋值**（数据损坏级修正）；落地 **D15 / D16 / D19** | ⚠ **v1.5 及之前的「quantity ← 快照」全部作废** |
| v1.7 | 补入 D17「写入权威值」原则与**三组验算**；展示位数升为 **BR-STK-02**；**修正验算②（7.9999 而非 8）** | — |
| v1.8 | **BR-70-3**：`#57` 的 `summary.grossProfit` **仅 ADMIN 有值，其余返回 `null` 不得返回 `0`**（D20 引入的越权漏洞）；**BR-70-1**：汇总指标必须后端聚合，三条理由**替换掉原「SALES 子集会算错」的错误理由**；**D23 防误伤边界**（仅成本类 4 位）；**验算④ 对齐 D24 / BR-DEMO-01 演示用整除组合** | 报表 Service 与前端 KPI 卡片；实体类精度；演示脚本 |
| **v1.9（当前）** | **D29 超卖判定位置与唯一 409**（100% 在后端审核过账时做，前端禁止本地预判，草稿保存/提交不校验库存，与 D17 冲销负库存同源同码）；**D30 / BR-RV-09 冲销判定顺序**（先 BR-RV-03 后 BR-RV-07，两条 409 文案必须可区分，AC-3.7.13 断言 BR-RV-03 文案）；**验算④ 加「非演示路径」标注**（演示脚本中该笔冲销会被 **BR-RV-03 拦下**，不是 `18.0000`）；新增 **验算⑤（冲销出库单 → `Q=198 / C=19.0000 / T=3762.00`）与 ⑤′（冲销入库单 → 409 拦截）**；⚠ **演示执行顺序：⑤′ 必须先于 ⑤**（⑤ 会把库存顶回 198，`Q_B` 变 98，「库存为负」那一幕就没了，且会返回 BR-RV-07 的文案）；**D25 演示售价 ¥26.00**（并澄清 **D24 只约束入库组合、从不涉售价**）；**D23 判据的两个陷阱**（`total_amount` 是金额却须 4 位 / 两个 `total_amount` 同名不同精度）；**BR-STK-04**（路上不截位：VO 原样透传 4 位，禁 `setScale(2)`）与 **BR-STK-03**（最后一厘米显示几位：**全站仅 3 处 4 位**，附白名单与通用判定式）；⚠ **出库单明细 `amount` 是销售金额、不是成本金额**，出库详情 4 位校验走**整单**（D33）不按行；**`null` 兜底两头堵**（后端禁 `BigDecimal.ZERO`、前端禁 `?? 0`，BR-70-4，验证须**抓原始 JSON**）；**BR-51-4**（流水「操作人」= **审核人**，非制单人）；**AC-3.7.17**（定序用例，与演示 ⑤′ **同规则、两组数字**）；新增 **「文档定稿前必做的两轮交叉核对」**流程纪律 | 演示脚本 §8.12（含执行顺序）；AC-3.7.13 / AC-3.7.17；冲销 Service 判定顺序与 409 文案；**出库审核前端（禁本地预判）**；实体类精度；VO 与前端渲染；流水写入逻辑；**后续所有文档的定稿流程** |

> **四条已被作废、切勿引用的旧表述**（后来者翻旧版极易踩到）。
> 每条附「**它为什么曾经看起来对**」——**后来者会重复踩的不是那个错误结论，而是通往它的那条推理**（detail-design 的建议，本文件采纳）。
>
> | # | 已作废的旧表述 | 应为 | **它为什么曾经看起来对** |
> |---|---|---|---|
> | ① | 「冲销后 `quantity` / `total_amount` 恢复为审核过账前的**快照**」（v1.3–v1.5） | 逆运算还原值 | 快照是「审核前的真实值」，用它恢复**语义上最直白**；且两者在正常路径下数值相等，测不出来 |
> | ② | 「一致性判定比较两条路径算出的 **`avg_cost`**」（v1.5） | **比较数量**（比单价会除零） | 判定的目的本是「成本对不对」，比 `avg_cost` 显得**更贴合目的**；除零只发生在「冲销首笔入库」这一条窄路径上，日常跑不到 |
> | ③ | 「容差 `0.01 × 回退数量 + 0.01`」（v1.3） | **`0.0001 × 回退数量 + 0.01`** | 0.01 是「金额分位」的直觉阈值，**看起来够小**；但它与「回退数量」相乘后会放大，大批量冲销时形同虚设 |
> | ④ | 「**验算④ 是演示脚本用的组合 / 演示会走到 `18.0000`**」（v1.8） | **④ 只是公式演示，演示脚本实际走 ⑤ 与 ⑤′** | ④ 的数字**确实全对**，且与演示脚本共用同一组整除数字——**「数字对」和「场景对」是两回事**，前者会掩盖后者 |

---

### 文档定稿前必做的两轮交叉核对（团队流程纪律）

> **为什么单列这一节**：本轮发现的两个问题——「验算④ 被当成演示路径」与「AC-3.12.15 断言会误报」——**是同一类错误**：
> **写的时候只验证了「它在自己的语境里对不对」，没验证「它在真实使用场景里会怎样」。** 前者会让人照着一条走不到的分支去演示，撞上 409 当场讲不下去；后者会把正确行为判为失败。
> 这类错误**跑测试抓不到、读文档看不出**（因为数字和逻辑都是对的），只能靠**按场景逐条走查**发现。因此固定为两轮流程，**每份文档进入终稿前各走一遍**。

**第 1 轮：按演示脚本逐幕核对数字**

拿 SRS §8.12 的 13 步，一幕一幕走完所有文档里的**算例 / 验算 / AC 期望值**，逐条问一句：**「这一步在演示路径上走得到吗？」**

| 核对动作 | 判据 |
|---|---|
| 走 §8.12 的每一步，比对本文件 §6.4 的验算与各文档的 AC 期望值 | 数字必须逐位一致；不一致的当场定位是谁的错 |
| 凡**在演示路径上走不到**的分支 | **必须显式标注「非演示路径」**，不得让人照着它去演示 |
| 凡演示会**撞上异常分支**的步骤 | 把期望的**错误码与文案**一并写出来，不要只写「失败」 |

> 本轮的直接产物就是验算④ 的标注：它的数字全对，但演示走到那一步时库存已降至 13，撞的是 BR-RV-03 的 409。**若不标注，照它准备演示的人会期待 `18.0000`。**

**第 2 轮：按角色核对可见性**

拿三个角色（**ADMIN / WAREHOUSE / SALES**）分别过一遍**每个报表与每个字段**，逐条问一句：**「只有一个人的时候，这条断言还成立吗？」**

| 核对动作 | 判据 |
|---|---|
| 三角色 × 各报表 / 字段矩阵（本文件 §6.4.5） | 与 SRS 的可见性口径逐格比对 |
| 凡用到「**两者不同**」的断言 | 一律改写为**守恒式**（如 `SALES_A + SALES_B = ADMIN`），并写明前置条件 |
| 凡**单人场景下也成立**的断言 | **禁止断言「与 ADMIN 不同」** —— 单人时两者本就该相等，那样会把正确行为判为失败 |

> 本轮的直接产物是 AC-3.12.15 的改写：原写法「ADMIN 与 SALES 的总额必须不同」用演示数据跑就会挂——**D24 全程只有一名销售员开单，此时两者相同才是正确行为**。改为三断言（不等 / 不等 / **加法守恒**）后，既不误报，还能定位是漏算还是重复算。

**两轮的共同要求**：走查**必须比对外文件**（演示脚本 §8.12、SRS 的 AC、各文档的行数版本），**不能只读自己这一份**——这两个问题都是交叉比对才暴露的，任何一份文档单独看都发现不了。

---

## 一、系统总体架构

### 1.1 架构模式选型

本系统采用**前后端分离 + 单体后端（Monolith）+ 分层架构（Layered Architecture）**的组合模式。

| 维度 | 结论 | 一句话理由 |
|---|---|---|
| 前后端关系 | **分离**（前端独立工程 `easy-stock-web`，后端独立工程 `easy-stock-server`，通过 HTTP JSON 通信） | 见 §9.1 决策说明 |
| 后端形态 | **单体**，不拆微服务 | 单一部署单元、单数据库、无跨服务事务需求；拆微服务带来的注册中心、网关、链路追踪成本与作业收益完全不成比例 |
| 后端内部结构 | **五层分层**（表现层 / 接口层 / 横切层 / 业务层 / 数据访问层 / 数据层） | 分层清晰是评分项，也是答辩时能讲清楚的架构证据 |
| 缓存中间件 | **不引入 Redis**（D8 配套决策，见 site-spec §6.2） | 单实例部署，本地 `ConcurrentHashMap` 足够（P2） |
| 定时任务 | **Spring `@Scheduled`** 进程内调度，不引入 Quartz / XXL-Job | 作业级一个定时扫描任务，引调度中心属于过度设计 |

### 1.2 系统总体架构图

```mermaid
graph TD
    subgraph CLIENT["① 客户端"]
        B["浏览器 Chrome / Edge<br/>Vue Router 动态路由 + Pinia 状态"]
    end

    subgraph WEB["② 前端层 · easy-stock-web · Vite 5 · :5173"]
        V["views · 15 个页面"]
        CP["components · ProTable / SearchBar / OrderFormDrawer / StatusTag"]
        DR["directives/permission.js<br/>v-permission 按钮级显隐（体验优化层）"]
        AX["api/request.ts · Axios 拦截器<br/>注入 Authorization: Bearer token<br/>统一解包 data · 401 跳登录 · 错误码提示"]
    end

    subgraph GATE["③ 网关 / 拦截层 · easy-stock-server · :8080"]
        CR["WebMvcConfig<br/>CORS 配置 + 拦截器注册 + /api 路由"]

        JI["JwtInterceptor · HandlerInterceptor<br/>校验签名与有效期 → 写入 UserContext（ThreadLocal）"]
        PA["PermissionAspect · @Around 环绕通知<br/>读取 @RequirePermission 权限码并比对"]
        LA["LogAspect · @Log 环绕通知<br/>耗时统计 + password 脱敏 → sys_operation_log"]
    end

    subgraph BIZ["④ 接口层 + 业务层"]
        CT["controller · 14 个 Controller · 69 个接口"]
        SV["service / service.impl · 8 个业务模块<br/>@Transactional 事务边界 · 状态机 · 移动加权成本计算"]
        JB["job/StockAlertJob · @Scheduled cron 0 0 9 * * ?<br/>库存预警扫描（可由 /api/alerts/scan 手动触发）"]
        EH["GlobalExceptionHandler · @RestControllerAdvice<br/>统一响应包装 + 错误码下发"]
    end

    subgraph DAO["⑤ 数据访问层"]
        MP["mapper 接口 · MyBatis-Plus 3.5.6<br/>分页插件 / 逻辑删除 / 元对象自动填充"]
        XM["resources/mapper/*.xml<br/>报表聚合与联表手写 SQL"]
    end

    subgraph DATA["⑥ 数据层"]
        DB[("MySQL 8.0 · 库名 easy_stock<br/>14 张表 · InnoDB · utf8mb4")]
    end

    B -->|"用户点击"| V
    V --> CP
    V --> DR
    CP --> AX
    AX -->|"HTTP JSON · /api/**"| CR
    CR --> JI
    JI -->|"token 缺失 / 过期 → 401"| AX
    JI --> PA
    PA -->|"权限码不匹配 → 403"| AX
    PA --> LA
    LA --> CT
    CT --> SV
    SV --> MP
    MP --> XM
    XM --> DB
    JB -->|"定时扫描 或 手动触发"| SV
    SV -.->|"抛出 BizException / Exception"| EH
    CT -.-> EH
    EH -->|"{code, message, data}"| AX
```

### 1.3 请求链路说明（以「ADMIN 审核通过一张销售出库单」为例）

一次请求从浏览器发出到库存扣减落库，共经过 **11 个环节**，每个环节职责单一、可单独答辩：

| # | 环节 | 位置 | 做了什么 | 失败时 |
|---|---|---|---|---|
| 1 | 用户点击「审核通过」 | `views/sale/outbound/index.vue` | 按钮加 `loading` 并防抖，禁止双击 | — |
| 2 | 发起请求 | `src/api/outbound.ts` → `src/api/request.ts` | Axios 请求拦截器注入 `Authorization: Bearer <token>` | 无 token 直接跳登录 |
| 3 | Vite 代理转发 | `vite.config.ts` | `/api` → `http://localhost:8080`，开发环境零跨域 | — |
| 4 | CORS 与拦截器注册 | `config/WebMvcConfig` | 匹配 `/api/**`，放行 `/api/auth/login` 与 Knife4j 资源 | — |
| 5 | **JWT 鉴权** | `security/JwtInterceptor` | 解析 token → 校验签名与过期 → 把 `userId / roleCode / permissions` 写入 `UserContext`（ThreadLocal） | 抛 401，前端清 token 跳登录 |
| 6 | **权限校验** | `security/PermissionAspect` | 环绕通知读取方法上的 `@RequirePermission("outbound:audit")`，与 UserContext 中的权限码集合比对 | 不在集合内抛 403 |
| 7 | **操作日志环绕** | `aspect/LogAspect` | 记录开始时间，方法返回/抛异常后落 `sys_operation_log`（含耗时、URL、参数脱敏） | 日志失败不影响主流程 |
| 8 | 参数绑定与校验 | `OutboundOrderController` | `@Valid` + `@RequestBody`，把 `pass / remark` 绑定为 DTO | 校验失败抛 400 |
| 9 | **业务执行（事务边界）** | `OutboundOrderServiceImpl#audit` | ① 校验单据必须是待审核态；② 逐条明细 CAS 扣库存；③ 写 `inv_transaction` 流水（含 `unit_cost` 成本快照）；④ 单据状态 `1→2` 用 `UPDATE ... WHERE status = 1` 收口 | 任一环节抛 `BizException(409)`，**整个事务回滚** |
| 10 | 持久化 | `BizOrderMapper` / `InvStockMapper` / `InvTransactionMapper` | MyBatis-Plus 单表操作 + 复杂查询走 XML | SQL 异常被全局处理器兜底为 500 |
| 11 | 响应返回 | `GlobalExceptionHandler` / 正常返回 | 统一包装成 `{code:0, message:"操作成功", data:null}` | 异常时按错误码表下发 `code + message` |

**链路的三个关键设计点**

1. **认证（第 5 步）与授权（第 6 步）分离**：认证只回答「你是谁」，授权只回答「你能不能做」。两者分属拦截器与 AOP，代码上互不耦合，答辩时可以分别指向两个类。
2. **日志切面（第 7 步）在权限校验之后**：这样 403 请求不会被无差别记录，日志表里留下的都是「已通过鉴权、真正触达业务」的操作，审计价值更高。
3. **事务边界（第 9 步）严格收在 Service 方法上**：「库存扣减 + 流水写入 + 单据状态变更」必须在同一个事务里，三者任何一项失败都必须整体回滚——这是 `inv_stock` 与 `inv_transaction` 能对得上的唯一保障。

### 1.4 架构约束（开发必须遵守）

| 约束 | 说明 |
|---|---|
| 前端不得硬编码菜单 | 侧边菜单与按钮权限一律来自 `POST /api/auth/login` 返回的 `menus[]` 与 `permissions[]`（site-spec §5.3） |
| 前端隐藏 ≠ 安全 | `v-permission` 只做体验优化，**后端 `@RequirePermission` 是唯一权威**（site-spec §2.3） |
| Controller 不写业务规则 | Controller 只做参数校验与结果装配，判断「能不能审核」这类规则全部下沉到 Service |
| 跨模块调用走 Service 接口 | 例如报表模块需要出库数据，调用 `OutboundOrderService` 的方法，不得直接引用其 Mapper |
| 统一响应包装 | 所有接口（含登录）返回 `{code, message, data}`，不允许出现裸对象或裸字符串 |
| 单一数据源 | 库存真相在 `inv_stock`（余额）与 `inv_transaction`（台账），任何页面不得自行累加推算 |

---

## 二、技术架构分层

### 2.1 分层总览

系统共分 **六层**（表现层在前端进程，其余五层在后端进程）：

| 层次 | 职责 | 技术组件 | 关键类 / 包命名 | 明确禁止 |
|---|---|---|---|---|
| **表现层**<br/>Presentation | 页面渲染、路由与动态菜单、全局状态、交互反馈、图表可视化、按钮级权限显隐 | Vue 3.4 + `<script setup>` + **TypeScript**（D4）、Vite 5、Element Plus 2.7、Pinia 2、Vue Router 4、Axios 1、ECharts 5、dayjs、nprogress | `src/views/**`、`src/components/**`、`src/stores/{user,app}.ts`、`src/router/index.ts`、`src/directives/permission.ts` | 禁止在 `views` 里散落 `axios` 直接调用（必须经 `src/api/*.ts`）；禁止引入第二套 UI 框架（Bootstrap / Tailwind） |
| **接口层**<br/>Controller | 接收 HTTP 请求、URL 与 Body 绑定、`@Valid` 参数校验、调用 Service、装配 VO | Spring Web MVC、`spring-boot-starter-validation`、Knife4j 4.x（OpenAPI3）、EasyExcel 4.x（导出） | `com.easystock.controller.*Controller`（14 个）、`domain.dto.*`、`domain.vo.*` | 禁止写 `if (status == 1)` 这类业务判断；禁止直接注入 Mapper |
| **横切层**<br/>Cross-Cutting | 认证、授权、操作日志、全局异常、跨域、JSON 序列化 | `HandlerInterceptor`、Spring AOP、`@RestControllerAdvice`、`WebMvcConfig` | `security/{JwtUtil, JwtInterceptor, RequirePermission, PermissionAspect, UserContext}`、`aspect/LogAspect`、`annotation/Log`、`common/GlobalExceptionHandler`、`config/*` | 禁止在切面里抛业务异常以外的原始异常；`UserContext` 使用后必须在 `finally` 中 `remove()` |
| **业务层**<br/>Service | 业务规则、状态机流转、库存与移动加权成本计算、事务边界、预警扫描 | Spring 声明式事务 `@Transactional`、自定义枚举状态机、Spring `@Scheduled` | `com.easystock.service.*Service` + `service.impl.*ServiceImpl`、`domain.enums.{OrderTypeEnum, OrderStatusEnum, AlertTypeEnum, BizTypeEnum, GroupByEnum}`、`job/StockAlertJob` | 禁止在 Service 里出现 `HttpServletRequest`；禁止吞异常（`catch` 后不打日志不抛出） |
| **数据访问层**<br/>Mapper | 单表 CRUD、分页查询、复杂联表与聚合 SQL | **MyBatis-Plus 3.5.6**（`PaginationInnerInterceptor`、`MetaObjectHandler` 自动填充、`@TableLogic` 逻辑删除） | `com.easystock.mapper.*Mapper`、`resources/mapper/*.xml` | 禁止在 XML 里用 `${}` 拼接参数（见 §7.6）；禁止 `SELECT *`（字段显式列出） |
| **数据层**<br/>Data | 数据持久化、事务与行级锁、索引加速 | MySQL 8.0，库 `easy_stock`，InnoDB，`utf8mb4 / utf8mb4_general_ci` | `resources/db/schema.sql`（只含 DDL，不含任何 INSERT） | 禁止物理删除（全表 `del_flag` 逻辑删除）；`inv_transaction` 只追加，禁止 UPDATE 与 DELETE |

### 2.2 分层调用规则

```mermaid
graph TD
    A["表现层 views / components"] --> B["api/*.ts"]
    B --> C["接口层 Controller"]
    C --> D["业务层 Service 接口"]
    D --> E["业务层实现 ServiceImpl（事务边界）"]
    E --> F["数据访问层 Mapper"]
    F --> G[("数据层 MySQL")]
    X["横切层<br/>JwtInterceptor / PermissionAspect / LogAspect / GlobalExceptionHandler"] -.->|"环绕 C、E"| C
    X -.-> E
    J["job.StockAlertJob"] --> D
    H["表现层禁止直接访问 Mapper 或数据库"]:::red
    classDef red fill:#FEE4E2,stroke:#F04438,color:#B42318
```

**四条铁律**

1. **只能上层调下层**，禁止反向依赖（Service 不得感知 Controller 与 HTTP 协议）。
2. **同层可横向调用，但必须走接口**：采购模块要读商品档案，注入 `ProductService` 接口而非 `ProductMapper`。
3. **实体不外泄**：Controller 层对外的入参是 `DTO`、出参是 `VO`，`domain.entity` 只在 Service 与 Mapper 之间流转（`sys_user.password` 因此天然不会出现在任何响应里）。
4. **横切层不参与业务决策**：切面只做「校验 / 记录 / 兜底」，不修改业务数据。

### 2.3 各层关键类清单（与 site-spec §7.2 目录结构一一对应）

| 层 | 包 / 目录 | 关键类或文件 | 数量 |
|---|---|---|---|
| 表现层 | `src/views` | `login`、`dashboard`、`base/{product,category,supplier,customer}`、`purchase/inbound`、`sale/outbound`、`inventory/{stock,alert,stocktaking,transaction}`、`report/{sales,profit}`、`system/user`、`error/{404,403}` | 15 页 |
| 表现层 | `src/components` | `ProTable`、`SearchBar`、`StatCard`、`charts/{TrendChart,PieChart}`、`OrderFormDrawer`、`OrderDetailDrawer`、`ProductSelect`、`StatusTag`、`SvgIcon` | 9 组 |
| 表现层 | `src/api` | `auth`、`dashboard`、`category`、`product`、`supplier`、`customer`、`inbound`、`outbound`、`stocktake`、`inventory`、`alert`、`report`、`user`、`role`、`log` | 15 个文件 |
| 接口层 | `com.easystock.controller` | `Auth`、`Dashboard`、`Category`、`Product`、`Supplier`、`Customer`、`InboundOrder`、`OutboundOrder`、`Stocktake`、`Inventory`、`Alert`、`Report`、`User`、`Role` | **14 个 Controller**<br/>（`LogController` 已随 **D44** 删除：`/api/logs` 无前端入口、无角色持有 `log:view`；审计留痕改由 `aspect/LogAspect` 写 `sys_operation_log` 表，对外不提供查询） |
| 横切层 | `com.easystock.security` | `JwtUtil`、`JwtInterceptor`、`RequirePermission`、`PermissionAspect`、`UserContext` | 5 个 |
| 横切层 | `com.easystock.aspect` / `annotation` / `common` | `LogAspect`、`@Log`、`Result`、`PageResult`、`PageQuery`、`BizException`、`ErrorCode`、`GlobalExceptionHandler` | 8 个 |
| 横切层 | `com.easystock.config` | `WebMvcConfig`（CORS + 拦截器）、`MybatisPlusConfig`（分页插件 + 元对象填充）、`ScheduleConfig`（`@EnableScheduling`）、`Knife4jConfig` | 4 个 |
| 业务层 | `com.easystock.service` | 按 §三 的 8 个模块划分，每模块 `XxxService` + `impl/XxxServiceImpl` | 8 组 |
| 业务层 | `com.easystock.job` | `StockAlertJob`（库存预警扫描） | 1 个 |
| 数据访问层 | `com.easystock.mapper` + `resources/mapper` | 与 14 张表对应的 Mapper 接口，报表与联表查询集中在 XML | 14+ |
| 数据层 | `resources/db` | `schema.sql`（14 张表 DDL，无 INSERT） | 1 个 |

---

## 三、模块划分

### 3.1 模块划分原则

按**业务域（Business Domain）**而非技术职能划分模块，共 8 个模块，与 site-spec §3 的菜单结构、§5 的接口分组严格对齐。划分依据：

1. **单一职责**：一个模块只对一个业务闭环环节负责（如「采购」只管入库单，不管库存余额怎么算）。
2. **依赖方向单向**：档案 → 单据 → 库存 → 报表，上层可依赖下层，反向禁止。
3. **对外暴露接口，内部隐藏实现**：模块间只通过 `XxxService` 接口通信。

### 3.2 模块清单

| # | 模块 | 后端包 / Service | 前端路由 | 包含的功能点 | 依赖的接口分组 | 接口数 | 依赖的其他模块 |
|---|---|---|---|---|---|---|---|
| M1 | **权限模块** | `com.easystock.security`<br/>`AuthService` | `/login` | 登录签发 JWT、获取用户信息、登出、修改密码；运行时鉴权（拦截器 + 权限注解）；操作日志切面 | `/api/auth/*` | **4** | 系统模块（读取 `sys_role_permission`） |
| M2 | **档案模块** | `CategoryService`<br/>`ProductService`<br/>`SupplierService`<br/>`CustomerService` | `/base/product`<br/>`/base/category`<br/>`/base/supplier`<br/>`/base/customer` | 商品 CRUD（含安全库存阈值、建档同步生成 `inv_stock` 零库存行）、分类两级树、供应商 CRUD、客户 CRUD、编码唯一性校验、关联数据删除保护 | `/api/categories/*` 5<br/>`/api/products/*` 6<br/>`/api/suppliers/*` 6<br/>`/api/customers/*` 6 | **23** | 无（最底层主数据） |
| M3 | **采购模块** | `InboundOrderService` | `/purchase/inbound` | 采购入库单新建/编辑/删除（仅草稿）、提交审核（`0→1`）、**审核通过（`1→2`，库存↑ + 按 BR-IN-04 重算移动加权成本 + 生成 INBOUND 流水）**、驳回、**冲销（`2→3`，按 BR-RV-02 逆运算回退库存与成本 + 生成 REVERSE 反向流水）** | `/api/inbound-orders/*` | **8** | 档案模块、库存模块 |
| M4 | **销售模块** | `OutboundOrderService` | `/sale/outbound` | 销售出库单新建/编辑/删除（仅草稿）、提交审核、**审核通过（`1→2`，BR-OUT-03 防超卖四层扣库存 + 生成 OUTBOUND 流水 + BR-OUT-05 成本双写快照到 `biz_order_item` 与 `inv_transaction`）**、驳回、冲销（`2→3`，库存加回，**不重算成本**） | `/api/outbound-orders/*` | **8** | 档案模块、库存模块 |
| M5 | **盘点模块** | `StocktakeService` | `/inventory/stocktaking` | 按分类生成盘点单（自动带出账面数快照）、保存实盘数（后端算差异）、提交审核、**审核通过（`1→2`，按盘盈/盘亏生成 `STOCKTAKE_PROFIT` / `STOCKTAKE_LOSS` 调整流水并把库存校正为实盘数）**、删除草稿 | `/api/stocktakes/*` | **7** | 档案模块、库存模块 |
| M6 | **库存模块** | `InventoryService`<br/>`AlertService`<br/>`job/StockAlertJob` | `/inventory/stock`<br/>`/inventory/alert`<br/>`/inventory/transaction` | 实时库存分页查询（冗余返回 `alertFlag`）、库存流水台账查询、**库存预警扫描定时任务（每日 09:00）+ 手动扫描 `POST /api/alerts/scan`**、预警处理（`0→1`） | `/api/inventory/*` 2<br/>`/api/alerts/*` 3 | **5** | 档案模块（读取商品阈值） |
| M7 | **报表模块** | `DashboardService`<br/>`ReportService` | `/dashboard`<br/>`/report/sales`<br/>`/report/profit` | 工作台汇总（今日/本月销售额、待审数、预警数、近 7 日趋势、TOP5 商品、待办清单）、销量报表（按商品/分类/客户/月份分组 + 趋势）、利润报表（仅 ADMIN，见 D10）、Excel 导出；**统计口径：只计 `status=2`，已冲销 `status=3` 不计入**（见 §6.4.4） | `/api/dashboard/*` 1<br/>`/api/reports/*` 4 | **5** | 采购、销售、库存模块（只读聚合） |
| M8 | **系统模块**（后端 3 服务 / 前端 1 页） | `UserService`<br/>`RoleService`<br/>`LogService`（仅接口） | `/system/user`（**无 `/system/log`**，D5 / D41） | 用户 CRUD（BCrypt 加密、禁删自己与唯一管理员）、启停、角色列表、权限树、角色权限勾选配置（全量覆盖）、操作日志查询 | `/api/users/*` + `/api/roles/*` 9 | **9** | 无（数据被权限模块读取）<br/>（`/api/logs` 已随 D44 删除，AOP 仍落 `sys_operation_log`，但不再对外提供查询） |

> **接口数合计：4 + 23 + 8 + 8 + 7 + 5 + 5 + 9 = 69**，与 site-spec §5（D44 删除 `/api/logs` 后）的 69 个接口完全一致，无遗漏、无重复。

### 3.3 模块关系图

> **箭头方向 = 依赖方向**（`A --> B` 表示 A 调用 B 的能力或数据）。

```mermaid
graph TD
    SEC["M1 权限模块 auth<br/>4 个接口<br/>JWT 签发 / 拦截器 / 权限注解 / 日志切面"]
    BASE["M2 档案模块 base<br/>23 个接口<br/>商品 · 分类 · 供应商 · 客户"]
    PUR["M3 采购模块 purchase<br/>8 个接口 · 入库单 INBOUND"]
    SAL["M4 销售模块 sale<br/>8 个接口 · 出库单 OUTBOUND"]
    STK["M5 盘点模块 stocktake<br/>7 个接口 · 盘点单 STOCKTAKE"]
    INV["M6 库存模块 inventory<br/>5 个接口<br/>余额 · 台账 · 预警 + 定时任务"]
    RPT["M7 报表模块 report<br/>5 个接口<br/>工作台 · 销量 · 利润"]
    SYS["M8 系统模块 system<br/>10 个接口<br/>用户 · 角色权限 · 操作日志"]

    SEC -.->|"认证 / 授权 / 埋点（横切全部模块）"| BASE
    SEC -.-> PUR
    SEC -.-> SAL
    SEC -.-> STK
    SEC -.-> INV
    SEC -.-> RPT
    SEC -.-> SYS

    PUR -->|"读商品与供应商主数据"| BASE
    SAL -->|"读商品与客户主数据"| BASE
    STK -->|"读商品与分类快照"| BASE
    INV -->|"扫描商品 min/max 阈值"| BASE

    PUR -->|"审核过账：库存↑ + 重算移动加权成本 + 写流水"| INV
    SAL -->|"审核过账：CAS 扣库存 + 按移动加权价结转成本 + 写流水"| INV
    STK -->|"审核过账：按盘盈盘亏校正库存 + 写流水"| INV

    RPT -->|"聚合入库金额与成本"| PUR
    RPT -->|"聚合出库金额与 unit_cost 快照"| SAL
    RPT -->|"聚合流水与库存总值"| INV

    SEC -->|"运行时读取 角色-权限关系"| SYS

    classDef cross fill:#E7F6EF,stroke:#12B76A,color:#067647
    class SEC cross
```

> 上图中「M1 权限模块」以虚线连接全部模块，表示它是**横切关注点**：任何模块的接口请求都要先过 `JwtInterceptor` 与 `PermissionAspect`。它的数据来源（角色—权限关系）由 M8 系统模块维护，运行时由 M1 读取。

### 3.4 模块间调用规则

| 规则 | 说明 |
|---|---|
| 单据模块改库存，必须经库存模块 | 采购/销售/盘点审核过账时调用 `InventoryService` 的方法完成「余额更新 + 流水写入」，**不得自己写 `inv_stock` 的 UPDATE**，否则流水与余额的一致性无法保证 |
| 报表模块只读，不写业务数据 | 报表模块的 Service 方法一律不加写操作，允许加 `@Transactional(readOnly = true)` 提示数据库优化 |
| 档案模块是唯一主数据出口 | 商品名称、规格、单位、参考价格在单据明细里做**快照冗余**（`biz_order_item.product_name` / `unit_price`），商品改名不污染历史单据 |
| 定时任务归属库存模块 | `StockAlertJob` 只调用 `AlertService.scan()`，扫描逻辑与手动触发接口 `POST /api/alerts/scan` 复用同一个方法，保证两条路径行为一致 |
| 模块间不共享 Entity 的可变状态 | 跨模块传递用 VO/DTO，避免一个模块改了对象属性影响另一个模块 |

---

## 四、部署架构

### 4.1 环境清单

| 环境 | 用途 | 前端 | 后端 | 数据库 | 访问方式 |
|---|---|---|---|---|---|
| **开发环境** | 日常编码与联调 | 本机 `npm run dev`（Vite Dev Server，`http://localhost:5173`），`/api` 经 Vite proxy 转发到 8080 | 本机 IDEA 直接运行 `EasyStockApplication.main()`，`http://localhost:8080` | 本机 MySQL 8.0（`localhost:3306`，库 `easy_stock`） | 单人本机访问 |
| **演示环境** | 答辩现场演示 | 同一台笔记本：`npm run build` 产出 `dist/`，用 `vite preview --port 5173`（或 `npx serve dist`）托管 | `mvn clean package -DskipTests` 打 `easy-stock-server.jar`，`java -jar` 启动 | 同机 MySQL 8.0 实例 | 笔记本直连投影；如需其他设备访问，改用局域网 IP 并开放端口 |
| 生产环境 | **不涉及** | — | — | — | 本系统为课程作业，不实施生产部署 |

### 4.2 部署架构图

```mermaid
graph TB
    subgraph PC["演示笔记本 · Windows 10/11（单台物理机）"]
        subgraph FRONT["前端运行时"]
            NR["Node.js 18+<br/>vite preview 托管 dist/<br/>:5173"]
            PX["Vite proxy<br/>/api → http://localhost:8080"]
        end
        subgraph BACK["后端运行时"]
            JV["JRE / JDK 17"]
            JAR["easy-stock-server.jar<br/>Spring Boot 内嵌 Tomcat<br/>:8080"]
            SCH["@Scheduled 进程内调度<br/>每日 09:00 预警扫描"]
        end
        subgraph STORE["存储"]
            MY[("MySQL 8.0 :3306<br/>库 easy_stock · 14 表")]
            FS["本地文件系统<br/>upload/ 商品图片"]
        end
        DOC["Knife4j /doc.html<br/>接口文档（答辩现场演示）"]
    end

    BR["浏览器"] -->|"http://localhost:5173"| NR
    NR --> PX
    PX -->|"http://localhost:8080/api/**"| JAR
    JAR --> JV
    JAR --> SCH
    JAR -->|"JDBC · HikariCP 连接池"| MY
    JAR --> FS
    BR -->|"http://localhost:8080/doc.html"| DOC
    ADMIN["答辩教师机（可选）<br/>同一局域网"] -.->|"http://192.168.x.x:5173"| NR
```

### 4.3 启动顺序与端口约定

| 顺序 | 步骤 | 验证方式 |
|---|---|---|
| 1 | 启动 MySQL 8.0，执行 `resources/db/schema.sql` 建库建表 | `SHOW TABLES;` 应返回 14 张表；**DDL 中不含任何业务数据 INSERT**（D9） |
| 2 | 启动后端 `EasyStockApplication`（端口 **8080**） | 浏览器打开 `http://localhost:8080/doc.html` 能看到 Knife4j 接口清单 |
| 3 | 启动前端 `npm run dev`（端口 **5173**） | 打开 `http://localhost:5173` 出现登录页；登录后能取到 `menus[]` |
| 4 | 首次使用：用管理员账号登录，在「系统管理 → 用户管理」录入仓管员与销售员账号（D9：全部由页面录入） | 三个演示账号可分别登录并看到不同菜单 |

> **端口约定**：前端 5173、后端 8080、MySQL 3306，三个端口写死在 `vite.config.ts` 与 `application.yml` 中，中途不修改，避免联调期出现「端口打架」的低级故障。

### 4.4 为什么不做容器化部署（Docker / K8s）

| 维度 | 容器化方案 | 本机直连方案 ✅ | 结论 |
|---|---|---|---|
| **作业目标匹配度** | 容器化属于运维工程能力，课程评分关注点在「需求分析 → 设计 → 编码 → 数据库 → 界面」 | 直连部署把全部时间留给功能与文档 | 直连胜出 |
| **环境依赖** | 需装 Docker Desktop（Windows 上依赖 WSL2 / Hyper-V，机房机器常因虚拟化未开启而装不上） | 只需 JDK 17 + Node 18 + MySQL 8 三件套 | 直连胜出 |
| **答辩风险** | 现场若需 `docker pull` 或镜像构建，网络不通即演示失败；且排查容器网络问题的时间不可控 | `java -jar` + `vite preview` 两条命令，10 秒内可重启 | 直连胜出 |
| **故障定位** | 容器内的日志、数据库连接需要额外 exec / 端口映射 | IDEA 控制台直接看堆栈，断点可直接打 | 直连胜出 |
| **技术展示** | 容器化本身能加分 | 本项目的加分点放在「CAS 防超卖 + 移动加权成本 + 统一单据模型」三处技术深度上 | 直连胜出（加分点已足够，不靠运维堆料） |
| **单实例事实** | 微服务/容器编排的价值在于横向扩展与多实例编排 | 本系统单体、单实例、无 Redis、无消息队列，容器编排无对象可编 | 直连胜出 |

**折中方案（可选，P2）**：若确实想展示工程化能力，可提供一份 `Dockerfile`（仅打包后端 jar 与前端 dist）与 `docker-compose.yml`（后端 + MySQL 两个服务）放进仓库根目录作为「部署方案展望」，但**演示环境仍走本机直连**，不把答辩风险押在容器上。同时在答辩 PPT 的「后续规划」页写明——把不做的东西讲成「有计划地不做」，本身就是工程判断力的体现。

### 4.5 配置与环境隔离

| 配置项 | 开发环境 `application-dev.yml` | 演示环境 `application.yml` |
|---|---|---|
| 数据库连接 | `jdbc:mysql://localhost:3306/easy_stock` | 同左（同一台机器，无需切库） |
| 端口 | `server.port: 8080` | 同左 |
| JWT 密钥 | 写在配置文件中（`jwt.secret`），**不硬编码在 Java 代码里**（site-spec §6.2） | 同左 |
| CORS 允许来源 | `http://localhost:5173` | 追加局域网地址；推荐实际走 Vite proxy，从源头消灭跨域 |
| Knife4j | 开启（`/doc.html`） | 开启（答辩现场演示接口清单） |
| SQL 日志 | 开启（`log-impl: StdOutImpl`），方便联调 | 关闭，减少控制台噪音 |
| 定时任务 cron | `0 0 9 * * ?`，同时提供 `POST /api/alerts/scan` 手动触发 | 同左；**答辩现场靠手动扫描接口立刻造出预警数据**，不等第二天 |

#### 4.5.1 配置项清单（照抄即可，不用再翻文档找键名）

> 后端 `easy-stock-server/src/main/resources/application.yml`（`spring.profiles.active=dev` 时叠加 `application-dev.yml`）

| 键 | 示例值 | 说明 | 必改 |
|---|---|---|---|
| `server.port` | `8080` | 后端端口，前端 Vite proxy 指向它 | 否 |
| `spring.datasource.url` | `jdbc:mysql://localhost:3306/easy_stock?useUnicode=true&characterEncoding=utf8&serverTimezone=Asia/Shanghai` | 库名固定 `easy_stock`；`serverTimezone` 不写会差 8 小时 | 部署时 |
| `spring.datasource.username` / `password` | `root` / 你的本机密码 | 账号密码 | **是** |
| `spring.datasource.driver-class-name` | `com.mysql.cj.jdbc.Driver` | MySQL 8 驱动 | 否 |
| `spring.datasource.druid.initial-size` / `max-active` | `5` / `20` | 连接池；演示量级够用 | 否 |
| `mybatis-plus.configuration.map-underscore-to-camel-case` | `true` | 下划线转驼峰，关闭会导致 `avgCost` 全为 null | 否 |
| `mybatis-plus.configuration.log-impl` | `org.apache.ibatis.logging.stdout.StdOutImpl`（dev）/ 不配（prod） | SQL 日志 | dev 开、prod 关 |
| `jwt.secret` | 32 位以上随机串 | **不得硬编码在 Java 里**（site-spec §6.2）；泄露＝可伪造任意角色 token | **是** |
| `jwt.expire-hours` | `8` | token 有效期 | 否 |
| `easy-stock.bootstrap.admin-password` | `123456` | **首个 admin 的初始口令**（D40），只在建号时读取一次 | 建议改 |
| `easy-stock.alert.cron` | `0 0 9 * * ?` | 预警扫描定时（每天 09:00）；也可 `POST /api/alerts/scan` 手动触发 | 否 |
| `knife4j.enable` | `true` | `/doc.html`，答辩现场演示接口清单 | 否 |
| `file.upload-dir` | `./uploads` | 商品图存放目录（可选功能） | 部署时 |

> 前端 `easy-stock-web/.env.development` / `.env.production`

| 键 | dev | prod | 说明 |
|---|---|---|---|
| `VITE_API_BASE_URL` | `/api`（走 Vite proxy） | 后端真实地址 | 换域名时改这里 |
| `VITE_DEMO_ACCOUNT_ENABLED` | `'true'` | `'false'` | 登录页一键填充区块开关（D28）；**必须写 `=== 'true'` 判断，环境变量是字符串** |
| `VITE_PROXY_TARGET` | `http://localhost:8080` | — | `vite.config.ts` 里 proxy 的 target |
| `easy-stock.cors.allowed-origins` | `http://localhost:5173` | CORS 允许来源；**dev / prod 取值不同**（§4.5 表格里有差异，原 13 键清单漏列此项） | 是 |
| `easy-stock.bootstrap.admin-username` | `admin` | **D40** 引导管理员的用户名 | 否 |
| `easy-stock.bootstrap.admin-real-name` | `系统管理员` | **D40** 引导管理员的姓名 | 否 |

> **配置键合计 16 个**（原清单 13 个 + 骨架落地时补的上表末三行）。

> ⚠ 三条**不存在**的配置：① 没有 `demo.*` 一键填充后端配置（D28 纯前端）；② 没有多数据源；③ 没有 Redis（token 无状态、无缓存需求）。

---

## 五、接口设计概览

> 本节是 site-spec.md §5「接口契约表（69 个接口，D44）」的**概要级索引**，不重复逐接口的字段定义。开发时以 §5 的逐条契约为唯一事实来源，本节只回答「风格、包装、分页、错误码、分组统计」五个横切问题。

### 5.1 RESTful 风格约定

| 约定项 | 规范 | 示例 |
|---|---|---|
| Base Path | `/api` | `/api/products` |
| 资源命名 | 名词**复数**、全小写、多词用 `-` 连接 | `/api/inbound-orders`、`/api/outbound-orders` |
| 路径参数 | 资源标识放路径，筛选条件放 query | `GET /api/products/{id}`、`GET /api/products?categoryId=3` |
| 方法语义 | `GET` 查询 / `POST` 新增 / `PUT` 全量更新 / `DELETE` 逻辑删除 | `DELETE /api/products/{id}` → `del_flag = 1` |
| 状态转移动词 | 对资源的非 CRUD 动作，用**子资源动词后缀** | `POST /api/inbound-orders/{id}/submit`、`/audit`、`/reverse`、`POST /api/alerts/{id}/handle` |
| 命名风格 | 全部 `lowerCamelCase` | `pageNum`、`orderDate`、`payableAmount` |
| 时间格式 | 时间 `yyyy-MM-dd HH:mm:ss`，日期 `yyyy-MM-dd` | `createTime`、`orderDate` |
| 数值格式 | 金额单位「元」返回数字，前端 `toFixed(2)` 展示；数量返回数字 | `totalAmount: 1250.5` |
| 空值约定 | 对象为空返回 `null`，集合为空返回 `[]`，**禁止返回 null 数组** | `items: []` |
| 认证 | 除 `POST /api/auth/login` 外，全部请求需 Header `Authorization: Bearer <token>` | — |
| 幂等 | 不做幂等 Token；用「**单据状态前置校验** + `UPDATE ... WHERE status = 1` 影响行数」保证不重复过账 | 见 §6.3 |
| 接口文档 | Knife4j 4.x（OpenAPI3）自动生成 `/doc.html`，Controller 必写 `@Operation` 摘要 | 答辩现场可直接演示 |

> **关于「子资源动词」的说明（答辩备选问答）**：`POST /orders/{id}/audit` 严格来说不是纯 REST（纯 REST 要求一切皆为资源）。我们的取舍是——**状态机动作优先保证语义可读与前端调用简单**：如果用 `PUT /orders/{id} {status: 2}` 表达审核，就把「库存扣减」这个重副作用藏进了一个普通更新接口里，前端无法一眼看出这个请求会动库存。用显式动词后缀，接口清单本身就成了一份状态机文档。

### 5.2 统一响应包装

所有接口（**包括登录**）一律返回同一结构，HTTP 状态码恒为 **200**，业务成功与否由 `code` 表达：

```json
{
  "code": 0,
  "message": "操作成功",
  "data": {}
}
```

| 字段 | 类型 | 说明 |
|---|---|---|
| `code` | int | `0` 成功，非 0 为错误码（见 §5.4） |
| `message` | String | 成功时为「操作成功」；**409 业务冲突时后端必须写成一句人话，前端直接展示给用户** |
| `data` | 泛型 T | 对象 / 数组 / 分页对象 / `null` |

**为什么 HTTP 状态码恒为 200**：统一由 `code` 承载业务结果后，前端 Axios 响应拦截器只需一处分支即可处理全部错误，不必在「HTTP 错误」与「业务错误」两套机制之间切换；同时避开了部分浏览器/网关对非 200 响应的特殊处理。**副作用**是 4xx/5xx 语义被折叠进 body，因此日志与 `sys_operation_log` 里必须同时记录 `success` 与 `errorMsg`，保证排查时信息不丢。

### 5.3 分页规范

| 项 | 约定 |
|---|---|
| 入参 | `pageNum`（int，默认 1）+ `pageSize`（int，默认 10）；GET 用 query、POST 用 body 均可 |
| 出参结构 | `data = { records: [], total: 128, pageNum: 1, pageSize: 10, pages: 13 }` |
| **数组字段名** | **固定叫 `records`**，对齐 MyBatis-Plus `IPage`，前端 `ProTable` 只认这一个名字，不得改成 `list` / `rows` |
| 实现 | `MybatisPlusConfig` 注册 `PaginationInnerInterceptor(DbType.MYSQL)`；Mapper 方法入参 `Page<T>`、返回 `IPage<T>` |
| 前端封装 | `hooks/useTable.ts` 统一维护 `pageNum / pageSize / total / loading / records` |
| 不分页接口 | 下拉选择器类接口（`/select`、`/tree`）返回纯数组并限制条数（商品选择器限 20 条） |

### 5.4 错误码表（前后端共用一份）

> 搬运自 site-spec §5.1，前后端共用同一份常量：后端维护 `common/ErrorCode` 枚举，前端维护 `utils/request.ts` 中的分支映射。**任何新增错误码必须同步两处。**

| code | 含义 | 典型触发场景 | 前端处理 |
|---|---|---|---|
| `0` | 成功 | — | 正常渲染 |
| `400` | 参数校验失败 | `@Valid` 校验不通过、必填缺失、数值越界 | `ElMessage.error(message)`，`message` 内含首个错误字段描述 |
| `401` | 未登录 / Token 过期 | 无 token、签名错误、token 超过 8 小时有效期 | 清空 token → `router.replace('/login')` |
| `403` | 无权限 | 权限码不在当前用户 `permissions[]` 内 | `ElMessage.error('你没有该操作权限')` |
| `404` | 资源不存在 | 路径参数 ID 查无记录、路由未匹配 | `ElMessage.error(message)` |
| `409` | **业务冲突** | 库存不足、单据状态不允许当前操作、编码重复、存在关联数据不可删、重复处理预警、禁删自己/唯一管理员 | `ElMessage.warning(message)`，**直接把后端 message 展示给用户** |
| `500` | 系统异常 | 未捕获的运行时异常、SQL 异常 | `ElMessage.error('系统繁忙，请稍后再试')`，同时 `console.error` |

### 5.5 接口分组与数量统计

| 分组 | Base Path | 接口数 | 对应模块 | 对应前端 `src/api` 文件 |
|---|---|---:|---|---|
| 认证 | `/api/auth` | **4** | M1 权限 | `auth.ts` |
| 工作台 | `/api/dashboard` | **1** | M7 报表 | `dashboard.ts` |
| 商品分类 | `/api/categories` | **5** | M2 档案 | `category.ts` |
| 商品 | `/api/products` | **6** | M2 档案 | `product.ts` |
| 供应商 | `/api/suppliers` | **6** | M2 档案 | `supplier.ts` |
| 客户 | `/api/customers` | **6** | M2 档案 | `customer.ts` |
| 采购入库单 | `/api/inbound-orders` | **8** | M3 采购 | `inbound.ts` |
| 销售出库单 | `/api/outbound-orders` | **8** | M4 销售 | `outbound.ts` |
| 盘点单 | `/api/stocktakes` | **7** | M5 盘点 | `stocktake.ts` |
| 库存 | `/api/inventory` | **2** | M6 库存 | `inventory.ts` |
| 库存预警 | `/api/alerts` | **3** | M6 库存 | `alert.ts` |
| 报表 | `/api/reports` | **4** | M7 报表 | `report.ts` |
| 用户与角色 | `/api/users`、`/api/roles`、`/api/permissions` | **9** | M8 系统 | `user.ts`、`role.ts` |
| **合计** | — | **69** | — | 14 个文件（**`log.ts` 已随 D44 删除**） |

**接口形态分布**

| 形态 | 数量 | 说明 |
|---|---:|---|
| 查询类（`GET`） | 30 | 分页列表 13 个、树与下拉 5 个、详情 6 个、图表与汇总 3 个、系统查询 3 个（**`/api/logs` 已随 D44 删除，原 31**） |
| 新增类（`POST` 资源新增） | 8 | 分类、商品、供应商、客户、入库单、出库单、盘点单、用户 各 1 个 |
| 更新类（`PUT`） | 11 | 资源全量更新 8 个 + 改密 / 改状态 / 配置角色权限 3 个 |
| 删除类（`DELETE`） | 8 | 全部为逻辑删除，`del_flag = 1` |
| 认证与状态转移动作（`POST`） | 12 | 登录、登出 2 个 + `submit`×3、`audit`×3、`reverse`×2、`handle`×1、`scan`×1 共 10 个 |
| **合计** | **69** | 30 + 8 + 11 + 8 + 12 = 69，与 §三 八大模块求和一致（D44 后） |

---

## 六、数据库设计概览

> 本节是 `database-design.md` 的**架构视角摘要**：讲清 14 张表怎么分组、关系怎么落地、连接与事务怎么管。字段级定义以 `site-spec.md` §4 为准，索引与建表顺序以 `database-design.md` 为准。

### 6.1 表清单（14 张，按域分组）

| 域 | 表名 | 中文名 | 职责 | 写入方 |
|---|---|---|---|---|
| **权限域**<br/>（4 张） | `sys_user` | 用户表 | 账号、BCrypt 密码、单选角色、启停、最近登录 | M8 系统模块 |
| | `sys_role` | 角色表 | `ADMIN` / `WAREHOUSE` / `SALES` 三角色 | M8 系统模块（初始化 3 条） |
| | `sys_permission` | 权限表 | 目录 / 菜单 / 按钮三级，含前端路由 `path` | M8 系统模块 |
| | `sys_role_permission` | 角色权限关联表 | 角色与权限的多对多拆解 | M8 系统模块 |
| **档案域**<br/>（4 张） | `base_category` | 商品分类表 | 两级树（`parent_id` 自关联） | M2 档案模块 |
| | `base_product` | 商品表 | 主数据；**阈值 `min_stock` / `max_stock` 直接放本表**，不建独立规则表 | M2 档案模块 |
| | `base_supplier` | 供应商表 | 入库单往来对象 | M2 档案模块 |
| | `base_customer` | 客户表 | 出库单往来对象 | M2 档案模块 |
| **单据域**<br/>（2 张） | `biz_order` | 单据主表 | **统一承载** `INBOUND` / `OUTBOUND` / `STOCKTAKE` 三类单据（D6） | M3 / M4 / M5 |
| | `biz_order_item` | 单据明细表 | 明细行；盘点单复用 `book_quantity` / `diff_quantity`；出库写 `unit_cost` 成本快照 | M3 / M4 / M5 |
| **库存域**<br/>（3 张） | `inv_stock` | 实时库存表 | 余额 + **移动加权平均成本 `avg_cost`** + **`version` 乐观锁** | M6 库存模块（经单据模块调用） |
| | `inv_transaction` | 库存流水表 | **只追加，禁止 UPDATE / DELETE**；台账唯一真相 | M6 库存模块 |
| | `stock_alert_record` | 库存预警记录表 | 定时任务扫描写入，含触发时库存与阈值快照 | `StockAlertJob` |
| **日志域**<br/>（1 张） | `sys_operation_log` | 操作日志表 | 谁在何时动了什么，含耗时、IP、脱敏参数、异常摘要 | `LogAspect` 横切写入 |

**全局约定（三条硬规则）**

1. **主键统一 `bigint`，字段名统一 `id`**；金额 `decimal(12,2)`；数量 `decimal(14,3)`（支持 kg / L 等小数单位）；时间 `datetime`，由 MyBatis-Plus `MetaObjectHandler` 自动填充。
   **D12 精度连带落地（存储 4 位 / 展示 2 位）**：`inv_stock.avg_cost` `decimal(12,4)`、`biz_order_item.unit_cost` `decimal(12,4)`、**`inv_stock.total_amount` `decimal(14,4)`**。
   ⚠ **两个 `total_amount` 同名不同义，实体类勿混**：`inv_stock.total_amount` 是**库存总值**（派生值 = `quantity × avg_cost`，`decimal(14,4)`）；`biz_order.total_amount` 是**单据金额**（用户录入的业务金额，保持 `decimal(12,2)`）。
2. **全表逻辑删除** `del_flag tinyint default 0`，不做物理删除。**两个例外**：① `inv_transaction` 连逻辑删除也不用——**只追加**；② `biz_order_item` 按 **D11 不加 `del_flag`**（只加 `create_time`），因此**任何 SQL 中不得出现针对单据明细的 `AND del_flag = 0` 过滤**，明细随单据整体删除。
3. **只初始化系统级数据**（3 条角色、1 个管理员账号、菜单与按钮权限），**不预置任何业务数据**（D9）。

### 6.2 ER 关系图（简版）

> 完整带字段的 ER 图见 `database-design.md` §二。下图为**架构视角的简版**，只表达关系与基数。

```mermaid
erDiagram
    sys_role ||--o{ sys_user : "授予角色"
    sys_role ||--o{ sys_role_permission : "角色持有权限"
    sys_permission ||--o{ sys_role_permission : "权限分配给角色"
    sys_user ||--o{ sys_operation_log : "操作留痕"
    sys_user ||--o{ biz_order : "制单 / 审核"

    base_category ||--o{ base_category : "parent_id 两级树"
    base_category ||--o{ base_product : "分类下挂商品"
    base_supplier ||--o{ biz_order : "INBOUND 的 partner_id 逻辑外键"
    base_customer ||--o{ biz_order : "OUTBOUND 的 partner_id 逻辑外键"

    base_product ||--|| inv_stock : "一对一 库存余额"
    base_product ||--o{ biz_order_item : "出现在单据明细"
    base_product ||--o{ inv_transaction : "多次变动构成台账"
    base_product ||--o{ stock_alert_record : "阈值触发预警"

    biz_order ||--o{ biz_order_item : "单据头 - 明细 一对多"
    biz_order ||--o{ biz_order : "source_order_id 溯源链"
    biz_order ||--o{ inv_transaction : "审核过账生成流水"
```

**关系落地的三种方式（架构决策）**

| 方式 | 用在哪 | 理由 |
|---|---|---|
| **物理外键** | `biz_order_item.order_id → biz_order.id`、`sys_role_permission` 的两列 | 强内聚关系，明细不能脱离单据存在，用数据库约束兜底 |
| **逻辑外键 + 业务校验** | `biz_order.partner_id`（多态指向供应商或客户）、`biz_order.source_order_id` | MySQL 物理外键无法表达多态关联，由 `partner_type` 决定指向，Service 层校验存在性 |
| **逻辑外键 + 普通索引** | 其余跨域引用（`inv_transaction.product_id`、`stock_alert_record.product_id` 等） | 物理外键会让删数据时出现难定位的约束报错；跨域引用改用普通索引 + Service 校验，可维护性与性能兼得 |

### 6.3 连接与事务策略

#### 6.3.1 数据库连接

| 项 | 策略 |
|---|---|
| 连接池 | Spring Boot 默认 **HikariCP**，`maximum-pool-size` 取默认 10 即可（单实例、并发极低） |
| 连接参数 | `useUnicode=true&characterEncoding=utf8mb4&serverTimezone=Asia/Shanghai&useSSL=false` |
| 长连接风险 | 演示环境单实例短时运行，无需处理连接泄漏；`UserContext` 的 `ThreadLocal` 必须在 `finally` 中 `remove()`，防止线程复用导致用户信息串号 |
| 慢 SQL | 报表聚合走 `resources/mapper/*.xml` 手写 SQL，上线前用 `EXPLAIN` 确认走了 §五 `database-design.md` 的索引（如 `idx_type_status_date`、`idx_product_time`） |

#### 6.3.2 事务边界

| 场景 | 事务边界 | 说明 |
|---|---|---|
| **单据审核过账**（采购/销售/盘点） | `XxxServiceImpl#audit` 整个方法加 `@Transactional(rollbackFor = Exception.class)` | 「库存余额更新 + 流水写入 + 单据状态变更」必须在同一事务内，任一失败全回滚 |
| **单据冲销** | `XxxServiceImpl#reverse` 同上 | 反向流水与库存回退必须同生共死 |
| **单据新增/编辑**（主子表） | Service 方法加事务 | 头与明细一起写，明细写失败则整单回滚 |
| **档案 CRUD** | 单表操作，由 MyBatis-Plus 自动提交即可；商品新增需同步插 `inv_stock` 零库存行，**加事务** | 保证「商品建了但库存行没建」不会出现 |
| **报表查询** | `@Transactional(readOnly = true)` | 只读提示，帮助数据库优化；不加写操作 |
| **定时任务扫描** | `AlertService#scan` 整体加事务；扫描结果另写一条 `sys_operation_log`（module=「定时任务」）留痕 | 扫描中途失败不留半截预警数据 |
| **操作日志落库** | **不加事务包裹业务方法**，采用环绕通知在业务方法返回后写入 | 避免日志写入失败拖垮业务；也避免业务失败时日志随事务一起回滚（失败操作更需要留痕） |

**事务传播行为约定**：默认 `Propagation.REQUIRED`。**唯一例外**是操作日志——`LogAspect` 在业务事务之外记录，保证业务回滚后日志仍在。

#### 6.3.3 并发一致性：乐观锁（核心）

出库审核的库存扣减走「**乐观锁 CAS 条件更新 + 数据库事务 + 前置状态校验 + 前端防抖**」四层防护（对应 SRS 规则 **BR-OUT-03**，详见 site-spec §6.3）：

```sql
UPDATE inv_stock
   SET quantity = quantity - #{q}, version = version + 1
 WHERE product_id = #{productId}
   AND version    = #{version}
   AND quantity  >= #{q}      -- 防超卖的最后一道闸门
```

| 层 | 作用 | 缺失后果 |
|---|---|---|
| `quantity >= #{q}` 条件 | 即使乐观锁被绕过，也**不可能把库存扣成负数** | 演示现场出现负库存 |
| `version` 乐观锁 | 防两人同时改同一商品库存导致「丢失更新」 | 库存数据被静默覆盖 |
| `@Transactional` | 保证余额、流水、单据状态原子一致 | 三者对不上，台账失真 |
| `UPDATE biz_order SET status=2 WHERE id=? AND status=1` | 影响行数为 0 即抛异常，防重复过账 | 双击按钮导致重复入库/出库 |
| 前端 `loading` + 防抖 | 禁止双击 | 产生重复请求 |

**验收方式**：写一段 10 线程并发审核同一张出库单的测试，结果必须**有且仅有 1 条成功**，其余返回 409。测试截图进答辩 PPT。

> **⚠ 超卖判定的位置与唯一错误码（决策 D29）**
> **① 判定 100% 在后端审核过账时做**，返回 **409**；**草稿保存与提交审核不校验库存**（草稿不代表实际出库，提前校验会把「先开单、后备货」的正常业务挡在门外）。
> **② 前端禁止本地预判拦截**——不要用前端拿到的库存数去预先判断「够不够」并 disabled 提交按钮。
> **③「库存不够」全系统只有 409 一种编码**：出库超卖（本处）与冲销导致负库存（**D17 / BR-RV-03**，§6.4.3）**同源同码**，前端按同一分支处理。
>
> **对应 SRS 规则编号（引用时用编号，不写散文）**
>
> | 内容 | 编号 |
> |---|---|
> | 超卖由后端审核过账时判定：条件更新 `AND quantity >= #{q}` + 乐观锁 + 事务 | **BR-OUT-03** |
> | 前端**禁止**本地预判拦截；草稿保存与提交**均不校验库存**；绕过前端仍须被拦 | **BR-49-1** |
> | 前端**直出后端 `message`**，禁止另写一套文案 | **BR-49-2** |
> | 全系统「库存不够」只有 **409** 一种码（与冲销致负同源同码） | **BR-49-3** |
> | 为什么禁止前端预判（缓存库存 + 先查后改窗口期） | **BR-49-4** |
> | `message` 必须含**商品名 / 当前库存 / 本次数量 / 缺口**四项；**缺口 Z 由后端一次性算好整句下发，前端不拼接、不做减法**（D32） | **BR-OUT-09** |
> | 验收：保存 50 箱能存能提、只在审核时 409；文案逐字一致 | **AC-3.8.10** / **AC-3.8.11** |
>
> ⚠ **BR-49-2 与 BR-OUT-09 是一对，别只做一条**：前端直出后端文案（BR-49-2）保证了文案来源唯一；`message` 四项内容由后端整句下发（BR-OUT-09）保证了前端**不需要拼接**。若前端自行拼接，就等于又发明了一套文案，BR-49-2 也就失效了。
>
> **为什么必须禁止前端预判（附反例）**：前端预判必然是「**先查后改**」两步，而这两步之间库存可能已被他人改掉——
> ```
> T1 前端读库存 = 100（够，按钮可点）
> T2 他人审核出库 100 → 库存 = 0
> T3 本端提交 → 后端 CAS 判定失败 → 409
> ```
> 依赖前端预判的结果是：**要么把本可以成功的单据挡掉**（预判过严），**要么给了用户「能提交」的假承诺**（预判过松）。**只有后端的 CAS 条件更新是「判定与写入」原子完成的**，其余任何位置的判断都不成立。
>
> **与「前端防抖」的关系（勿混淆）**：上表第 4 层的防抖防的是**重复提交**（双击），**不是预判库存**。D29 禁止的是后者，前者保留——两者是不同目的的不同机制，删防抖会导致重复请求。

#### 6.3.4 数据一致性校验口径（三条恒等式）

> 这三条是「库存会不会算错」这一质询的标准答案，答辩前必须跑一遍自检 SQL。
> **交叉引用**：本节三条恒等式即 `requirements-spec.md` §7.4 的「数据正确性设计」验收口径，两处表述一致；若后续修订，必须同时改。

1. **余额恒等式**：对每个商品，`inv_stock.quantity` 必须等于该商品在 `inv_transaction` 中所有 `quantity` 之和；
   > ⚠ **`inv_transaction.quantity` 是有符号量**（SRS §7.2.4）：**入库为正、出库为负，`REVERSE` 与原变动符号相反**。
   > **不采用**「`quantity` 恒为正、方向看 `biz_type`」的写法——因为**余额恒等式（AC-7.3.1）与流水连续性（AC-7.3.2）都建立在有符号量之上**：只有带符号才能「直接求和」等于余额，若恒为正则每次求和都要先按 `biz_type` 判方向，两条恒等式都写不成一行。
   > 验算区一致：演示第 12 幕冲销出库单生成的 REVERSE 是 **`+185`**，把 13 顶回 198。`inv_stock.avg_cost` 必须等于**最后一次「入库过账」或「入库冲销」后**按移动加权公式重算的结果——**盘盈与盘亏不触发重算，不在该重算序列内**（D13 / BR-PD-07）。
2. **流水连续性**：同一商品相邻两条流水，「前一条的 `after_quantity`」必须等于「后一条的 `before_quantity`」，不允许断档。
3. **单据与流水对应**：每张 `status=2` 的 `biz_order`，其在 `inv_transaction` 中的流水条数必须等于该单据明细的商品种类数；`status=3`（已冲销）的单据必须存在等量的 `REVERSE` 反向流水。

> **金额侧的校验禁区（BR-STK-01 · 库存总值唯一口径）**
> `inv_stock.total_amount` **恒等于 `quantity × avg_cost`**，这是库存总值的唯一口径。**两个同名 `total_amount` 不要搞混**：这里是 `inv_stock.total_amount`（库存总值，`decimal(14,4)` 存储），不是 `biz_order.total_amount`（单据金额，`decimal(12,2)`）。
> **不要求、也不应校验「`total_amount` 等于流水 `amount` 的累加和」**——移动加权平均下，出库按**当时**的均价结转，流水金额累加与之不等价是**该算法的固有特性，不是数据错误**。
> 因此上述三条恒等式**只校验数量维度**；任何把「金额累加和」写成校验项的 SQL 都会产生大量误报，应视为缺陷而非发现。
> 冲销场景同理：按 BR-RV-06，**不做「原总值 − 本次单据金额」的记账式冲减**，只保证 `total_amount = quantity × avg_cost` 成立。

> **⚠ 流水「操作人」字段的归属（BR-51-6 / D35；前稿记为 BR-51-4，指同一语义，易错点）**
> `inv_transaction.create_by` / 操作人字段记录的是**审核人**（执行审核过账动作的人），**不是制单人**。
> **验收**：`WHERE t.create_by = o.create_by` 命中行数**须为 0**（**AC-3.9.14**）——这条 SQL 可直接跑，是比人工检查更可靠的判据。
> **理由**：库存变动**发生在审核过账那一刻**，制单人只是录入了一张草稿单据；草稿期间库存没有任何变动，若记制单人，则流水台账上会出现「某人改了库存、但那人从未执行过库存操作」的错位，追溯时无法对齐。
> **连带要求**：冲销生成的 `REVERSE` 流水同理，记**执行冲销的人**（冲销权仅 ADMIN，见 §6.4.3）。
> **与 `biz_order` 的分工**：单据侧保留 `create_by`（制单人）与审核人两个字段，用于「谁开的单 / 谁批的」的业务追溯；**流水侧只认审核人**，两个维度不要混用，也不要用 `biz_order.create_by` 回填流水。

#### 6.4 业务规则口径落地（与 requirements-spec.md 对齐）

> 本节把 SRS 中已冻结的业务规则（D7、BR-IN-04、BR-OUT-03、BR-OUT-05、BR-RV-02、报表统计与可见性口径）落到**架构可执行的实现口径**上。
> **职责划分**：规则的「是什么」与验收表述以 `docs/requirements-spec.md` 为准；本节只回答「这条规则由哪个模块、在哪个事务环节、写哪几张表来实现」。冲突时以 `decisions-g1.md` 为准。

| 口径来源 | 规则要点 | 实现位置（模块 + 方法） | 落库影响 |
|---|---|---|---|
| **D7 状态机四态** | `0 草稿 / 1 待审核 / 2 已审核 / 3 已冲销`；界面只显示四态标签，status=2 显示「已完成」 | 采购/销售/盘点 `XxxServiceImpl#{submit, audit, reverse}`，枚举 `domain.enums.OrderStatusEnum`；前端 `components/StatusTag` | `biz_order.status`、`audit_by`、`audit_time`、`audit_remark` |
| **BR-IN-04 + D13 移动加权平均** | **只有「入库过账」与「入库冲销」会改变 `avg_cost`**；出库、盘盈、盘亏均不重算 | `InventoryService#applyInbound`（入库审核事务内调用） | `inv_stock.avg_cost`、`total_amount` |
| **BR-OUT-03 防超卖四层** | CAS 条件更新 + 乐观锁 + 事务 + 防抖 | `OutboundOrderServiceImpl#audit` | `inv_stock`、`inv_transaction`、`biz_order.status` |
| **BR-OUT-05 成本双写快照** | 出库审核时把当刻 `avg_cost` 同时写入两处 | `OutboundOrderServiceImpl#audit` | `biz_order_item.unit_cost`、`inv_transaction.unit_cost` + `amount` |
| **BR-RV-01/02/03/06/07/08 冲销回滚** | **`quantity` ← 逆运算还原值（当前 ∓ 变动量，带负库存闸门）**；`avg_cost` ← 逆运算值（分母 ≤ 0 置 0，出库冲销不重算）；`total_amount` ← 派生 `quantity × avg_cost`。**`before_quantity` 快照仅作 BR-RV-07 校验基准，不参与赋值** | `InboundOrderServiceImpl#reverse`、`OutboundOrderServiceImpl#reverse` | `inv_stock`、`inv_transaction`（`biz_type = REVERSE`） |
| **报表统计口径** | 只统计 `status = 2`；`status = 3` 不计入 | `ReportServiceImpl`、`DashboardServiceImpl` | 只读，不写业务表 |
| **报表可见性 D10** | 利润仅 ADMIN；销量 SALES 仅本人、WAREHOUSE 隐藏金额列 | `ReportServiceImpl` 行/列级过滤 + `@RequirePermission("report:profit")` | 只读 |

##### 6.4.1 移动加权平均成本（BR-IN-04）

```
新成本单价 =（原库存数量 × 原成本单价 + 本次入库数量 × 本次入库单价）÷（原库存数量 + 本次入库数量）
```

| 规则 | 说明 |
|---|---|
| 原库存为 0 | 新成本单价**直接取本次入库单价**，避免 `0 ÷ 0` |
| 分母为 0 | 单价置 0，**不允许除零异常逃逸到全局异常处理器** |
| 计算精度 | 金额保留 2 位、数量保留 3 位；**成本单价与库存总值按 D12 保留 4 位**（`avg_cost` `decimal(12,4)`、`total_amount` `decimal(14,4)`），**中间结果不提前截断**，只在最后一步按目标精度四舍五入；**展示层统一取 2 位** |
| 重算后同步 | `inv_stock.total_amount = quantity × avg_cost` 一并更新（**派生**，4 位存储，见 §6.1 约定 1） |

**重算时机（D13 拍定：全系统只有两种动作会改变 `avg_cost`）**

| 业务动作 | 是否改变 `avg_cost` | 说明 |
|---|:--:|---|
| **① 采购入库审核通过** | ✔ | **唯一的正向重算点**，走 BR-IN-04 公式 |
| **② 入库单冲销** | ✔ | **唯一的逆向重算点**，按 BR-RV-02 逆运算还原（见 §6.4.3） |
| 销售出库审核通过 | ✘ | 只**读取**当刻 `avg_cost` 作为单位成本快照（BR-OUT-05） |
| 盘点审核通过（**盘盈**） | ✘ | **D13**：盘盈按当刻 `avg_cost` 入账，数量与金额同比例放大，**均价天然不变** |
| 盘点审核通过（**盘亏**） | ✘ | **D13**：按当刻 `avg_cost` 结转损失，不重算 |
| 出库单冲销 | ✘ | 只回滚数量，**不重算成本** |

> **D13 决策说明（答辩口径）**：盘点盘盈**不走成本重算**。理由是盘盈在业务上是「账面找回」而非新增采购成本——没有真实的采购单价可供加权，若强行重算，就要回答「盘盈的成本从哪来」这个无解问题，答辩现场容易被追问到死。按当刻均价入账后，数量与金额同比例放大、均价不变，与移动加权公式自洽。
> **答辩一句话**：**成本只在有真实采购价发生时才重算**——采购入库是正向重算，入库冲销是逆向还原，盘盈盘亏都不重算。

> **BR-PD-07 数学等价性推导（答辩时可直接写在黑板上）**
>
> ```
> 若盘盈也执行 BR-IN-04 重算，则本次「入库单价」取的就是当刻 avg_cost 本身：
>
> 新成本 =（原数量 × 原成本 + 盘盈数量 × 原成本）÷（原数量 + 盘盈数量）
>        = 原成本 ×（原数量 + 盘盈数量）÷（原数量 + 盘盈数量）
>        = 原成本
> ```
>
> **结论**：对盘盈而言，**重算与不重算的结果完全相同**。因此保留「不重算」不是业务妥协，而是**在数学等价的前提下选择逻辑更简洁的一条路**——既少一次无意义的计算，也避免把「无来源的盘盈数量」计入加权权数、稀释真实采购成本口径。这条推导是回答「为什么不重算」这个质询的最强证据。

> **架构收益**：把重算点收窄到「入库过账」和「入库冲销」两处方法后，`avg_cost` 的所有变更路径都收敛在 `InventoryService` 内部，§6.3.4 的第 1 条恒等式因此可被单测精确覆盖——这是「成本算得对不对」这一质询的技术底气。

##### 6.4.2 成本双写快照（BR-OUT-05）

出库审核过账时，把当刻 `inv_stock.avg_cost` **同时写入两处**：

| 落地字段 | 所属表 | 精度（D12） | 用途 |
|---|---|---|---|
| `biz_order_item.unit_cost` | 单据明细 | `decimal(12,4)` | 单据维度的成本留痕，详情页可查 |
| `inv_transaction.unit_cost` + `amount` | 库存流水 | `decimal(12,4)` / `decimal(12,2)` | 台账维度的成本留痕，流水可追溯 |

> **D12 / D15 / D23 精度说明**：`inv_stock.avg_cost`、`biz_order_item.unit_cost`、`inv_transaction.unit_cost` 三处**成本类单价**由 `decimal(12,2)` 改为 **`decimal(12,4)`**。原因是出库成本结转要算 `quantity × unit_cost`，若单价只存 2 位，多笔明细累加后尾差会逐笔放大，最终导致「利润报表毛利」与「库存金额变动」对不上——而这两者不一致恰恰是 §6.3.4 恒等式要抓的问题。
>
> ⚠ **防误伤边界（D23）**：**只有「成本类」字段是 4 位**。以下字段**保持 `decimal(12,2)` 不变**，不要顺手把所有价格列一起改了：
>
> | 字段 | 所属表 | 保持精度 | 为什么不动 |
> |---|---|---|---|
> | `unit_price` | `biz_order_item` | `decimal(12,2)` | 业务**成交单价**，用户录入，本来就是 2 位 |
> | `purchase_price` | `base_product` | `decimal(12,2)` | 商品档案**参考进货价**（标价） |
> | `sale_price` | `base_product` | `decimal(12,2)` | 商品档案**参考销售价**（标价） |
> | `total_amount` / `discount_amount` / `payable_amount` | `biz_order` | `decimal(12,2)` | 单据金额，用户侧业务金额 |
>
> 判据很简单：**参与「移动加权平均成本」计算与留痕的才是成本类**，其余一律 2 位。
> 这个判据的价值在于**新加字段时能直接判定，不必回头翻枚举表**——比逐字段列举更耐用。
>
> ⚠ **判据的一个表象陷阱（detail-design 采用该句式后补充）**：`inv_stock.total_amount` 是**金额**、不是单价，却**必须 `decimal(14,4)`**。
> 原因有二：① 它是**冲销逆运算的分子**（`C =（total_amount − q × P）÷ Q_B`，见 §6.4.3）；② 它必须严格满足 BR-STK-01 的 `T = Q × C`，而 `C` 是 4 位。
> 若把「成本类」读成「单价类」而把它截成 2 位，**这个错误极其隐蔽**——2 位在页面上看起来完全正常，**只有执行冲销还原时才会差出尾数**，而那时大家会先怀疑冲销算法而不是精度。
>
> ⚠ **同名不同精度（写实体类时必踩）**：`inv_stock.total_amount`（库存总值，`decimal(14,4)`）与 `biz_order.total_amount`（单据金额，`decimal(12,2)`）**同名不同义、精度也不同**。两个实体类上都应加注释，勿因同名而统一处理。
>
> **存储与展示分工（BR-STK-02）**
>
> | 字段 | 存储 | 展示 |
> |---|---|---|
> | `inv_stock.avg_cost` | `decimal(12,4)` | **实时库存列表展示 4 位**（让「数量 × 均价 = 总值」现场可核对）；其余位置 2 位 |
> | `inv_stock.total_amount` | `decimal(14,4)` | 2 位 |
> | `biz_order_item.unit_cost` | `decimal(12,4)` | 默认 2 位；**出库单详情抽屉的结转成本列 4 位**（BR-STK-03 白名单 ③，同屏 `Σ(quantity × unitCost) = costAmount`） |
> | `biz_order.total_amount` | `decimal(12,2)` | 2 位 |

- 报表直接 `SUM(quantity × unit_cost)`，**禁止实时反推成本**。
- **为什么必须快照**：入库价会波动，若报表在查询时用「当前 `avg_cost`」反推历史出库成本，一次后续采购就会把过去三个月的利润全部改掉——历史利润被未来价格污染，报表失去意义。快照把「那一刻的成本」冻结下来，入库价波动不影响已发生的利润（这也是 site-spec §5.14 给出的答辩标准答案）。
- **双写必须在同一个事务内完成**，与库存扣减、流水写入、状态变更一同受 `@Transactional` 保护。
- **存储与传输不截位（BR-STK-04）**：**严禁 VO 层对 `avgCost` / `unitCost` 做 `setScale(2)` 后再下发**，原样透传 4 位；展示几位交给前端按场景定。
  > **理由**：`setScale(2)` 会让页面上的「单价 × 数量 ≠ 金额」——而这恰是 BR-STK-01 / BR-STK-02 留给现场核对的**唯一锚点**。
- **展示位数的同视图共存规则（BR-STK-03）**：默认 `unitCost` 展示 **2 位**；当**同一视图内同时出现 `unitCost` 与 `costAmount`** 时，**该视图的 `unitCost` 改为 4 位展示**，让「数量 × 单位成本 = 成本金额」现场可心算。

> **⚠ BR-STK-03 与 BR-STK-04 的划界（两条常被当成一条）**
> **BR-STK-04 管「路上不能截」**——存储与传输必须 4 位；
> **BR-STK-03 管「最后一厘米显示几位」**——由前端按场景定，默认 2 位、**乘法因子与乘积同屏时 4 位**。
> 截断只能发生在**渲染的最后一步**，且**只对单价列做，金额列另算**。
>
> **全站 4 位展示只有 3 处（白名单，名单外出现 4 位即为误改）**
> 通用判定式：**凡乘法因子与乘积同屏，因子 4 位；单独出现回落 2 位。**
>
> | # | 位置 | 同屏等式 |
> |---|---|---|
> | ① | P11 实时库存**均价列** | `数量 × 均价 = 库存总值` |
> | ② | P14 库存流水**单位成本列** | `amount = quantity × unit_cost`（此处 `amount` 是**成本**口径） |
> | ③ | 出库单**详情抽屉的结转成本列** | `Σ(quantity × unitCost) = 单据头 costAmount`（**D33**，见下） |
>
> **⚠ 两个 `amount` 不是同一个字段（易踩）**：出库单**明细行**的 `amount` 是**销售金额**（`unitPrice × quantity`），**不是成本金额**。
> 因此出库详情的 4 位校验必须走**整单**——`Σ(quantity × unitCost)` === 单据头 `costAmount`（D33）；
> **不能按行校验**，因为按行时等式右侧根本不存在（明细行上没有成本金额字段）。

##### 6.4.3 冲销回滚（BR-RV-01 / 02 / 03 / 06 / 07 / 08）

入库单冲销（`status 2 → 3`）时，库存与成本按「**逆运算还原数量与成本、总值由公式派生、快照仅作校验基准**」的方式回退：

```
回退后库存数量 = 当前 quantity ∓ 本次变动量   （入库冲销 −q ／ 出库冲销 +q）
回退后成本单价 =（现有库存金额 − 本次冲销数量 × 原入库单价）÷（现有库存数量 − 本次冲销数量）
```

**三个字段的写入值来源（三者来源不同，不可混用）**

| 字段 | 写入值来源 | 依据 |
|---|---|---|
| `inv_stock.quantity` | **逆运算还原值** = 当前 `quantity` ∓ 本次变动量，**受 BR-RV-03 负库存闸门约束** | **BR-RV-08**（D17） |
| `inv_stock.avg_cost` | **逆运算值**（出库冲销不重算；分母 ≤ 0 时置 0） | BR-RV-02 + BR-RV-07 |
| `inv_stock.total_amount` | **派生值 = `quantity × avg_cost`** | BR-STK-01 |

> **⚠ 快照不参与赋值（BR-RV-08 / D17，数据损坏级修正）**
> 流水 `before_quantity` 快照**仅作为 BR-RV-07 的校验基准，绝不用于给任何字段赋值**。
> 早期版本曾写作「`quantity` ← `before_quantity` 快照」，该写法会**静默损坏数据**，反例：
> ```
> 入库 100（库存 0 → 100）→ 出库 30（100 → 70）→ 冲销那张入库单
>   · 按快照赋值：quantity = 0  ← 出库 30 的影响被一并抹掉，库存凭空少 30，且绕过了负库存闸门
>   · 正确行为  ：70 − 100 = −30 < 0 → BR-RV-03 拦截 → 409「冲销将导致库存为负，请先处理相关出库单据」，库存保持 70
> ```
> 因此三个字段一律取**逆运算还原值**：快照若在容差内就等于还原值（写谁都一样），一旦不等说明中间被别的单据动过、**直接终止，根本轮不到赋值**。
>
> **写入权威值原则（决策 D17）**：**校验通过时快照值与逆运算值相等，故两者数值等价；但全项目统一以「逆运算值」为写入权威值。** 这样即使某个调用方漏写了 BR-RV-07 自检，逆运算路径仍会被 BR-RV-03 负库存闸门兜住（抛 409），而取快照则会静默写入错数据。**前者是「可防御的」，后者是「可损坏的」——这就是统一取逆运算值的全部理由。**

> **口径收敛说明**：BR-RV-01 说「冲销后 `quantity` 等于审核过账前的数值」，BR-STK-01 说「`total_amount` 恒等于 `quantity × avg_cost`」。两者并不冲突，但 BR-RV-01 的表述**只在「该单据之后没有其它单据改动过」的正常路径下成立**——若期间被改动过，走 BR-RV-03 / BR-RV-07 终止，而不是强行恢复快照。**不可把 BR-RV-01 实现成无条件赋值**（那正是上面那个数据损坏反例的成因）。
> `total_amount` 取「派生」而非「取金额快照」，可让 BR-STK-01 **严格成立**而非近似成立，这也是 D12 / D15 把 `total_amount` 提到 `decimal(14,4)` 的原因（见 §6.1 约定 1）。

**其余规则**

| 项 | 规则 |
|---|---|
| **负库存闸门（BR-RV-03）** | 冲销入库单时 `quantity = 当前 quantity − q` 必须 **≥ 0**；若为负 → **终止并返回 409**，message =「冲销将导致库存为负，请先处理相关出库单据」，**库存保持原值不动**，不生成 REVERSE 流水，原单仍为「已完成」 |
| `avg_cost` 逆运算 | 分母（= 现有库存数量 − 本次冲销数量，即冲销前的库存数量）**> 0 时按公式反推，≤ 0 时置 0** |
| **一致性判定（BR-RV-07，D14）** | 比较「**快照基准值**」与「**逆运算还原值**」，阈值 = **`0.0001 × 回退数量 + 0.01`**：<br>**路径 A（快照基准，仅用于比对）**：`Q_A = 流水记录的 before_quantity`<br>**路径 B（逆运算还原值，即实际写入值）**：`Q_B = 当前 quantity − 本次冲销数量`<br>✅ **`\|Q_A − Q_B\|` ≤ 阈值 → 一致**：说明期间无其它单据改动，快照值与还原值本就相等，**写入 `Q_B`**；<br>❌ **> 阈值 → 不一致**：**终止并回滚**，返回 `409`，message 为「单据数据异常，冲销已终止，请联系管理员核查（差异 X.XXXX）」，落 `sys_operation_log`（`success = 0`）。**禁止静默修正**（D14 原文） |
| **`avg_cost` 还原（判定通过后）** | `C =（当前 total_amount − 本次数量 × 原入库单价）÷（当前 quantity − 本次冲销数量）`；**分母 ≤ 0 时 `avg_cost` 置 0**（BR-RV-02 既有规则——冲销首笔入库即命中此分支，库存回到空）。<br>⚠ 分母取**逆运算还原值**，不取 `before_quantity` 快照（BR-RV-08 一致性要求） |
| **为什么判定的对象是「数量」而不是「单价」** | 早期版本曾设计成比较两条路径算出的 `avg_cost`，但路径 A 需以 `before_quantity` 为分母，**冲销首笔入库时 `before_quantity = 0` 会直接除零**——而演示脚本「入库 100 → 冲销」恰好就踩这个分支。改为比较数量后**全程不出现除法**，阈值仍保留 `0.0001 × 回退数量 + 0.01` 用于吸收 kg / L 等小数单位的舍入 |
| **为什么这两条路径能抓出问题** | `Q_A` 是那笔交易发生**当时记录**的真实库存，`Q_B` 是用**当前**库存倒推的。<br>· 期间**无**其它出入库 → `当前 quantity = before_quantity + 本次数量`，两者相等（仅舍入差）→ 一致 ✅<br>· 期间**有**其它出入库 → 当前库存已漂移，两者差值即漂移量 → 显著超阈值 → 409 ❌<br>这正是 detail-design §3.4 **R10**「单据审核后其商品又发生过出入库则不允许冲销」的数学表达——**R10 不是另加的规则，而是这条断言的自然结果** |
| **无需新增字段** | 两条路径只用到 `inv_transaction` 现有字段（`before_quantity`、`amount`、`unit_cost`、`quantity`），**不需要 `before_amount` / `after_amount`**。总额走「派生（= `quantity × avg_cost`）」而非「取金额快照」，既满足 BR-RV-01 的语义，又不突破 SRS 的字段冻结 |
| **判定口径防误读** | BR-RV-07 的「不一致」特指**超出舍入界的实质差异**；舍入界内是精度固有现象，**若也按不一致终止，则冲销永远执行不了**。阈值就是用来区分这两者的 |
| **拦截分工（勿合并，但必须定顺序）** | **BR-RV-07** 管「**数据对不对得上**」（快照基准 vs 逆运算还原值）；**BR-RV-03**（`quantity >= q` 条件）管「**会不会冲成负库存**」（写入时的闸门，正向出库与反向冲销都受它约束）。两者是**不同阶段的不同拦截**，实现上分两处写，不要合并成一个判断 |
| **⚠ 两者执行顺序：先 BR-RV-03，后 BR-RV-07（决策 D30 / SRS 规则 BR-RV-09，两处表述一致）** | 二者存在**同时命中**的重叠区：期间有净出库、且回退后 `Q_B < 0`（**演示脚本的 ⑤′ 与测试用的 AC-3.7.17 都落在此区**）。D30 原文：**固定顺序，先判 BR-RV-03，命中即返回 409 并终止；只有 BR-RV-03 通过后才判 BR-RV-07**。三条理由：<br>**① 可处置性**：BR-RV-03 → 「冲销将导致库存为负，**请先处理相关出库单据**」——用户当场知道下一步该干什么；BR-RV-07 → 「单据数据异常，**请联系管理员核查**」——把一起**正常的业务冲突**上报成了**数据故障**，还会把用户引导去找管理员，处置路径是错的。<br>**② 安全**：`Q_B < 0` 时**根本走不到除法**，彻底杜绝以负数为分母。<br>**③ 顺序只决定谁先说话，不减少任何一条拦截**（team-lead 补充）：`Q_B ≥ 0` 时 BR-RV-03 放行、BR-RV-07 正常判；`Q_B = 0` 时由「`avg_cost` 分母 ≤ 0 置 0」兜住。**复看此条时不要误以为 BR-RV-03 会吞掉数据异常的检测。**<br>实现顺序固定为：**① 算 `Q_B = quantity ∓ q` → ② BR-RV-03 负库存闸门（不过即终止）→ ③ BR-RV-07 一致性比对 → ④ 赋值**。<br>**两条 409 的 `message` 必须可区分**（D30 明文）：BR-RV-03 为「冲销将导致库存为负，请先处理相关出库单据」；BR-RV-07 为「单据数据异常，冲销已终止，请联系管理员核查（差异 X.XXXX）」。**AC-3.7.13 断言的是 BR-RV-03 的文案。** |
| 快照缺失兜底 | 若流水快照缺失（历史数据），跳过 BR-RV-07 校验，直接走逆运算；`avg_cost` 分母 ≤ 0 时置 0，`total_amount` 随之置 0 |
| 出库单冲销 | `quantity` 逆运算 **+q**（库存加回），**不重算成本**（不动 `avg_cost`）；`total_amount` 同样按 `quantity × avg_cost` 派生 |
| **冲销权限** | 入库单与出库单的**冲销均仅 ADMIN**（D16），与审核权分离 |
| 流水 | 生成一条 `biz_type = REVERSE` 的反向流水，`quantity` 取原入库数量的**负值**，`before_quantity / after_quantity` 正常填写，保证 §6.3.4 第 2 条「流水连续性」不被破坏 |
| 事务要求 | 与审核同等对待：「库存回退 + 流水写入 + 状态 `2 → 3`」必须在同一 `@Transactional` 内完成 |
| 幂等 | 状态前置校验必须是 `status = 2`，并用 `UPDATE ... WHERE status = 2` 影响行数收口，防止重复冲销 |

> **现场可验证的验收点（答辩加分项）**
> **正常路径**（该单据之后无其它单据改动）：先记录审核过账前的 `quantity` / `avg_cost` / `total_amount`，执行审核，再执行冲销——`quantity` 逐位回到原值，`avg_cost` 与 `total_amount` 在 4 位精度下回到原值（允许 `0.0001` 级舍入差）。老师可以现场心算核对，比讲公式更有说服力。
> **异常路径（AC-3.7.13，强烈建议演示）**：入库 100 → 出库 30 → 冲销那张入库单 → 期望 **409「冲销将导致库存为负，请先处理相关出库单据」**、**库存仍为 70（不得为 0）**、**无 REVERSE 流水**、**原单仍为「已完成」**。这条直接证明系统不会因为一次误操作而抹掉别人的出库记录，是「数据不会算错」最有力的一幕。
> **演示脚本中的同构一幕见验算⑤′**（库存 13 → 冲销 100 箱入库单 → 同一条 409）。注意此情形下 BR-RV-03 与 BR-RV-07 **会同时命中**，按下方「先 BR-RV-03 后 BR-RV-07」的顺序，返回的是**可处置性更强的那条文案**。

**六行验算表（答辩现场可逐条核对，建议直接抄进 PPT）**

| 场景 | 过程 | 结果 |
|---|---|---|
| **① 库存回空** | 入库 100@10（库存 0 → 100）→ 冲销 | `Q_A = 0`、`Q_B = 100 − 100 = 0` → 一致；`avg_cost` 分母为 0 → 置 0；`quantity = 0`、`total_amount = 0 × 0 = 0` → **库存回到空** ✅ |
| **② 回到期初** | 期初 50@8（T=400）→ 入库 100@10（Q=150、C=9.3333、T=1399.9950）→ 冲销该入库单 | `Q_A = 50`、`Q_B = 150 − 100 = 50` → 一致；`avg_cost = (1399.9950 − 1000) ÷ 50 = `**`7.9999`**；`total_amount = 50 × 7.9999 = 399.9950` → **回到期初（差 0.0001，在 `TOL_COST` 内）** ✅ |
| **③ 期间被改动过** | 入库 100@10 → 入库 50@12（Q=150、T=1600）→ 冲销**第一张** | `Q_A = 0`、`Q_B = 150 − 100 = 50` → 差值 50 **≫ 阈值** → **409 终止**，库存保持 150 ✅ |
| **④ 演示用整除组（D24 / BR-DEMO-01）** | 入库 100@¥18 → 均价 `18.0000` → 入库 100@¥20 → **均价重算 `19.0000`** → **立即**冲销第二张入库单（中间**无盘点、无出库**） | `Q_A = 100`、`Q_B = 200 − 100 = 100` → 一致；`avg_cost =（3800 − 100×20）÷ 100 = 18.0000`；`total_amount = 100 × 18 = 1800` → **逐位回到第一张入库后的状态，全程无舍入** ✅<br>⚠ **这是纯算法验算，不是演示脚本会走到的路径** —— 见下方「④ 与演示脚本的关系」 |
| **⑤ 演示实际成功路径（D24 / BR-DEMO-01）** | 两次入库（Q=200、C=`19.0000`、T=3800）→ 盘点调整为 198（**盘亏 2，均价不重算**，`T = 198 × 19 = 3762.00`）→ 出库 185（Q=13、C 仍 `19.0000`）→ **冲销那张出库单** | `Q_A = 198`（出库前库存）、`Q_B = 13 + 185 = 198` → 一致 ✅；出库冲销**不重算成本**（BR-RV-02）→ `C` 保持 `19.0000`；`T = 198 × 19 = `**`3762.00`** → **逐位回到盘点完成后的状态** ✅ |
| **⑤′ 演示的拦截一幕（AC-3.7.13）** | 同上，冲销环节改为冲销那张 **100 箱入库单** | `Q_B = 13 − 100 = −87 < 0` → **BR-RV-03 拦截** → **409**「冲销将导致库存为负，请先处理相关出库单据」；**`Q` 仍为 13**、**无 REVERSE 流水**、**原单仍为「已完成」** ✅ |

> **⚠ ⑤′ 与 AC-3.7.17 是「同一条规则、两组数字」，不要互相校对**
> SRS 把这条定序钉成了可执行用例 **AC-3.7.17**（注意：**不是** 3.7.15，那个号已被「0 元单价合法 / D21」占用），场景为：**入库 200（0→200）→ 出库 185（200→15）→ 冲销那张 200 的入库单**，两条同时命中（`Q_B = 15 − 200 = −185 < 0`；`Q_A = 0` vs `Q_B = −185`，差 185 ≫ 阈值）。
> **两组的数字不同是有意为之，不是笔误**：
>
> | | 入库结构 | 有无盘点 | 冲销前库存 | **冲销对象** | `Q_B` | 用途 |
> |---|---|---|---|---|---|---|
> | **⑤′** | 两张各 100（100@18 + 100@20） | **有**（200 → 198） | **13** | **其中一张 100 箱** | **−87** | **答辩演示**，与 §8.12 十三幕一致 |
> | **AC-3.7.17** | **一张 200** | **无** | **15** | **那张 200 箱整单** | **−185** | **自动化用例**，最小化场景 |
>
> ⚠ **注意两组在「入库结构」上也不同**（这是本轮被实际误解过一次的地方）：演示是**两张各 100**，用例是**一张 200**。
> 若把用例的「一张 200」误读成演示的「两张各 100」，就会算出 `15 − 100 = `**`−85`**——
> **−85 是「无盘点 + 冲销 100 箱」这个第三组合的结果，它不对应任何一条现有用例。** 三个数字（−87 / −185 / −85）**都 `< 0`，断言结果相同**，但只有前两个有对应场景，**不要拿 −85 去改任何一方**。
>
> **两者断言的是同一件事**：返回必须是 **BR-RV-03 的文案**，返回 BR-RV-07 的「单据数据异常…」**即判失败**（不是「文案不同但可接受」）。
> **若有人拿 AC-3.7.17 的数字去改演示脚本，或拿演示的 13 去核对用例，会以为对方写错了**——此处显式标注以免后续反复。

> **⚠ 演示执行顺序：⑤′ 必须先于 ⑤（否则要演的那一幕会消失）**
> 这一条由 test-cases 在执行用例时发现，是本轮最容易被忽略的一处：
> ```
> 若先跑 ⑤（冲销出库单）：库存 13 → 198
> 再跑 ⑤′（冲销入库单）：Q_B = 198 − 100 = 98 ≥ 0 → BR-RV-03 不再命中
>                        ↓
>    此时由 BR-RV-07 命中（Q_A = 100 vs Q_B = 98，差 2 ≫ 阈值 0.02）
>    → 返回的仍是 409，但文案变成了「单据数据异常…请联系管理员核查」
> ```
> **后果有两层**：① 「库存为负」那一幕**根本看不到**（因为库存被 ⑤ 顶回去了）；② 演示者正准备讲「系统拒绝抹掉出库记录」，弹出的却是「数据异常请联系管理员」，**话术与画面完全对不上，现场会卡住**。
> **因此演示脚本必须固定顺序：先 ⑤′（拦截一幕），再 ⑤（成功一幕）。** 用例侧同样受此约束（test-cases 已在 E2E-04 场景 G 写明）。
> **顺带印证了 D30 的必要性**：两条拦截都会返回 409，**只有文案能区分**。若不区分文案，这个顺序错误在演示现场是**看不出来的**——都是 409，页面上都只是「操作失败」。

> **演示收尾与流水条数（D34）**
> 演示**第 13 步（刷新并核对报表）改到「第 12 步两幕冲销都演完之后」**——否则报表里还留着那笔已被冲销的出库，收尾核对会对不上。
> 演完全程后流水共 **5 条**，连续性为：
> ```
> 0 → 100（入库①）→ 200（入库②）→ 198（盘点）→ 13（出库 185）→ 198（冲销出库，REVERSE +185，操作人 admin）
> ```
> 构成：`INBOUND × 2` + `STOCKTAKE × 1` + `OUTBOUND × 1` + `REVERSE × 1`。
> ⚠ **最后那条 REVERSE 现在会摆到台面上**（D34 之前它只是在后台生成）：答辩时可直接翻流水页，用上面那串数字核对 §6.3.4 第 2 条「流水连续性」——**这是「台账能对得上」最直观的一幕**，比讲恒等式更有说服力。
> 验算⑤ 的三个数字 **不受影响**，仍是 `Q=198 / C=19.0000 / T=3762.00`。

> **①～⑤′ 的分工（答辩时不要混用）**
> **①～③ 是算法验算**，其中 ② 特意选用除不尽的组合，用来暴露「精度级联」这一真实现象；
> **④ 也是算法验算**（与演示脚本共用同一组整除数字，但**走的不是同一个分支**）；**⑤ / ⑤′ 才是演示脚本实际走的两步**。
> **话术**：主流程用 **⑤** 讲「冲销能逐位回到盘点后的状态」，用 **⑤′** 讲「系统拒绝抹掉别人的出库记录」；**想展示「容差与 4 位精度」时，另外单独拿 ② 那组数据讲**，不要在同一组数据里既讲算法又解释舍入——老师会丢焦点。
>
> **为什么必须分开讲（detail-design 补的执行层理由，比「会丢焦点」更本质）**：
> 两组数据混着讲时，`7.9999` 会被当成 **bug** 当场追问；而要解释它，需要临时展开「4 位精度 + 容差机制 + 派生写入」**三条口径**，
> 结果是**主流程那套「可心算」的数字也一起被拖下水**——观众会开始怀疑每一个数字。代价不是「讲乱了」，是**可信度被整体污染**。分开讲则各占 30 秒、各自独立成立，前一组讲完可以干净地收尾。

> **⚠ ④ 与演示脚本的关系（srs-doc 核对后补充，拿 ④ 去演示前务必读完）**
> ④ 假设「两次入库后**立即**冲销第二张」，中间**没有叠加盘点与出库**。但演示脚本（§8.12 / D24 / BR-DEMO-01）走到冲销环节时，库存已经过「盘点调整为 198 → 出库 185」降至 **13**，
> 此时冲销那张 100 箱入库单会被 **BR-RV-03 拦下返回 409**——即 **⑤′**，而**不是** ④ 的 `18.0000`。
> **若照着 ④ 去演示，会期待看到均价回到 `18.0000`，结果撞上 409，当场讲不下去。**
> 所以：**④ 只用于说明逆运算公式本身**（`(3800 − 100×20) ÷ 100 = 18`，一步心算），**演示脚本请照 ⑤ / ⑤′ 演**。两者不是「④ 算错了」，而是「**④ 是公式演示，⑤ 是脚本路径**」。
>
> **演示售价口径（D25，team-lead 已拍定）**：出库单价统一取 **¥26.00**——`185 × 26 = 4810`（销售额）、`185 × 19 = 3515`（成本）、毛利 `1295`、毛利率 `26.92%`，均价 `19.0000` 由 `(100×18 + 100×20) ÷ 200` 整除得来。
> ⚠ **不要引用任何来源不明的 ¥28.00**（那是内容策划早期草稿，决策卡中查无此项）。
>
> **⚠ 编号澄清（D24 曾被编辑事故破坏，勿引错）**：`decisions-g1.md` 一度被误编辑（D25 行被并入 D27、D20/D24 的「理由」列被吞），**已由 team-lead 复原为 D1–D33**。
> **D24 只约束入库组合（100@18 / 100@20 的整除演示数据），从不涉及售价**；**售价是 D25 冻结的 ¥26.00**。
> 若手上文档里有「D24 含 28.00」的表述，那是被破坏版本留下的残留，**按 D25 的 26.00 订正**。
>
> **⚠ 演示时的成本口径（比数字更重要）**：出库结转的成本**必须按加权均价 `19.0000` 算**（`185 × 19 = 3515`），**不能用第一次的入库价 `18.00`**。
> 用 18.00 的后果不是「数字演错了」，而是**把「移动加权平均」这个功能本身绕过去了**——演示全程就不存在重算，等于没演。

> **③ 的一个边界（srs-doc 裁定，本文件采纳）**：若期间出入库的**净效果为 0**（如先 +30 再 −30），则 `Q_A = Q_B`，BR-RV-07 判定一致、**允许冲销**。此时冲销后库存确实回到审核前状态、业务上安全，因此**不额外禁止**——若强行禁止，会制造一个「看起来被拦、但其实很安全」的假失败。

> **⚠ 验算② 的精度级联（答辩必答点，由 detail-design 复核发现）**
> 注意 `total_amount` 是**派生自 4 位 `avg_cost`** 的：`150 × 9.3333 = `**`1399.9950`**，而不是数学上的精确值 1400。因为 `avg_cost` 由 `1600 ÷ 150 = 9.33333…` 四舍五入到 4 位得 `9.3333`，这个舍入被 `total_amount` 派生时放大了 150 倍。
> 因此冲销还原出的 `avg_cost` 是 **`7.9999` 而非 `8`**，与期初的 `8` 相差 `0.0001`。
> **这是精度固有现象，不是数据错误**，且差值恰在 `TOL_COST = 0.0001` 边界内。**答辩时若演示这一幕，请主动说明「差 1 个万分位是 4 位精度的正常舍入，容差机制正是为此而设」**——主动讲比被追问好。
> 若希望这一幕演示得"整整齐齐"，可在演示脚本里选用能被整除的单价（如 50@8 → 100@10，均价恰为 9.3333 的场景改用 100@10 → 100@12，均价 = 11.0000 无舍入）。
>
> ⚠ **早期版本勘误**：v1.2 曾写作「快照与逆运算必须逐位一致，不等即 409」，会**误杀每一笔正常冲销**；v1.3 改为宽容差（`0.01 × 回退数量`）仍偏松、会放过并发污染；**v1.4 起以 BR-RV-07 的 `0.0001 × 回退数量 + 0.01` 为准**。

##### 6.4.4 报表统计口径

| 口径 | 规则 | SRS 规则编号 |
|---|---|---|
| **计入范围** | **只统计 `status = 2`（已审核）的单据**；草稿 `0`、待审核 `1` 一律不计入 | **BR-RPT-02** |
| **已冲销 `3`** | **不计入报表**——冲销意味着业务撤销，其反向流水已在库存侧抵消，报表侧必须同步剔除，否则销售额与库存变动对不上 | **BR-RPT-02** |
| 销量金额 | `salesAmount = Σ 出库单明细 amount`（仅 `status = 2` 的单据） | — |
| 成本金额 | `costAmount = Σ (明细 quantity × unit_cost)`，`unit_cost` 取 **BR-OUT-05 的双写快照** | **BR-RPT-04** |
| 毛利与毛利率 | `grossProfit = salesAmount − costAmount`；`grossProfitRate = grossProfit ÷ salesAmount` | — |
| 除零保护 | `salesAmount` 为 0 时毛利率返回**数值 0**（不是 `null` / 空串），严禁出现 `NaN` / `Infinity`；均价同理 | **BR-RPT-03** |
| 日期边界 | 按 **`order_date`（单据日期）** 而非 `create_time` 过滤与归集，**补录的上月单据计入上月**；跨度为闭区间 | **BR-RPT-01** |
| 实现方式 | 报表 SQL 集中在 `resources/mapper/*.xml`，统一带 `AND o.status = 2 AND o.del_flag = 0` 条件；`ORDER BY` 与 `GROUP BY` 字段走**白名单映射**（见 §7.6） |

##### 6.4.5 报表与数据的角色可见性（D10）

| 数据 | ADMIN | WAREHOUSE | SALES | 实现方式 |
|---|---|---|---|---|
| 利润报表 | ✔ 全量 | ✘ | ✘ | `@RequirePermission("report:profit")` + 动态菜单不返回该路由 |
| 销量报表 | ✔ 全量 | ⚠ 只读，**隐藏金额列** | ⚠ **仅本人单据** | Service 层 SQL 追加 `AND o.create_by = #{currentUserId}`（SALES）；VO 中金额字段置 `null`（WAREHOUSE） |
| 销量报表 **KPI 汇总对象 `summary`**（D20） | ✔ 返回 `salesAmount` / `orderCount` / `totalQuantity` / `grossProfit` | ⚠ `grossProfit` = **`null`**；`salesAmount` = **`null`**（隐藏金额列） | ⚠ `grossProfit` = **`null`**；其余按「仅本人」口径聚合 | **后端单独聚合，不复用明细列表循环累加**；`grossProfit` 仅 ADMIN 有值，**非 ADMIN 必须返回 `null` 而非 `0`**（BR-70-3 / AC-3.12.12） |
| 出库单列表的成本额与毛利 | ✔ 返回 `costAmount` / `grossProfit` | `null` | `null` | `OutboundVO` 按角色分支填充 |
| 工作台利润字段 | ✔ 返回 | `null` | `null` | `DashboardVO.monthProfit` 非 ADMIN 返回 `null` |

**实现纪律（BR-RPT-05，已由 SRS 升格为需求级约束）**：**行级过滤与列级脱敏都必须在后端 Service / VO 层完成**，前端只做展示分支。严禁「后端返回全量、前端负责隐藏」——那是把安全边界画在了浏览器里（与 §7.4 越权防护同源）。

> **汇总指标必须由后端聚合（BR-70-1）**
> 报表页顶部的 KPI 卡片（`summary`）由后端**单独聚合查询**返回，**不得**复用明细列表在 Service 层循环累加，更严禁前端在浏览器里计算。三条硬理由，任一即不可违反：
> 1. **分页**（最硬的一条，无需任何权限假设）：明细表分页返回，前端只拿得到当前一页，累加出来必然偏小。
> 2. **列级过滤**：WAREHOUSE 的金额列本就是 `null`，前端无数据可算。
> 3. **行级过滤与越权**：把他人单据下发到浏览器再筛等于数据泄露；前端一旦漏筛就会把他人销售额算进 SALES 的总额。
>
> ⚠ **易错提示**：不要把「SALES 看到的明细是本人子集、所以前端会算错」当作理由——该说法不成立：若后端行级过滤正确，子集本身是对的，前端在其上累加反而是对的。**答辩被追问「为什么不在前端算」时，用分页那条一击即中。**
>
> ⚠ **另一条同类陷阱（AC-3.12.15）**：在带行级过滤的明细上累加，得到的数字**看起来完全合理**（不像 `null` 或报错那样扎眼），但口径是错的。这类 bug 在答辩现场最难堪——老师换个号点一下就露，值得一条独立验收点。
>
> **但断言不能简单写成「两角色的总额必须不同」——那样会误报。** 若区间内只有一个销售员的单据（**演示脚本 D24 正是这种情形**），则 SALES 的总额本来就应该等于 ADMIN 的总额，此时「两者不同」反而说明过滤错了。
>
> **正确的用例构造**：造**两个销售员**，各自在同一区间内有出库单，然后断言三件事——
> 1. `SALES_A` 的总额 **≠** `ADMIN` 的总额（因为还包含 `SALES_B` 的单据）
> 2. `SALES_A` 的总额 **≠** `SALES_B` 的总额
> 3. **`SALES_A` + `SALES_B` = `ADMIN`**（加法守恒，比"不等"更强，且能定位漏/重了哪一笔）
>
> 第 3 条是关键：它不依赖"两个人的业绩恰好不等"这个前提，且能区分「过滤没生效」与「过滤生效但算错了」。若只有单人数据，则退化为断言「SALES 总额 = 该用户名下单据之和」，不要断言与 ADMIN 不同。

> **`grossProfit` 的角色约束（BR-70-3 / AC-3.12.12）**
> 销量报表对 SALES 与 WAREHOUSE **都可见**（D18②），因此 `summary.grossProfit` **仅 ADMIN 返回数值，其余角色必须返回 `null`**——若无条件返回，这两个角色读接口即可拿到经营毛利，**构成对 D10（利润报表仅 ADMIN 可见）的越权**。
> **不得返回 `0` 占位**：前端会渲染出「毛利 ¥0.00」，同样是泄露，且比 `null` 更难发现。前端纪律：字段为 `null` 时**整体隐藏毛利卡片**，不得用破折号 / `--` / `0` 占位，也不得留空白格导致布局塌陷。
>
> **两头堵的落地纪律（后端 / 前端各一条，缺一即失效）**
> - **后端**：VO 与 Service 层**禁止用 `BigDecimal.ZERO` 兜底**（如 `vo.setGrossProfit(profit == null ? BigDecimal.ZERO : profit)`）。这类「善意兜底」会把 `null` 变成 `0`，**等于在服务端把脱敏结果又变回泄露**，且日志里看不出异常。
> - **前端**：**禁止 `?? 0` / `|| 0`** 兜底，同上。`null` 必须一路传到渲染层，由渲染层决定「隐藏」而非「替换」。
> - **为什么必须两头都写**：任一端兜底，另一端做得再对也白搭——而两端由不同人实现，**只在一处写纪律，另一处的人根本不知道有这条约束**。

---

## 七、安全设计

### 7.1 认证流程

采用「**登录换 JWT → 每次请求携带 → 拦截器解析 → ThreadLocal 传递**」的无状态认证链路。

```mermaid
sequenceDiagram
    autonumber
    participant U as 用户
    participant F as 前端 Vue3
    participant AC as AuthController
    participant AS as AuthService
    participant JU as JwtUtil
    participant DB as MySQL
    participant JI as JwtInterceptor
    participant UC as UserContext

    U->>F: 输入账号密码，点击登录
    F->>AC: POST /api/auth/login {username, password}
    AC->>AS: login(dto)
    AS->>DB: 按 username 查询 sys_user（含 role_id）
    DB-->>AS: 用户记录（BCrypt 密码散列）
    AS->>AS: BCryptPasswordEncoder.matches 比对（失败 → 401）
    AS->>AS: 校验 status=1，否则 403
    AS->>DB: 联查 sys_role / sys_role_permission / sys_permission
    DB-->>AS: roleCode + permissions[] + menus[]（动态路由数据源）
    AS->>JU: 生成 JWT（载荷 userId / roleCode，有效期 8 小时）
    JU-->>AS: token
    AS->>DB: 回写 last_login_time / last_login_ip
    AS-->>AC: LoginVO
    AC-->>F: {code:0, data:{token, tokenType, expiresIn, userInfo, menus}}
    F->>F: Pinia 存 token 与 userInfo，按 menus 生成动态路由
    F-->>U: 进入工作台

    Note over F,JI: 此后每一次业务请求
    F->>JI: 携带 Authorization: Bearer <token>
    JI->>JU: 解析并校验签名与有效期
    alt 校验通过
        JU-->>JI: Claims（userId / roleCode）
        JI->>UC: 写入 ThreadLocal（userId / roleCode / permissions）
        UC-->>JI: 放行 → 进入 PermissionAspect 权限码比对
    else 校验失败（无 token / 过期 / 签名错误）
        JI-->>F: {code:401, message:"登录已过期，请重新登录"}
        F->>F: 清空 token → router.replace('/login')
    end
```

**关键约定**

| 项 | 约定 |
|---|---|
| Token 载体 | 请求头 `Authorization: Bearer <token>`，**不放 Cookie**（避免 CSRF，且前后端分离下 Header 更直观） |
| 有效期 | **8 小时**（`expiresIn: 28800`），与一个工作日等长 |
| 密钥管理 | `jwt.secret` 写在 `application.yml`，**禁止硬编码进 Java 代码** |
| 载荷内容 | 只放 `userId`、`roleCode`、`username` 三个非敏感字段；**禁止放密码、手机号、权限清单**（权限清单每次由拦截器从库或缓存取，避免 token 过长与权限变更不生效） |
| 放行规则 | 仅 `POST /api/auth/login` 与 Knife4j 文档资源放行，其余 `/api/**` 全部拦截 |
| 登出 | 无状态方案下服务端不维护黑名单，前端删除 Pinia 中的 token 并跳登录页即可；如需强制下线，后续可加 token 版本号（P2） |
| ThreadLocal 清理 | `UserContext.remove()` 必须写在 `try-finally` 的 `finally` 块中，防止 Tomcat 线程池复用导致用户信息串号 |

### 7.2 授权（RBAC）

**授权模型**：经典 RBAC 三级（用户 — 角色 — 权限）。一个用户只持一种角色（`sys_user.role_id` 单选，多角色为预留升级点）。

> **关于 `@PreAuthorize` 的说明**：`@PreAuthorize` 是 Spring Security 的方法级注解，其生效依赖 Security 的过滤器链与方法拦截器。本项目按 site-spec §6.2 的决策**不引入 Spring Security starter（不启用其过滤器链）**，仅引入 `spring-security-crypto` 模块用于 BCrypt 加密。因此本系统采用**功能等价的自研方案**：自定义 `@RequirePermission("sale:outbound:audit")` 注解 + `PermissionAspect` 环绕通知。职责与 `@PreAuthorize` 完全一致，但依赖更短（只有 jjwt + spring-aop），答辩时能把「登录 → 拦截 → 权限校验」整条链路指着自己写的类讲通。

**三层控制，缺一不可**

| 层 | 机制 | 位置 | 作用 |
|---|---|---|---|
| ① 动态路由（菜单级） | 登录后按 `menus[]` 过滤静态路由，未授权路由不注册 | 前端 `router/index.ts` | 用户看不到也进不去无权页面 |
| ② 按钮级显隐 | `v-permission="'outbound:audit'"` 指令 | 前端 `directives/permission.ts` | **体验优化，非安全边界** |
| ③ 方法级校验（权威） | `@RequirePermission` + `PermissionAspect` 环绕通知，比对 `UserContext` 中的权限码集合，不匹配抛 403 | 后端 `security/PermissionAspect` | **唯一权威**，绕过前端直接发请求也会被拦 |

**权限码命名规范**：`模块:资源:动作`，如 `product:create`、`inbound:audit`、`outbound:reverse`、`report:profit`。全项目共 40 个权限码（清单位于 site-spec §5.2），前后端共用一份。

**角色与关键权限对照（D2 制单审核分离 · D16 审核与冲销权限 · D19 盘点审核权）**

| 能力 | ADMIN | WAREHOUSE | SALES | 依据 |
|---|:--:|:--:|:--:|---|
| 采购入库：制单 / 提交 | ✔ | ✔ | ✘ | site-spec §2.2 |
| 采购入库：审核 / 驳回 | ✔ | ✘ | ✘ | **D16 仅 ADMIN** |
| 销售出库：制单 / 提交 | ✔ | ✘ | ✔ | site-spec §2.2 |
| 销售出库：审核 / 驳回 | ✔ | ✔ | ✘ | **D16 ADMIN + WAREHOUSE** |
| **冲销（入库单与出库单）** | ✔ | ✘ | ✘ | **D16 仅 ADMIN** |
| 盘点：建单 / 保存实盘数 | ✔ | ✔ | ✘ | site-spec §2.2 |
| **盘点：审核（确认调整）** | ✔ | ✘ | ✘ | **D19 仅 ADMIN** |
| 利润报表 | ✔ | ✘ | ✘ | D10 |

> **三条内控红线（答辩高频提问点，必须在按钮级 `@RequirePermission` 控制，而非仅菜单级）**
> 1. **制单权与审核权分离**（D2）：销售员开单、仓管员或管理员审核。
> 2. **审核权按单据类型分化**（D16）：**采购入库审核仅 ADMIN**（涉及付款金额），**销售出库审核 ADMIN + WAREHOUSE**（仓管负责发货出库）。
> 3. **冲销权仅 ADMIN**（D16）：冲销会回滚已过账的库存，是系统里破坏力最大的动作，必须收口到管理员一人；同理**盘点审核仅 ADMIN**（D19），因为盘盈盘亏会直接改写库存账面数。

### 7.3 密码存储

| 项 | 方案 |
|---|---|
| 算法 | **BCrypt**（`BCryptPasswordEncoder`，来自 `spring-security-crypto`，强度默认 10） |
| 存储 | `sys_user.password` 存散列值（60 位字符串），**明文永不落库、永不返回前端** |
| 比对 | 登录时用 `matches(明文, 散列)`，不自行实现摘要算法 |
| 传输 | 演示环境 HTTP 明文传输；生产建议 HTTPS（P2）。**答辩说明**：局域网单机演示场景，风险可接受；若需加固，前端可对密码做一次前端散列再传（不替代 HTTPS，仅防明文抓包） |
| 修改密码 | `PUT /api/auth/password` 需校验旧密码；`PUT /api/users/{id}` 中 `password` 为空表示不改密码 |
| 初始化 | D9 要求不预置业务数据，管理员账号由首次使用时在页面录入 |

> **为什么不用 MD5 / SHA**：MD5 与 SHA 是快速摘要算法，配合彩虹表可在秒级反查明文；BCrypt 内置随机盐且计算代价可调，即使两张表被拖库，同一密码的散列值也不同，是口令存储的最低合格线。

### 7.4 越权防护

| 越权类型 | 场景举例 | 防护措施 |
|---|---|---|
| **垂直越权** | SALES 直接调 `DELETE /api/users/{id}`；WAREHOUSE 直接调 `POST /api/outbound-orders/{id}/audit` | `@RequirePermission` 方法级注解统一拦截；菜单与按钮的隐藏只是补充 |
| **水平越权** | SALES 登录后查看/修改其他销售员的单据；SALES 在销量报表里看到全公司数据 | **D10 数据行级过滤**：`OutboundOrderServiceImpl` 与 `ReportServiceImpl` 的查询中，若当前用户 `roleCode = SALES`，SQL 追加 `AND o.create_by = #{currentUserId}`；单条查询与审核时同样校验归属 |
| **列级越权**（敏感字段） | WAREHOUSE 在销量报表看到金额；非 ADMIN 看到进货价与毛利 | **D10 列级脱敏**：`SalesSummaryVO` 与 `ProfitVO` 中的金额字段对 WAREHOUSE 置 `null`；`OutboundVO` 的 `costAmount` / `grossProfit`、`DashboardVO.monthProfit` 对非 ADMIN 置 `null`（完整矩阵见 §6.4.5） |
| **状态越权** | 直接调审核接口去审一张「草稿」单，绕过前端置灰 | 所有状态转移动作在 Service 入口做前置状态校验，并用 `UPDATE ... WHERE status = 1` 影响行数收口 |
| **参数篡改** | 改 Body 里的 `unitPrice`、`totalAmount` | 金额由后端按 `unit_price × quantity` 重算；`total_amount` / `payable_amount` 是冗余字段，后端覆盖写入，不信任前端传入值 |
| **ID 遍历** | 遍历 `/api/products/{id}` | 单条查询统一带 `del_flag = 0`；敏感操作（审核/冲销）落 `sys_operation_log`，异常频次可被发现 |
| **越权删除** | ADMIN 删掉自己或删掉唯一管理员 | `DELETE /api/users/{id}` 内置两条业务规则：禁止删自己、禁止删最后一个 ADMIN，违反返回 409 |

### 7.5 参数校验

**校验分层，三重防护**

| 层 | 机制 | 覆盖 |
|---|---|---|
| 前端 | Element Plus `el-form` 的 `rules`，主子表支持嵌套与动态校验；单据明细至少 1 行的校验 | 即时反馈，减少无效请求 |
| 接口层 | `@Valid` / `@Validated` + DTO 上的 `@NotBlank`、`@NotNull`、`@Size`、`@DecimalMin`；`@Validated` 支持嵌套校验 `items: @Valid List<OrderItemDTO>` | 统一返回 400，`message` 取首个字段错误 |
| 业务层 | Service 内的**业务规则校验**，如：商品编码重复、单据非草稿态、库存不足、存在关联数据不可删 | 统一返回 409，message 写成一句人话 |

**校验规则要点**

- 所有 `必填` 字段必须在 DTO 上标注，禁止只写在前端（前端校验可被绕过）。
- 数值类字段同时标注范围：金额 `>= 0`、数量 `> 0`、密码 `6–20` 位、账号 `4–20` 位。
- 时间区间（报表 `startDate` / `endDate`）校验「起始不晚于结束」，并限制最大跨度（如 366 天），防止全表扫描。
- 校验失败时 `message` 必须点名具体字段与原因，例如「商品【可口可乐 330ml】库存不足，当前可用 13，本次需出库 85」。

### 7.6 SQL 注入与 XSS 防护

| 威胁 | 防护措施 | 禁止事项 |
|---|---|---|
| **SQL 注入** | ① MyBatis 中**一律使用 `#{}` 预编译占位符**；② 报表 XML 里的 `IN` 与动态条件用 `<foreach>` 生成占位符；③ `ORDER BY` / 排序字段名使用**白名单映射**（前端传 `sortBy=amount` → 后端映射为固定列名），不拼接原始字符串；④ 分页由 MyBatis-Plus 插件处理 | **禁止 `${}` 拼接参数**；禁止字符串拼 SQL；禁止把前端传入的字段名直接放进 `ORDER BY` |
| **XSS 跨站脚本** | ① 前端默认使用 Vue 的 `{{ }}` 插值（自动 HTML 转义）；② 商品名称、备注等用户输入字段一律走文本插值，**不使用 `v-html`**；③ 后端在入库前对文本字段做长度与字符白名单校验；④ 响应头层面由浏览器默认防护兜底 | 禁止在任何页面使用 `v-html` 渲染用户输入；禁止把用户输入拼进 `innerHTML` |
| **CSRF** | Token 放在 `Authorization` Header 而非 Cookie，天然不随请求自动携带，CSRF 风险极低 | — |
| **CORS** | `WebMvcConfig` 精确配置允许来源（`http://localhost:5173`），**不使用 `*`**；开发环境推荐走 Vite proxy 从源头消除跨域 | 禁止 `allowedOrigins("*")` 配 `allowCredentials(true)` |
| **敏感信息泄露** | ① `UserVO` 不含 `password` 字段（Entity 不出 Controller）；② 日志参数脱敏：`password` 等字段替换为 `******`；③ 500 错误对外只返回固定文案，堆栈只进日志 | 禁止把完整堆栈返回前端 |
| **文件上传**（商品图，P2） | 校验文件类型白名单与大小上限，重命名存储，不保留原始文件名；上传目录与 jar 同级，不放在 classpath 内 | 禁止按前端传来的文件名直接落盘 |

---

## 八、异常处理设计

### 8.1 异常分类

| 类别 | 代表异常 | 抛出位置 | 错误码 | 是否可预期 |
|---|---|---|---:|:--:|
| **业务异常** | `BizException`（自定义，携带 `code` 与 `message`） | Service 层主动抛出 | `409`（主）、`404`、`403` | 是，属于正常业务流程的一部分 |
| **参数校验异常** | `MethodArgumentNotValidException`、`BindException`、`ConstraintViolationException` | Controller 入口 `@Valid` | `400` | 是 |
| **认证异常** | `JwtException`、`ExpiredJwtException`、未携带 token | `JwtInterceptor` | `401` | 是 |
| **授权异常** | `PermissionDeniedException`（自定义） | `PermissionAspect` | `403` | 是 |
| **请求方式/路径异常** | `HttpRequestMethodNotSupportedException`、`NoHandlerFoundException` | Spring MVC | `400` / `404` | 是 |
| **系统异常** | `NullPointerException`、`DataIntegrityViolationException`、SQL 异常等 | 任意位置 | `500` | 否，属于缺陷 |

**设计原则**

1. **业务异常必须带一句人话 message**：409 的 `message` 会被前端直接 `ElMessage.warning` 展示给用户，因此必须写成「商品【可口可乐】库存不足，当前可用 13，本次需出库 85」，绝不能写成「stock not enough」或空串。
2. **系统异常对外隐藏细节**：500 一律返回固定文案「系统繁忙，请稍后再试」，完整堆栈只写入日志与 `sys_operation_log.error_msg`。
3. **不在 Service 里 try-catch 后静默吞掉**：要么处理并抛出业务异常，要么不捕获。唯一允许吞异常的地方是「不影响主流程的旁路逻辑」（如日志写入失败、最近登录时间回写失败）。

### 8.2 全局异常处理器

统一由 `com.easystock.common.GlobalExceptionHandler`（`@RestControllerAdvice`）处理，按异常类型从具体到宽泛排列：

| 捕获顺序 | 异常类型 | 返回 code | 返回 message | 日志级别 |
|---|---|---:|---|---|
| 1 | `BizException` | 异常自带（通常 409） | 异常自带的业务描述 | `warn`（业务冲突不算系统故障，但需留痕） |
| 2 | `PermissionDeniedException` | `403` | 「你没有该操作权限」 | `warn` |
| 3 | `JwtException` / `ExpiredJwtException` | `401` | 「登录已过期，请重新登录」 | `info` |
| 4 | `MethodArgumentNotValidException` | `400` | 取 `BindingResult` 中首个字段错误描述 | `info` |
| 5 | `ConstraintViolationException` | `400` | 首个约束违反描述 | `info` |
| 6 | `HttpRequestMethodNotSupportedException` | `400` | 「请求方式不支持」 | `info` |
| 7 | `NoHandlerFoundException` | `404` | 「接口不存在」 | `info` |
| 8 | `DataIntegrityViolationException` | `500` | 「系统繁忙，请稍后再试」（日志中记录真实约束名，很可能是唯一索引冲突） | `error` + 完整堆栈 |
| 9 | `Exception`（兜底） | `500` | 「系统繁忙，请稍后再试」 | `error` + 完整堆栈 |

> **为什么兜底 message 不暴露真实错误**：课程演示环境虽无外部攻击者，但把 `NullPointerException` 的堆栈甩到页面上，既难看又会在答辩时放大缺陷观感；统一文案 + 后台留痕是正确做法。

### 8.3 异常处理流程

```mermaid
flowchart TD
    A["Controller / Service 抛出异常"] --> B{"异常类型判断"}
    B -->|"BizException 业务异常"| C["取自定义 code 与 message<br/>如 409 库存不足"]
    B -->|"MethodArgumentNotValidException"| D["取 BindingResult 首个字段错误<br/>code = 400"]
    B -->|"JwtException / 无 token"| E["code = 401 登录已过期"]
    B -->|"PermissionDeniedException"| F["code = 403 无权限"]
    B -->|"请求方式 / 路径不匹配"| G["code = 400 或 404"]
    B -->|"其他 Exception"| H["code = 500<br/>message 固定为「系统繁忙，请稍后再试」"]

    H --> H2["log.error 打印完整堆栈"]
    C --> I["GlobalExceptionHandler 统一包装<br/>Result.fail（code, message）"]
    D --> I
    E --> I
    F --> I
    G --> I
    H2 --> I

    I --> J["LogAspect 落 sys_operation_log<br/>success = 0，errorMsg 存摘要"]
    J --> K["返回 HTTP 200 + {code, message, data: null}"]
    K --> L["前端 request.ts 响应拦截器按 code 分支处理"]
    L --> M1["401 → 清 token 跳登录"]
    L --> M2["403 → 提示无权限"]
    L --> M3["409 → warning 直接展示后端 message"]
    L --> M4["500 → 提示系统繁忙 + console.error"]
```

### 8.4 操作日志落库设计

日志由 `@Log(module = "销售出库", operation = "审核出库单")` 注解 + `LogAspect` 环绕通知统一采集，落到 `sys_operation_log` 表。

| 落库字段 | 来源 | 说明 |
|---|---|---|
| `user_id` / `username` / `real_name` | `UserContext`（ThreadLocal） | 快照冗余，用户被删后日志仍可读 |
| `module` / `operation` | `@Log` 注解属性 | 页面上按模块筛选 |
| `request_method` / `request_url` | `HttpServletRequest` | |
| `method_signature` | `JoinPoint` 的方法全限定签名 | 便于定位代码位置 |
| `params` | 入参 JSON，**脱敏后**存储 | `password`、`oldPassword`、`newPassword` 字段替换为 `******` |
| `ip` / `user_agent` | 请求头 / Hutool 工具 | |
| `cost_ms` | 环绕通知计时 | 慢操作可在日志页排序发现 |
| `success` / `error_msg` | 正常返回记 1；抛异常记 0 并存异常摘要（截断至 2000 字符） | **失败操作更要留痕** |

**三条落库纪律**

1. **日志写入不参与业务事务**：`LogAspect` 在业务方法返回/抛异常后写入，业务回滚不会带走日志，日志失败也不会拖垮业务。
2. **只记录通过鉴权的请求**：`LogAspect` 的执行顺序在 `PermissionAspect` 之后（通过 `@Order` 控制），因此 401 / 403 请求不会被无差别记录，日志表里留下的都是真正触达业务的操作。
3. **参数必须脱敏**：任何包含 `password` 字样的字段在序列化为 JSON 后立即替换，禁止明文入库。

---

## 九、关键技术决策（答辩要点）

> 每条决策统一按「**结论 → 备选方案 → 权衡 → 代价与应对 → 答辩一句话**」展开。这五条是答辩时最容易被追问的点，务必能脱稿讲清。

### 9.1 为什么前后端分离

| 项 | 内容 |
|---|---|
| **结论** | 前端 `easy-stock-web`（Vue 3 + Vite，端口 5173）与后端 `easy-stock-server`（Spring Boot，端口 8080）**两个独立工程**，通过 `/api/**` 的 HTTP JSON 通信，后端不渲染任何页面 |
| **备选方案** | ① 传统 SSR：Spring Boot + Thymeleaf/JSP 服务端渲染；② 纯前端 + 后端 BaaS |
| **权衡** | 分离的收益是**职责解耦与并行开发**：前端专注 15 页交互与图表，后端专注 69 个接口与库存算法，双方按 `site-spec.md` §5 的契约并行开工，互不阻塞；且同一套接口天然可复用于未来的小程序或 App。代价是引入跨域与鉴权两套额外机制 |
| **代价与应对** | 跨域：开发环境用 Vite proxy 转发，从源头消灭跨域；演示环境用 `vite preview` 同机托管，同样同源。鉴权：无 Cookie/Session，改用 JWT（见 9.4） |
| **答辩一句话** | 「前后端分离让前端 15 个页面和后端 69 个接口能按一份契约并行开发，接口层还能直接复用到未来的移动端；跨域用 Vite 代理从源头解决，会话用 JWT 承载，两个代价都可控。」 |

### 9.2 为什么用统一单据模型

| 项 | 内容 |
|---|---|
| **结论** | 采购入库单、销售出库单、盘点单三类单据**共用 `biz_order` + `biz_order_item` 两张表**，用 `order_type`（`INBOUND` / `OUTBOUND` / `STOCKTAKE`）区分业务语义（D6） |
| **备选方案** | 三类单据各自建表（采购单 + 采购明细、销售单 + 销售明细、盘点单 + 盘点明细，共 6–8 张表） |
| **权衡** | 三类单据的**表头字段重合度超过 80%**（单号、往来对象、单据日期、金额、状态、制单人、审核人、审核意见、备注）。抽象后：状态机写一套、编号生成器写一套、审核/冲销逻辑写一套、列表查询与权限码写一套，**表数从 8 张压到 2 张，代码量减少约 40%**。这是本项目最划算的一次抽象 |
| **代价与应对** | 代价是 `order_type` 带来的**多态语义**：`partner_id` 可能指向供应商也可能指向客户，`total_amount` 在三类单据里含义不同。应对手段有三：① 制定 `site-spec` §4.3 的**字段使用对照表**强制约束；② **DTO 按类型拆分**——`InboundDTO` 只有 `supplierId`、`OutboundDTO` 只有 `customerId`，Controller 强制填充 `orderType` 与 `partnerType`，前端拿不到「填错对象」的机会；③ 开发中期跑一次数据自检 SQL |
| **答辩一句话** | 「三类单据表头字段重合度超过 80%，统一建模后状态机、编号生成器、审核冲销逻辑只写一套，8 张表压到 2 张；多态语义用『字段使用对照表 + 按类型拆分 DTO』两个手段约束住。」 |

### 9.3 为什么用 MyBatis-Plus（而不是 JPA 或纯 MyBatis）

| 项 | 内容 |
|---|---|
| **结论** | ORM 选 **MyBatis-Plus 3.5.6**，单表 CRUD 零 XML，报表类复杂查询仍写 XML |
| **备选方案** | ① Spring Data JPA；② 原生 MyBatis（全部手写 XML）；③ JDBC Template |
| **权衡** | JPA 的 `Repository` + 方法名推导看似省事，但**联表聚合与动态条件查询一旦复杂就难以调优**，生成的 SQL 不可控，答辩时被问「这条 SQL 怎么执行的」答不上来；原生 MyBatis 则要为 14 张表手写大量重复的单表 CRUD。MyBatis-Plus 取中间：**单表 CRUD、分页、逻辑删除、`create_time` 自动填充全部内置**，同时**保留手写 SQL 的能力** |
| **代价与应对** | 代价是团队需理解 `Wrapper` 与插件机制。应对：规定「**单表走 MP 的 `LambdaQueryWrapper`，联表与聚合一律写 XML**」，报表 SQL 集中在 `resources/mapper/*.xml`，既好排查，又能作为**手写 SQL 的技术深度证据**进 PPT |
| **答辩一句话** | 「MyBatis-Plus 帮我们省掉了 14 张表的重复单表 CRUD 与分页样板代码，同时把联表聚合和报表查询留给手写 XML——既有开发效率，又保留了能讲清楚的 SQL 调优证据。」 |

### 9.4 为什么 JWT 无状态（而不是 Session）

| 项 | 内容 |
|---|---|
| **结论** | 登录成功后签发 **JWT**（jjwt 0.12.6，有效期 8 小时），此后每次请求携带 `Authorization: Bearer <token>`，服务端用 `JwtInterceptor` 解析校验，**不保存任何服务端会话** |
| **备选方案** | ① Tomcat Session + Cookie（有状态）；② Session + Redis 集中存储 |
| **权衡** | 前后端分离下 Cookie 会引入 CSRF 与跨域携带（`SameSite` / `withCredentials`）的一堆配置坑；Session 还要额外引入 Redis 才能支持多实例。JWT 方案下：**服务端零会话存储**，`java -jar` 重启后用户不用重新登录，演示时更稳；且「签发 → 携带 → 校验 → 放行」四个环节各自对应一个类，答辩时能指着代码讲通 |
| **代价与应对** | 代价有两条：① **无法主动踢人下线**（token 签发后 8 小时内始终有效）——应对是 token 只放 `userId` 与 `roleCode`，敏感操作（改密、删用户）在 Service 里二次校验；若确需强制下线，后续在 `sys_user` 加一个 token 版本号字段即可（P2）；② **token 有体积**——应对是载荷只放三个短字段，权限清单由拦截器从库读取而非塞进 token，避免 token 过长与权限变更不生效 |
| **答辩一句话** | 「JWT 让服务端不保存任何会话，服务重启后用户不掉线，演示更稳；无法主动踢人的代价通过『敏感操作二次校验』补上，后续加一个 token 版本号字段就能支持强制下线。」 |

### 9.5 为什么库存要乐观锁

| 项 | 内容 |
|---|---|
| **结论** | `inv_stock` 表加 **`version` 字段**，出库扣减走**乐观锁 CAS 条件更新**：`UPDATE inv_stock SET quantity = quantity - #{q}, version = version + 1 WHERE product_id = ? AND version = ? AND quantity >= #{q}`，影响行数为 0 即抛 `BizException(409)` |
| **备选方案** | ① `SELECT ... FOR UPDATE` 悲观行锁；② 分布式锁（Redis / Redlock）；③ 数据库悲观锁表 |
| **权衡** | 悲观锁要**严格保证加锁顺序**否则可能死锁，且写锁会显著抬高锁等待，代码里还要处处小心事务范围；分布式锁需要引入 Redis，与本系统「单实例、无中间件」的定位冲突。CAS 方案**无锁等待、实现短、可验证**——扣减是否成功只看 UPDATE 的影响行数，一行 `if (rows == 0) throw` 就能说清楚 |
| **代价与应对** | 代价是**高并发下重试率上升**（本项目并发极低，不构成问题），以及**必须配合事务与幂等**才能完整。因此落地为四层：① `quantity >= #{q}` 保证库存不可能被扣成负；② `version` 防丢失更新；③ `@Transactional` 保证余额、流水、单据状态原子一致；④ `UPDATE biz_order SET status=2 WHERE id=? AND status=1` 防重复过账，再加前端按钮 `loading` 防抖 |
| **验收方式** | 写一段 **10 线程并发审核同一张出库单**的测试，结果必须**有且仅有 1 条成功、其余返回 409**，测试代码与结果截图进答辩 PPT |
| **答辩一句话** | 「库存扣减用乐观锁 CAS 而非悲观锁：无锁等待、无死锁风险、实现只需一行影响行数判断；再叠上事务、状态前置校验和前端防抖四层防护，保证任何并发下库存都不会被扣成负数、单据不会被重复过账。」 |

---

## 附录 A · 与上游文档的一致性核对

| 核对项 | 上游口径 | 本文档位置 | 结果 |
|---|---|---|:--:|
| 系统命名 | 存易通 EasyStock（D1） | 文档头 | ✔ |
| 技术栈版本 | site-spec §6.2（JDK 17 / Boot 3.2.5 / MP 3.5.6 / MySQL 8 / jjwt 0.12.6 / Knife4j 4.x） | §二、§四 | ✔ 逐字一致，无自造版本 |
| 前端技术栈 | Vue 3.4 + Vite 5 + Element Plus 2.7 + Pinia 2 + Router 4 + Axios 1 + ECharts 5、**TypeScript**（D4） | §二 | ✔ |
| 页面数 | 15 页（D5 + D41） | §一、§二 | ✔ |
| 表数量 | 14 张，库名 `easy_stock`（D6） | §三、§六 | ✔ |
| 单据状态 | 后端枚举 `0 草稿 / 1 待审核 / 2 已审核 / 3 已冲销`（D7） | §三、§六 | ✔ |
| 接口数量 | 69 个（site-spec §5，D44 删 `/api/logs`） | §五 统计表，8 模块求和 = 69 | ✔ |
| 错误码 | `0 / 400 / 401 / 403 / 404 / 409 / 500`（site-spec §5.1） | §5.4、§八 | ✔ |
| 分页字段 | `records` / `total` / `pageNum` / `pageSize` / `pages` | §5.3 | ✔ |
| 成本口径 | 移动加权平均（D3） | §三、§6.1 | ✔ |
| 报表可见性 | 利润报表仅 ADMIN（D10） | §三、§7.2 | ✔ |
| 演示数据 | 不预置业务数据，全部页面录入（D9） | §四、§6.1 | ✔ |
| 鉴权方案 | 自定义 JWT + 拦截器 + `@RequirePermission` + AOP，**不启用 Spring Security 过滤器链** | §7.1、§7.2 | ✔（已说明为何不用 `@PreAuthorize`） |
| 防超卖 | CAS 条件更新 + 事务 + 状态校验 + 前端防抖（**BR-OUT-03**） | §6.3.3、§9.5 | ✔ |
| 移动加权重算时机 | **BR-IN-04 + D13**：公式同上；**只有「入库过账」与「入库冲销」改变 `avg_cost`**，盘盈/盘亏均不重算 | §6.4.1 | ✔ |
| 冲销回滚口径 | **BR-RV-01/02/08**：`quantity` ← 逆运算还原值（**不取快照**）；`avg_cost` ← 逆运算值（分母 ≤ 0 置 0）；`total_amount` ← 派生 `quantity × avg_cost`。**快照仅作 BR-RV-07 校验基准**。⚠ 此行 v1.3 曾写作「按快照回滚 quantity / total_amount」，**已作废**（数据损坏级缺陷） | §6.4.3 | ✔（已修正） |
| 明细表逻辑删除 | **D11**：`biz_order_item` **不加 `del_flag`**，加 `create_time`；SQL 中禁止针对明细的 `del_flag` 过滤 | §6.1 约定 2 | ✔ |
| 成本字段精度 | **D12**：`inv_stock.avg_cost`、`biz_order_item.unit_cost` 为 `decimal(12,4)`，展示层再取 2 位 | §6.1 约定 1、§6.4.2 | ✔ |
| 成本双写快照 | **BR-OUT-05**：出库审核时写入 `biz_order_item.unit_cost` 与 `inv_transaction.unit_cost`，报表直接 SUM，禁止实时反推 | §6.4.2 | ✔ |
| 冲销逆运算 | **BR-RV-02**：入库冲销按逆运算回退成本，分母 ≤ 0 置 0；出库冲销不重算 | §6.4.3 | ✔ |
| 报表统计口径 | **只计 `status = 2`，已冲销 `status = 3` 不计入** | §6.4.4、§三 M7 | ✔ |
| 报表可见性 | 利润仅 ADMIN；销量 SALES 仅本人、WAREHOUSE 隐藏金额列（D10） | §6.4.5、§7.4 | ✔ |
| 数据一致性三条恒等式 | `requirements-spec.md` §7.4 | §6.3.4（已加交叉引用） | ✔ |
| 库存总值唯一口径 | **BR-STK-01**：`total_amount` 恒等于 `quantity × avg_cost`，**不校验流水 amount 累加和**；恒等式只校验数量 | §6.3.4 禁区说明 | ✔ |
| 盘盈等价性 | **BR-PD-07**：盘盈重算与不重算数学等价，取不重算 | §6.4.1 推导 | ✔ |
| 冲销容差 | **BR-RV-06**：不做记账式冲减；存储 4 位、展示 2 位；理论舍入界 `0.0001 × 回退数量` | §6.4.3 | ✔ |
| 冲销一致性判定 | **BR-RV-07（D14）**：阈值 `0.0001 × 回退数量 + 0.01`；一致→**写逆运算值**+ 三个值留痕；不一致→终止回滚 + 409「单据数据异常，冲销已终止，请联系管理员核查（差异 X.XXXX）」，**禁止静默修正** | §6.4.3 | ✔ |
| 冲销拦截分工 | **BR-RV-07** 管「数据对不对得上」；**BR-RV-03**（`quantity >= q`）管「会不会冲成负库存」；**两者分属不同阶段，不合并** | §6.4.3 | ✔ |
| 一致性判定的两条路径 | **路径 A（流水回溯）** 用流水 `before_quantity` 作分母；**路径 B（公式逆运算）** 用「当前 quantity − 本次数量」作分母。分母不同是能抓出漂移的关键；**不新增 `before_amount` / `after_amount` 字段** | §6.4.3 | ✔ |
| 展示位数分工（BR-STK-02） | **实时库存列表的 `avg_cost` 列展示 4 位**（让「数量 × 均价 = 库存总值」在页面上可现场核对）；`biz_order_item.unit_cost`、利润报表成本列、库存流水单价列、库存总值列**一律 2 位**。配套 AC-3.9.9：任意一行「数量 × 均价」四舍五入到 2 位必须与总值列一致 | §6.4.2、§7.2 | ✔ |
| 库存总值精度 | D12 连带 / **D15**：`inv_stock.total_amount` = **`decimal(14,4)`** 存储、2 位展示；与 `biz_order.total_amount`（`decimal(12,2)`）同名不同义 | §6.1 约定 1、§6.3.4 | ✔ |
| **冲销数量取值** | **BR-RV-08（D17）**：`quantity` ← **逆运算还原值**（当前 ∓ 变动量，带负库存闸门），**不取 `before_quantity` 快照**；快照仅作 BR-RV-07 校验基准 | §6.4.3 | ✔ |
| 冲销负库存闸门 | **BR-RV-03**：冲销后 quantity < 0 → 409「冲销将导致库存为负，请先处理相关出库单据」，**库存保持原值、无 REVERSE 流水、原单仍为已完成**（AC-3.7.13） | §6.4.3 | ✔ |
| 审核权分化 | **D16**：采购入库审核仅 ADMIN；销售出库审核 ADMIN + WAREHOUSE；**冲销仅 ADMIN** | §7.2 | ✔ |
| 盘点审核权 | **D19**：盘点单审核（确认调整）**仅 ADMIN**；建单与保存实盘数 ADMIN + WAREHOUSE | §7.2 | ✔ |
| 报表四项统一口径 | **BR-RPT-01~05**：按 `order_date` / 只计 status=2 / 除零返回 0 / 只读快照 / 过滤在后端 | §6.4.4、§6.4.2、§6.4.5 | ✔ |

## 附录 B · 答辩时讲架构的三句话

1. **总体架构**：前后端分离的单体分层系统——浏览器 → Vue3 前端 → JWT 拦截器与权限切面 → Controller → Service（事务边界）→ MyBatis-Plus → MySQL，请求链路上的认证与授权分离，认证回答「你是谁」，授权回答「你能不能做」。
2. **数据一致性**：库存采用「余额表 + 流水台账」双写，余额用乐观锁 CAS 防超卖，流水只追加不修改——余额算错时用流水重放就能定位，三条恒等式（`inv_stock.quantity` 等于流水之和、流水前后量连续、每张已审单据对应等量流水）是数据正确性的验收标准。
3. **设计取舍**：统一单据模型、MyBatis-Plus、JWT 无状态、乐观锁这四个决策，共同点是**用最少的中间件换取最大的可讲清楚性**——不引 Redis、不引 Spring Security 全家桶、不做容器化，把复杂度预算全部留给「库存算法与并发正确性」这个真正的得分点。

---

> **文档维护说明**：本文件由 requirement-architect（文构间）维护，是架构层面的唯一事实来源。若开发过程中发生架构级变更（新增模块、调整分层、改变部署形态），必须先更新本文档再改代码；若与 `site-spec.md` / `decisions-g1.md` 出现冲突，以 `decisions-g1.md` 为准并回写其余文档。
