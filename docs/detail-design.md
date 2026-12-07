# 存易通 EasyStock · 详细设计说明书（detail-design.md）

> 交付对象：后端实现者（本人）、答辩准备、 teachers 追问时的答案底稿
> 文档版本：**v1.8**（演示数字统一 D24 + 角色隔离 `null` 后端纪律 ｜ 终稿）｜ 作者：backend-engineer（柯云生）｜ 状态：**已落盘，可直接照此编码**

## 〇、文档定位与口径声明

| 项 | 说明 |
|---|---|
| 本文回答什么 | 「关键技术点**具体是怎么实现的**」——审核过账怎么保证不出负数、均价怎么算、状态流转怎么拦、事务边界画在哪 |
| 本文不回答什么 | 页面长什么样（见 `design-spec.md`）、字段定义细节（见 `site-spec.md` §4）、表关系与索引（见 `database-design.md`） |
| 唯一事实来源 | `site-spec.md` **v1.4（929 行）** 的 §4 数据模型与 §5 接口契约（**共 69 个接口，已冻结；D44 删除 `/api/logs`**）；冲突时以 `decisions-g1.md` 为准 |
| 算法与事务对齐 | 与 `architecture-design.md` **v1.9 §6.3–§6.4** 及 `requirements-spec.md` 的 BR 编号保持一致，已落地：**D11**（明细无 `del_flag`）、**D12 + D15**（成本字段 `decimal(12,4)`、库存总值 `decimal(14,4)`、容差 `0.0001 × 数量 + 0.01`）、**D13**（只有入库过账与入库冲销改 `avg_cost`）、**D14**（BR-RV-07 容差自检，严禁静默修正）、**D16**（采购入库审核仅 ADMIN / 销售出库审核 ADMIN+WAREHOUSE / 冲销仅 ADMIN）、**D17**（**采纳 BR-RV-08：快照只作 `Q_A` 校验基准，绝不参与赋值**）、**D19**（盘点单审核仅 ADMIN）、**D20**（利润趋势复用 `profit/list?trendGroupBy=DAY\|MONTH`，**不新增接口**，总数仍 69（D44），缺失日期后端补 0）、**D21**（明细单价 `>= 0`）、**D22**（VO 下发 `statusLabel`）、**D23**（`unit_cost` 统一 `decimal(12,4)`，仅成本类；业务单价/标价仍 `decimal(12,2)`，**不得批量误改**）、**D24**（**只约束演示的入库组合**：两次入库数量必须相同 → `100@18 → 100@20 → 均价恰为 19.0000` 整除无舍入；**禁止**「100@18 + 50@20」这类产生 18.6667 的组合；**演示必须走两次入库**。**此条不涉售价**）、**D25**（**演示售价定 `26.00`**，完整链：盘亏 2 → 出库 **185 @26.00** → 余 **13**、缺口 7 → 销售 **4810.00** / 成本 **3515.00** / 毛利 **1295.00** / **26.92%**；**成本必须按加权均价 19.0000 结转，用 18.00 等于把「移动加权平均」这个功能演没了**；**`28.00`（早期草稿的售价）从未被任何裁决确认，已作废**）、**D26**（销量 KPI 挂进现有 `#57 /api/reports/sales-summary` 的响应 `summary` 对象，**不新增接口**，守 69（D44）；此条覆盖 D18② 的「新增端点」表述）、**D27**（`unit_cost` 默认展示 2 位；**同视图同时出现 `unitCost` 与 `costAmount` 时该视图按 4 位**，保证「数量 × 单位成本 = 成本金额」可现场心算）、**D28**（登录页「一键填充演示账号」是**纯前端能力**，走前端环境变量 `VITE_DEMO_ACCOUNT_ENABLED` + `v-if` **整块渲染**，**后端不引入任何 `demo.*` 配置项**）、**D29**（**超卖判定 100% 在后端审核过账时做，返回 `409`**，`message` 格式「当前账面库存 X 箱，本次出库 Y 箱，缺口 Z 箱」；**前端禁止本地预判拦截**，只直出后端 message；草稿保存与提交**不校验库存**；与 D17「冲销将导致库存为负 → `409`」**同源同码**）、**D30 / BR-RV-09**（冲销时 BR-RV-03 与 BR-RV-07 同时命中 → **固定先判 BR-RV-03**，通过后才判 BR-RV-07；两条文案必须可区分，AC-3.7.13 断言的是 **BR-RV-03** 的文案）、**D31**（演示第 7 步**出库审核人固定为仓管员 `store`**，不是 admin；流水**不补 `createBy` 筛选**，改为每行展示「操作人 + 关联单号」）、**D32**（409 文案的**三项 X / Y / Z 全部由后端下发**，前端**整句直出、不拼接、不做减法**）、**D33**（AC-3.9.10 改**整单校验** `Σ(quantity × unitCost)` 舍入 2 位 === 单据头 `costAmount`，**不新增 `OutboundItemVO.costAmount` 字段**）、**D36**（**作废数字必须点名，不许抹掉**：自查改为**白名单制**——`28.00` 只允许出现在**作废声明的说明文字**里，出现在**用例数据 / 期望值 / 演示脚本 / 算例**中即为违反。**为凑 `grep` 归零而抹掉数字，是拿"检查方便"换"防护失效"**；不点名的作废声明等于没有，后来人不知道被否掉的是哪个数，下次仍可能把 `28.00` 当新想法重新引进来）、**D37**（**驳回「`quantity` 恒为正」**：`inv_transaction.quantity` **有符号**——入库 `+100`、出库 `−185`、冲销入库单 `−100`、冲销出库单 `+185`；**`bizType` 只说明业务类型，不承载方向**。这是**数据字典字段语义**，单方面改等于破 `site-spec.md` §4 与 SRS §7.2.4 的契约）、**D38**（演示第 12 步两幕冲销是**硬顺序**：先冲销 100 箱入库单被 BR-RV-03 拦 → 后冲销 185 箱出库单成功；**不得调换**）、**BR-51-4**（流水的「操作人」= **触发库存变动的审核人**，**不是制单人**；用 `sale` 筛库存流水恒为 0 条属正确行为）、**BR-51-6 / D35**（写入纪律：`create_by` 必须取 `UserContext.getUserId()`，**严禁**取 `biz_order.create_by`；`REVERSE` 同理记执行冲销的人；验收 **AC-3.9.14** 命中行数必须为 0）、**BR-RV-03 / BR-RV-07 / BR-RV-08**、**BR-STK-01 / BR-STK-02**、**BR-PD-07**、**BR-RPT-01~05**、**BR-70-3**（非 ADMIN 的 `summary.grossProfit` 必须 `null`）、**BR-70-4**（**后端禁止 `0` 兜底**：所有按角色隔离的字段一律 `null`，VO 层**直接不填充**；与前端「禁 `?? 0`」**两头堵**，缺一边即被对方兜底抵消）、**BR-STK-03**（同视图 `unitCost` + `costAmount` 时该视图按 4 位展示）、**BR-STK-04**（**后端不得截位**：严禁 VO 层对 `avgCost` / `unitCost` 做 `setScale(2)` 再下发，原样透传 4 位）。<br>⚠ arch 与 SRS 冲突时**以 SRS 的 BR 编号为准**并回写 arch（D17 即以此覆盖了 arch 的「quantity 取快照赋值」写法） |
| 字段口径 | 本文所有字段、枚举值、错误码与 `site-spec.md` **逐字一致**，不做任何重命名 |
| 代码形态 | 全文只出现**伪代码与伪 SQL**（写在代码块里用于说明），不产出 `.java` / `.xml` / `.sql` 文件 |

### 0.1 全文用到的一致性口径（先立规矩，后面所有算法都依赖它）

> 这三条是本文所有算法的共同前提，答辩被追问「库存会不会算错」时先答这三条。

1. **流水是唯一真相**：`inv_transaction` 只追加、不修改、不删除；`inv_stock` 是余额快照，可由流水重放复算。
2. **总额派生（BR-STK-01，库存总值唯一口径）**：`inv_stock.total_amount` **恒等于 `quantity × avg_cost`**（`decimal(14,4)` 派生写入，不取整），**不要求等于流水 `amount` 的累加和**——移动加权平均下两者数学上不等价，属算法固有特性而非数据错误，**禁止**把「总值 = Σ流水金额」写成一致性自检。
3. **出库不改均价（决策 D13）**：全系统**只有「入库过账」与「入库冲销」两个动作会改变 `avg_cost`**。出库、盘盈、盘亏、出库冲销、盘点冲销一律**只读取/只回滚，不重算**。这是移动加权平均的标准性质，也是本文 §2.1 算法的边界。
4. **精度口径（决策 D12 + D15）**：`inv_stock.avg_cost` 与 `biz_order_item.unit_cost` 为 **`decimal(12,4)`**；**`inv_stock.total_amount` 为 `decimal(14,4)`**（存储 4 位、展示 2 位，与 avg_cost 同源）；其余金额列仍为 `decimal(12,2)`。中间计算不提前截断，只在最后一步四舍五入。**金额类一致性容差统一为 `0.0001 × 数量 + 0.01`**（覆盖原「容差 0.02」的表述）。
5. **⚠ 两个「成本类」判据的表象陷阱（arch v1.9 提醒，写实体类时会正面撞上）**
   - **判据**：「参与移动加权平均成本计算与留痕的才是成本类」——用它替代枚举字段名，新增字段时能直接判。
   - **唯一例外表象**：**`inv_stock.total_amount` 是金额、不是单价，却必须 `decimal(14,4)`**。因为它是**冲销逆运算的分子**（`C = (total_amount − q×P) ÷ Q_B`），且必须严格满足 `T = Q × C`。**若有人把「成本类」读成「单价类」，就会顺手把它截成 2 位**——这个错误极隐蔽：**2 位看起来完全正常，只有冲销还原时才差出尾数**。
   - **同名不同精度**：`inv_stock.total_amount`（`decimal(14,4)`，库存总值）与 `biz_order.total_amount`（`decimal(12,2)`，单据金额）**同名不同义**。两个实体类上都要加注释，**写 SQL 联表时最容易取错列**。

### 0.2 错误码使用约定（与 `site-spec.md` §5.1 一致）

| code | 本文的使用场景 |
|---|---|
| `400` | 参数校验失败（`@Valid` 命中、明细为空、数量 ≤ 0） |
| `401` | Token 缺失/过期/被篡改 |
| `403` | `@RequirePermission` 权限码未命中 |
| `404` | 单据/商品/用户不存在（含逻辑删除） |
| `409` | **业务/资源状态冲突**：状态不允许（含**冲销被拦**）、**库存不足（防超卖）**、乐观锁冲突耗尽、编码重复、重复处理预警、存在关联数据不可删。**不是冲销专用码** |
| `500` | 未预期异常（数据一致性自检失败等） |

> 所有 `409` 的 `message` 必须是**一句能直接弹给老师看的人话**。防超卖的**唯一文案格式**（D29 定稿）：**「当前账面库存 X 箱，本次出库 Y 箱，缺口 Z 箱」**，例如「当前账面库存 13 箱，本次出库 50 箱，缺口 37 箱」（数字取自 §2.1.8 算例 B 演示链路步骤 7）。
> **⚠ D32：三项 X / Y / Z 全部由后端在 `message` 里一次性下发，前端整句直出——不拼接、不做减法、不套模板。** 禁止「后端只给 X / Y、前端算 `Z = Y − X`」的写法。两条理由：① 与 D29「前端禁止本地预判」同一条原则——**前端手上的"可用数"是缓存值，并发下可能与后端 CAS 实际读到的不同**（前端显示 13、后端实际读到 11），此时前端算的"缺口 37"与后端判定的"缺口 39"对不上，**而这个数字会被老师当场念出来**；② 「前端自算避免两处维护」恰恰制造了两处维护——后端维护 X/Y、前端再维护模板 + 减法逻辑，改一处忘一处；**后端整句下发才是真正的单点维护**。③ 缺口是**业务结论**（要不要补采购、补多少），不是展示细节，与 D22「状态文案由后端下发」同理。
> **⚠ `409` 不是冲销专用码**：本系统 `409 Conflict` 统一用于「**业务/资源状态冲突**」这一类，**冲销被拦**（状态不允许、冲销将导致库存为负、BR-RV-07 一致性校验不通过）与**出库库存不足（防超卖）**、乐观锁重试耗尽、重复审核，**全部返回 `409`**，靠 `message` 区分，不另设码。**全系统「库存不够」只有 `409` 一种码**（与 D17「冲销将导致库存为负 → 409」同源同码）。见本节上表与 §6.5 异常分类。

---

## 一、核心业务流程时序图

> 共 5 张。前 4 张对应任务书要求（登录鉴权 / 入库审核过账 / 出库扣减防超卖 / 盘点过账纠平），第 5 张「单据冲销」为补充，因为冲销的反向流水生成规则同样属于核心技术点。
> 图中 `rect` 包裹区域 = **事务边界**；每张图下方配「关键节点说明」，逐条标出事务从哪一步开始、在哪一步提交、失败回滚到哪。

### 1.1 登录鉴权：JWT 签发 → 拦截器 → 返回用户信息与菜单

```mermaid
sequenceDiagram
    autonumber
    actor U as 用户
    participant C as AuthController
    participant S as AuthServiceImpl
    participant B as BCryptPasswordEncoder
    participant M as MySQL
    participant J as JwtUtil
    participant I as JwtInterceptor
    participant P as PermissionAspect

    U->>C: POST /api/auth/login（username, password）
    C->>S: login(LoginDTO)
    S->>M: SELECT sys_user WHERE username = ? AND del_flag = 0
    M-->>S: 用户行（含 password 密文）或空
    alt 用户不存在
        S-->>C: BizException 401 用户名或密码错误
    else 用户存在但 status = 0
        S-->>C: BizException 403 账号已停用，请联系管理员
    else 正常
        S->>B: matches(明文, 密文)
        B-->>S: true 或 false
        alt 密码不匹配
            S-->>C: BizException 401 用户名或密码错误
        else 匹配成功
            S->>M: SELECT sys_role WHERE id = role_id（取 role_code / role_name）
            S->>M: SELECT sys_permission 经 sys_role_permission 联查该角色权限码
            M-->>S: perm_code 集合 + 菜单行
            S->>J: generateToken(userId, username, roleCode)
            J-->>S: token（有效期 8 小时 = 28800 秒）
            S->>M: UPDATE sys_user SET last_login_time / last_login_ip
            S-->>C: LoginVO（token, userInfo, permissions, menus）
            C-->>U: code=0
        end
    end

    U->>I: 携带 Authorization Bearer token 访问任意业务接口
    I->>I: 校验签名与过期时间
    alt 无效或过期
        I-->>U: 401 未登录或登录已过期
    else 有效
        I->>I: 解析出 userId / roleCode / permissions 写入 UserContext（ThreadLocal）
        I->>P: 放行到目标方法，触发 @RequirePermission 环绕通知
        alt 权限码命中
            P-->>U: 正常执行
        else 未命中
            P-->>U: 403 你没有该操作权限
        end
        I->>I: finally 中 UserContext.clear()（线程池复用必须清理）
    end
```

**关键节点说明**

| 节点 | 说明 |
|---|---|
| ① 认证与授权分离 | 认证在 `JwtInterceptor`（校验「你是谁」），授权在 `PermissionAspect`（校验「你能不能干这件事」）。两者职责不混，权限码写死在方法注解上，**后端是唯一权威**，前端 `v-permission` 只做按钮置灰。 |
| ② 事务边界 | **登录链路全程不加事务**。它是三次独立读 + 一次 `last_login_time` 更新；更新失败不影响发牌，用 `try-catch` 吞掉并只记 warn 日志，避免「打点失败导致登不进去」。 |
| ③ 菜单不硬编码 | `menus` 由 `sys_permission`（`perm_type` 1 目录 / 2 菜单 / 3 按钮）按 `sort` 组装成两级树返回；前端路由按 `path` 动态注册，因此新增页面只需插一条权限数据。 |
| ④ 安全项 | 密码只做 BCrypt 比对，永不回传；`params` 落操作日志时对 `password` / `oldPassword` / `newPassword` 字段替换为 `******`；登录失败统一返回「用户名或密码错误」，不区分是账号不存在还是密码错，避免账号枚举。 |
| ⑤ ThreadLocal 清理 | `UserContext.clear()` 必须放在 `finally`，否则 Tomcat 线程池复用会串号（上一个用户的身份被下一个请求读到）。这是本项目最容易踩且最难查的坑。 |

---

### 1.2 采购入库审核过账：状态校验 → 事务 → 单据 / 流水 / 库存三写

```mermaid
sequenceDiagram
    autonumber
    actor U as 管理员 ADMIN
    participant C as InboundOrderController
    participant P as PermissionAspect
    participant S as InboundOrderServiceImpl
    participant O as OrderStateMachine
    participant I as InventoryServiceImpl
    participant K as CostService
    participant M as MySQL

    U->>C: POST /api/inbound-orders/{id}/audit（pass=true）
    C->>P: @RequirePermission("inbound:audit")
    P-->>C: 403 或 放行
    C->>S: audit(orderId, pass, remark)

    rect rgb(255, 246, 230)
    Note over S,M: ▼ 事务开始（READ_COMMITTED / rollbackFor=Exception / timeout=10s）
    S->>M: SELECT biz_order WHERE id = ? AND del_flag = 0
    M-->>S: 单据头
    S->>O: checkTransition(order, AUDIT)
    alt 当前 status != 1 待审核
        O-->>S: BizException 409 单据当前状态为「草稿」，不能审核
        Note over S,M: ▲ 回滚点 R1：尚未产生任何写操作
    else 状态合法
        S->>M: SELECT biz_order_item WHERE order_id = ? ORDER BY product_id
        M-->>S: 明细行
        loop 逐条明细（按 product_id 升序，固定加锁顺序防死锁）
            S->>I: applyInbound(productId, quantity, unitPrice, ...)
            I->>M: SELECT inv_stock WHERE product_id = ?
            M-->>I: 当前 quantity / total_amount / avg_cost / version
            I->>K: recalculateAvgCost(oldQty, oldTotal, inQty, inPrice)
            K-->>I: newAvgCost / newTotalAmount
            I->>M: UPDATE inv_stock SET quantity=quantity+?, total_amount=?, avg_cost=?, version=version+1 WHERE product_id=? AND version=?
            alt 影响行数 = 0
                M-->>I: 0
                Note over I,M: 乐观锁冲突 → 重试至多 3 次
                I-->>S: BizException 409 库存已被其他单据修改，请刷新后重试
            else 影响行数 = 1
                I->>M: INSERT inv_transaction（biz_type=INBOUND, quantity=+q, before/after 快照, unit_cost）
            end
        end
        S->>M: UPDATE biz_order SET status=2, audit_by=?, audit_time=NOW(), audit_remark=? WHERE id=? AND status=1
        alt 影响行数 = 0
            M-->>S: 0
            S-->>C: BizException 409 单据状态已变更，请勿重复审核
            Note over S,M: ▲ 回滚点 R2：库存与流水全部回滚，数据库回到审核前
        end
        Note over S,M: ▲ 事务提交 C1：单据状态、N 条流水、N 行库存同时生效
    end
    end

    S-->>C: 无返回（data = null）
    C-->>U: code=0 操作成功
```

**关键节点说明**

| 节点 | 说明 |
|---|---|
| ① 事务起点 | 事务从 `InboundOrderServiceImpl.audit()` **进入即开始**，而不是等到第一条 UPDATE。原因：状态校验与后续写入必须看到同一份数据快照，否则「校验时是待审核、写数据时已被别人审核」的窗口就关不上。 |
| ② 唯一提交点 | 提交发生在方法正常返回时（上图中「事务提交 C1」）。此后**不再有任何补偿写操作**。 |
| ③ 三个回滚点 | **R1** 状态校验失败：尚未产生任何写操作，回滚零成本；**R2** 单据状态 CAS 更新影响行数为 0（说明并发中别人已审核）：此前已写入的 N 条流水与 N 行库存**全部回滚**，库存一分不涨；**R3**（图中未画出）为任意一条明细的乐观锁重试耗尽抛 409，同样全回滚。 |
| ④ 为什么用 `WHERE status = 1` 做最后一道 | 这是防重复过账的**幂等闸门**。即便用户双击、前端防抖失效、网关重放，第二次请求的这条 UPDATE 影响行数必为 0，直接 409。比引入幂等 Token 表轻量得多，也符合 `site-spec.md` §5.1「不做事前幂等 Token，用状态前置校验 + 影响行数保证」的约定。 |
| ⑤ 明细遍历顺序 | 强制 `ORDER BY product_id` 升序。多商品单据在并发下若两个事务以相反顺序更新同一批商品行，会形成交叉等待而死锁；固定顺序可消除该风险。 |
| ⑥ 操作日志 | `@Log` 切面用 `REQUIRES_NEW` 独立提交（详见 §6.3），**不参与本事务**，否则回滚会把「审核失败」这条审计留痕一起抹掉。 |

---

### 1.3 销售出库扣减库存：防超卖校验 + 乐观锁失败重试

```mermaid
sequenceDiagram
    autonumber
    actor U as 管理员或仓管
    participant C as OutboundOrderController
    participant S as OutboundOrderServiceImpl
    participant I as InventoryServiceImpl
    participant M as MySQL

    U->>C: POST /api/outbound-orders/{id}/audit（pass=true）
    C->>S: audit(orderId, pass, remark)

    rect rgb(240, 248, 255)
    Note over S,M: ▼ 事务开始（READ_COMMITTED / rollbackFor=Exception）
    S->>M: SELECT biz_order WHERE id=? AND order_type='OUTBOUND'
    S->>S: 状态必须为 1 待审核，否则 409
    S->>M: SELECT biz_order_item WHERE order_id=? ORDER BY product_id
    loop 逐条明细
        S->>I: applyOutbound(productId, qty, operatorId, orderId, orderNo)
        I->>M: SELECT inv_stock WHERE product_id=?（读 version 与当前 quantity）
        M-->>I: version=v, quantity=q0
        Note over I: 预检 q0 >= qty，不足则立即 409（快失败，省一次 UPDATE）
        loop 乐观锁重试，最多 3 次
            I->>M: UPDATE inv_stock SET quantity=quantity-?, total_amount=total_amount-?*unit_cost, version=version+1 WHERE product_id=? AND version=? AND quantity >= ?
            alt 影响行数 = 1
                M-->>I: 1（扣减成功，行锁在事务提交时释放）
                I->>M: INSERT inv_transaction（biz_type=OUTBOUND, quantity=-q, unit_cost=当时 avg_cost 快照）
                I-->>S: 返回本次结转成本额
                Note over I: 跳出重试循环
            else 影响行数 = 0
                M-->>I: 0（version 已被改 或 quantity 已不足）
                I->>M: SELECT inv_stock WHERE product_id=?（当前读，重取 version 与 quantity）
                alt 重读发现 quantity < qty
                    I-->>S: BizException 409 商品【X】库存不足，当前可用 N，本次需出库 M
                    Note over S,M: ▲ 回滚点 R：整单回滚，库存不扣、流水不写、状态不变
                else 仅为 version 冲突，重试次数未耗尽
                    Note over I: 休眠 50ms×重试序号 后进入下一轮
                else 重试 3 次仍失败
                    I-->>S: BizException 409 商品【X】库存正被其他单据修改，请稍后重试
                end
            end
        end
    end
    S->>M: UPDATE biz_order SET status=2 WHERE id=? AND status=1
    S->>M: UPDATE biz_order_item SET unit_cost=? WHERE id=?（回填成本快照，供利润报表 SUM）
    Note over S,M: ▲ 事务提交：库存、流水、单据状态、成本快照同时生效
    end

    C-->>U: code=0（库存不足时返回 409 + 点名商品的中文 message）
```

**关键节点说明**

| 节点 | 说明 |
|---|---|
| ① 事务起点 | 与入库一致：`audit()` 进入即开始事务。「**校验库存**」与「**扣减库存**」必须在同一事务内，否则就是典型的 check-then-act 竞态（§2.2.4 给出反例推演）。 |
| ② 四层防护落位 | **第 ① 层**在 SQL 的 `AND quantity >= ?`——数据库原子条件更新，任何情况下不可能扣成负数；**第 ① 层的第二个机制**在 `AND version = ?`——防丢失更新；**第 ② 层**在 `@Transactional`——余额/流水/状态原子一致；**第 ③ 层**在 `UPDATE biz_order ... WHERE status = 1`——防重复过账；**第 ④ 层**在前端 `loading` + 防抖。四层缺一不可，逐层说明见 §2.2 与 §3.3。 |
| ③ 快失败预检 | 循环前先 `SELECT` 判断 `quantity >= qty`，库存明显不足时直接抛 409 并记录一条 `success=0` 的操作日志，不进入重试循环。这不是防超卖的依靠（真正依靠是第 ① 层），只是减少无谓的 UPDATE 与锁竞争。 |
| ④ 重试的隔离级别前提 | 重试需要**重新读到别人已提交的新 version**。MySQL 默认 `REPEATABLE READ` 下，同一事务内的普通 `SELECT` 是快照读，重读会拿到旧 version，导致 3 次重试全部浪费。因此本方法显式声明 `isolation = READ_COMMITTED`（详见 §2.2.3）。 |
| ⑤ 回滚点 R | 任一明细扣减失败（不足 or 重试耗尽），抛 `BizException(409)` → 因为 `rollbackFor = Exception.class`，此前已扣减的**其他商品库存一并回滚**，绝不出现「A 商品扣了、B 商品没扣」的半截单据。 |
| ⑥ 成本快照回填 | 审核瞬间把 `inv_stock.avg_cost` 写回 `biz_order_item.unit_cost` 并同步写进 `inv_transaction.unit_cost`。**利润报表直接 SUM 这个快照，不做实时反推**，这是 `site-spec.md` 风险表第 6 条的缓解措施，也保证后续入库价格波动不会污染历史毛利。 |

---

### 1.4 盘点过账纠平：账面数 vs 实盘数 → 盘盈盘亏两条反向流水

```mermaid
sequenceDiagram
    autonumber
    actor W as 管理员或仓管（建单 / 录实盘数 / 提交）
    actor U as 管理员 ADMIN（仅 ADMIN 可确认调整，D19）
    participant C as StocktakeController
    participant S as StocktakeServiceImpl
    participant I as InventoryServiceImpl
    participant M as MySQL

    W->>C: POST /api/stocktakes/{id}/submit
    C->>S: submit(orderId)（状态 0 到 1，校验实盘数已全部填写）
    U->>C: POST /api/stocktakes/{id}/audit（pass=true）
    C->>S: audit(orderId, pass, remark)
    Note over C: @RequirePermission("stocktake:audit") 仅 ADMIN，WAREHOUSE → 403

    rect rgb(245, 240, 255)
    Note over S,M: ▼ 事务开始（READ_COMMITTED / rollbackFor=Exception）
    S->>M: SELECT biz_order WHERE id=? AND order_type='STOCKTAKE' AND status=1
    S->>M: SELECT biz_order_item WHERE order_id=? ORDER BY product_id
    loop 逐条差异行（diff_quantity != 0）
        alt diff_quantity > 0（盘盈）
            S->>I: applyStocktake(productId, +diff)
            I->>M: UPDATE inv_stock SET quantity=quantity+diff, total_amount=total_amount+diff*avg_cost, version=version+1 WHERE product_id=? AND version=?
            I->>M: INSERT inv_transaction（biz_type=STOCKTAKE_PROFIT, quantity=+diff, unit_cost=当前 avg_cost）
        else diff_quantity < 0（盘亏）
            S->>I: applyStocktake(productId, -loss)
            I->>M: UPDATE inv_stock SET quantity=quantity-?, total_amount=total_amount-?*avg_cost, version=version+1 WHERE product_id=? AND version=? AND quantity >= ?
            alt 影响行数 = 0
                I-->>S: BizException 409 商品【X】账面数量已变化，实盘数小于当前库存，请重新盘点
                Note over S,M: ▲ 回滚点 R：整单回滚
            end
            I->>M: INSERT inv_transaction（biz_type=STOCKTAKE_LOSS, quantity=-loss, unit_cost=当前 avg_cost）
        end
        I->>M: UPDATE inv_stock SET quantity=?（以实盘数为准的最终校准，见说明 ④）
    end
    S->>M: UPDATE biz_order SET status=2, audit_by=?, audit_time=NOW() WHERE id=? AND status=1
    alt 影响行数 = 0
        S-->>C: BizException 409 单据状态已变更，请勿重复审核
    end
    Note over S,M: ▲ 事务提交：库存校正为实盘数 + 差异流水 + 单据状态同时生效
    end
    C-->>U: code=0
```

**关键节点说明**

| 节点 | 说明 |
|---|---|
| ① 事务起点 | 与出入库同理，`audit()` 进入即开始。盘点的特殊性在于：**差异计算用的是建单时快照的 `book_quantity`，而不是过账那一刻的实时库存**，所以必须在事务内重新校验「实盘数是否仍小于当前可用库存」。 |
| ①′ 权限分工（**D19**） | **建单 / 保存实盘数 / 提交**：ADMIN + WAREHOUSE（权限码 `stocktake:edit`）；**确认调整（审核）**：**仅 ADMIN**（`stocktake:audit`）。仓管录完数提交后**不能再自己确认**，必须换管理员账号——这是内控要求，也是验收点 **AC-3.11.8**。 |
| ② 盘盈 / 盘亏两条反向流水 | 标题中的「两条反向流水」指的是**两种方向相反**的流水类型：盘盈写 `STOCKTAKE_PROFIT`（quantity 为正）、盘亏写 `STOCKTAKE_LOSS`（quantity 为负）。但**同一商品在一次盘点中只会命中其中一条**——`diff_quantity > 0` 走盘盈分支，`< 0` 走盘亏分支，`= 0` 不产生流水。这与 `site-spec.md` §5.11 第 51 号接口「对 `diffQuantity≠0` 的行生成调整流水」一致。 |
| ③ 回滚点 R | 盘亏时若 `quantity >= loss` 不成立（说明建单后又有出库把库存拿走了），抛 409 整单回滚，提示用户重新盘点。**盘亏绝不允许把库存扣成负数**——这是库存系统的底线。 |
| ④ 最终校准步骤 | 差异流水写完后，再以 `UPDATE inv_stock SET quantity = 实盘数` 做一次**绝对值校准**，确保「账 = 实」。这一步与前面的增量更新在同一事务内，最终值以实盘数为准，即使中间有 rounding 也能对齐。 |
| ⑤ 均价处理 | 盘盈按**当前 `avg_cost`** 入账，盘亏按**当前 `avg_cost`** 结转，两者**都不触发均价重算**（因为数量与总值同比例变动，比值不变）。已由**决策 D13 冻结**：盘盈是「账面找回」而非新增采购成本，没有真实采购单价可加权，因此**一律按当刻 `avg_cost` 入账、不重算均价**。 |
| ⑥ 无差异行 | `diff_quantity = 0` 的商品不写流水、不更新库存、不加 version，避免无意义的版本推进与锁竞争。 |

---

### 1.5 单据冲销：反向流水生成与库存回滚（补充图）

```mermaid
sequenceDiagram
    autonumber
    actor U as 管理员 ADMIN
    participant C as OrderController
    participant S as OrderServiceImpl
    participant I as InventoryServiceImpl
    participant M as MySQL

    U->>C: POST /api/{inbound|outbound}-orders/{id}/reverse（reason）
    C->>S: reverse(orderId, reason)

    rect rgb(255, 240, 245)
    Note over S,M: ▼ 事务开始（READ_COMMITTED / rollbackFor=Exception）
    S->>M: SELECT biz_order WHERE id=? AND status=2（仅已审核可冲销）
    alt 状态非 2
        S-->>C: BizException 409 仅「已完成」状态的单据可以冲销
        Note over S,M: ▲ 回滚点 R1
    end
    S->>M: SELECT inv_transaction WHERE biz_order_id=? ORDER BY id
    M-->>S: 原单据过账时生成的流水集合（含 quantity / unit_cost / before_quantity）
    loop 逐条原流水
        S->>I: applyReverse(tx, operatorId)
        I->>M: SELECT inv_stock WHERE product_id=?（当前 quantity / total_amount / version）
        Note over I: BR-RV-07 比数量：Q_A=tx.before_quantity（仅基准不赋值） vs Q_B=当前quantity-tx.quantity（写入值）
        alt 差值 > 容差（0.0001×回退数量 + 0.01）
            I-->>S: BizException 409 单据数据异常，冲销已终止，请联系管理员核查（差异 X.XXXX）
            Note over S,M: ▲ 回滚点 R2：BR-RV-07 终止，数据库零变更，落 success=0 日志（严禁静默修正）
        else 差值在容差内
            I->>M: UPDATE inv_stock SET quantity=逆运算还原值, avg_cost=逆运算值, total_amount=quantity*avg_cost, version=version+1 WHERE product_id=? AND version=? AND quantity >= ?
            alt 影响行数 = 0（BR-RV-03 负库存闸门拦下）
                I-->>S: BizException 409 冲销将导致库存为负，请先处理相关出库单据
                Note over S,M: ▲ 回滚点 R3
            end
            I->>M: INSERT inv_transaction（biz_type=REVERSE, quantity=-原quantity, before/after 快照, unit_cost=原unit_cost, amount=-原amount）
        end
    end
    S->>M: UPDATE biz_order SET status=3, audit_remark=? WHERE id=? AND status=2
    alt 影响行数 = 0
        S-->>C: BizException 409 单据状态已变更，请刷新后重试
    end
    Note over S,M: ▲ 事务提交：库存回退 + 等量 REVERSE 流水 + 状态 3 终态
    end
    C-->>U: code=0
```

**关键节点说明**

| 节点 | 说明 |
|---|---|
| ① 回滚数据源 | 以原单据在 `inv_transaction` 中的流水为准逐条处理。**注意 `before_quantity` 只用于比对、绝不写入**（BR-RV-08）：若把 `quantity` 直接赋成快照，中间发生的出库会被抹掉且绕过负库存闸门（反例见 §2.1.6）。 |
| ② 写入值来源（D13 + BR-RV-08） | `quantity` ← **逆运算还原值**（`当前 quantity − tx.quantity`）；`avg_cost` ← 逆运算值（分母 ≤ 0 置 0），**出库冲销不重算**；`total_amount` ← **派生 `quantity × avg_cost`**（BR-STK-01），不取任何金额快照。三个来源各不相同。 |
| ②′ BR-RV-07 容差自检 | 冲销**前**比对「快照值」与「逆运算值」：差值 ≤ `0.0001 × 回退数量 + 0.01` 视为**一致**（正常冲销，以逆运算值写入，并把三个值写进操作日志**留痕但不静默**）；超出则**终止 + 回滚 + 409 + `success=0` 日志**，**严禁静默修正**。 |
| ②″ 两处拦截不合并 | **BR-RV-07** 管「数据对不对得上」（冲销前自检）；**BR-RV-03**（`UPDATE ... AND quantity >= q`）管「会不会冲成负库存」（写入时闸门）。两处独立实现，不要合并成一次判断。 |
| ③ 等量性校验 | 一致性口径第 3 条要求：`status=3` 的单据必须存在**等量**的 `REVERSE` 流水（§八 验证点 5 会实测）。因此冲销时必须按原流水条数逐条生成，不能合并成一条汇总流水。 |
| ④ 终态只读 | 冲销后 `status=3` 为终态，不允许再编辑、再审核、再冲销。状态机白名单中 `3` 的出边为空（§3.2）。 |
| ⑤ 权限 | 冲销权限码 `inbound:reverse` / `outbound:reverse` **仅 ADMIN 持有**，与制单权、审核权共同构成三权分立，是内控要求也是答辩高频提问点。 |

---

## 二、两个关键算法

> 这两个算法是本项目仅有的「有技术含量」的地方，也是答辩被追问时的主要战场。§2.1 回答「成本怎么算」，§2.2 回答「库存怎么扣才不出负数」。

### 2.1 移动加权平均成本重算（对应决策 D3）

#### 2.1.1 公式（对齐 `architecture-design.md` §6.4.1 / BR-IN-04）

设某商品本次入库前库存数量为 `Q0`、加权成本单价为 `C0`，本次入库数量为 `q`、入库单价为 `p`：

```
新加权成本单价  C1 = (Q0 × C0 + q × p) ÷ (Q0 + q)      ← 中间结果不提前截断
新库存数量      Q1 = Q0 + q
新库存总值      A1 = Q1 × C1                           ← 派生，decimal(14,4)，不取整（BR-STK-01）
```

落库：`inv_stock.avg_cost = C1`（`decimal(12,4)`，HALF_UP）、`inv_stock.quantity = Q1`、`inv_stock.total_amount = A1`（`decimal(14,4)`，展示 2 位）。

| 规则 | 说明 |
|---|---|
| 原库存 `Q0 = 0` | `C1` **直接取本次入库单价 `p`**，避免 `0 ÷ 0` |
| 分母 `Q0 + q ≤ 0` | `C1` 置 `0`，**不允许除零异常逃逸到全局异常处理器** |
| 计算精度（**D12 + D15**） | `avg_cost`、`biz_order_item.unit_cost` 为 **`decimal(12,4)`**；**`inv_stock.total_amount` 为 `decimal(14,4)`**（展示 2 位）；中间结果不截断，只在最后一步四舍五入；金额类一致性容差 **`0.0001 × 数量 + 0.01`** |
| 总额同步（**BR-STK-01**） | 重算后必须把 `total_amount` **派生写入**为 `quantity × avg_cost`（`decimal(14,4)`，**不做 ROUND**）。这是**恒等式而非近似相等**：`total_amount` 恒等于 `数量 × 加权成本`，**不要求等于流水 `amount` 的累加和** |

> **为什么 `avg_cost` 必须存 4 位（D12 的落地理由）**：出库结转的算式是 `quantity × unit_cost`，若 `unit_cost` 只有 2 位，每笔出库的舍入误差会**逐笔累积放大**，最终「利润报表毛利」与「库存金额变动」对不上——这正是 D12 要解决的问题。存 4 位后单笔误差 ≤ 0.00005，几十笔累积仍在 0.01 量级内。
> **展示口径（重要）**：库存列表页的 `avg_cost` 列**展示 4 位**（与存储一致）。这样使用者用「数量 × 均价」心算能**精确对上** `total_amount`；若展示 2 位则会出现 ≤0.3 的观感差异（§2.1.5）。金额类字段一律展示 2 位。此点已同步 fe-design。

#### 2.1.2 触发时机

| 场景 | 是否重算 `avg_cost` | 说明 |
|---|---|---|
| 采购入库单审核过账（`1→2`） | ✅ **触发**（唯一主场景） | 逐条明细调用重算，同一单据内多条明细不同商品互不影响 |
| 销售出库单审核过账 | ❌ 不触发 | 出库不改变均价；只按 BR-STK-01 **派生重写** `total_amount = quantity × avg_cost` |
| 盘点盘盈 | ❌ 不触发 | 按当前 `avg_cost` 入账，数量与总值同比例增加，比值不变 |
| 盘点盘亏 | ❌ 不触发 | 按当前 `avg_cost` 结转，数量与总值同比例减少，比值不变 |
| 入库单冲销 | ✅ 触发（逆运算还原） | 按 §2.1.6 逆运算还原；`total_amount` 派生 |
| 出库单 / 盘点单冲销 | ❌ 不触发 | 只回滚数量与总额，**不动 `avg_cost`**；`total_amount` 派生 |

> 一句话答辩口径（**决策 D13**）：**「全系统只有『入库过账』和『入库冲销』两个动作会改变 `avg_cost`，出库与盘点只改数量、不改价」**。
> 盘盈为什么不重算：**盘盈是「账面找回」而不是新增采购成本，没有真实采购单价可以加权**，因此按当刻 `avg_cost` 入账，数量与总值同比例增加，均价自然不变。

**BR-PD-07 盘盈等价性推导（答辩很有说服力，建议现场推）**：盘盈按**当刻均价**入账时，「重算」与「不重算」在数学上**结果完全相同**，所以可以直接取「不重算」：

```
新成本 = (原数量 × 原成本 + 盘盈数量 × 原成本) ÷ (原数量 + 盘盈数量)
       = 原成本 × (原数量 + 盘盈数量) ÷ (原数量 + 盘盈数量)
       = 原成本        ← 恒等，故取「不重算」分支即可，无需特殊处理
```

> 这条的意义：它把 D13 从「一个约定」升级成「一个可证明的等价」，老师追问「盘盈为什么不算成本」时，直接把这三行推给他看。

#### 2.1.3 伪代码（10 行内）

```
function recalculateAvgCost(oldQty, oldAvgCost, inQty, inPrice):
    if (inQty == null || inQty <= 0)   throw BizException(400, "入库数量必须大于 0")
    if (oldQty < 0 || oldAvgCost < 0)  throw BizException(500, "库存数据异常，请核对流水")
    if (oldQty == 0)                   return (inPrice, inQty * inPrice)             // 首次入库：直接取进价
    newQty = oldQty + inQty
    if (newQty <= 0)                   return (ZERO, ZERO)                            // 分母≤0：置 0，不外抛除零
    // 中间结果不提前截断，只在最后一步四舍五入到 4 位（D12）
    newAvg = (oldQty*oldAvgCost + inQty*inPrice).divide(newQty, 4, HALF_UP)
    return (newAvg, newQty * newAvg)      // 总额派生，decimal(14,4)，不取整（BR-STK-01 恒等）
```

#### 2.1.4 边界情况

| 边界 | 处理 |
|---|---|
| **原库存为 0（首次入库）** | `A0 = 0` → `A1 = q × p` → `C1 = p`。公式天然成立，**不需要特判** |
| **本次数量为 0** | DTO 层 `@NotNull` + 自定义校验拦截返回 `400`「明细数量必须大于 0」；Service 内二次防御再抛一次，防止绕过 |
| **除零：`Q0 + q ≤ 0`** | 因 `q > 0` 数学上不可达；仍保留 `if (newQty <= 0) return (ZERO, ZERO)` 作为防御式分支，**不允许除零异常逃逸到全局异常处理器** |
| **原库存为负 / 均价为负** | 说明历史数据已损坏，`500`「库存数据异常，请核对流水」并**中止过账**，防止脏数据继续扩散 |
| **精度截断（D12 + D15）** | `avg_cost` / `unit_cost` 落库 **4 位**；`inv_stock.total_amount` 落库 **`decimal(14,4)`**（展示 2 位）。禁止在中间步骤先按 2 位截断再参与后续运算，否则误差会被后续出库结转放大 |
| **`avg_cost` 为 null** | 商品建档时同步插入 `inv_stock(quantity=0, avg_cost=0.00, total_amount=0.00)`，故非 null；Service 仍用 `Objects.requireNonNullElse(x, ZERO)` 兜底 |
| **单价为 0（赠品/样品入库）** | 允许。`A1` 不变、`Q1` 增加 → 均价被摊薄下降，符合「白拿的货拉低成本」的业务直觉 |
| **小数单位（kg / L）** | 全程 `BigDecimal` + `decimal(14,3)`，禁止用 `double` 参与金额运算 |

#### 2.1.5 尾差口径（答辩会被追问，必须主动说）

决策 **D12**（`avg_cost` / `unit_cost` → `decimal(12,4)`，`inv_stock.total_amount` → **`decimal(14,4)`**）叠加 **BR-STK-01** 之后，尾差问题的性质变了：**「库存总值 = 数量 × 加权成本」由派生写入保证恒等，不再需要任何固定容差**。

**严格成立（零容差，可用一条 SQL 校验）**

- `inv_stock.total_amount = inv_stock.quantity × inv_stock.avg_cost` —— 每次写入时**派生计算**（BR-STK-01），是**恒等**而非近似相等。

**明确不校验（BR-STK-01，务必遵守）**

- ❌ **禁止**校验「`total_amount` = `Σ inv_transaction.amount`」。移动加权平均下出库按**当时均价**结转，它与流水金额累加**在数学上不等价**，这是**算法固有特性，不是数据 error**。写这条自检会产生大量误报，本文已从自检清单中删除。
- 三条一致性恒等式**只校验数量维度**：`Σ流水.quantity == quantity`、流水连续性、单据与流水条数对应。

**展示口径（BR-STK-02：D12 的唯一登记例外，arch §6.4.2 + 附录 A 已登记）**

| 位置 | 展示位数 |
|---|---|
| 实时库存列表（P08）「加权平均成本」列 | **4 位小数** |
| 其余金额列、所有报表 | 2 位 |

- **为什么必须例外**：答辩演示很可能有**两次不同价采购**（否则移动加权平均没东西可展示）。若均价显示 2 位，老师现场算「13 × 10.67 = 138.71」而 `total_amount` 显示 138.67，会**被当场指出「乘不起来」**。**列表现场能对得上，比列表美观重要。**
- **与 D24 的关系**：演示脚本用的 18/20 组合均价恰为 `19.0000`，2 位 4 位都一样，**这个坑不会在演示现场出现**；但列口径不能靠「正好整除」兜底——老师随手改一笔 `33 @7.77` 就会露。所以**展示 4 位是常态口径，18/20 只是让演示更干净**。
- **前端要求**：该列 `formatter` 用 4 位，**不要沿用全局金额格式化函数**；并在列头标注「**均价（加权成本，4 位小数）**」，避免看起来像显示错误。后端无需改动，`avg_cost` 本就是 `decimal(12,4)`。
- **验收 AC-3.9.9**：任意一行「`数量 × 均价(4 位)`」四舍五入到 2 位，必须与库存总值列**完全一致**。
- **答辩话术**：「均价存 4 位、总值存 4 位、页面均价展示 4 位，所以数量乘均价恒等于库存总值；至于它不等于各批进货额的简单累加，那是移动加权平均的固有特性，不是算错了。」

**BR-STK-03 / BR-STK-04 的划界（两条不要混成一条）**

> **BR-STK-04 管「路上不能截」**（存储与传输**必须** 4 位：严禁 VO 层 `setScale(2)` 后再下发）；
> **BR-STK-03 管「最后一厘米显示几位」**（前端按场景定：默认 2 位，**乘法因子与乘积同屏时 4 位**）。
> **截断只能发生在渲染的最后一步，且只对单价列做，金额列另算。**

责任方不同是拆成两条的原因：混成一条时容易变成「前后端都以为对方负责」。

**⚠ 全站只有 3 处展示 4 位（白名单，名单外即为误改）**

通用判定式：**凡「乘法因子」与「乘积」同屏，因子 4 位；单独出现回落 2 位。**

| # | 位置 | 同屏等式 |
|---|---|---|
| ① | P11 实时库存**均价**列 | `数量 × 均价 = 库存总值` |
| ② | P14 库存流水**单位成本**列 | `amount = quantity × unit_cost`（此处 `amount` 是**成本**口径） |
| ③ | 出库单**详情抽屉的结转成本**列 | `Σ(quantity × unitCost) = 单据头 costAmount`（**D33**） |

> 白名单第 ③ 项对后端的要求：**出库单详情抽屉的 `unitCost` 必须是 4 位**——若实现里把它按 2 位统一渲染，就违反了 BR-STK-03。

**⚠ 两个 `amount` 不是同一个字段（最容易踩的一处）**

| 位置 | 含义 | 等式 |
|---|---|---|
| 出库单**明细行** `amount` | **销售金额** = `unitPrice × quantity` | 卖给客户的钱 |
| 单据头 `costAmount` | **结转成本** = `Σ(quantity × unitCost)` | 自己的成本 |

两个字段同名、都在出库单上、业务上都叫「金额」。**当成同一个字段时代码不会报错，只是数字对不上**——所以出库详情的 4 位校验**必须走整单**（D33），**不能按行**（按行时等式右侧根本不存在：明细行上没有成本金额字段）。

**残余的有界偏差（可接受）**：冲销按逆运算还原时 `avg_cost` 会残留 **0.0001 量级**的差（§2.1.6 算例：10.0000 → 9.9999）。BR-RV-07 已把这个量级纳入容差（阈值 `0.0001 × 回退数量 + 0.01`），不视为异常。

#### 2.1.6 冲销还原：逆运算写入 + 快照比对（BR-RV-02 / BR-RV-07 / BR-RV-08，D13 + D14）

**三个字段的写入值来源各不相同，禁止统一取快照**——这是本节最容易写错的地方：

| 字段 | 写入值来源 | 规则 |
|---|---|---|
| `inv_stock.quantity` | **逆运算还原值** = `当前 quantity − tx.quantity`（`tx.quantity` 带正负号：入库冲销做减、出库冲销做加） | **BR-RV-08**，且必须过 BR-RV-03 负库存闸门 |
| `inv_stock.avg_cost` | **逆运算值**（BR-RV-02）：`(现有库存金额 − 本次冲销数量 × 原入库单价) ÷ (现有库存数量 − 本次冲销数量)`；分母 > 0 反推、≤ 0 置 0 | 出库冲销**不重算**，保持原值 |
| `inv_stock.total_amount` | **派生** = `quantity × avg_cost` | **BR-STK-01**，不取任何金额快照 |
| 快照字段 `before_quantity` / `unit_cost` | **只用于 BR-RV-07 比对，绝不参与赋值** | BR-RV-08 |

> ⚠️ **禁止把 `inv_stock.quantity` 直接赋值为 `tx.before_quantity`**（BR-RV-08 明令禁止）。
> **反例**：入库 100（0→100）→ 出库 30（100→70）→ 冲销那张入库单。
> - ❌ 按快照赋值 → `quantity = 0`：**出库 30 的影响被抹掉，库存凭空少 30**，且**绕过 BR-RV-03 的负库存闸门**；
> - ✅ 按逆运算 → `70 − 100 = −30 < 0` → BR-RV-03 拦截 → `409`，**库存保持 70**。

**BR-RV-07 判定对象是「数量」，不是「单价」**（arch v1.5 定稿）：

| 项 | 公式 |
|---|---|
| **路径 A（流水快照）** | `Q_A = 流水记录的 before_quantity` |
| **路径 B（当前推导）** | `Q_B = 当前 quantity − 本次冲销数量`（入库冲销做减、出库冲销做加） |
| **判定** | `\|Q_A − Q_B\|` ≤ `0.0001 × 回退数量 + 0.01` → **一致**；超出 → 终止回滚 + `409` + 日志，**禁止静默修正** |
| **`avg_cost` 还原**（**判定通过后**才算） | `C =（当前 total_amount − 本次数量 × 原入库单价）÷（当前 quantity − 本次冲销数量）`；**分母 ≤ 0 时置 0** |

> **为什么判定必须比数量而不是比单价**：比单价时路径 A 要以 `before_quantity` 为分母做逆运算，**冲销首笔入库时 `before_quantity = 0` → 直接除零**，而演示脚本「入库 100 → 冲销」恰好必踩这个分支（arch v1.5 第一版即因此撤回）。**改比数量后判定阶段全程不出现除法，除零风险归零**；阈值保留用于吸收 kg/L 小数单位的舍入。

```
function reverseByTransaction(tx, current):   // tx = 原流水，quantity/amount 带正负号
    QA  = tx.before_quantity                  // 路径 A：流水快照，仅作基准，绝不赋值
    QB  = current.quantity - tx.quantity      // ① 路径 B：逆运算还原值 = 写入值（BR-RV-08）

    // ② BR-RV-03 负库存闸门 —— 必须先于 BR-RV-07（arch v1.9 裁定，见下方顺序说明）
    if (QB < 0):
        logOperation(success=0, "冲销终止：BR-RV-03 负库存闸门 Q_B=" + QB)
        throw BizException(409, "冲销将导致库存为负，请先处理相关出库单据")

    // ③ BR-RV-07 一致性比对（判定阶段无除法，不可能除零）
    diff = abs(QA - QB)
    tol  = 0.0001 * abs(tx.quantity) + 0.01   // D15 舍入界
    if (diff > tol):
        logOperation(success=0, "冲销终止：Q_A=" + QA + " Q_B=" + QB + " 差值=" + diff)
        throw BizException(409, "单据数据异常，冲销已终止，请联系管理员核查（差异 " + diff + "）")
    logOperation(success=1, "冲销一致性校验通过：Q_A=" + QA + " Q_B=" + QB + " 差值=" + diff)

    // ④ 赋值。分母取「还原值 Q_B」而非快照 QA —— 快照不参与赋值，
    //    分母也必须取还原值，否则两处口径打架（arch v1.6 更正）
    if (QB == 0) return (QB, ZERO, ZERO)      // 库存回空：置 0（冲销首笔入库），不外抛除零
    avg = (current.total_amount - tx.quantity * tx.unit_price).divide(QB, 4, HALF_UP)  // 原入库单价
    return (QB, avg, QB * avg)                // 总额派生（方案 C / BR-STK-01），不做减法
```

**⚠️ 判定顺序是硬要求：先 BR-RV-03，后 BR-RV-07（决策卡 **D30** / SRS 规则 **BR-RV-09** —— 同一条规则的两个编号，不是两条规则；arch v1.9 同步）**

演示链路里**两条拦截会同时命中**（余 13 时冲销那张 100 箱入库单：`Q_B = −87 < 0` 命中 BR-RV-03，`|Q_A − Q_B| = 187 ≫ 0.02` 也命中 BR-RV-07），**两条都返回 409 但文案不同，而 AC-3.7.13 只认 BR-RV-03 那一条**，所以顺序必须固定：

```
① 计算 Q_B = quantity ∓ q
② BR-RV-03 负库存闸门（Q_B < 0 → 409「冲销将导致库存为负，请先处理相关出库单据」，终止）
③ BR-RV-07 一致性比对（|Q_A − Q_B| > 阈值 → 409「单据数据异常…」，终止）
④ 赋值三个字段
```

| 理由 | 说明 |
|---|---|
| **可处置性** | BR-RV-03 的文案告诉用户「先处理相关出库单据」，**用户当场知道干什么**；BR-RV-07 的「请联系管理员核查」会把一起**正常业务冲突**上报成**数据故障**，还把用户支去找管理员，**处置路径是错的** |
| **安全** | `Q_B < 0` 时先拦住，**根本走不到除法**，`avg_cost` 逆运算不会出现负分母 |

**不重叠区不受影响**（顺序不吞掉任何一条拦截）：期间为净**入库**（`Q_B > Q_A`）→ BR-RV-03 通过、由 BR-RV-07 拦截 ✅；`Q_B = 0`（库存回空）→ BR-RV-03 通过、由 ④ 的置 0 分支处理 ✅；期间净出库但 `Q_B ≥ 0` → BR-RV-03 通过、由 BR-RV-07 拦截 ✅。

| 判定 | 处理 |
|---|---|
| 差值 **≤** `0.0001 × 回退数量 + 0.01` → **一致** | 正常冲销，**以「逆运算值 `Q_B`」写入**；把「`Q_A` / `Q_B` / 差值」三个数写进 `sys_operation_log`——**留痕但不静默** |
| 差值 **>** 阈值 → **不一致** | **回滚事务 + `409`**「单据数据异常，冲销已终止，请联系管理员核查（差异 X.XXXX）」，落 `success = 0` 日志。**严禁静默修正**（D14 原文） |

> **为什么必须是容差而不是「逐位相等」**：逐位一致会**误杀每一笔正常冲销**——4 位精度下虽小但非零的舍入差会让功能不可用。现按 D14 / BR-RV-07 收紧为 `0.0001 × 回退数量 + 0.01`。

**⚠️ R10 不要单独实现**：「单据审核后其商品又发生过出入库则不允许冲销」**不是一条独立规则**，它是 BR-RV-07 这条断言的**自然结果**——两条路径的差值本身就是期间的漂移量，漂移非零即被终止。**Service 里只写 BR-RV-07 一处判定，不要再写一遍 R10**，否则两处阈值必然漂移。
**边界**：若期间出入库**净效果为 0**（先 +30 后 −30），则 `Q_A = Q_B`，**允许冲销**——此时库存确实回到审核前状态，业务上安全。**以 BR-RV-07 为准，不要按字面 R10 拒绝。**

**两处拦截分工明确，实现上分两处写、不要合并**

| 规则 | 管什么 | 时机 |
|---|---|---|
| **BR-RV-07** | 数据**对不对得上**（`Q_A` vs `Q_B`） | 冲销**前**的自检（**顺序上排第二**） |
| **BR-RV-03**（`UPDATE ... AND quantity >= q`） | 会不会**冲成负库存** | 写入**时**的闸门（**顺序上排第一**，见上方「判定顺序是硬要求」） |

**BR-RV-03 在冲销侧的落地**（正向出库之外，冲销同样要过这道闸门）：

| 触发条件 | 处理 |
|---|---|
| 冲销入库单后 `quantity < 0` | **`409`「冲销将导致库存为负，请先处理相关出库单据」**；**库存保持原值不动**、**不生成 `REVERSE` 流水**、**原单仍为「已完成」** |

**两条 409 的文案必须可区分（D30 硬要求）**

| 规则 | `message` | 谁断言 |
|---|---|---|
| **BR-RV-03** | 「冲销将导致库存为负，**请先处理相关出库单据**」 | **AC-3.7.13 断言的是这条** |
| **BR-RV-07** | 「**单据数据异常**，冲销已终止，请联系管理员核查（差异 X.XXXX）」 | §2.1.6 一致性自检 |

> 顺序写反的后果：演示第 12 幕会把一起**正常的业务冲突**报成「数据异常，请联系管理员核查」——**既误报性质，又把用户支去找管理员**，现场讲不下去。

> 这条不是理论分支：**AC-3.7.13 就是它的实测用例**（入库 100 → 出库 30 → 冲销入库单 → 409、库存仍为 70）。答辩时**演这一幕比演正常路径更有说服力**——它同时证明了「不会抹掉后续单据」和「负库存闸门有效」，建议在演示脚本里单独留一步。
> **演示脚本可直接接在 §2.1.8 算例 B 之后**：跑完步骤 4（余 13）后，去冲销步骤 2 那张 @20.00 的入库单 → `Q_B = 13 − 100 = −87 < 0` → **`409`**，库存仍为 **13**，不生成 `REVERSE` 流水。数字与演示链路同源，老师能顺着算。
> 与之成对的**正向**用例是 **AC-3.7.14**（新商品入库 100 @18.00 → 立即冲销 → 必须 `code=0` 不得 409，均价归 0；SRS 原文写 `¥10.00`，**演示脚本统一改用 18.00**）。一正一负把容差夹在中间：只有负向会放任「逐位相等」误杀每笔冲销，只有正向会放过真实的数据异常。**自测顺序建议 14 → 13 → 10**。

**BR-RV-01 适用范围**：「冲销后 quantity 等于审核前数值」仅在**该单据之后没有其他单据改动过**的正常路径下成立；被改动过则走 BR-RV-03 / BR-RV-07 **终止**，**不得实现成无条件赋值**。

**六组验算（与 arch §6.4.3 / SRS BR-RV-07 逐位对齐；①②③④ 是算法验算，⑤ / ⑤′ 是演示实际路径）**

**① 入库 100@10 → 冲销（期间无其它操作）**

```
Q_A = before_quantity = 0 ；Q_B = 100 − 100 = 0 → 差值 0 → 一致 ✅
avg_cost 分母 = 0 → 置 0 ✅
结果：quantity = 0、avg_cost = 0、total_amount = 0 × 0 = 0 → 库存回空 ✅
```

**② 期初 50@8 → 入库 100@10（Q=150、avg=9.3333、total=1399.9950）→ 冲销这张入库单**

```
Q_A = 50 ；Q_B = 150 − 100 = 50 → 差值 0 → 一致 ✅
avg_cost = (1399.9950 − 100×10) ÷ 50 = 399.9950 ÷ 50 = 7.9999 ✅（精确回到期初的 8，差 0.0001 在舍入界内）
total_amount = 50 × 7.9999 = 399.9950 ✅
```

**③ 入库 100@10 → 入库 50@12 → 冲销第一张**

```
Q_A = 0 ；Q_B = 150 − 100 = 50 → 差值 50 >> 阈值 → 409 ✅
```

> ③ 的 `409` 是**预期行为**，它正是「审核后又发生过出入库则不允许冲销」的数学表达——但这条结论由 BR-RV-07 **一次判定**得出，**不要另写一遍 R10**。

**④ 整除组合（D24 / BR-DEMO-01，对应 arch 验算④）—— ⚠ 纯算法验算，非演示路径**

```
入库 100@18.00 → Q=100、avg=18.0000、total=1800.0000
再入库 100@20.00 → Q=200、avg=(100×18 + 100×20)÷200 = 19.0000（整除）、total=3800.0000
冲销第二张 → Q_B = 200 − 100 = 100，与 Q_A（before_quantity=100）差值 0 ✅
             avg = (3800 − 100×20) ÷ 100 = 1800 ÷ 100 = 18.0000 → 逐位回到第一张入库后的状态 ✅
             total = 100 × 18.0000 = 1800.0000 ✅   全程无舍入
```

> ⚠ **④ 假设的是「两次入库后立即冲销」，而演示脚本中间还夹了盘点与出库，库存已降到 13，走不到这个分支。** 它只用来证明「整除组合下 BR-RV-07 差值恰为 0、均价逐位还原」，**照它写演示脚本会撞 409**。演示实际路径看 ⑤ / ⑤′；**代码注释里若要引示例，引 ⑤，不要引 ④**。

**⑤ 冲销出库单（演示实际路径之一，成功）**

```
前置：盘点后 Q=198、C=19.0000、T=3762.00 → 出库 185 → Q=13
冲销那张 185 箱出库单 → Q_A = 198 ；Q_B = 13 + 185 = 198 → 差值 0 → 一致 ✅
                        出库冲销不重算成本（D13）→ C 保持 19.0000
                        T = 198 × 19.0000 = 3762.00 → 逐位回到盘点后状态 ✅
```

**⑤′ 冲销入库单（演示实际路径之二，被拦）**

```
同上前置 Q=13，冲销那张 100 箱入库单 → Q_B = 13 − 100 = −87 < 0
→ BR-RV-03 先命中 → 409「冲销将导致库存为负，请先处理相关出库单据」
→ Q 仍 13、无 REVERSE 流水、原单仍「已完成」 ✅
（此幕同时命中 BR-RV-07，但按 D30 / BR-RV-09 的顺序，返回的是 03 的文案）
```

**⚠ ⑤′ 与 AC-3.7.17 是「同一条规则、两组数字」，不要互相校对**

| | **入库结构** | 有无盘点 | 冲销前库存 | **冲销对象** | `Q_B` | 用途 |
|---|---|---|---|---|---|---|
| **⑤′** | **两张各 100**（100@18 + 100@20） | **有**（200 → 198） | **13** | **其中一张 100 箱** | **`13 − 100 = −87`** | 答辩演示，与 SRS §8.12 十三幕一致 |
| **AC-3.7.17** | **一张 200** | **无** | **15** | **那张 200 箱整单** | `15 − 200 =` **−185** | 自动化用例，场景最小化（**独立的、最小化的场景，不是"演示去掉盘点"**） |

> **两组数字不同是有意为之，不是笔误**——真正的差异在**入库结构**（两张各 100 vs 一张 200）与**冲销对象**（其中一张 vs 整单），不是"夹没夹盘点"。两者断言的是**同一件事**：**必须返回 BR-RV-03 的文案**「冲销将导致库存为负，请先处理相关出库单据」；返回 BR-RV-07 的「单据数据异常…」**即判失败**，不是「文案不同但可接受」。
> **⚠ 若把用例的「一张 200」误读成演示的「两张各 100」，就会算出 `15 − 100 = −85`。** 三个数字（−87 / −185 / −85）**都 `< 0`、断言结果相同**，但**只有前两个有对应场景，不要拿 −85 去改任何一方**。
> **为什么这条要单独写出来**：三个数字都 `< 0`、测试全绿——**「结论不受影响」恰恰是这类笔误能长期存活的原因**。**数字错了但测试全绿，比数字错了测试报红更危险**，因为它不会逼任何人去查。
> **一个能省掉以后所有争论的恒等式**：在「一次入库 + 一次出库 + 冲销该入库单」这类场景里，`Q_B = (入库量 − 出库量) − 入库量 =` **−出库量**，**恒等于出库量的相反数**。所以 −185（出库 185）与 −87（出库 185，中间夹了盘亏 2）**结构上是同一个式子**。**不是巧合，也不是抄错数。**
> ⚠ **编号已订正**：本用例编号为 **AC-3.7.17**；**AC-3.7.15 已被「0 元单价合法（D21）」占用**（见 §八 11g），两者不是同一条。

**⚠️ 演示执行顺序：⑤′ 必须先于 ⑤（D38 硬顺序，不可调换）**

```
正确：先 ⑤′（冲销入库单，Q_B = 13 − 100 = −87）→ 409（BR-RV-03）
      后 ⑤ （冲销出库单，Q_B = 13 + 185 = 198）→ 成功，13 → 198

反了：先 ⑤（冲销出库单）→ 库存 13 → 198
      再 ⑤′（冲销入库单）→ Q_B = 198 − 100 = 98 ≥ 0 → BR-RV-03 不再命中
                          → BR-RV-07 命中（Q_A = 100 vs Q_B = 98，差 2 ≫ 0.02）
                          → 仍是 409，但文案变成「单据数据异常…」
```

**两层后果**：① 「库存为负」那一幕**根本看不到**（库存已被顶回 198）；② 演示者要讲「系统拒绝抹掉出库记录」，弹出的却是「数据异常请联系管理员」，**话术与画面完全对不上**。

> **关键在于：顺序反了这个错误在页面上完全看不出来——两个都是 409、都显示「操作失败」，只有文案能区分。** 这反过来证明了 D30「两条 409 文案必须可区分」不是洁癖，是**唯一能发现这类错误的手段**。

**⚠ 精度级联：验算② 的 7.9999 不是 bug，但答辩必须主动讲**

`avg_cost` 存 4 位，而 `total_amount` **派生自这个 4 位值**，于是单次舍入会被数量放大：`150 × 9.3333 = 1399.9950`（数学精确值是 `150 × 9.33333… = 1400`）。冲销还原时 `399.9950 ÷ 50 = 7.9999`，与期初的 `8.0000` 差 **0.0001**。

- **这不是数据错误**：差值恰好落在容差 `TOL_COST = 0.0001` 的边界内，容差机制正是为此而设。
- **答辩建议（重要）**：**主动讲「差 1 个万分位是 4 位精度的正常舍入，容差机制正为此而设」，比被老师当场算出来再解释好得多。**
- **若想演示得整整齐齐**：把演示脚本的单价换成**能整除的组合**。**决策 D24 已统一：演示脚本用 `100 件 @18.00 → 再 100 件 @20.00 → 均价恰为 19.0000`**，无舍入，冲销后精确回到 `18.0000`。把舍入话题留给「老师追问时我再解释」而不是「现场翻车」。
- **算法算例与验算**（本节 §2.1.6 验算 ①②③④、§2.1.8 算例 A 的 `100@10 → 50@12`）只用于**说明公式与精度边界**，**可用任意整除或非整除组合**（其中验算② 的 `50@8 → 100@10 → 还原 7.9999` 必须保留非整除，否则精度级联现象根本演示不出来）；但**凡标注「演示脚本 / 演示链路」处一律用 D24 + D25 的 18.00 / 20.00 / 26.00 / 阈值 20**（见 §2.1.8 算例 B、验算 ⑤ / ⑤′）。
- **两组数据的分工（arch v1.8 定稿，演示时严格遵守）**：**主流程用 ④（18/20）演示**，数字可现场心算「`(100×18 + 100×20) ÷ 200 = 19`」；**想展示「容差与 4 位精度」时，另外单独拿 ② 那组数据讲**。**不要在同一组数据里既讲算法又解释舍入**——老师会丢焦点，两边都记不住。

#### 2.1.7 对利润报表的影响

1. **成本快照化**：出库单审核瞬间，把当时的 `inv_stock.avg_cost` 同时写入 `biz_order_item.unit_cost` 与 `inv_transaction.unit_cost`（双写）。
2. **报表只做 SUM，不做反推**：
   - `salesAmount = Σ biz_order_item.amount`（`order_type='OUTBOUND'` 且 `status=2`）
   - `costAmount  = Σ (biz_order_item.quantity × biz_order_item.unit_cost)`
   - `grossProfit = salesAmount − costAmount`、`grossProfitRate = grossProfit / salesAmount`
3. **不污染历史**：后续进货价涨跌只影响未来的 `avg_cost`，已审核出库单的 `unit_cost` 快照不变，历史毛利不回改。
4. **冲销对冲**：出库单冲销后，报表仍按 `status=2` 过滤，被冲销单据（`status=3`）自动从利润中剔除；若统计口径要求看「净额」，则额外对 `REVERSE` 流水取负相加。
5. **除零防护**：`salesAmount = 0` 时 `grossProfitRate` 返回 `0` 而非 `NaN`；`productCount` 用 `COUNT(DISTINCT product_id)`。

#### 2.1.8 具体算例（任务书指定例 + 答辩演示链路）

**算例 A：入库 100@10 元，再入库 50@12 元 → 均价 10.67**（任务书指定例）

> ⚠ **本例只用于说明公式与精度，不是演示脚本。** 演示脚本请用下方算例 B 的 **18.00 / 20.00 / 26.00 / 阈值 20** 组合（D24 + D25）。

| 步骤 | 操作 | 数量 `quantity` | 总值 `total_amount` | 均价 `avg_cost`（存 4 位） | 计算式 |
|---|---|---|---|---|---|
| 0 | 建档 | 0 | 0.0000 | 0.0000 | 商品建档时同步插入库存行 |
| 1 | 入库 100 @10.00 | 100 | 100×10.0000 = **1000.0000** | **10.0000** | 原库存为 0 → 均价**直接取本次进价** |
| 2 | 入库 50 @12.00 | 150 | 150×10.6667 = **1600.0050** | (100×10.0000 + 50×12.0000)÷150 = **10.6667** | ✅ 均价展示 2 位即 **10.67**，与任务书目标值一致 |
| 3 | 出库 85 | 65 | 65×10.6667 = **693.3355** | **10.6667（不变）** | 出库不重算均价；结转成本 `85 × 10.6667 = 906.6695`；`1600.0050 − 906.6695 = 693.3355` 自洽 |

> **说明 1**：`total_amount` 为 `decimal(14,4)` **派生写入**（`数量 × 均价`），故恒等式**严格成立、零容差**，展示时取 2 位（1600.01 / 693.34）。
> **说明 2**：步骤 2 的 `1600.0050` 与「真实进货额 1000 + 600 = 1600.00」相差 0.005，这是移动加权平均的**固有特性**——按 **BR-STK-01**，**不要求**总值等于流水金额累加，也**禁止**把这条写成自检（会误报）。

**算例 B：答辩现场演示链路（D24 统一口径，对齐 `content-plan.md` 第六章，全程可心算核对）**

**★ 本表的 `18.00 / 20.00 / 26.00 / 阈值 20`（D24 + D25）是答辩演示脚本的唯一数字口径**，全项目凡写「演示脚本」处一律照抄本表。**已作废的第二套数字：`~~10.00 / 12.00~~`、`~~28.00~~`（早期草稿售价，`28.00` 从未被任何裁决确认）**——按 **D36** **作废声明必须点名**，故此处保留数字；**但 `28.00` 只允许出现在作废声明里，出现在任何用例数据 / 期望值 / 演示脚本 / 算例中即为违反**。

| 步骤 | 操作 | 数量 | 总值 `total_amount` | 均价 `avg_cost` | 备注 |
|---|---|---|---|---|---|
| 1 | 入库 100 @**18.00** | 100 | 100×18.0000 = **1800.0000** | **18.0000** | 原库存为 0 → 均价**直接取本次进价**；生成 `INBOUND` 流水 quantity=+100 |
| 2 | 再入库 100 @**20.00** | 200 | 200×19.0000 = **3800.0000** | (100×18.0000 + 100×20.0000)÷200 = **19.0000** | ✅ **整除、无舍入**——这正是 D24 选 18/20 的原因。两次不同价采购让移动加权「有东西可展示」，又不引入万里分位残差 |
| 3 | 盘点盘亏 2 | 198 | 198×19.0000 = **3762.0000** | **19.0000（不重算，D13）** | 生成 `STOCKTAKE_LOSS` 流水 quantity=−2，`unit_cost` 19.0000，成本 **38.00** |
| 4 | 出库 **185** @售价 **26.00**（审核人 **`store`**） | **13** | 13×19.0000 = **247.0000** | **19.0000（不重算）** | 生成 `OUTBOUND` 流水 quantity=−185，`unit_cost` 快照 **19.0000**，结转成本 185×**19.0000** = **3515.00**。⚠ **成本必须按加权均价 19.0000 结转，用 18.00 等于把「移动加权平均」这个功能演没了** |
| 5 | 预警扫描 | — | — | — | 13 < `min_stock` **20** → 写 `stock_alert_record`（`alert_type='LOW'`, `diff_quantity=7`） |
| 6 | 利润报表 | — | — | — | `salesAmount` = 185×26.00 = **4810.00**；`costAmount` = 185×19.0000 = **3515.00**；毛利 = **1295.00**，毛利率 **26.92%** |
| 7 | 再开一张出库 **50** 的单并审核 | 13（**不变**） | 247.0000（**不变**） | 19.0000 | ❌ `409`「当前账面库存 **13** 箱，本次出库 **50** 箱，缺口 **37** 箱」——**防超卖演示点（D29）**，单据停在待审核、库存与流水均不变 |
| 8 | 冲销两幕 | 见下 | — | — | ① 冲销那张 100 箱**入库单** → `Q_B = 13 − 100 = −87 < 0` → **`409`**（BR-RV-03），库存仍 **13**、无 `REVERSE` 流水；② 冲销那张 185 箱**出库单** → **成功**，`Q_B = 13 + 185 = 198`，成本不重算（D13），逐位回到盘点后状态（`Q=198`、`C=19.0000`、`T=3762.00`） |

**恒等式当场可验（老师随手按计算器都对得上）**

- 数量链：`100 → 200 → 198 → 13`，即「`200 − 2 − 185 = 13`」，且 `13 < 20` 触发预警（缺口 7）；步骤 7 再出库 50 被拒后**仍为 13**（防超卖未穿透）；步骤 8② 冲销出库单后**回到 198**。
- 金额链：`13 × 19.0000 = 247.0000` = 库存总值列；`185 × 19.0000 = 3515.00` = 结转成本；`3762.0000 − 3515.00 = 247.0000` 自洽；利润 `4810.00 − 3515.00 = 1295.00` 自洽。
- 均价链：`(1800 + 2000) ÷ 200 = 19.0000`（整除），**全程不出现 19.0001 / 18.9999 这类残差**，因此演示链路里**成本侧**不会因容差被拦。

**步骤 8 的两幕为什么一成一败（答辩最容易被追问的一处）**

| 幕 | 冲销对象 | `Q_B` | 结果 | 原因 |
|---|---|---|---|---|
| ① | 100 箱**入库**单 | `13 − 100 = −87` | **`409`**（BR-RV-03） | 期间已出库 185，库存不够还原这张入库单 |
| ② | 185 箱**出库**单 | `13 + 185 = 198` | **成功** | 出库冲销是**加回**库存，且 `Q_B = 198` 与 `Q_A = 198` 差值 0；**出库冲销不重算成本**（D13），故 `C` 保持 19.0000 |

> 两幕放在一起演，正好证明冲销是**逆运算**而不是"删掉这笔账"：能还原就还原（②），还原会冲成负的就明确拒绝（①）。
> **⚠ D38：顺序必须 ① → ②，是不可调换的硬顺序**。若先演 ②（库存被顶回 198），再演 ① 时 `Q_B = 198 − 100 = 98 ≥ 0`，**BR-RV-03 不再命中**，改由 BR-RV-07 报「单据数据异常」——仍是 409，**观众看不出异常**（页面上都只显示"操作失败"），**但演示论点从「业务冲突被正确拦下」变成了「你的数据有问题」，整幕作废**。详见 §2.1.6。

**演示的操作人分工（D31，决定第 13 步追溯能不能讲通）**

| 步骤 | 操作 | **过账/审核人** |
|---|---|---|
| 1 / 2 | 两次采购入库 | **`admin`** |
| 3 | 盘点确认调整 | **`admin`**（D19：仅 ADMIN） |
| 4 | 出库 185 | **`store`（仓管员）** —— D16 允许 WAREHOUSE 审出库 |
| 8 | 冲销 | **`admin`**（D16：冲销仅 ADMIN） |

- **为什么第 4 步必须是 `store`**：若出库也由 `admin` 审，整条 `inv_transaction` 里就只有 `admin` 一个人，**第 13 步「按操作人追溯」无从讲起**。改由 `store` 审出库后，流水里 `admin`（入库 ×2、盘点、冲销）与 `store`（出库）**各留其痕**，顺带把 D16「制单人永远 ≠ 审核人」的内控分离演了出来（`sale` 制单、`store` 审核）。
- **流水里永远没有 `sale`**，这不是 bug：`inv_transaction` 记的是**触发库存变动的人（审核人）**，销售员只制单、从不过账（BR-51-4）。`sale` 的痕迹落在单据详情的「制单人」字段。
- **流水列表不补 `createBy` 筛选**（D31 明令）：补了也筛不出 `sale`，反而多一个演示时点开是空的控件。改为**每行展示「操作人 + 关联单号」**，点单号进详情看「制单人 / 审核人 / 时间」。**零新增需求，接口数守 69（D44）。**

**D34：第 13 步放在两幕冲销都演完之后，流水是 5 条**

| # | `bizType` | `quantity` | 操作人 | 余额链 |
|---|---|---|---|---|
| 1 | `INBOUND` | +100 | `admin` | `0 → 100` |
| 2 | `INBOUND` | +100 | `admin` | `100 → 200` |
| 3 | `STOCKTAKE_LOSS` | −2 | `admin` | `200 → 198` |
| 4 | `OUTBOUND` | −185 | **`store`** | `198 → 13` |
| 5 | `REVERSE`（冲销 185 箱出库单） | **+185** | **`admin`** | `13 → 198` |

- **完整性**：`0 → 100 → 200 → 198 → 13 → 198`，相邻两条 `after_quantity` == 下一条 `before_quantity`（§八 第 7 条）。
- **后端必须保证两件事**：① 第 5 条 `REVERSE` **必须在流水列表中可见**，**不得被 `bizType` 过滤漏掉**（演示第 13 步就是看它；AC-3.9.11：默认不筛选时列表必须显示 **5 行**）；② `quantity` **有符号**（入库正 / 出库负，`REVERSE` 与原变动相反），故冲销出库单写 **`+185`**、冲销入库单写 **`−100`**。
- **为什么必须保有符号**：余额恒等式 `inv_stock.quantity − Σ(inv_transaction.quantity) = 0`（§0.1 第 1 条）与流水连续性（前一条 `after_quantity` == 后一条 `before_quantity`）**都直接建立在有符号量之上**。若改成「恒为正、方向看 `biz_type`」，这两条校验就得重写成「先按类型判正负再求和」——**凭空多一处会写错的地方，收益为零**（展示层本来就是按符号着色：`+100` 绿、`−85` 红）。**有符号时「`Σ(quantity)` 直接就是当前库存」，答辩一句话能讲完；恒为正则讲不出来。**
- **操作人**：`REVERSE` 记**执行冲销的人**（`admin`，冲销权仅 ADMIN），不是原单的审核人 `store`。

> 这是 D9「不做演示数据」决策能成立的前提：数字整、链路短、每一步都能心算复核。
> **冲销演示固定在步骤 8 的两幕**（见上表与 §2.1.6 验算 ⑤ / ⑤′）：先冲销入库单被 `409` 拦下，再冲销出库单成功回到 198。**不要**演「两次入库后立刻冲销 @20.00 那张单」——那是 §2.1.6 验算④ 的**纯算法验算路径**，演示链路里中间夹了盘点与出库，库存已降到 13，**走不到那个分支，照它演会撞 409**。

---

### 2.2 防超卖并发扣减方案（技术深度点，对应 `site-spec.md` §6.3）

**结论：不使用分布式锁。** 与 `architecture-design.md` §6.3.3（BR-OUT-03）完全一致，采用**四层防护**：

| 层（arch §6.3.3 口径） | 对应本文小节 | 作用 |
|---|---|---|
| ① **CAS 条件更新**（`quantity >= q` 防超卖 + `version` 防丢失更新） | **§2.2.1** | 数据库层原子闸门，不可能扣成负数 |
| ② **`@Transactional`**（余额 / 流水 / 状态原子一致） | **§2.2.3** | 三者对不上则台账失真 |
| ③ **前置状态校验**（`UPDATE biz_order ... WHERE status = 1`） | **§3.3** | 防重复过账 |
| ④ **前端 `loading` + 防抖** | 前端（已同步 fe-design） | **仅禁止双击**，与库存判定无关 |

> 本文 §2.2.1–§2.2.3 是对第 ①② 层的**实现级展开**；第 ① 层内部再细分为「原子条件更新」与「version 乐观锁重试」两个机制（§2.2.1 / §2.2.2）。命名与 arch 一致，不另起一套。

**⚠️ D29：超卖判定 100% 在后端「审核过账」时做，前端禁止任何形式的本地预判**

| 要求 | 说明 |
|---|---|
| 判定位置 | **只在 `POST /outbound-orders/{id}/audit` 过账时**，由 §2.2.1 的原子条件更新判定（影响行数 == 0 → `409`） |
| 前端做什么 | 明细行**只显示只读的「可用 N 箱」**，**不拦截、不弹窗、不阻断、不禁用审核按钮**；审核失败时**直出后端 `message`**，**不得另写一套文案**（AC-3.8.11 逐字比对） |
| 草稿保存 / 提交 | **不校验库存**（AC-3.8.10：开单录 50 箱能存、能提交，只在审核时 `409`） |
| 与第 ④ 层的关系 | 第 ④ 层的 `loading` + 防抖是**防双击**，不是库存预判，**不要把它理解成"客户端先算一遍"** |

> **理由正是 §2.2.4 那个「先查再改」并发反例**：前端拿到的是**缓存/查询时刻的库存**，「先查再改」天然有窗口期，并发下必然误判——既会**放过**真实的超卖（查的时候够、扣的时候不够），也会**误杀**正常的出库（查的时候不够、实际够）。所以**一律以后端原子条件更新为准**。
> **与 D17 同源同码**：D29 的「库存不够 → `409`」与 D17 的「冲销将导致库存为负 → `409`」是**同一个状态码**，一个系统里「库存不够」只有一种表达。

#### 2.2.1 第 ① 层：原子条件更新 SQL（防超卖的最后一道闸门）

```sql
UPDATE inv_stock
   SET quantity     = quantity     - #{qty},
       total_amount = total_amount - #{qty} * #{unitCost},
       version      = version      + 1,
       update_time  = NOW()
 WHERE product_id = #{productId}
   AND version    = #{version}
   AND quantity  >= #{qty}          -- ★ 防超卖核心：不可能把库存扣成负数
```

要点：

1. **`quantity >= #{qty}` 是真正的保险丝**。InnoDB 执行这条 `UPDATE` 时会对目标行加**排他行锁**并以「当前读」读取最新已提交值，条件判断与写入在同一原子操作内完成，**不存在 check 与 act 之间的时间窗**。
2. **`version = #{version}` 防丢失更新**。它保证「我这次扣减是基于我刚看到的那个版本」，若期间有人改过，影响行数必为 0。
3. **命中唯一索引** `uk_product_id`，InnoDB 将锁退化为 **record lock（只锁一行）**，不产生 gap lock，锁粒度最小。
4. 判断成功的标志是 **影响行数 == 1**，而不是先 SELECT 再判断。任何「先查后写」的写法在这里都是缺陷。
5. `total_amount` 的扣减用同一个 `unitCost`（= 本次读到的 `avg_cost`），保证金额与数量同步，不会出现「数量扣了金额没扣」。

#### 2.2.2 第 ② 层：version 乐观锁失败重试策略

```
MAX_RETRY = 3                                   // 最多 3 次（首次尝试 + 2 次重试）
for (i = 1; i <= MAX_RETRY; i++):
    stock = SELECT inv_stock WHERE product_id = ?        // 每次循环重新读（RC 下为最新已提交值）
    if (stock == null)                    throw BizException(404, "商品库存记录不存在")
    if (stock.quantity < qty)             throw BizException(409, "商品【"+name+"】库存不足，当前可用 "
                                                + stock.quantity + "，本次需出库 " + qty)   // 真不足，不重试
    unitCost = stock.avg_cost
    rows = stockMapper.deduct(productId, qty, unitCost, stock.version)   // 第 ① 层那条 SQL
    if (rows == 1):
        INSERT inv_transaction (biz_type='OUTBOUND', quantity=-qty, unit_cost=unitCost,
                                before_quantity=stock.quantity, after_quantity=stock.quantity-qty, ...)
        return unitCost.multiply(qty)                                   // 返回本次结转成本额
    sleep(50 * i)                                                       // 退避：50ms → 100ms
throw BizException(409, "商品【"+name+"】库存正被其他单据修改，请稍后重试")
```

| 策略项 | 取值 | 理由 |
|---|---|---|
| 重试次数 | **3 次**（首次 + 2 次重试） | 单机局域网部署，并发量是个位数；3 次足以覆盖「一个并发事务提交」的场景，再多无意义 |
| 重试间隔 | **50ms × i**（50 / 100 ms），线性退避 | 后台管理系统对延迟不敏感；间隔太短会在同一锁竞争窗口内空转 |
| **区分「真不足」与「版本冲突」** | 重读后若 `quantity < qty` → 立即 `409` 库存不足**不重试**；仅版本冲突才重试 | 库存真不够时重试 3 次纯属浪费 150ms，且报错信息更准确 |
| 失败错误码 | 库存不足 → `409`；重试耗尽 → `409`；记录不存在 → `404` | 全部落在契约里定义的 `409` 业务冲突，前端 `ElMessage.warning` 直出后端 message |
| 重试位置 | 在**外层事务内部**重试 | 重试只是重读 + 重发 UPDATE，不涉及已写入的数据；若把重试放到事务外，会破坏「整单原子」 |

> **重试为什么不会造成重复扣减？** 因为每次重试都重新读 `version`，且 UPDATE 带 `version` 条件。即便上一次 UPDATE 事实上成功了（例如网络抖动导致影响行数回传丢失这种极端情况），重试时 version 已变，条件不成立，不会二次扣减。

#### 2.2.3 第 ③ 层：事务隔离级别与行锁

```java
@Transactional(isolation = Isolation.READ_COMMITTED, rollbackFor = Exception.class, timeout = 10)
```

| 要点 | 说明 |
|---|---|
| **为什么显式降级为 `READ_COMMITTED`** | MySQL 默认 `REPEATABLE READ`。在 RR 下，同一事务内的普通 `SELECT` 是**快照读**，重试时重读 `inv_stock` 会拿回事务开始时的旧 `version`，导致 3 次重试用同一个旧 version 反复失败、白白耗尽。降级到 RC 后，每次 `SELECT` 都能读到别人**已提交**的新 version，重试才有意义。 |
| **UPDATE 不受隔离级别影响** | InnoDB 的 `UPDATE` 走**当前读**（current read），无论 RR 还是 RC 都读最新已提交版本并加锁。所以第 ① 层的 `quantity >= ?` 在任何隔离级别下都是安全的——**隔离级别只影响重试时的重读**。 |
| **锁的粒度** | `WHERE product_id = ?` 命中 `uk_product_id` 唯一索引 → 退化为单行 record lock，不锁间隙。 |
| **锁的释放时机** | 遵循两阶段锁协议，行锁在**事务提交时**才释放，而不是语句结束。因此事务必须短——审核方法 `timeout = 10s`，且循环内不做远程调用、不做文件 IO。 |
| **死锁预防** | 单据明细强制 `ORDER BY product_id` 升序处理，保证并发事务以**相同顺序**请求行锁，从根上消除交叉等待型死锁。 |
| **不使用 `SELECT ... FOR UPDATE` 的理由** | 悲观锁会让所有并发扣减串行化，锁等待时间随并发线性上升；且必须严格保证加锁顺序否则可能死锁。CAS 方案无锁等待、代码短、**可验证**（10 线程测试）。这是 `site-spec.md` §6.3 明确选定的权衡。 |
| **不使用 Redis 分布式锁的理由** | 单机部署（`site-spec.md` §6.2 明确不引 Redis）；引入分布式锁还要处理超时、续期、误释放，答辩解释成本远大于收益。 |

#### 2.2.4 为什么不能写成「先查再改」：并发反例推演

设定：某商品当前库存 **100**，管理员与仓管**同时**审核两张出库单，各需出库 **80**。

**写法一（先查再改，按绝对值写回）—— 丢失更新**

| 时刻 | 事务 T1 | 事务 T2 | 库中实际值 |
|---|---|---|---|
| t1 | `SELECT quantity` → 100 | | 100 |
| t2 | | `SELECT quantity` → 100 | 100 |
| t3 | `UPDATE quantity = 20`（100−80） | | 20 |
| t4 | 提交 | | 20 |
| t5 | | `UPDATE quantity = 20`（100−80） | **20** |
| t6 | | 提交 | **20** |

> 结果：两单共出库 160，库存却只减了 80。**库存虚高 80，账面永远对不上流水**。T2 的写入完全覆盖了 T1，典型的 lost update。

**写法二（先查判再 `quantity = quantity - 80`）—— 负库存（超卖）**

| 时刻 | 事务 T1 | 事务 T2 | 库中实际值 |
|---|---|---|---|
| t1 | 判 `100 >= 80` 通过 | | 100 |
| t2 | | 判 `100 >= 80` 通过 | 100 |
| t3 | `UPDATE quantity = quantity - 80`（加行锁，未提交） | | 20 |
| t4 | | `UPDATE` 请求同一行锁 → **阻塞等待** | 20 |
| t5 | 提交，释放锁 | | 20 |
| t6 | | 获得锁，当前读得 20，`20 - 80` | **−60** |

> 结果：库存 **−60**，超卖。**注意写法二里「判断」和「扣减」虽然在同一事务内，但中间隔了一次 `SELECT` 与一次 `UPDATE`，这一段时间窗就是致命的**——只要判断依据不是 UPDATE 语句自己读到的值，就一定会出问题。

**写法三（本项目：原子条件更新）—— 正确**

| 时刻 | 事务 T1 | 事务 T2 | 库中实际值 |
|---|---|---|---|
| t3 | `UPDATE ... WHERE quantity >= 80` → 影响 **1** 行，加行锁 | | 20 |
| t4 | | `UPDATE` 请求同一行锁 → **阻塞** | 20 |
| t5 | 提交，释放锁 | | 20 |
| t6 | | 获得锁，当前读得 20，`20 >= 80` **不成立** → 影响 **0** 行 | 20 |
| t7 | | 抛 `409`「商品【X】库存不足，当前可用 20，本次需出库 80」 | **20** |

> 结果：**T1 成功、T2 报库存不足、库存 20、永不为负**。这就是 §八 验证点 1 要实测的场景：10 线程并发审核同一出库单，必须**且只能**成功 1 条，其余全部 `409`。

**一句话总结（答辩原话）**：「先查再改的错误不在于『查』，而在于把『查到的值』当成『写时的值』。正确做法是把判断条件写进 UPDATE 的 WHERE 里，让数据库在一次原子操作内完成『判断 + 写入』。」

> **因此：前端不预判（D29）。** 这个反例不只是"服务端别这么写"的告诫，它同样否证了"客户端先查一遍可用库存再决定要不要发请求"——**前端的库存是缓存，窗口期比同事务内的 SELECT 还长**。所以前端只展示只读的「可用 N 箱」，判定与拦截一律交给后端过账时的原子条件更新。

---

## 三、单据状态机实现

### 3.1 状态枚举定义

```java
// domain/enums/OrderStatusEnum.java
public enum OrderStatusEnum {
    DRAFT   (0, "草稿"),
    PENDING (1, "待审核"),
    AUDITED (2, "已审核"),   // 前端 UI 文案为「已完成」（决策 D7）；后端枚举与接口文档保留「已审核」
    REVERSED(3, "已冲销");
}
```

| status | 后端枚举 | **UI 文案（前端唯一口径）** | 色值 | 是否终态 | 库存是否已变动 |
|---|---|---|---|---|---|
| 0 | `DRAFT` | 草稿 | `#667085` | 否 | 否 |
| 1 | `PENDING` | 待审核 | `#F79009` | 否 | 否 |
| 2 | `AUDITED` | **已完成** | `#12B76A` | 否（可冲销） | **是** |
| 3 | `REVERSED` | 已冲销 | `#F04438` | **是** | 已回滚 |

> 决策 D7 要求：后端枚举与接口文档保持 `0/1/2/3`，**前端标签只显示四态且 status=2 显示「已完成」**。因此 `OrderStatusEnum` 额外提供一个 `getUiLabel()`：`AUDITED` 返回「已完成」，其余返回自身描述，VO 出口统一取 `uiLabel`，避免前后端各写一套映射。

### 3.2 流转动作白名单（后端强校验）

**通用规则（三类单据共用，写在 `OrderStateMachine` 里，不写在 Controller 里）**

| 动作 | 允许的当前状态 | 目标状态 | 是否需事务 | 非法流转错误码与 message |
|---|---|---|---|---|
| 新建 `create` | 无 | 0 | ✅（主子表同写） | — |
| 编辑 `update` | `{0}` | 0 | ✅（删明细+插明细） | `409`「单据当前状态为「已完成」，不允许编辑」 |
| 删除 `delete` | `{0}` | 逻辑删除 | ❌（单表 UPDATE） | `409`「仅草稿状态的单据可删除」 |
| 提交审核 `submit` | `{0}` | 1 | ✅ | `409`「仅草稿状态的单据可提交审核」 |
| 审核通过 `audit(pass=true)` | `{1}` | 2 | ✅ **（核心事务）** | `409`「仅待审核状态的单据可审核」 |
| 驳回 `audit(pass=false)` | `{1}` | 0 | ✅ | `409` 同上；`remark` 为空 → `400`「驳回意见不能为空」 |
| 冲销 `reverse` | `{2}` | 3 | ✅ **（核心事务）** | `409`「仅「已完成」状态的单据可冲销」 |
| 查看 `read` | `{0,1,2,3}` | — | ❌ | — |

**非法 message 的统一生成规则**（保证是一句人话，前端可直接直出）：

```
"单据当前状态为「" + current.getUiLabel() + "」，不允许执行「" + actionLabel + "」"
```

**按单据类型展开的权限与角色要求**

| 单据 | 动作 | 权限码 | 允许角色 | 备注 |
|---|---|---|---|---|
| `INBOUND` | 新建/编辑/删除/提交 | `inbound:edit` / `inbound:submit` | ADMIN、WAREHOUSE | SALES 无采购权 |
| `INBOUND` | 审核 / 驳回 | `inbound:audit` | **仅 ADMIN** | 入库涉及应付金额，收口到管理员 |
| `INBOUND` | 冲销 | `inbound:reverse` | **仅 ADMIN** | |
| `OUTBOUND` | 新建/编辑/删除/提交 | `outbound:edit` / `outbound:submit` | ADMIN、SALES | WAREHOUSE 不开销售单 |
| `OUTBOUND` | 审核 / 驳回 | `outbound:audit` | ADMIN、**WAREHOUSE** | 仓管确认实物可发，体现制单/审核分离 |
| `OUTBOUND` | 冲销 | `outbound:reverse` | **仅 ADMIN** | |
| `STOCKTAKE` | 新建/保存实盘/删除/提交 | `stocktake:edit` | ADMIN、WAREHOUSE | 明细由后端生成，不可增删 |
| `STOCKTAKE` | 审核（确认调整） | `stocktake:audit` | **仅 ADMIN**（决策 **D19**） | 无冲销动作（`status=3` 对盘点单不出边） |

> **制单权与审核权必须分离**是内控要求，也是答辩高频提问点：销售员开单、仓管或管理员审核，**按钮级控制而非菜单级**，且**后端 `@RequirePermission` 是唯一权威**，前端 `v-permission` 只做置灰。

**角色-动作权限矩阵（决策 D16 + D19 冻结，全项目唯一口径）**

| 动作 | 采购入库 | 销售出库 | 盘点单 |
|---|---|---|---|
| 新建 / 编辑 / 删除 / 提交 | ADMIN、WAREHOUSE | ADMIN、SALES | ADMIN、WAREHOUSE |
| **审核通过 / 驳回** | **仅 ADMIN** | ADMIN、**WAREHOUSE** | **仅 ADMIN**（D19） |
| **冲销** | **仅 ADMIN** | **仅 ADMIN** | 不支持 |

> D16 明确：**采购入库审核仅 ADMIN**（涉及应付金额，收口管理员）；**销售出库审核 ADMIN + WAREHOUSE**（仓管确认实物可发）；**冲销一律仅 ADMIN**。D19 另把**盘点单审核收窄为仅 ADMIN**（盘点调整直接改库存，属高权动作）。

### 3.3 状态 CAS 更新（防重复过账的幂等闸门）

```sql
-- 审核通过
UPDATE biz_order
   SET status = 2, audit_by = #{auditorId}, audit_time = NOW(), audit_remark = #{remark}
 WHERE id = #{id} AND status = 1 AND del_flag = 0

-- 驳回
UPDATE biz_order
   SET status = 0, audit_by = #{auditorId}, audit_time = NOW(), audit_remark = #{remark}
 WHERE id = #{id} AND status = 1 AND del_flag = 0

-- 冲销
UPDATE biz_order
   SET status = 3, audit_by = #{auditorId}, audit_time = NOW(), audit_remark = #{reason}
 WHERE id = #{id} AND status = 2 AND del_flag = 0
```

> 三条 SQL 的 `AND status = #{expect}` 是**防重复过账的关键**：影响行数为 0 立即抛 `409`「单据状态已变更，请勿重复操作」，整单回滚。配合前端按钮 `loading` + 防抖，构成双保险。这与 `site-spec.md` §5.1「不做幂等 Token，用状态前置校验 + 影响行数保证」的约定一致。

### 3.4 冲销的反向流水生成规则

| 规则 | 内容 |
|---|---|
| **R1 数据源** | 以 `SELECT * FROM inv_transaction WHERE biz_order_id = #{orderId} ORDER BY id` 的结果为准，**逐条取反**，不重新计算、不合并成汇总流水 |
| **R2 数量取反** | `quantity = −原流水.quantity`，`amount = −原流水.amount` |
| **R3 类型标记** | `biz_type = 'REVERSE'`；`biz_order_id` 与 `biz_order_no` 保留**原单据**的 ID 与单号，保证溯源链完整 |
| **R4 快照** | `before_quantity` = 更新前 `inv_stock.quantity`，`after_quantity` = `before_quantity + quantity`；`unit_cost` = 原流水 `unit_cost` |
| **R5 库存回退（D13 + BR-RV-08，三个字段来源不同）** | `quantity` ← **逆运算还原值**（`当前 quantity − tx.quantity`），**禁止直接赋 `before_quantity` 快照**；`avg_cost` ← 逆运算值，分母 > 0 反推、≤ 0 置 0；`total_amount` ← **派生 `quantity × avg_cost`**（BR-STK-01），不取任何金额快照。`OUTBOUND` 冲销：只回滚数量与总额，**不动 `avg_cost`**；`STOCKTAKE` 冲销：按 `STOCKTAKE_PROFIT`/`STOCKTAKE_LOSS` 反向数量回退，均价不变 |
| **R6 等量性** | 生成的 `REVERSE` 流水条数必须**等于**原单据的流水条数。这是 `database-design.md` §七 一致性口径第 3 条的验收点，由 §八 验证点 5 实测 |
| **R7 终态** | 冲销后 `status = 3`，状态机出边为空，任何写操作一律 `409` |
| **R8 不可重复** | `WHERE status = 2` 影响行数为 0 即中断，杜绝二次冲销 |
| **R9 BR-RV-07 一致性自检（强制，判定对象是「数量」）** | 冲销**前**逐条比对：`Q_A = 流水 before_quantity`（仅作基准，绝不赋值）与 `Q_B = 当前 quantity − 本次冲销数量`（= 写入值）。`\|Q_A − Q_B\|` **≤ `0.0001 × 回退数量 + 0.01`** 视为一致（正常冲销，**以 `Q_B` 写入**，并把「`Q_A` / `Q_B` / 差值」写进 `sys_operation_log` **留痕但不静默**）；**超出则终止 + 回滚 + `409`「单据数据异常，冲销已终止，请联系管理员核查（差异 X.XXXX）」+ `success=0` 日志**。**严禁静默修正**（D14）。**判定阶段全程无除法**，不会除零 |
| **R10 BR-RV-03 负库存闸门（强制，冲销侧同样适用）** | 写入 `inv_stock` 的 UPDATE 必须带 `AND quantity >= #{q}`。**冲销入库单后 `quantity < 0`** → `409`「冲销将导致库存为负，请先处理相关出库单据」，且**库存保持原值不动、不生成 `REVERSE` 流水、原单仍为「已完成」**（实测用例 AC-3.7.13）。它与 R9 **是两处独立拦截**：R9 管「数据对不对得上」（冲销前），R10 管「会不会冲成负库存」（写入时），**不得合并成一次判断** |
| **R11「审核后又发生出入库则不允许冲销」—— ⚠️ 不要单独实现** | 它是 **R9 这条断言的自然结果**，不是独立规则：两条路径的差值本身就是期间漂移量，漂移非零即被终止。**Service 里只写 R9 一处判定，禁止再写一遍本条**，否则两处阈值必然漂移。**边界**：期间出入库**净效果为 0**（先 +30 后 −30）时 `Q_A = Q_B`，**允许冲销**——此时库存确实回到审核前状态，业务上安全。以 R9 为准，**不要按本条字面拒绝** |
| **R12 均价还原时机** | `avg_cost` 的逆运算**只在 R9 判定通过之后**才计算；`before_quantity ≤ 0` 分支（冲销首笔入库 → 库存回空）由 BR-RV-02 既有规则兜住，**均价置 0**，不会再崩 |

### 3.5 状态机集中化的收益

`OrderStateMachine` 是一个无状态的 Spring 组件，只做三件事：`checkTransition(order, action)`、`getUiLabel(status)`、`buildIllegalMessage(current, action)`。

- **Controller 里不出现任何 `if (status == 1)`**：所有状态判断收口到一处，改状态机不用翻 8 个 Controller。
- **新增单据类型零改动**：`STOCKTAKE` 复用同一套 `checkTransition`，只是动作白名单不同（配置化）。
- **前后端口径一致**：`uiLabel` 由后端下发，前端不写第二套映射表（D7 的落地保证）。

---

## 四、类与包设计

### 4.1 包结构（对齐 `site-spec.md` §7.2，本文补充 Service 层职责）

```
com.easystock
├─ common/          Result<T> · PageResult<T> · PageQuery · BizException · ErrorCode
│                   GlobalExceptionHandler · StockChangeContext
├─ config/          WebMvcConfig(CORS+拦截器) · MybatisPlusConfig(分页插件+元对象填充)
│                   ScheduleConfig(@EnableScheduling) · Knife4jConfig
├─ security/        JwtUtil · JwtInterceptor · RequirePermission · PermissionAspect · UserContext
├─ annotation/      @Log(module=..., operation=...)
├─ aspect/          LogAspect（REQUIRES_NEW 落 sys_operation_log，密码字段脱敏）
├─ controller/      Auth · Dashboard · Category · Product · Supplier · Customer
│                   InboundOrder · OutboundOrder · Stocktake · Inventory · Alert
│                   Report · User · Role · Log                      ← 15 个（与 arch §2.3 一致），只做参数转发，不写业务规则
├─ service/         + impl/   每模块一接口一实现（见 §4.2）
├─ mapper/          接口 + resources/mapper/*.xml（报表与联表查询集中在 XML）
├─ domain/
│  ├─ entity/       14 个，与表一一对应
│  ├─ dto/          InboundDTO · OutboundDTO · StocktakeDTO · ProductDTO · UserDTO · LoginDTO ...
│  ├─ vo/           InboundVO · OutboundVO · StocktakeVO · StockVO · TransactionVO · AlertVO
│  │                DashboardVO · ProfitVO · SalesSummaryVO · UserVO · MenuTreeVO ...
│  └─ enums/        OrderTypeEnum · OrderStatusEnum · AlertTypeEnum · BizTypeEnum · GroupByEnum
└─ job/             StockAlertJob
```

**分层铁律**

1. **Controller 只做三件事**：接收 DTO → 调 Service → 包装 `Result`。不写 `if (status == 1)`，不做金额计算。
2. **业务规则只写在 Service**，状态判断收口到 `OrderStateMachine`。
3. **Mapper 只写数据访问**，复杂联表走 XML，报表 SQL 集中在 `ReportMapper.xml`。

### 4.2 关键类与方法签名

```java
// ── 库存域：全部库存变动的唯一入口，禁止在 Service 之外直接 UPDATE inv_stock ──
public interface InventoryService {
    /** 入库：quantity 增加 + 均价重算（BR-IN-04）+ 写 INBOUND 流水。arch §6.4 记为 applyInbound */
    BigDecimal applyInbound(StockChangeContext ctx);

    /** 出库：原子条件扣减 + version 乐观锁重试 + 写 OUTBOUND 流水 + 成本双写快照（BR-OUT-05）。返回本次结转成本额 */
    BigDecimal applyOutbound(StockChangeContext ctx);

    /** 盘点调整：ctx.diffQuantity > 0 盘盈 / < 0 盘亏。均按当刻 avg_cost 结转，不重算均价（D13） */
    BigDecimal applyStocktake(StockChangeContext ctx);

    /** 冲销：quantity/avg_cost 走逆运算、total_amount 派生（BR-RV-08 + BR-STK-01），
        快照 before_quantity 仅用于 BR-RV-07 容差比对；生成 REVERSE 流水 */
    BigDecimal applyReverse(InvTransaction originTx, Long operatorId);

    InvStock getByProductId(Long productId);
    List<StockCheckDiff> checkBalance();      // 一致性自检：Σ流水 vs 库存余额
}

// ── 成本域：纯函数，无 IO，便于单测 ──
public interface CostService {
    BigDecimal recalculateAvgCost(BigDecimal oldQty, BigDecimal oldAvgCost,
                                  BigDecimal inQty, BigDecimal inPrice);   // §2.1.3（含总额派生）
    BigDecimal reverseAvgCost(BigDecimal currentTotal, BigDecimal txQty,
                              BigDecimal originUnitPrice, BigDecimal restoredQty); // §2.1.6，分母≤0 返回 ZERO
    BigDecimal deriveTotalAmount(BigDecimal quantity, BigDecimal avgCost);  // BR-STK-01 派生，decimal(14,4)
}

// ── 单据域：三类单据各一个 Service，共用 OrderStateMachine ──
public interface InboundOrderService {
    Long create(InboundDTO dto);                       // 落 status=0
    void update(Long id, InboundDTO dto);              // 仅 status=0
    void delete(Long id);                              // 仅 status=0，逻辑删除
    void submit(Long id);                              // 0 → 1
    void audit(Long id, Boolean pass, String remark);  // 1 → 2（过账）或 1 → 0（驳回）
    void reverse(Long id, String reason);              // 2 → 3
    InboundVO detail(Long id);
    IPage<InboundVO> page(OrderQuery query);           // 列表不含 items
}
// OutboundOrderService 同构，VO 额外含 costAmount / grossProfit（仅 ADMIN 非 null）
// StocktakeOrderService 同构，无 reverse；create 由后端生成明细并快照 book_quantity

// ── 状态机：无状态组件 ──
@Component
public class OrderStateMachine {
    void checkTransition(BizOrder order, OrderActionEnum action);   // 非法抛 BizException(409)
    String getUiLabel(Integer status);                              // status=2 → 「已完成」（D7）
    String buildIllegalMessage(Integer currentStatus, OrderActionEnum action);
}

// ── 预警 ──
public interface AlertService {
    ScanResultVO scanStockAlert();                                  // 定时任务与手动触发共用
    void handle(Long alertId, String handleRemark, Long handlerId); // status 0→1，重复处理 409
    IPage<AlertVO> page(AlertQuery query);
}

// ── 报表 ──
public interface ReportService {
    ProfitSummaryVO profitSummary(LocalDate start, LocalDate end);                    // 仅 ADMIN
    IPage<ProfitVO> profitList(PageQuery q, LocalDate s, LocalDate e, GroupByEnum g); // 仅 ADMIN
    IPage<SalesSummaryVO> salesSummary(PageQuery q, LocalDate s, LocalDate e, GroupByEnum g);
    List<TrendVO> salesTrend(LocalDate s, LocalDate e, TrendTypeEnum type);           // 缺失日期补 0
    // D20：不新增接口。利润趋势 = profitList(trendGroupBy=DAY|MONTH)
    //      ⚠ 参数名是 trendGroupBy，不是 groupBy —— groupBy 已被排名表分组维度占用
    //      （取值 PRODUCT/MONTH），两者正交；trendGroupBy 不传则不返回 trend
}

// ── 安全 ──
public class JwtUtil {
    String generateToken(LoginUser user);   // 有效期 28800 秒，密钥来自配置，不硬编码
    LoginUser parseToken(String token);     // 过期/篡改抛 JwtException → 401
}
```

`StockChangeContext`（一次库存变动的入参载体，`record` 或 Lombok `@Data`）：

| 字段 | 含义 |
|---|---|
| `productId` / `productName` | 商品（名称用于 409 文案点名） |
| `quantity` | 变动数量，**有符号**：入库为正、出库为负、盘盈为正 / 盘亏为负；**`REVERSE` 符号与原变动相反**——冲销出库单写 **`+185`**（库存回补）、冲销入库单写 **`−100`**（库存回退）。⚠ **方向由符号表达，不由 `biz_type` 表达**：`biz_type` 只说明变动的**来源**，不承载正负 |
| `unitPrice` | 入库单价（仅 `INBOUND` 用） |
| `unitCost` | 结转成本（出库/盘亏/冲销用，取自当时的 `avg_cost`） |
| `bizType` | `INBOUND` / `OUTBOUND` / `STOCKTAKE_PROFIT` / `STOCKTAKE_LOSS` / `REVERSE` |
| `bizOrderId` / `bizOrderNo` | 关联单据（编号做快照） |
| `operatorId` | 操作人，写入 `inv_transaction.create_by`。⚠ **BR-51-6 / D35 写入纪律：必须取「当前登录的审核人」`UserContext.getUserId()`，严禁取所关联单据的 `biz_order.create_by`**；**`REVERSE` 流水同理，记「执行冲销的人」（冲销权仅 ADMIN），不是原单审核人**。**顺手取成单据制单人是本项目最隐蔽的一处错**——两者都是「人」、都能从单据对象上拿到，`setOperator(order.getCreateBy())` 写起来非常自然、**值合法、非空、不报错**，只有真追溯时才发现对不上人。**验收 AC-3.9.14：对每条 `inv_transaction` 执行 `WHERE t.create_by = o.create_by`，命中行数必须为 0**。**联调最快判据（前端侧）：流水页面的「操作人」列一旦出现 `sale`，即说明后端取错了人** |

### 4.3 DTO / VO 清单

| 类别 | 类名 | 关键字段（与 §5 契约一致） |
|---|---|---|
| 请求 | `LoginDTO` | username, password |
| 请求 | `InboundDTO` / `InboundItemDTO` | orderDate, supplierId, remark, discountAmount, items[] / productId, quantity, unitPrice, remark。**⚠ 明细 DTO 无 `id`** = 全量替换语义，编辑时必须「详情 → 变更 → 整份提交」，否则 PUT 会把明细提交成空数组 |
| 请求 | `OutboundDTO` / `OutboundItemDTO` | 同上，往来对象换 customerId。**同样无 `id`**（全量替换） |
| 请求 | `StocktakeSaveDTO` | items[] { **id**, quantity(实盘数), remark }。**⚠ 唯独这个有 `id`** = 必须按行回写（盘点明细由后端生成，行要定位到具体商品） |
| 请求 | `AuditDTO` | pass, remark（驳回时必填） |
| 请求 | `ReverseDTO` | reason |
| 请求 | `AlertHandleDTO` | handleRemark |
| 请求 | `PageQuery` | pageNum(默认1), pageSize(默认10) |
| 响应 | `LoginVO` | token, tokenType="Bearer", expiresIn=28800, userInfo{id, username, realName, roleCode, roleName, permissions[], menus[]} |
| 响应 | `MenuTreeVO` | id, parentId, permName, permCode, permType, path, icon, sort, children[] |
| 响应 | `DashboardVO` | todaySalesAmount, todayOrderCount, monthSalesAmount, monthProfit(非ADMIN为null), stockTotalAmount, alertPendingCount, pendingAuditCount, trend[], topProducts[], todoList[] |
| 响应 | `ProductVO` | 含 quantity、`alertFlag='NORMAL'/'LOW'/'HIGH'` |
| 响应 | `InboundVO` / `OutboundVO` | orderNo, supplierName/customerName, totalQuantity, totalAmount, discountAmount, payableAmount, status, **`statusLabel`（D22）**, createByName, auditByName, auditTime, items[]；Outbound 另含 costAmount, grossProfit（**仅 ADMIN 非 null**，其余角色为 `null`）。**⚠ `OutboundItemVO` 不新增 `costAmount` 字段**（D33：成本按**整单**结转，逐行拆出来没有独立语义） |
| 响应 | `StocktakeVO` | 同 `InboundVO` 的头字段 + **`statusLabel`（D22）**；items[] 含 bookQuantity, quantity(实盘), diffQuantity |
| 响应 | `StockVO` | productId, productCode, productName, spec, unit, categoryName, quantity, avgCost（**前端展示 4 位小数**，BR-STK-02；列头标注「均价（加权成本，4 位小数）」）, totalAmount（展示 2 位，存储 `decimal(14,4)`）, minStock, maxStock, alertFlag |
| 响应 | `TransactionVO` | id, productName, bizType, bizOrderNo, quantity, beforeQuantity, afterQuantity, unitCost, amount, createByName, createTime |
| 响应 | `AlertVO` | id, productId, productName, alertType, currentQuantity, minStock, maxStock, diffQuantity, status, createTime, handleRemark, handleByName, handleTime |
| 响应 | `ScanResultVO` | scanned, added |
| 响应 | `SalesSummaryVO` | rank, groupKey, quantity, amount, orderCount, avgPrice |
| 响应 | `ProfitVO` / `ProfitSummaryVO` | groupKey, quantity, salesAmount, costAmount, grossProfit, grossProfitRate / totalSalesAmount, totalCostAmount, grossProfit, grossProfitRate, orderCount, productCount |
| 响应 | `UserVO` | **不含 password** |
| 响应 | `PageResult<T>` | records[], total, pageNum, pageSize, pages（**数组字段固定叫 records**） |

**三个跨字段的落地约定**

| 约定 | 内容 |
|---|---|
| **`statusLabel`（D22）** | 后端随接口下发，**前端优先渲染**；`0` 草稿 / `1` 待审核 / `2` **已完成** / `3` 已冲销。**色值永不下发**，由前端按 `decisions-g1.md` 的四态表决定；前端保留本地回落，回写契约前也不会白屏。后端枚举仍是 `AUDITED`，只是 `uiLabel` 出口为「已完成」 |
| **`unit_cost` 精度（D23）** | `biz_order_item.unit_cost` 与 `inv_transaction.unit_cost` 统一 **`decimal(12,4)`**（成本结转快照）。存 2 位会在 `SUM(quantity × unit_cost)` 时把 D12 想消灭的尾差重新放回来，导致利润报表与库存页口径对不上——**这是 D12 必须连带改 `unit_cost` 的原因**。⚠ **别把 `unit_price` 一起改**：`unit_price`（业务成交单价，用户录入）保持 **`decimal(12,2)`**；`base_product.purchase_price` / `sale_price`（标价）同样是 `decimal(12,2)`。**只有成本类是 4 位** |
| **null 的三级展示口径** | ① **单元格级**（单个数值为 null）→ 显示 `—`，前端 `NumText` 内部判空跳过格式化，不会 `.toFixed` 崩；② **列级**（WAREHOUSE 看出库成本列）→ **整列不渲染**；③ **容器级**（WAREHOUSE 的毛利 KPI 卡）→ **不渲染整张卡**。理由是 D10「无权限的不渲染」，一张写着 `—` 的空壳卡看着像取数失败 |

---

## 五、接口实现要点（5 个最复杂接口）

> 只给实现步骤与 SQL 思路，不给完整 mapper 代码。全部字段名与 `site-spec.md` §5 逐字一致。

**全章通用的三条实现纪律（D11 / D12 / D13）**

1. **D11 — 明细表没有 `del_flag`**：`biz_order_item` **只加 `create_time`，不加 `del_flag`**。所有涉及明细的 SQL **禁止出现 `AND del_flag = 0`**；明细随单据整体删除（编辑时先 `DELETE FROM biz_order_item WHERE order_id = ?` 再整批插入），不做逻辑删除。实体类与 Mapper 签名同步去掉该字段。
2. **D12 + D15 — 成本字段 4 位精度**：`inv_stock.avg_cost`、`biz_order_item.unit_cost` 为 **`decimal(12,4)`**；结转运算 `quantity × unit_cost` **禁止先把 `unit_cost` 截断到 2 位**再相乘（那正是 D12 要消灭的逐笔放大误差）。**⚠ 两个 `total_amount` 同名不同义，实体类千万别混**：`inv_stock.total_amount` = 库存总值，`decimal(14,4)`，**派生值**；`biz_order.total_amount` = 单据金额，`decimal(12,2)`，用户录入。
3. **D13 — 只有两个动作改 `avg_cost`**：入库过账、入库冲销。盘盈、盘亏、出库、出库冲销、盘点冲销一律**只读取或只回滚，不重算**。
4. **D21 — 明细单价校验 `>= 0`，不是 `> 0`**：`unitPrice` / 售价允许为 **0**（0 元赠品、样品、搭赠），但**不允许为负**。DTO 上用 `@DecimalMin(value = "0", inclusive = true)` 而非 `@DecimalMin("0.01")`；数量仍然是 `> 0`（**两者别写反**）。§2.1.4「单价为 0」那行的业务含义不变——`total_amount` 不增、数量增，均价被摊薄下降。
   > **提示文案有讲究（BR-33-4）**：必须是**「单价不能为负数」**，**不得写成「单价必须大于 0」**——后者会把合法的 0 元赠品一并挡掉。

### 5.1 【#35】`POST /api/inbound-orders/{id}/audit` — 采购入库审核过账

| 步骤 | 内容 |
|---|---|
| 1 | AOP 校验 `@RequirePermission("inbound:audit")`，不通过 → `403` |
| 2 | 参数校验：`pass` 非空；`pass=false` 时 `remark` 必填 → `400`「驳回意见不能为空」 |
| 3 | 查单据 `WHERE id=? AND order_type='INBOUND' AND del_flag=0`，不存在 → `404` |
| 4 | `orderStateMachine.checkTransition(order, AUDIT)`，非 `status=1` → `409` |
| 5 | **驳回分支**：CAS `UPDATE ... SET status=0 WHERE id=? AND status=1`，影响行数 0 → `409`；直接返回，**不进库存逻辑** |
| 6 | **通过分支**：查明细 `ORDER BY product_id`（固定加锁顺序防死锁） |
| 7 | 逐条调 `inventoryService.applyInbound(ctx)`：读库存 → `costService.recalculateAvgCost(...)` → 原子 UPDATE（带 `version` 条件，失败重试 3 次）→ `INSERT inv_transaction(biz_type='INBOUND', quantity=+q)` |
| 8 | 回写单据头合计：`total_quantity = Σ quantity`，`total_amount = Σ amount`，`payable_amount = total_amount − discount_amount` |
| 9 | CAS `UPDATE biz_order SET status=2, audit_by=?, audit_time=NOW(), audit_remark=? WHERE id=? AND status=1`，影响行数 0 → `409`「单据状态已变更，请勿重复审核」（此时前面所有库存与流水**全部回滚**） |
| 10 | `@Log` 切面以 `REQUIRES_NEW` 落 `sys_operation_log`，operation=「审核入库单 RK20250615000001」 |

```sql
-- 明细（带商品快照字段）
SELECT i.id, i.product_id, p.product_name, p.spec, p.unit, i.unit_price, i.quantity, i.amount
  FROM biz_order_item i
  JOIN base_product p ON p.id = i.product_id
 WHERE i.order_id = #{orderId}
 ORDER BY i.product_id

-- 库存行（含乐观锁版本）
SELECT product_id, quantity, avg_cost, total_amount, version
  FROM inv_stock WHERE product_id = #{productId}

-- 原子更新（入库：数量与总值都增，均价由 CostService 算出后写入）
UPDATE inv_stock
   SET quantity = quantity + #{qty}, total_amount = #{newTotal},
       avg_cost = #{newAvg}, version = version + 1, update_time = NOW()
 WHERE product_id = #{productId} AND version = #{version}

-- 流水（只追加）
INSERT INTO inv_transaction
  (product_id, biz_type, biz_order_id, biz_order_no, quantity,
   before_quantity, after_quantity, unit_cost, amount, create_by, create_time)
VALUES (#{productId}, 'INBOUND', #{orderId}, #{orderNo}, #{qty},
        #{beforeQty}, #{afterQty}, #{newAvg}, #{amount}, #{operatorId}, NOW())

-- 单据头合计回写
UPDATE biz_order
   SET total_quantity = #{sumQty}, total_amount = #{sumAmount},
       payable_amount = #{sumAmount} - discount_amount
 WHERE id = #{orderId}
```

> **为什么 `unit_cost` 写 `newAvg`**：入库流水记录的是「这批货进来后系统认定的成本价」，便于日后按流水重放复算均价。

### 5.2 【#43】`POST /api/outbound-orders/{id}/audit` — 销售出库审核（防超卖主战场）

| 步骤 | 内容 |
|---|---|
| 1 | AOP 校验 `outbound:audit`（ADMIN / WAREHOUSE）→ 否则 `403` |
| 2 | 同 §5.1 的参数校验与状态校验（`order_type='OUTBOUND'`、`status=1`） |
| 3 | 驳回分支同上，**不进库存逻辑** |
| 4 | 查明细 `ORDER BY product_id`，**逐条**调 `inventoryService.applyOutbound(ctx)`：走 §2.2 的四层防护；任一失败抛 `409` 且 message **点名具体商品**并**一次性给出三个数**——**「当前账面库存 13 箱，本次出库 50 箱，缺口 37 箱」**（D29 + **D32**：X / Y / Z **全部由后端算好下发**，前端整句直出，**不拼接、不做 `Z = Y − X` 的减法**） |
| 5 | 用 `applyOutbound` 返回的结转成本额回填 `biz_order_item.unit_cost`（成本快照，供利润报表 SUM） |
| 6 | 回写单据头合计；`OutboundVO` 的 `costAmount` / `grossProfit` 仅在 ADMIN 时计算并填充，其余角色返回 `null`（D10） |
| 7 | CAS `1→2`，影响行数 0 → `409` |
| 8 | 日志落库；失败时 `success=0` 且 `error_msg` 存摘要（不含堆栈全量） |

```sql
-- 核心扣减（四层防护第 ① 层，见 §2.2.1）
UPDATE inv_stock
   SET quantity = quantity - #{qty}, total_amount = total_amount - #{qty} * #{unitCost},
       version = version + 1, update_time = NOW()
 WHERE product_id = #{productId} AND version = #{version} AND quantity >= #{qty}

-- 成本快照回填（利润报表的数据来源，避免实时反推）
UPDATE biz_order_item SET unit_cost = #{unitCost} WHERE id = #{itemId}

-- 出库流水
INSERT INTO inv_transaction
  (product_id, biz_type, biz_order_id, biz_order_no, quantity,
   before_quantity, after_quantity, unit_cost, amount, create_by, create_time)
VALUES (#{productId}, 'OUTBOUND', #{orderId}, #{orderNo}, -#{qty},
        #{beforeQty}, #{afterQty}, #{unitCost}, #{costAmount}, #{operatorId}, NOW())
```

> **验收硬指标**：10 线程并发审核同一张出库单，**必须且只能成功 1 条**，其余返回 `409`，`inv_stock.quantity` 不为负，`inv_transaction` 只多出 1 条/商品。截图进答辩 PPT。

### 5.3 【#51】`POST /api/stocktakes/{id}/audit` — 盘点过账纠平

| 步骤 | 内容 |
|---|---|
| 1 | AOP 校验 `stocktake:audit`——**仅 ADMIN**（决策 **D19**；WAREHOUSE 只能建单与录实盘数，不能确认调整） |
| 2 | 校验 `order_type='STOCKTAKE'`、`status=1`；提交时已校验实盘数全部填写（#50），此处**再校验一次**（防御前端绕过） |
| 3 | 驳回分支：`1→0`，不进库存逻辑 |
| 4 | 查明细 `ORDER BY product_id`，**只处理 `diff_quantity != 0` 的行** |
| 5 | `diff > 0` 盘盈：`UPDATE ... SET quantity=quantity+diff, total_amount=total_amount+diff*avg_cost ... WHERE version=?` → 写 `STOCKTAKE_PROFIT` 流水（quantity=+diff） |
| 6 | `diff < 0` 盘亏：`UPDATE ... WHERE version=? AND quantity >= loss` → **影响行数 0 立即 `409`「商品【X】账面数量已变化，实盘数小于当前库存，请重新盘点」并整单回滚** → 写 `STOCKTAKE_LOSS` 流水（quantity=−loss） |
| 7 | 最终校准：`UPDATE inv_stock SET quantity = #{实盘数}, avg_cost = #{派生值}, total_amount = #{派生值}` —— 以实盘数为绝对准，消除增量累加的舍入偏差 |
| 8 | CAS `1→2`，影响行数 0 → `409` |

```sql
-- 盘亏（关键：带 quantity >= loss 的原子条件，绝不允许扣成负数）
UPDATE inv_stock
   SET quantity = quantity - #{loss}, total_amount = total_amount - #{loss} * #{avgCost},
       version = version + 1, update_time = NOW()
 WHERE product_id = #{productId} AND version = #{version} AND quantity >= #{loss}

-- 盘盈
UPDATE inv_stock
   SET quantity = quantity + #{profit}, total_amount = total_amount + #{profit} * #{avgCost},
       version = version + 1, update_time = NOW()
 WHERE product_id = #{productId} AND version = #{version}

-- 最终校准（同事务内，以实盘数为准）
UPDATE inv_stock SET quantity = #{actualQty}, total_amount = #{total}, avg_cost = #{avg}
 WHERE product_id = #{productId} AND version = #{version}
```

> **盘盈盘亏都不重算均价**（§2.1.2）：因为数量与总值同比例变动，比值不变。这一条必须在答辩时说清，否则老师会问「盘盈的货按什么价入账」。

### 5.4 【#56】`POST /api/alerts/scan` — 库存预警扫描（手动触发，与定时任务同源）

| 步骤 | 内容 |
|---|---|
| 1 | AOP 校验 `alert:scan`（ADMIN / WAREHOUSE） |
| 2 | 一次联表查询取回所有「当前库存越界」的商品（SQL 见下） |
| 3 | 查一次已存在的**未处理**预警，构造去重 Set（key = `productId + ":" + alertType`） |
| 4 | 遍历结果，未命中去重 Set 的插入 `stock_alert_record`；`scanned` 计数遍历条数、`added` 计数实际插入条数 |
| 5 | 每条插入 **独立事务**（`REQUIRES_NEW`），单条失败 try-catch 后继续，不拖垮整批 |
| 6 | 返回 `{ scanned, added }`；结果写 `sys_operation_log`（module=「定时任务」） |

```sql
-- 越界扫描（min/max 为空或 0 的一侧不参与判断）
SELECT p.id AS product_id, p.product_name, p.unit,
       p.min_stock, p.max_stock,
       COALESCE(s.quantity, 0) AS quantity
  FROM base_product p
  LEFT JOIN inv_stock s ON s.product_id = p.id
 WHERE p.del_flag = 0 AND p.status = 1
   AND ( (p.min_stock IS NOT NULL AND COALESCE(s.quantity, 0) <  p.min_stock)
      OR (p.max_stock IS NOT NULL AND p.max_stock > 0
          AND COALESCE(s.quantity, 0) > p.max_stock) )
 ORDER BY p.id

-- 去重基线（只取未处理的，见 §7.3）
SELECT product_id, alert_type FROM stock_alert_record WHERE status = 0

-- 插入
INSERT INTO stock_alert_record
  (product_id, product_name, alert_type, current_quantity,
   min_stock, max_stock, diff_quantity, status, create_time)
VALUES (#{productId}, #{productName}, #{alertType}, #{quantity},
        #{minStock}, #{maxStock}, #{diffQuantity}, 0, NOW())
```

`diff_quantity` 口径：`LOW` → `min_stock − quantity`（缺口量，正数）；`HIGH` → `quantity − max_stock`（超出量，正数）。

### 5.5 【#59 / #60】`GET /api/reports/profit/*` — 利润报表聚合（仅 ADMIN，D10）

| 步骤 | 内容 |
|---|---|
| 1 | AOP 校验 `report:profit`，非 ADMIN → `403`（**利润报表对仓管与销售一律不可见**） |
| 2 | 参数校验：`startDate` / `endDate` 必填且 `start <= end`，跨度 ≤ 366 天 → 否则 `400` |
| 3 | 汇总与明细**共用同一段 WHERE 与同一个成本表达式**，只是 GROUP BY 不同，避免两处口径写歪 |
| 4 | 在 SQL 层完成聚合、排序与分页（MyBatis-Plus 分页插件 + 手写 XML），**不在 Java 内存里分组** |
| 5 | `grossProfitRate` 在 Java 侧计算并做除零防护：`salesAmount = 0` 时返回**数值 `0`**（不是 `null`、不是 `NaN`、不许异常逃逸） |
| 6 | `rank` 由后端按分页序号计算：`(pageNum − 1) × pageSize + idx + 1`，不用窗口函数（可移植性更好） |

**BR-RPT-01 ~ 05 逐条对应（与 SRS 规则编号一一对照）**

| 规则 | 口径 | 本文落地 |
|---|---|---|
| **BR-RPT-01** | 按 **`order_date`**（单据日期）过滤，而非 `create_time` | 全部报表 SQL 用 `o.order_date BETWEEN ? AND ?`——补录的上月单据计入上月 |
| **BR-RPT-02** | **只计 `status = 2`**（已审核）；草稿 / 待审核 / 已冲销一律不计 | `AND o.status = 2 AND o.del_flag = 0`，冲销意味着业务撤销，必须剔除，否则销售额与库存变动对不上 |
| **BR-RPT-03** | 除零返回**数值 0** | 见步骤 5 |
| **BR-RPT-04** | 成本**只读 `unit_cost` 快照**，禁止实时反推 | `SUM(quantity × unit_cost)`，`unit_cost` 来自 BR-OUT-05 双写 |
| **BR-RPT-05** | **行级过滤与列级脱敏必须在后端 Service / VO 层完成** | SALES 追加 `AND o.create_by = #{currentUserId}`；WAREHOUSE 金额字段 VO 置 `null`。严禁后端返回全量让前端隐藏 |

```sql
-- 汇总 #59
SELECT COUNT(DISTINCT o.id)          AS order_count,
       COUNT(DISTINCT i.product_id)  AS product_count,
       SUM(i.quantity)               AS quantity,
       SUM(i.amount)                 AS sales_amount,
       SUM(i.quantity * i.unit_cost) AS cost_amount
  FROM biz_order o
  JOIN biz_order_item i ON i.order_id = o.id
 WHERE o.order_type = 'OUTBOUND'
   AND o.status     = 2
   AND o.del_flag   = 0
   AND o.order_date BETWEEN #{start} AND #{end}

-- 明细 #60（groupBy = PRODUCT）
SELECT i.product_id AS group_key, p.product_name,
       SUM(i.quantity)               AS quantity,
       SUM(i.amount)                 AS sales_amount,
       SUM(i.quantity * i.unit_cost) AS cost_amount
  FROM biz_order o
  JOIN biz_order_item i ON i.order_id = o.id
  LEFT JOIN base_product p ON p.id = i.product_id
 WHERE <同上>
 GROUP BY i.product_id, p.product_name
 ORDER BY sales_amount DESC

-- 明细 #60（groupBy = MONTH）
SELECT DATE_FORMAT(o.order_date, '%Y-%m') AS group_key,
       SUM(i.quantity) AS quantity, SUM(i.amount) AS sales_amount,
       SUM(i.quantity * i.unit_cost) AS cost_amount
  FROM <同上> GROUP BY DATE_FORMAT(o.order_date, '%Y-%m') ORDER BY group_key
```

> **成本不反推**是这张报表的性能与正确性双重保证：`unit_cost` 是审核那一刻写入 `biz_order_item` 的快照（BR-OUT-05 双写），`SUM(quantity × unit_cost)` 一次扫完，**不需要 join `inv_stock`、不需要按时间重放流水**。这是 `site-spec.md` 风险表第 6 条的落地。

**SQL 注入防护（arch §7.6，本接口必须遵守）**

- `ORDER BY` / `GROUP BY` 字段走**白名单映射**：前端传 `sortBy=amount` → 后端映射为固定列名 `sales_amount`，**禁止 `${}` 拼接、禁止把前端字段名直接放进 `ORDER BY`**；不在白名单内的一律 `400`。
- 时间区间与分页参数全部用 `#{}` 预编译占位符。

**角色可见性（D10，行级与列级都在后端做）**

| 角色 | 可见范围 | 实现方式 |
|---|---|---|
| ADMIN | 全量 | `@RequirePermission("report:profit")` + 返回全字段 |
| WAREHOUSE | 销量报表只读、**隐藏金额列** | 报表 VO 中金额字段**置 `null`**（不是返回全量让前端隐藏） |
| SALES | **仅本人单据** | Service 层 SQL 追加 `AND o.create_by = #{currentUserId}` |

> **实现纪律**：行级过滤与列级脱敏**必须在后端 Service / VO 层完成**，前端只做展示分支。严禁「后端返回全量、前端负责隐藏」——那是把安全边界画在了浏览器里。

**决策 D20：趋势与 KPI 一律走参数/响应扩展，不新增接口（接口总数保持 69 不变，D44）**

| 诉求 | 实现方式 |
|---|---|
| **毛利趋势** | `GET /api/reports/profit/list?trendGroupBy=DAY\|MONTH`，**不是新接口**。⚠ **参数名是 `trendGroupBy`，不是 `groupBy`** —— #60 的 `groupBy` 已被**排名表分组维度**占用（取值 `PRODUCT` / `MONTH`），两者**语义正交**：`groupBy` 管「排名表按什么维度分组」，`trendGroupBy` 管「趋势按什么时间粒度」。复用同一参数会让「按商品排名 + 按天看趋势」这个组合无法表达，还会改变现有参数的取值域 |
| **不传时** | **不返回 `trend` 字段**，其余行为与现在**完全一致**（向后兼容） |
| **趋势序列缺失日期** | **后端补 0**（不是让前端补空点）。`trendGroupBy=DAY` 时按日期区间生成连续序列，无数据的日期补 `0`；`MONTH` 同理 |
| **销量报表 KPI（#57）** | 响应扩展 `summary` 汇总对象（销售总额 / 订单数 / 销售数量 / 毛利），**由后端单独写一个聚合查询** |
| **权限** | 利润相关**仅 ADMIN**，非 ADMIN → `403`；`trendGroupBy` 取值走白名单（`DAY` / `MONTH`），不在白名单 → `400` |

```sql
-- trendGroupBy = DAY（D20 新增）：按天聚合，缺失日期由后端补 0
SELECT DATE(o.order_date) AS group_key,
       SUM(i.quantity)               AS quantity,
       SUM(i.amount)                 AS sales_amount,
       SUM(i.quantity * i.unit_cost) AS cost_amount
  FROM biz_order o JOIN biz_order_item i ON i.order_id = o.id
 WHERE o.order_type = 'OUTBOUND' AND o.status = 2 AND o.del_flag = 0
   AND o.order_date BETWEEN #{start} AND #{end}
 GROUP BY DATE(o.order_date)
 ORDER BY group_key
```

> **与 §5.5 早先表述的差异（已作废）**：我此前对 fe-design 说过「缺失月份后端不补 0、前端补空点」，**该说法已被 D20 推翻**，现按上表由**后端补 0**。已同步 fe-design 更正。
> **为什么坚持不新增接口**：`site-spec.md` §5 已声明接口字段冻结，新增一个接口会让总数 69 → 70，与全文统计、SRS、前端 `api` 层对不上。增加**可选**参数 `trendGroupBy` 的成本远低于破冻结。

**最终裁决：维持 D20，不新增 `profit/trend` 端点（另一案已删除）**

| 裁决理由 | 说明 |
|---|---|
| **契约冻结比需求表述更硬** | `site-spec.md` §5 标题即「接口契约（唯一事实来源，共 **70** 个接口）」，`architecture-design.md` §5 与 `README.md` 均按 70 统计。破一次要同步改三处统计 + 版本号；而 SRS **不绑定具体 URL，只约束功能与口径**（BR-69-4），故 FR-69 的表述无需改动 |
| **前端改动只有一处** | 只需把调用换成 `profit/list?trendGroupBy=DAY`，鉴权 / 403 / 补 0 / 错误处理全部复用现成封装 |
| **新增端点的长期维护面更大** | 多一处鉴权配置、多一条 Knife4j 文档、多一组测试用例；而它与 `profit/list` 共用同一段 SQL，语义上本就是同一查询的两种投影 |

> **澄清一个关键误解**：前端最初反对的是**更早那版** `groupBy=MONTH`——只能返回 `2026-01` 这样的月粒度，近 30 天只有 1 个点，**确实画不出按天趋势图**。而 **D20 的 `trendGroupBy=DAY` 就是天粒度**，满足设计稿「按天统计毛利」，该质疑已被解决。

```java
// ReportService 内部，不新增 Controller 端点（最终实现形态）
if (params.getTrendGroupBy() != null) {                       // 不传则不返回 trend，向后兼容
    List<ProfitVO> daily = profitMapper.listGroupByDay(start, end);   // 与排名表共用同一段聚合 SQL
    result.setTrend(fillMissingDates(daily, start, end));             // 后端补 0（FR-69 要求，不能丢）
}
// @RequirePermission("report:profit") 沿用现有配置 —— 非 ADMIN 403；无新增鉴权点
```

**销量 KPI 的取数位置（与毛利趋势同思路，已定稿）**：走 **`#57 sales/summary` 响应扩展 `summary` 对象，不新增端点**。SRS **FR-70 已写明「由现有销量接口响应扩展提供，不新增端点」**，SRS **不绑定 URL**；D18 里「新增 `GET /api/reports/sales-summary`」的表述以本条为准作废。**接口总数仍守 69（D44）**。前端此前为两案做的 `getSalesKpi()` 适配器可保留——它只是把取值位置收口到一处，字段名一致则页面零改动，**不是"两案并行"**。

**⚠ #57 `sales/summary` 的 `summary` 必须由后端单独聚合，禁止前端拉明细自己算**

`ReportService` 里为 `summary` 单独写一个聚合查询。三条理由按硬度排序（**答辩被追问「为什么不在前端算」，用第 ① 条一击即中**）：

| # | 理由 | 说明 |
|---|---|---|
| **① 分页（最硬，且不依赖任何权限假设）** | 前端只拿得到**当前一页**的明细，在其上累加**必然偏小**。这是纯数学问题，与权限、角色、过滤条件全都无关 |
| **② 列级过滤** | WAREHOUSE 的金额列本就是 `null`，**根本无数据可算** |
| **③ 行级过滤与越权** | 把全量下发到浏览器再筛，等于泄露——安全边界画在了浏览器里 |

> ⚠️ **一条已被撤回、切勿引用的错误理由**：「SALES 的明细是『仅本人』子集，前端在其上累加会算错」——**这条不成立**。若后端行级过滤正确，子集本身是对的，在其上累加反而是对的（只是口径不同）。请勿用它论证。

**BR-70-3：`summary.grossProfit` 的角色可见性（SRS 发现的 D20 越权漏洞，必守）**

| 字段 | ADMIN | WAREHOUSE | SALES |
|---|---|---|---|
| `summary.grossProfit` | 数值 | **`null`** | **`null`** |
| 其余 `summary` 字段 | 数值 | 金额列 `null` | 仅本人口径 |

> **不得返回 `0` 占位**——前端会渲染出「毛利 ¥0.00」，**同样是泄露，且比 `null` 更难发现**。请在 `SalesSummaryVO` 的组装处按角色分支置 `null`，**不要图省事用 `BigDecimal.ZERO` 兜底**——这一处最容易被「加个默认值」的习惯带偏。
> 原因：销量报表对 SALES 与 WAREHOUSE **都可见**，若 `summary` 无条件返回毛利，这两个角色读接口就能拿到经营数据，构成对 **D10** 的越权。

**后端对称纪律：角色隔离字段一律 `null`，禁止任何形式的"善意兜底"**

前端已在 `utils/format.ts` 写死 `money(null) = '—'`，且**前端代码里禁止写 `?? 0`**；但这套降级**只在后端确实返回 `null` 时才生效**。若后端顺手把 `null` 填成 `0`，前端拿到的就不是 `null`，`—` 根本不会触发，页面照样渲染「毛利 ¥0.00」——**我们花了两轮才堵住的 D10 越权会被另一端的"善意兜底"悄悄抵消**。

| 纪律 | 要求 |
|---|---|
| 覆盖范围 | 采购单价、`avgCost`、`unitCost`、成本额、`totalAmount`、`grossProfit`——**所有按角色隔离的字段** |
| 返回值 | 无权限角色一律 **`null`**。**禁止** `BigDecimal.ZERO` / `0` / 空串 `""` 兜底 |
| 实现方式 | VO 层做列级过滤时**直接不填充**该字段（序列化即 `null`），**而不是填 `0` 再指望前端隐藏** |
| 注释要求 | 在该分支处写一行注释说明「前端 `money(null) = —` 的降级依赖后端给的是 `null`」，避免后人"顺手补默认值" |

> **这类问题必须两头堵**：前端禁 `?? 0` + 后端禁 `ZERO` 兜底，缺任何一边都会被另一边的兜底抵消。后端这一侧的责任更大——因为 `0` 一旦写进响应，前端无论怎么格式化都救不回来。

**BR-STK-03：同视图共存时 `unitCost` 不得提前四舍五入（后端侧的唯一要求）**

同一视图**同时**出现 `unitCost` 与 `costAmount` 时，老师会现场算「数量 × 单位成本 = 成本金额」。因此：

- 后端**不需要改存储**（`unit_cost` 本就是 `decimal(12,4)`）；
- **但严禁在 VO 层把 `unitCost` 提前 `setScale(2)` 再下发**——一旦截成 2 位，前端再怎么格式化都救不回来，现场必然对不上账；
- VO **原样透传 4 位**，展示位数由前端按场景决定（单独出现 2 位、与 `costAmount` 同视图 4 位）。

---

## 六、事务边界与异常处理

### 6.1 必须加 `@Transactional` 的方法

| 方法 | 隔离级别 | 传播行为 | 超时 | 理由 |
|---|---|---|---|---|
| `InboundOrderServiceImpl.audit` | `READ_COMMITTED` | `REQUIRED` | 10s | 单据状态 + N 条流水 + N 行库存必须原子 |
| `OutboundOrderServiceImpl.audit` | `READ_COMMITTED` | `REQUIRED` | 10s | 同上，且乐观锁重试需 RC 才能重读到新 version |
| `StocktakeOrderServiceImpl.audit` | `READ_COMMITTED` | `REQUIRED` | 10s | 同上 |
| `*.reverse`（入库/出库） | `READ_COMMITTED` | `REQUIRED` | 10s | 同上 + 反向流水等量性 |
| `InventoryServiceImpl#applyInbound / applyOutbound / applyStocktake / applyReverse` | `READ_COMMITTED` | `REQUIRED`（**并入外层**） | — | 这些方法是被 audit / reverse 调用的，必须共用同一个事务，绝不独立提交 |
| `Inbound/OutboundOrderServiceImpl.create` / `update` | 默认 | `REQUIRED` | 10s | 主子表：先删明细再插明细，中断会留下半张单 |
| `StocktakeOrderServiceImpl.create` | 默认 | `REQUIRED` | 10s | 一次性插入 N 条明细并快照 `book_quantity` |
| `*.submit` | 默认 | `REQUIRED` | — | 状态 CAS 需原子 |
| `ProductServiceImpl.create` | 默认 | `REQUIRED` | — | `base_product` + `inv_stock` 双写，库存行不能漏 |
| `RoleServiceImpl.updatePermissions` | 默认 | `REQUIRED` | — | 先删后插，中断会清空权限 |
| `AlertServiceImpl.handle` | 默认 | `REQUIRED` | — | `status 0→1` CAS，重复处理须 `409` |

**一律写 `rollbackFor = Exception.class`**——默认的 `RuntimeException` 回滚规则不够明确，且实现者容易误以为受检异常不回滚。

### 6.2 不需要事务的方法

查询类（`page` / `detail` / `tree` / `select`）、登录、登出、改密、工作台汇总、报表查询、日志查询。理由：单条读或单表写，加事务只会拉长锁持有时间。

### 6.3 **不能**放进主事务的操作（关键，容易踩坑）

| 操作 | 处理方式 | 原因 |
|---|---|---|
| **写 `sys_operation_log`** | `@Log` 切面 → `Propagation.REQUIRES_NEW` 独立提交 | 若并入主事务，**审计失败（如审核失败）的日志会随回滚一起消失**，而失败恰恰是最该留痕的；反过来日志写入异常也不能让业务失败 |
| **预警扫描的单条插入** | 每条 `REQUIRES_NEW`（或 try-catch 逐条兜底） | 一个商品插入失败不应让整批扫描回滚 |
| **Excel 导出 / 大批量循环** | 不加事务 | 耗时长，会撑爆 `timeout` 并长期持有行锁 |
| **任何远程调用 / 文件 IO** | 移到事务外 | 网络抖动会把事务拖到超时 |
| **重试期间的 `sleep`** | 控制在 150ms 内 | 事务内 sleep 会持有行锁，累计太久会拖垮并发 |

### 6.4 自调用陷阱（编码检查项）

Spring 的 `@Transactional` 基于 AOP 代理，**同类内部 `this.xxx()` 调用不会经过代理，事务不生效**。

- ✅ 正确：`OutboundOrderServiceImpl.audit()` → 注入 `InventoryService` Bean → `inventoryService.applyOutbound(...)`（跨 Bean，代理生效，共用外层事务）
- ❌ 错误：把 `applyOutbound` 写成 `OutboundOrderServiceImpl` 的 private 方法并 `this.applyOutbound(...)`

这也是 §4.2 把库存操作单独抽成 `InventoryService` 的**结构性理由**，不只是为了代码好看。同理 `@Log` 与 `@RequirePermission` 也依赖代理，**同类自调用同样失效**。

### 6.5 异常分类与回滚规则

| 异常 | 抛出位置 | HTTP/code | 是否回滚 | 说明 |
|---|---|---|---|---|
| `MethodArgumentNotValidException` | `@Valid` | `400` | 否（未进事务） | message 取首个字段错误描述 |
| `JwtException` / 无 token | `JwtInterceptor` | `401` | 否 | 前端清 token 跳登录 |
| `AccessDeniedException` | `PermissionAspect` | `403` | 否 | 「你没有该操作权限」 |
| `BizException(404)` | Service | `404` | **是** | 资源不存在或已删除 |
| `BizException(409)` | Service | `409` | **是** ⚠️ | 状态不允许 / 库存不足 / 乐观锁耗尽 / 编码重复 / 存在关联数据。**业务失败必须回滚已扣的库存**，这是最容易写错的一条 |
| `DuplicateKeyException` | Mapper | `409` | 是 | 转为人话「该编码已存在」 |
| 其他 `Exception` | 任意 | `500` | 是 | 「系统繁忙，请稍后再试」 |

**三条铁律**

1. **禁止 catch 住 `BizException` 后返回错误码而不抛出**。那样事务会正常提交，库存已经扣了却告诉用户失败了——这是最严重的数据事故。
2. `GlobalExceptionHandler` 只做「异常 → `Result`」的翻译，**不吞异常、不改业务语义**。
3. 敏感信息不落库：`params` 对 `password` / `oldPassword` / `newPassword` 替换为 `******`；`error_msg` 只存前 500 字符摘要，不存完整堆栈（堆栈含 SQL 与包名，属信息泄露）。

---

## 七、定时任务设计：库存预警扫描

### 7.1 执行周期与触发方式

```java
@EnableScheduling            // config/ScheduleConfig.java
@Component
public class StockAlertJob {
    @Scheduled(cron = "0 0 9 * * ?")     // 每天 09:00
    public void scan() { alertService.scanStockAlert(); }
}
```

| 项 | 设计 |
|---|---|
| 周期 | 每天 09:00 自动扫描一次（`cron = "0 0 9 * * ?"`，对齐 `site-spec.md` §6.4） |
| 手动触发 | `POST /api/alerts/scan`（权限 `alert:scan`，ADMIN / WAREHOUSE）——**答辩现场用它立刻造出预警数据**，避免干等定时任务 |
| 两者关系 | 定时任务与手动接口**调用同一个 `AlertService.scanStockAlert()`**，逻辑只有一份，不存在两套实现走偏 |
| 幂等 | 重复触发不产生重复预警（去重键保证），第二次调用返回 `added = 0` |

### 7.2 扫描逻辑

```
scanStockAlert():
    list = SELECT 越界商品（见 §5.4 第一条 SQL）       // base_product JOIN inv_stock
    existed = SELECT product_id, alert_type FROM stock_alert_record WHERE status = 0
    keySet = existed 转 Set("productId:alertType")
    scanned = list.size(); added = 0
    for (p in list):
        alertType = (p.quantity < p.min_stock) ? 'LOW' : 'HIGH'
        if (keySet.contains(p.productId + ":" + alertType)) continue        // 去重：已有未处理预警
        diff = ('LOW') ? (p.min_stock - p.quantity) : (p.quantity - p.max_stock)
        try:
            INSERT stock_alert_record (快照 min/max 与当前库存，status=0)   // REQUIRES_NEW 单条提交
            added++
        catch (Exception e):
            log.warn("商品 {} 预警写入失败：{}", p.productId, e.getMessage())   // 单条失败不影响整批
    写 sys_operation_log（module=「定时任务」，operation=「扫描库存预警：扫描 N 个商品，新增 M 条」）
    return { scanned, added }
```

### 7.3 去重策略

| 规则 | 内容 |
|---|---|
| **去重键** | `product_id + alert_type`，且**只在 `status = 0`（未处理）范围内去重**——严格对齐 `site-spec.md` §6.4「同一商品若已存在『未处理』的同类型预警 → 跳过（防止每天刷同一条）」 |
| **内存 Set 而非逐条 EXISTS** | 一次查回所有未处理预警构造 Set，避免 N 次子查询；预警表量级在千行以内，内存完全够用 |
| **LOW 与 HIGH 分别计数** | 同一商品理论上不可能同时低于下限且高于上限（`min_stock < max_stock`），但两者作为独立类型各自去重，逻辑更稳 |
| **已处理后再次越界的行为** | 已处理的预警（`status=1`）**不参与去重**，因此若库存仍未回到安全区间，次日会再生成一条新预警。这是**有意为之**（持续提醒），而非 bug；若希望「处理过就不再提醒」，把去重条件放宽为「不论状态」即可，但那样补货失败后将永远不再提醒，故不采用。此边界在答辩时主动说明。 |
| **兜底** | 数据库层可加 `uk(product_id, alert_type, status)` 或在 `product_id + alert_type` 上建普通索引加速去重查询 |

### 7.4 边界与失败处理

- **单实例部署**：本项目不引 Redis、不做分布式调度，因此不需要分布式锁。若将来多实例部署，需改用 Quartz 或加数据库锁表，否则会重复扫描（属已知边界，写在答辩 PPT「后续规划」里）。
- **任务执行留痕**：结果写入 `sys_operation_log`（`module=「定时任务」`），在系统里能查到，而不是只在控制台。
- **异常处理**：单商品插入失败只记 warn 并继续；整体异常由 `try-catch` 兜住，**不允许异常冒泡导致调度线程终止**（Spring 的 `@Scheduled` 单线程下，一次未捕获异常会让后续调度全部停摆）。

---

## 八、与测试用例的对应（8 个必须重点验证的点）

> 这 8 条是「技术深度」的验收清单，建议每条都留一张截图进答辩 PPT，尤其是第 1 条。

| # | 验证点 | 操作方式 | 期望结果 | 关联章节 |
|---|---|---|---|---|
| **1** | **并发两次出库不出现负库存** | 库存设为 100，用 10 个线程同时调 `POST /api/outbound-orders/{id}/audit`（同一张需出库 80 的单） | **恰好 1 个成功**，其余 9 个返回 `409` 且 message 点名商品；`inv_stock.quantity = 20` 且**不为负**；`inv_transaction` 只多 1 条 `OUTBOUND` 流水 | §2.2.4 / §5.2 |
| **2** | **重复点击审核不重复过账** | 同一张待审单据**连续两次**调审核接口（模拟双击、前端防抖失效） | 第一次 `code=0`；第二次 `409`「单据状态已变更，请勿重复审核」；库存只变动一次；流水条数 = 明细商品种类数 | §3.3 / §5.1 |
| **3** | **移动加权平均算例核对（D12 + BR-STK-01）**（**算法算例口径**，演示脚本见下方补充 15） | 入库 100 @10.00 → 入库 50 @12.00 | `quantity = 150`、`avg_cost = **10.6667**`（展示 2 位即 **10.67**）、`total_amount = **1600.0050**`，且 `150 × 10.6667 = 1600.0050` **恒等**；再出库 85 → 结转成本 `906.6695`，剩余 65、总值 `693.3355`，恒等仍成立。**不要校验总值 vs Σ流水金额** | §2.1.8 |
| **4** | **盘点过账纠平** | 建盘点单（账面 100）→ 填实盘 98 → 审核通过 | `inv_stock.quantity == 98`；生成 1 条 `STOCKTAKE_LOSS` 流水（`quantity = -2`，`unit_cost` = 当时均价）；`diff_quantity = 0` 的行**不生成流水**；盘亏为负时不得把库存扣成负数 | §1.4 / §5.3 |
| **5** | **冲销逆运算回退（D13 + BR-RV-08 + 等量性）** | 商品已有 50 @10.0000（qty 50、total 500.0000）→ 入库 100 @12.00（qty 150、avg 11.3333、total 1699.9950）→ 冲销该入库单 | 回到 `quantity = 50`（**逆运算值**，`150 − 100`；与快照 `before_quantity = 50` 差值 0，在容差内）、`avg_cost = 9.9999`、`total_amount = 499.9950`（派生）；`REVERSE` 流水条数 **等于** 原单据流水条数；单据 `status = 3` 且再操作一律 `409`；操作日志含「快照值 / 逆运算值 / 差值」 | §2.1.6 / §3.4 |
| **6** | **余额恒等式（BR-STK-01）** | 全流程跑完后，对每个商品跑一致性自检 | ① `Σ inv_transaction.quantity == inv_stock.quantity`（**严格相等，零容差**）；② `total_amount == quantity × avg_cost`（**严格相等，零容差**，派生写入保证）。③ **不校验** `total_amount == Σ inv_transaction.amount`——移动加权平均下两者数学上不等价，属算法固有特性，**误报之源，已移出自检清单** | §0.1 / §2.1.5 |
| **7** | **流水连续性（D34：演示第 13 步看的就是这条链）** | 同一商品按 `create_time, id` 排序遍历 `inv_transaction` | 相邻两条：前一条 `after_quantity` **严格等于** 后一条 `before_quantity`，无断档。**演示两幕冲销都演完后应为 5 条、连续性 `0 → 100 → 200 → 198 → 13 → 198`** | §0.1 / §1.2 |
| **8** | **越权与可见性隔离** | ① SALES 调 `POST /api/outbound-orders/{id}/audit`；② WAREHOUSE 调 `GET /api/reports/profit/summary`；③ SALES 查出库列表 | ① `403`；② `403`；③ `costAmount` 与 `grossProfit` 为 `null`，其余字段正常 | §3.2 / D10 |

**补充验证（有余力就做）**

| # | 验证点 | 期望结果 |
|---|---|---|
| 9 | **预警去重**：连点两次 `POST /api/alerts/scan` | 第二次 `added = 0`，`stock_alert_record` 不新增 |
| 10 | **驳回必填意见**：`pass=false` 且不传 `remark` | `400`「驳回意见不能为空」，单据状态仍为 `1` |
| 11 | **停售商品不可开单** | 商品 `status=0` 时单据保存返回 `409` |
| 11b | **D20 趋势取数**：`GET /api/reports/profit/list?trendGroupBy=DAY&startDate=...&endDate=...`（区间跨无数据日期） | 不新增接口，接口总数仍 **69**（D44）；返回的 `trend` 序列**缺失日期由后端补 0**（前端不补空点）；**不传 `trendGroupBy` 则不返回 `trend`**；传 `WEEK` 等非法值 → `400`；非 ADMIN → `403` |
| 11e | **D20 汇总口径（= AC-3.12.15）**：分别用 ADMIN 与 SALES 调 `GET /api/reports/sales/summary` 对比 `summary.销售总额` | 该值必须由**后端单独聚合查询**得出。若实现成「明细列表在 Java 里累加」，SALES 会因为 `AND o.create_by = ?` 行级过滤而只累加到本人业绩，与 ADMIN 的结果不一致——**此用例专门用于抓这个 bug**。**两角色拿到的总额必须不同**；若相同 → **行级过滤没生效**（结果看起来完全合理，换个号点一下就露，是最难堪的一类 bug） |
| 11c | **D21 单价可为 0**：明细 `unitPrice = 0` 保存单据；`unitPrice = -1` 保存单据 | `0` → `code=0`（赠品，均价被摊薄下降）；`-1` → `400`（`>= 0` 而非 `> 0`） |
| 11d | **AC-3.7.16（D22 状态文案）**：查三类单据列表看 `statusLabel` | `status=2` 的 `statusLabel` 必须是**「已完成」**，**不得出现「已审核」**；响应中**不含任何色值字段**（色值由前端按 D7 色值总表本地映射）；前端优先渲染该字段，取不到回落本地映射 |
| 11f | **AC-3.11.8（D19 盘点权限分工）**：用**仓管**账号建盘点单 → 录实盘数 → 提交 → **同一账号**点「确认调整」；再换**管理员**点 | 仓管：**按钮不渲染**，直调接口 → **`403`**；管理员：正常过账 `code=0`。**建单/录数/提交** 仓管可，`stocktake:audit` 只配 ADMIN |
| 11g | **AC-3.7.15（D21 单价可为 0）**：① `unitPrice = 0` 保存并审核；② `unitPrice = -1` 保存；③ `quantity = 0` 保存 | ① `code=0`（0 元赠品，均价被摊薄下降）；② `400` 且 message 为**「单价不能为负数」**——**不得写成「单价必须大于 0」**，后者会把合法的 0 元赠品挡掉；③ 仍须被拒（`quantity` 是 `> 0`） |
| 12 | **AC-3.7.13（必测，BR-RV-08 反例）**：入库 100（0→100）→ 出库 30（100→70）→ 冲销那张**入库单** | 返回 `409`；**库存仍为 70，绝不能变成 0**；无新增 `REVERSE` 流水；原单状态仍为「已完成」；`sys_operation_log` 多一条 `success=0` 记录。**这条专门验证「quantity 没有被直接赋成 `before_quantity` 快照」** |
| 12b | **AC-3.7.14（必测，正向；与 12 成对）**：新商品建档后入库 100 @**18.00**（按 D24 统一；该流水 `before_quantity = 0`，**正是除零陷阱分支**）→ **立即**冲销 | **`code=0`，不得 409**；库存回退为 `0`；`avg_cost` 与 `total_amount` 归 `0`（BR-RV-02「回退后数量 ≤ 0 则置 0」）；新增 **1 条** `REVERSE` 流水；原单状态「已冲销」；日志 `success=1` 且记录 `Q_A` / `Q_B` / 差值。**这条专门防止把容差实现成「逐位相等」而误杀每笔正常冲销** |
| 13 | **盘盈不改均价（D13）**：qty 10、avg 20.0000 时盘点实盘 15 → 过账 | `quantity = 15`、`avg_cost` **仍为 20.0000**（不重算）、`total_amount = 300.00`；生成 1 条 `STOCKTAKE_PROFIT` 流水 |
| 14 | **精度不被截断（D12）**：入库 33 @7.77 后查库 | `avg_cost` 落库为 `7.7700` 且保留 4 位；结转时 `33 × 7.7700` 用 4 位参与运算，不得先截成 7.77 再乘 |
| 15 | **D24 + D25 演示链路（演示脚本预演，必做）**：按 §2.1.8 算例 B 完整跑一遍——入库 100 @18.00 → 再入库 100 @20.00 → 盘点实盘 198 → 出库 **185 @26.00** → 预警扫描 → 利润报表 → 再开一张出库 **50** → 冲销两幕 | 均价 **`19.0000`**（不得出现 `19.0001` / `18.9999`）；数量链 `100 → 200 → 198 → **13**`；`total_amount = 247.0000` 且 `13 × 19.0000` **严格相等**；预警 `alert_type='LOW'`、`diff_quantity = **7**`；利润 `salesAmount **4810.00**` / `costAmount **3515.00**` / `grossProfit **1295.00**` / 毛利率 **26.92%**；出库 50 → **`409`**「当前账面库存 13 箱，本次出库 50 箱，缺口 37 箱」，单据停在待审核、**无流水**；冲销入库单 → **`409`**（BR-RV-03，库存仍 13、无 `REVERSE`）；冲销出库单 → **成功**，`Q = 198`、`C = 19.0000`、`T = 3762.00`。**这条是答辩前必须自己先跑通的一条** |
| 18 | **AC-3.8.10（D29：草稿不校验库存）**：库存 13 时，新建出库单录 **50 箱** → 保存草稿 → 提交审核 | **保存 `code=0`、提交 `code=0`**（前端**不得**禁用按钮、不得弹窗拦截）；**只在点审核时**返回 `409`「当前账面库存 13 箱，本次出库 50 箱，缺口 37 箱」；单据状态停在 `1`（待审核）、**无 `OUTBOUND` 流水** |
| 19 | **AC-3.8.11（D29 + D32：前后端文案逐字一致 + 前端不预判不自算）**：把后端 `409` 的 `message` 与页面提示逐字比对；并检查页面是否只显示只读的「可用 N 箱」 | 页面文案与后端 `message` **逐字相同**；**X / Y / Z 三项全部来自后端**，前端**没有** `Z = Y − X` 的减法、没有模板拼接；页面**没有**任何"先查库存再禁用审核按钮"的逻辑；明细行**不出现**标红阻断或保存时弹窗 |
| 20 | **AC-3.9.10（D33 整单校验，不新增 VO 字段）**：查一张已审核出库单，取单据头 `costAmount` 与明细 `items[]` 的 `quantity` / `unitCost` | `Σ(quantity × unitCost)` 四舍五入 2 位 **===** 单据头 `costAmount`（演示单商品场景退化为 `185 × 19.0000 = 3515.00` 可现场心算）。**`OutboundItemVO` 中不存在 `costAmount` 字段**——若响应里多出这个字段，说明有人为了让"按行验收好看"擅自加了 VO 字段，属契约突破 |
| 21 | **BR-51-6 / D35 + D31（流水操作人 = 审核人）**：① 用 `sale` 制单、`store` 审核一张出库单，查 `inv_transaction.create_by`；② 用 `sale` 筛库存流水；③ 跑 **AC-3.9.14**：`WHERE t.create_by = o.create_by` | ① `create_by` 必须是 **`store`（审核人）**，**不得是 `sale`（制单人）**；② 用 `sale` 筛**恒为 0 条**——这是**正确行为**，不是 bug；③ **命中行数必须为 0**。⚠ **只验库存数字验不出这条**——库存、金额、流水连续性全部正常，**错的只有人**。冲销的 `REVERSE` 流水同样记执行冲销的人（`admin`），不是原单审核人 |
| 16 | **AC-3.12.12（BR-70-3 后端侧）**：用 **SALES** 与 **WAREHOUSE** 分别调销量 KPI 接口，抓响应原文看 `summary.grossProfit` | 必须是 **`null`**（JSON 里是 `"grossProfit": null`），**绝不能是 `0` / `"0.00"` / `""`**。若是 `0`，说明后端某处用了 `BigDecimal.ZERO` 兜底——前端 `money(null) = —` 的降级会失效，页面渲染出「毛利 ¥0.00」，**D10 越权等于没堵**。这条要**看原始 JSON**，不能只看页面 |
| 17 | **BR-STK-03 / BR-STK-04（VO 不提前截断 + 整单校验）**：查一张已审核出库单，取明细 `items[]` 的 `quantity` / `unitCost` 与单据头 `costAmount`（**按整单求和，不是按行**） | ① `unitCost` 下发 **4 位**（如 `19.0000`），**不得**在 VO 层 `setScale(2)` 后下发（2 位一旦截掉前端救不回来）；② **`Σ(quantity × unitCost)` 舍入 2 位 === 单据头 `costAmount`**（D33 整单校验；演示单商品场景退化为 `185 × 19.0000 = 3515.00`）。⚠ **明细行的 `amount` 是销售金额 `unitPrice × quantity`，与成本不是同一条等式，不要拿它做成本校验** |

---

## 九、待裁决清单

### 9.1 已由 D11 / D12 / D13 消解（原清单作废）

| 原问题 | 决策 | 本文落地位置 |
|---|---|---|
| `biz_order_item` 是否加 `del_flag` | **D11**：只加 `create_time`，不加 `del_flag`；明细随单据整体删除 | §五 三条纪律第 1 条、全部明细 SQL |
| 成本字段精度与尾差 | **D12**：`avg_cost` / `unit_cost` 改 `decimal(12,4)`，展示层再取 2 位 | §0.1 第 4 条、§2.1.1、§2.1.5 |
| 盘盈是否走成本重算 | **D13**：不走。只有「入库过账」与「入库冲销」改 `avg_cost` | §0.1 第 3 条、§2.1.2、§1.4 说明⑤ |

### 9.2 已闭环（原清单撤回）

| 原问题 | 裁决 | 结果 |
|---|---|---|
| `inv_transaction` 是否补 `before_amount` / `after_amount` | **方案 C（总额派生）**，主理人 D17 确认 | **不加字段**。`total_amount` 派生写入 `quantity × avg_cost`，压根不取金额快照，字段冻结未被突破 |
| arch §6.4.3「`quantity` ← `before_quantity` 快照」与 SRS BR-RV-08 冲突 | **D17 采纳 BR-RV-08** | 快照**只作 BR-RV-07 的 `Q_A` 比对基准，绝不赋值**；写入值一律取逆运算 `Q_B` |
| BR-RV-07 判定公式（比单价 → 除零） | arch v1.5 定稿**改为比数量** | 判定阶段**全程无除法**，冲销首笔入库不再崩溃 |
| 库存列表 `avg_cost` 展示位数 | **BR-STK-02**：4 位（D12 唯一登记例外） | 列头标注「均价（加权成本，4 位小数）」，验收 AC-3.9.9 |

### 9.3 已闭环

| 原问题 | 裁决 | 结果 |
|---|---|---|
| 利润趋势图是否新增接口 | **D20**：不新增，走参数/响应扩展 | 毛利趋势 = `profit/list?trendGroupBy=DAY\|MONTH`（**可选**参数，不传则不返回 `trend`、行为不变）；趋势缺失日期**后端补 0**；#57 `sales/summary` 响应扩展 `summary`，**由后端单独聚合查询**。**接口总数保持 69 不变（D44）** |
| 演示数字口径不统一（`10.00 / 12.00` vs `18.00 / 20.00`；演示售价两版并存） | **D24 + D25**：演示脚本统一 `18.00 / 20.00 / 26.00 / 阈值 20`，**算法算例不受限** | §2.1.8 算例 B 为唯一演示口径（`100@18 → 100@20 → 均价 19.0000` → 盘亏 2 → 出库 185 @26.00 → 余 13、缺口 7 → 利润 4810 / 3515 / 1295 / 26.92%）；§2.1.8 算例 A 与 §2.1.6 验算 ①②③④ **保留任意组合**（验算② 的 `7.9999` 必须非整除以演示精度级联；**验算④ 是纯算法验算、非演示路径**，演示实际路径为 ⑤ / ⑤′）；§八 补充 15 为该链路的预演用例。**`28.00` 已作废**（D36 **点名保留**在作废声明里；白名单制：仅允许出现在说明文字中，**用例数据 / 期望值 / 演示脚本 / 算例中出现即为违反**） |

### 9.4 尚无固定结论（不阻塞开发）

| # | 事项 | 本文现状 |
|---|---|---|
| 1 | `statusLabel` 需由 srs-doc / 契约方回写进 `InboundVO` / `OutboundVO` / `StocktakeVO` 字段表（fe-design 登记为 A18） | **D22** 已确定后端下发该字段，本文 §4.3 已列入。前端有本地回落，回写前不会白屏 |
| 2 | ~~D20（复用）与 D18 / FR-69（新增 `profit-trend`）冲突~~ | **已裁决：维持 D20，不新增端点**（§5.5）。`fillMissingDates` 保留并挂进 `profit/list` 的 `trend` 分支内部。**接口总数守 69（D44）** |

---

## 结尾三行

- **实现中的关键取舍**：① 成本核算采用**教科书移动加权公式 + 总额派生**（BR-STK-01：`total_amount = quantity × avg_cost`，`decimal(14,4)`），代价是**明确放弃**「总值 = 流水金额累加」这一直觉校验（它在移动加权平均下数学上不成立，校验它只会产生误报），收益是「库存总值 = 数量 × 加权成本」**恒等成立**且页面可心算核对；② 冲销按 **BR-RV-08 用逆运算写入（`quantity` / `avg_cost`）+ 派生总额，`before_quantity` 快照仅用于 BR-RV-07 比对**，代价是三个字段来源各不相同、实现要分清楚，收益是**不会抹掉中间出库、不会绕过负库存闸门**；容差取 `0.0001 × 回退数量 + 0.01` 而非「逐位相等」，代价是要多维护一个常量，收益是**不会误杀每一笔正常冲销**；③ 防超卖选择 **CAS 条件更新 + version 乐观锁重试**而非 `SELECT ... FOR UPDATE` 悲观锁，代价是高并发下需要重试（3 次足够）、必须把隔离级别显式降为 `READ_COMMITTED` 才能让重试读到新 version，收益是无锁等待、**可用 10 线程测试当场验证**；④ 操作日志与预警扫描的单条写入刻意**移出主事务**（`REQUIRES_NEW`），代价是多一次提交，收益是审计留痕不随业务回滚一起消失。

- **未做安全项及原因**：① **不做登录验证码与登录失败锁定**——局域网单机部署、演示需要频繁切号，且 `site-spec.md` §十 将其列为 P2；② **不做接口级限流**——同样因内部系统 + 单实例，若上线公网需补（可用拦截器 + 本地计数器）；③ **不做字段级加密与审计级别权限（数据行级权限）**——本项目行级隔离只做到「SALES 只看本人单据」这一条，更细的需引入数据权限框架，`site-spec.md` 未要求；④ **不做 HTTPS 与传输加密**——本地部署，证书配置需用户自行完成；⑤ **错误堆栈不落库**（只存 500 字符摘要）与**敏感字段脱敏**（password → `******`）**已做**，这是底线项不是可选项。

- **需要用户去平台操作的步骤清单**：① 本机安装 **JDK 17** 并 `java -version` 确认（若为 JDK 8 须整体降级 Spring Boot 2.7.18，依赖版本全变，不能中途改）；② 本机安装并启动 **MySQL 8.0**，用 `utf8mb4` / `utf8mb4_general_ci` 建库 `easy_stock`；③ 在 `application.yml` 中填入**自己的数据库连接与 JWT 密钥**（密钥走环境变量或本地配置，**不得提交到 Git、不得硬编码进代码**，本文只给变量名不写值）；④ 按 `database-design.md` §六 的建表顺序执行 DDL（先权限域后档案域，避免外键报错），**只建表不插业务数据**（决策 D9）；⑤ 首次启动后用页面自行录入 3 个角色、1 个管理员账号与全部业务数据——**后端不预置任何业务数据**，演示按 `content-plan.md` 第六章的手工路线走。
