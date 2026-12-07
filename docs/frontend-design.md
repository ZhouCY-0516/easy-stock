# 存易通 EasyStock · 前端实现设计书（frontend-design.md）

> 交付对象：前端开发（Vue 3 + TypeScript）、联调、答辩准备
> 版本 v1.0 ｜ 状态：待评审 ｜ 作者：frontend-engineer（秦一页）
>
> **文档边界**：本文档**不产生任何代码文件**，只定义「怎么落地」——工程约定、目录、路由、布局、状态、API、组件、15 页逐个设计、开发顺序与自检。所有 CSS 数值与所有接口字段名都可追溯到上游文档，本文档不自造。

---

## 0. 阅读前必读：优先级、前提与冲突

### 0.1 上游优先级（冲突时自上而下取信）

| 序 | 文档 | 管什么 | 何时服从它 |
|:--:|---|---|---|
| 1 | `decisions-g1.md`（D1–D10） | 系统名、四态状态机、TS、页面数、RBAC 隔离口径 | 一切决策冲突 |
| 2 | `site-spec.md` **§5 接口契约** | 字段名、类型、必填、错误码 | **唯一事实来源**，本文档所有字段名全部照抄 §5 |
| 3 | `site-spec.md` §2 权限矩阵 / §3 页面清单 / §6 选型 | 角色能做什么、有哪些页 | 角色按钮与路由放行 |
| 4 | `design-spec.md` | 色值、间距、圆角、字号、控件规格、断点 | 一切视觉数值 |
| 5 | `content-plan.md` | 文案、按钮动词、术语 24 条、空态 | 一切中文文案 |

### 0.2 我在设计中发现的 8 处冲突（正文已按下述口径落地，需主理人回写确认）

| # | 冲突 | 我的处理（本文档采用的口径） | 依据 |
|:--:|---|---|---|
| C1 | **单据状态机**：`content-plan` §3.1 五态（含「已审核 → 仓管执行确认入库 → 已完成」，库存到「已完成」才变） vs `site-spec` §4.6 四态（status=2 审核通过**即时**变动库存） | ✅ **主理人已裁决：按四态**（见下文 C1 结论）：`0 草稿 / 1 待审核 / 2 已完成 / 3 已冲销`，审核通过即库存变动；**不设**「确认入库 / 确认出库」独立按钮与中间态 | site-spec §5.9/§5.10 明确 `pass=true → 1→2 并加/扣库存`；D7 明确「审核通过即库存变动生效」 |
| C2 | **「确认入库 / 确认出库」按钮动词**：`content-plan` §2.2 与 P6/P8 大量使用该文案 | 降级为**审核通过弹窗内的口径说明文案**，不作为独立按钮存在 | 同 C1 |
| C3 | **导出 Excel**：`site-spec` §2.2 定为 **P2 明确不做**，而 `content-plan` 演示脚本第 14 步要用 | ✅ **主理人已裁决：不写**。本期零导出按钮、零 `utils/download.ts` 实现；演示脚本第 14 步相应删除。已在 §12/§14.3-A11 标注为「P2 已知缺口」 | 符合 G1 范围分层（P2 可砍） |
| C4 | **页面数 16 vs 17**：`site-spec` §3.1 树（16 路由：入库/出库记录收 Tab、操作日志独立） vs `content-plan` §4 编号 P01–P17（入库/出库记录各独立、无操作日志） | **按 site-spec 的 16 条路由实现**；同时预留：把「入库记录 / 出库记录」两个 Tab 各自抽成独立组件（`InboundRecordTab.vue` / `OutboundRecordTab.vue`），若裁决独立成页，只需各注册一条路由，业务代码零改动。菜单显示**完全由后端返回的 `menus` 决定**，前端不硬编码菜单 | site-spec §5.3「前端不得硬编码菜单」+ D5 |
| C5 | **实时库存「库存金额」口径**：`content-plan` P10 写「账面库存 × 采购单价」 vs `site-spec` §4.4 `inv_stock.total_amount = quantity × avg_cost` | **按加权平均成本**：tooltip 改为「账面库存 × 加权平均成本」 | D3 移动加权平均优先于 content-plan 文案 |
| C6 | **筛选区状态下拉选项数**：`content-plan` §2.8 第 3 条要求 5 项（草稿/待审核/已审核/已完成/已冲销） | **只给 4 项**：草稿 / 待审核 / 已完成 / 已冲销；「已审核」不出现在任何界面 | D7 + design-spec §2.1 注 |
| C7 | **商品分类层级**：`content-plan` 术语表 #22「一级分类，不做多级树」 vs 接口 `GET /api/categories/tree` 明确返回**两级** children | 按接口实现两级 TreeTable；**导航栏限制两级**，二级行不渲染「新增子分类」按钮 | site-spec §5.5 #6 优先 |
| C8 | **Element Plus 引入方式**：`site-spec` §6.1 建议「完整引入起步，按需引入列 P2」 vs 本任务要求「按需引入」 | ✅ **主理人已裁决：采纳偏离**。保留 `unplugin-vue-components` 按需引入，并在 §12.1 注明「偏离 site-spec §6.1 的全量引入写法，**理由：包体积与首屏**」，同时给出四个必知踩坑兜底 | 正向优化，主理人确认 |

> **裁决状态小结**：C1（四态）/ C3（不导出）/ C8（按需引入）**已由主理人拍定**；C4–C7 属「按上游优先级自行取值」，实现不受阻塞；C2 随 C1 一并成立，但 content-plan §2.2 与 P6/P8 的按钮动词**建议回写**，否则联调时会被当成漏做功能。
> D7 口径复核：UI 四态 = 草稿（灰 `#667085`）/ 待审核（橙 `#F79009`）/ **已完成（绿 `#12B76A`，status=2）**/ 已冲销（红 `#F04438`）；蓝色 `#2563EB` **不作状态色**，只作主色与信息条。

### 0.3 第二轮输入后的增量调整（detail-design 同步）

detail-design 落盘后又同步了三条后端侧决策，我逐条核过 `site-spec.md` §3/§5，结论如下（**采纳与否都写清楚**，避免联调时两边理解不一致）：

| # | 新输入 | 我的处理 | 说明 |
|:--:|---|---|---|
| N1 | **单据 VO 下发 `statusLabel`**，status=2 返回「已完成」，要求前端直接渲染、不要再写 `status→文案` 映射 | **采纳，但做回落**。`StatusTag` 优先渲染 `row.statusLabel`，取不到时回落到本地 `map.ts`（本地映射同样按 D7 写死为「已完成」） | ⚠️ `statusLabel` 在**当前冻结的 §5 契约里不存在**（全文 grep 命中 0 次）。按「§5 是唯一事实来源」，我不能单方面依赖未进契约的字段；已列为 §14.3-A18，请后端把 `statusLabel` 回写进 `InboundVO`/`OutboundVO`/`StocktakeVO` 字段表，回写后前端自动生效 |
| N2 | **`avg_cost` 展示 4 位**（D12，`decimal(12,4)`），金额类仍 2 位 | **采纳**。新增展示精度档位表（**§10.2.1**），成本单价类统一 4 位，并在列头加 tooltip 解释「4 位小数是为了让『数量 × 均价 = 库存总值』可心算核对」 | §3.4 line 316 已确认 `avg_cost decimal(12,4)`、`total_amount decimal(14,4)` 页面展示 2 位（D15），与本文档 §8.8 的 tooltip 口径一致 |
| N3 | **`biz_order_item` 无 `del_flag`**（D11），编辑单据时整份 items 提交，不带 `deleted` 标记 | **采纳，且发现了配套差异**。`InboundItemDTO` / `OutboundItemDTO` **没有 `id` 字段** → 编辑即全量替换；**但 `StocktakeItemDTO` 有 `id`**（盘点明细由后端生成，必须按行回写）。两者写法不同，已在 §8.0.7 单列 | 这是最容易写混的一处：同一套抽屉，入库/出库不带 id、盘点带 id |
| N4 | 非 ADMIN 的 `costAmount`/`grossProfit`/`monthProfit` 为 `null`，要做判空 | **采纳，但分三层降级**（§11.6）：表格单元格 → `—`；整列 → 按 D10 隐藏；**KPI 容器 → 不渲染整张卡**（不做成「—」卡） | 见下方 N4 说明 |
| N5 | 审核按钮加 `loading` + 防重复 | 已在 §8.0.3 第 5 条与 §9.2 落地（`submitting` + `disabled` + 后端 CAS 兜底） | 无需改动 |
| N6 | 409 message 可直接展示 | 已在 §10.5 / §11.1 落地 | 无需改动 |

**N4 的一点点分歧（已回 detail-design，待其确认）**：对方口径是「非 ADMIN 判空展示 `—`」，我完全同意用在**表格单元格**上（出库列表的「销售成本 / 毛利」两列，WAREHOUSE / SALES 看到 `—`，从而避免对 `null` 调 `.toFixed(2)` 而崩溃）。但**工作台的 KPI 卡我坚持不渲染整张卡**，而不是渲染一张写着 `—` 的卡：三张有数、一张空芯色块加破折号，第一眼看过去像「系统取数失败」，演示时反而要解释半天。`—` 我留给「同一张表里个别行缺值」的场景，容器级缺失就用容器级处理（不渲染）。若对方坚持留占位卡，按其结论改。

### 0.4 第三轮裁决落地（D16 / D18 / D19 + SRS FR-69 / FR-70）

主理人已拍定 5 项阻塞缺口（统称决策 D18）与审核权细分（D16 + D19）。下表是**裁决 → 本文档改了哪里**的对照，逐项可验收：

| # | 裁决内容 | 落地位置 | 前端改动要点 |
|:--:|---|---|---|
| ① | **毛利趋势：复用 `#60`，不新增接口**（~~D18 原本定的 `profit-trend` 已由 **D20** 撤回~~） | §8.13 ② + §6.3 `report.ts` | 走 `GET /api/reports/profit/list?...&trendGroupBy=DAY`；**参数名是 `trendGroupBy`**（`groupBy` 已被排名维度占用）；缺日期由**后端补 0**（D20），前端不补点；接口总数维持 **70** |
| ② | **销量 KPI：挂在现有 `#57` 响应的 `summary` 字段**（~~D18 曾定「新增 `sales-summary` 接口」~~ → **D26 取代**，理由与 D20 相同：§5 已冻结 69 个接口（D44），两处例外就是没有例外） | §8.12 ② | 出参 `{ totalQuantity, totalAmount, orderCount, avgOrderAmount }`；经 `getSalesKpi()` 适配器单点取用，页面零改动；**绝不前端累加** |
| ③ | 列表筛选 **`status` 支持逗号分隔多值** | §8.6 ② / §8.7 | Tab「待入库 / 待出库」改为 **`status=0,1`** 一次请求；禁止「发两次请求在前端合并」的写法 |
| ④ | **SALES 的工作台与报表只返回本人单据**（后端按 `create_by` 过滤，前端不做客户端过滤）；毛利相关字段返回 `null` 而非 0，页面处理 | §8.2 / §8.12 / §11.6 | 前端**一行过滤代码都不写**；`null` 走三级降级（单元格 `—` / 列隐藏 / 卡隐藏） |
| ⑤ | 其余 12 项接口缺口按 **P2** 处理，本期不实现 | §14.3 状态列 | 逐条标注「本期不实现（已知缺口）」，实现时零 surprises |
| ⑥ | 审核权细分（**D16 + D19**，对应 SRS **BR-OUT-10**）：采购入库仅 ADMIN 可审；销售出库 ADMIN+WAREHOUSE 可审；**盘点仅 ADMIN 可审**（WAREHOUSE 只能建单与录实盘数）；冲销仅 ADMIN | §8.0.4 / §8.10 ③ | `can(row,'audit')` **必须按单据类型分答案**，禁止统一的 `hasPermission('audit')`；WAREHOUSE 走完盘点 Step3 后渲染「已提交待审核」页（§8.10 ③ 图示） |
| ⑦ | 精度（**D12 + D15**，对应 SRS **BR-STK-02**）：`avg_cost` 列 4 位，`total_amount` 等金额列 2 位 | §10.2.1 / §8.8 | 该列 formatter **不能用全局金额格式化函数**；列宽 110 → 130px |
| ⑧ | **D21** 单价允许 0、**D22** 后端下发 `statusLabel`、**D23** `unit_cost` 存储 `(12,4)` | §10.7.1-R5 / §7.3 / §14.3-A19 | D21：`unitPrice>=0`、`unitCost>=0`、`quantity>0`，文案只有「不能为空 / 不能为负数」，**禁止「必须大于 0」**；D22：有则直渲、无则回落、色值永不下发；D23：存储统一，展示仍 2 位 |
| ⑨ | ~~展示位数分工表（BR-STK-02 初版）：4 位只给 P08 的 `avgCost` 列~~ → **已被 ⑪ / BR-STK-03 取代** | §10.2.2 | ~~我对「同视图同时出现 `unitCost` 与 `costAmount` 时该不该 4 位」的保留意见~~ → **srs-doc 已采纳，立为 BR-STK-03，该项关闭**；保留原文作备查，实现一律按 ⑪ |
| ⑩ | **判空两级（NFR-46）**：列/卡不渲染，单元格才 `—`；`null` 不得回落 `0` | §11.6 | 验收点 AC-3.12.12 / AC-3.12.14；`format.money(null)` 必须返回 `—` |
| ⑪ | **展示 4 位的判定式（D27 / BR-STK-03）**：凡「乘法因子与乘积同屏」的画面，因子一律 4 位 | §10.2.2 / §8.11 / §8.7 / 自检 #15·#20 | 当前 4 位共 3 处：P11 均价列、P14 库存流水的单位成本列、出库详情抽屉的结转成本；单独出现 `unitCost` 时 2 位。**自检按「白名单 + 每处带同屏乘积注释」判定，不按命中数**（srs-doc 意见，防止把 BR-STK-03 允许的第四处误杀） |
| ⑫ | ~~销量 KPI 取数位置待二选一~~ → **D26 已定**（读 `#57` 的 `summary`，见 ②） | §8.12 | 该项关闭；~~`getSalesKpi()` 适配器的「方案 A」分支~~已删 |
| ⑬ | **D23 的防误伤边界（BR-STK-02）**：4 位**只属于成本类**（`avg_cost` / `unit_cost`）；成交单价 `unit_price`、商品标价 `purchase_price` / `sale_price`、单据金额 `biz_order.total_amount` **一律 `decimal(12,2)`、展示 2 位** | §10.2.1 / §10.2.2 防区 / 自检 #15 | 纪律一句话：**看到「4 位」先确认这是成本还是成交价，绝不全局替换 2→4**；改了不报错，只会让入库总金额 / 毛利 / 客单价同时失真，联调时极难发现 |
| ⑭ | **演示数字唯一链路（D24 入库组合 + D25 售价）**：入库 `100@18.00` → `100@20.00` → 均价 `19.0000` → 盘亏 2（余 198）→ 出库 **`185` @ `26.00`**（余 **13**）→ 阈值 20 触发 LOW（缺口 **7**）→ 销售 `4810.00` / 成本 `3515.00` / 毛利 `1295.00` / 毛利率 `26.92%` | §8.7 演示链路 / §8.8 / §8.9 / §8.13 / §13.1 M6 / 自检 #23 | **分工边界**：**D24 只约束入库组合**（两次入库数量相同 → 均价整除），**从头到尾没碰过售价**；**D25 早已把售价冻结为 `26.00`**。~~出库 180 / 售价 28.00 / 余 18 / 5040 / 3420 / 1620 / 32.14%~~ **全部作废**——`28.00` 来自 content-plan 早期草稿，**从未被任何裁决确认**。旧算法算例值 `10.00` / `12.00` 只留在算例里 |
| ⑮ | **`null` 两端对称纪律**：前端 `money(null) → '—'`、禁 `?? 0`；后端对无权限字段**一律返回 `null`、VO 层直接不填充**，禁 `BigDecimal.ZERO` / `0` / `""` 兜底 | §11.6 + 自检 #22 | 缺一边就被另一边的善意兜底抵消：**后端填 0 → 前端的 `—` 不触发**；**前端 `?? 0` → 后端的 `null` 白给**。验证必须**抓 Network 原始 JSON**，不能只看页面 |
| ⑯ | **D28 登录页演示账号开关**：`v-if="import.meta.env.VITE_DEMO_ACCOUNT_ENABLED === 'true'"` **整块控制渲染**（关闭后 DOM 里不存在，**不是置灰**）；键名 dev=true / prod=false；**后端不加任何 `demo.*` 配置** | §8.1 ① ③ ⑥-5 + 目录 `.env.*` | ~~`VITE_ENABLE_DEMO_ACCOUNT`~~ 旧键名作废。**环境变量是字符串**，必须 `=== 'true'`——写 `!!` 会把 `'false'` 判成真，这是该决策最典型的踩坑点 |
| ⑰ | **D29（推翻性）：前端不再预判拦截超卖**。开单页只**只读显示「可用 N 箱」**；**保存草稿与提交审核都不校验库存**，不弹窗、不置灰；超卖只在**审核过账**时由后端判 409，前端 `ElMessage.error(res.message)` **直出后端文案** | §8.7 ④ + §10.7.1 R7 + §11.1 | 原「数量 > 可用库存 → 输入框置错误态 + 红字 + 409 弹 ConfirmDialog 引导」**全部作废**。理由：前端拿的是缓存库存，并发下必然误判。全系统「库存不够」**只有 409 一种状态码**（BR-49-3） |
| ⑱ | **D30 冲销 409 优先级**：先 **BR-RV-03**（`冲销将导致库存为负，请先处理相关出库单据`）→ 通过后才判 **BR-RV-07**（`单据数据异常，冲销已终止，请联系管理员核查（差异 X.XXXX）`）；两条**都直出后端 message**，前端不自拼、不做分支改文案 | §8.0.3 配套约束之 2 | 两条文案必须可区分。**前置的 `ConfirmDialog` 确认文案与 409 的事后错误文案是两个位置，不要互相套用** |
| ⑲ | **D31 出库审核人固定为仓管员 `store`**（演示第 7 步），且 P09 体现 **D16「制单人永远 ≠ 审核人」** | §8.7 ⑥-4 | 流水记的是**触发库存变动的审核人**，销售员只制单从不过账 → **流水里永远不会有 `sale`**；若第 7 步也由 admin 审，整条流水只有一个人，第 13 步的「三人留痕」讲不通。当前登录者 === 制单人时审核按钮**不渲染**（不弹提示） |
| ⑳ | **D32 后端整句下发**：P07 / P09 拿到 409 后 `ElMessage.error(res.message)`，**不做 `Y − X` 算缺口、不套自己的文案模板** | §8.7 ④ + §11.1.1 | 「缺口 Z 箱」这个演示点**只有在原样展示后端整句时才成立**；我原设计里带「去采购入库」按钮的 `ConfirmDialog` 已撤（取舍记在 §8.7 ④） |
| ㉑ | **D33 整单校验**：`Σ(明细 quantity × unitCost)` 四舍五入 2 位 **===** 单据头 `costAmount`；**不新增 `OutboundItemVO.costAmount` 字段** | §8.7 ③ 演示链路 + 自检 #24 | 起因是我报的：明细行只有 `unitCost` 与 `amount`（`amount` 是销售金额），按行等式在页面上没有右侧项。演示为单商品，自然退化成 `185 × 19.0000 = 3,515.00` |
| ㉒ | **演示脚本三处定稿（SRS v1.15）**：① 报表页**只有「搜索 / 重置」**，无导出（R-8）；② 侧边导航**无「操作日志」入口**（R-9）；③ 演示第 13 步改用**库存流水**证明可追溯 | §8.12 ⑦ / §3.4 / §8.11 | 第 11 步判定：切换指标后**KPI 汇总数字不变**（KPI 走 `#57 summary`、趋势走 `#58`，两条独立链路，变了就是前端累加） |
| ㉓ | **D31 撤销「操作人」筛选**（BR-51-5）：库存流水筛选区固定三项——**商品 / 变动类型 / 日期范围**，`#53` 不加 `createBy` | §8.11 ② + §14.3 A7 撤回 | 撤销理由：流水记的是**触发库存变动的审核人**，销售员只制单从不过账，**补了也筛不出他**，等于放一个点开必空的控件。**要保留的是操作人列与关联单号跳转**，别连它们一起删 |
| ㉔ | **D34 第 13 步看 5 条流水**：第 13 步放在第 12 步两幕冲销都演完之后，第 5 条是 **`+185` REVERSE**（admin 冲销，绿色正数），连续性 `0→100→200→198→13→198` | §8.11 ③-ter | `REVERSE` 的变动数量是**正数**（出库单冲销把库存加回来）。把它过滤掉或一律渲染成红色负数，会把「冲销 = 产生反向流水，不是抹掉原记录」这一帧的关键证据抹掉 |
| ㉕ | **D35 操作人语义**：流水 `create_by` 取**当前审核人**，不取制单人 | §8.11 ③-bis | 前端不参与取值，但**页面上一旦出现 `sale` 就说明后端取错了人**——这是联调快检点。列头 tooltip 固定为「操作人 = 触发本次库存变动的审核人，不是制单人；销售员恒不出现在这一列」 |

> **原「新增 `profit-trend` 接口」的冲突已收敛（D20 终裁）**：结论是**复用 `#60` 且不新增第 71 个接口**，同时通过 **`trendGroupBy=DAY`** 支持按天粒度——我原先担心的「只有按月、答辩画面不成立」被 `DAY` 参数化解了，故撤回异议、按 D20 实现，具体见 §8.13。
> ✅ **口径已三方对齐（终裁 D20）**：srs-doc 澄清 **FR-69 从落稿起就不绑 URL**（BR-69-4 一直写的是「不新增接口、复用 `profit/list` 做参数扩展」），我早前看到的「新增 `profit-trend` 端点」是聊天消息内容而非文档内容；detail-design 也已终裁维持 D20。**三份文档现已一致**：功能要求全保留（出参语义、缺失日期后端补 0、非 ADMIN 403），形态落在 `profit/list` 的 `trend` 分支内部，接口总数守 69（D44）。~~「SRS FR-69 是旧口径，请 srs-doc 改」~~——该提醒作废，谨记 SRS 只约束功能与口径、**不绑定 URL**，接口形态一律以 `site-spec.md` §5 契约为准。

---

## 1. 技术栈与工程约定

### 1.1 依赖版本锁定（`package.json` 全部写死精确版本，禁止 `^`、`~`、`latest`）

| 分类 | 包 | 版本 | 说明 |
|---|---|---|---|
| 运行时 | `vue` | `3.4.38` | 与 `@vitejs/plugin-vue` 5.x 配套 |
| 运行时 | `vue-router` | `4.4.5` | |
| 运行时 | `pinia` | `2.2.6` | |
| 运行时 | `element-plus` | `2.7.8` | design-spec §1.7 的变量覆盖基于 EP 2.x CSS 变量体系 |
| 运行时 | `@element-plus/icons-vue` | `2.3.1` | 唯一图标来源（site-spec §6.1 硬约束 4），**不引第三方图标库** |
| 运行时 | `axios` | `1.7.7` | |
| 运行时 | `echarts` | `5.5.1` | |
| 运行时 | `dayjs` | `1.11.13` | 只装核心，按需 `extend` 插件 |
| 运行时 | `nprogress` | `0.2.0` | 路由进度条 |
| 构建 | `vite` | `5.4.8` | |
| 构建 | `@vitejs/plugin-vue` | `5.1.4` | |
| 构建 | `sass` | `1.79.4` | dart-sass，**不引第二套 CSS 框架**（site-spec §6.1 硬约束 1） |
| 构建 | `typescript` | `5.5.4` | |
| 构建 | `vue-tsc` | `2.1.6` | `npm run type-check` |
| 构建 | `unplugin-vue-components` | `0.27.4` | EP 按需引入（C8 / §12.1） |
| 构建 | `unplugin-auto-import` | `0.18.6` | 只自动导入 Vue / Pinia / Vue-Router 的 API，**不自动导入业务模块** |
| 规范 | `eslint` / `@vue/eslint-config-typescript` / `prettier` | `9.13.0` / `13.0.0` / `3.3.3` | 2 空格、单引号、行尾分号、行宽 120 |

**明确不装**（每条都给理由）：`pinia-plugin-persistedstate`（只持久化 3 个键，手写 20 行够用，少一个运行时依赖）、任何第二套 UI/CSS 框架、`lodash`（防抖自己写 8 行）、任何 webfont 包（本地部署无 CDN，字体走系统族，见 §12.5）。

### 1.2 TypeScript 严格度建议

| 选项 | 值 | 理由 |
|---|---|---|
| `target` / `module` | `ES2020` / `ESNext` | Vite 5 默认 |
| `moduleResolution` | `bundler` | 支持无扩展名导入 |
| `strict` | **`true`** | D4 全 TS；这是「接口字段写错能在编译期被发现」的唯一保障 |
| `strictNullChecks` | **`true`** | `monthProfit` 等非 ADMIN 字段按 §5.4 返回 `null`，必须显式处理，否则界面出 `¥null` |
| `noImplicitAny` | **`true`** | |
| `noUnusedLocals` / `noUnusedParameters` | **`true`** | 防止攒死代码 |
| `noImplicitReturns` / `noFallthroughCasesInSwitch` | **`true`** | 单据状态机全靠 switch 分支 |
| `exactOptionalPropertyTypes` | **`false`（有意关闭）** | 与 Vue props 可选语义、PATCH 式更新（`Partial<T>`）大量冲突，收益远小于噪音 |
| `verbatimModuleSyntax` | **`true`** | 强制 `import type`，避免类型被打进产物 |
| `isolatedModules` | `true` | Vite/esbuild 必需 |
| `skipLibCheck` | `true` | 第三方 d.ts 不校验，提速 |
| `paths` | `@/*` → `src/*` | 全站统一别名，**禁止出现 `../../..`** |
| `types` | `["vite/client"]` | 支持 `import.meta.env` |

类型落脚点：VO/DTO 全在 `src/types/`（按接口编号组织）；组件 props 一律 `defineProps<Props>()`，**禁止** `Array as PropType<T[]>` 老写法。

### 1.3 命名规范

| 对象 | 规范 | 正例 / 反例 |
|---|---|---|
| 目录 | **kebab-case** | `purchase/inbound/`、`pro-table/` |
| Vue 单文件组件 | **PascalCase** | `OrderFormDrawer.vue` ✗ `orderFormDrawer.vue` |
| 目录内主组件 | `index.vue`（`charts/` 例外，按 §7.1 扁平 `TrendChart.vue`） | `components/pro-table/index.vue` |
| 组件内私有子组件 | 扁平同级 `<Parent>` 前缀 | `OrderItemTable.vue` |
| `api/` 文件 | kebab-case 模块名 | `inbound.ts`、`report.ts` |
| `composables/` 文件 | `useXxx.ts` | `useTableQuery.ts` |
| `stores/` 文件 | `xxx.ts`，导出 `useXxxStore` | `user.ts` → `useUserStore` |
| `types/` 文件 | kebab-case 按业务域 | `order.ts`、`inventory.ts` |
| 变量 / 函数 | camelCase | `visibleCols` |
| 类型 / 接口 | PascalCase，**不带 `I` 前缀** | `InboundVO` ✗ `IInboundVO` |
| 常量 | `UPPER_SNAKE_CASE` | `ES_PALETTE`、`LOCAL_KEYS` |
| 枚举 | **不用 `enum`**，用 `as const` 对象 + 联合类型 | `export const STATUS = { DRAFT: 0, ... } as const`（理由：`const enum` 在 esbuild 下受限，普通 `enum` 有运行时产物） |
| CSS class | `es-` 前缀 + BEM-lite | `.es-card` / `.es-card__header` / `.es-tag--done` |
| emit 事件名 | kebab-case | `emit('row-click', row)` |
| 权限码 | 照抄 §5.2 `模块:资源:动作` | `'inbound:audit'` |
| localStorage key | `es:` 前缀 + 段名，集中在 `LOCAL_KEYS` | `es:token`、`es:user`、`es:sidebar` |

### 1.4 `<script setup lang="ts">` 统一写法

每个 `.vue` 的 `<script setup>` **必须按此顺序分区**（仅用一行注释标注分区名）：

```vue
<script setup lang="ts">
// 1 types         import type { InboundVO } from '@/types'
// 2 vue           import { ref, computed, onMounted } from 'vue'
// 3 components    子组件（按需引入下可不写，见 §12.1）
// 4 hooks/stores  const user = useUserStore()
// 5 api           import { getInboundPage } from '@/api/inbound'
// 6 constants     const DEFAULT_RANGE = 30
// 7 props/emits   const props = defineProps<Props>(); const emit = defineEmits<Emits>()
// 8 refs  9 computed  10 watch
// 11 lifecycle    onMounted / onBeforeUnmount / onActivated
// 12 methods      handleXxx
// 13 defineExpose 仅容器组件需要
</script>
```

配套三条硬规则：

1. props 用泛型 + `withDefaults`，不用运行时对象声明；
2. emits 用类型签名：`const emit = defineEmits<{ submit: [payload: InboundDTO]; cancel: [] }>()`；
3. 模板内**禁止**超过一行的 JS 表达式，复杂判断一律提 `computed`。

---

## 2. 目录结构（细化到文件名）

> 以 `site-spec.md` §7.1 为骨架，按 D4 把 `.js` 全改 `.ts`，并补齐 `types/`、`constants/`、`plugins/`、`directives/`、`theme/`。

```
easy-stock-web/
├─ index.html                        # <html lang="zh-CN">；<title>存易通 · 小微企业进销存管理系统</title>
├─ favicon.ico                       # Logo 单色版 32×32
├─ vite.config.ts                    # @ 别名、proxy '/api' → http://localhost:8080、按需引入插件
├─ tsconfig.json / tsconfig.node.json
├─ .env.development                  # VITE_API_BASE='/api'、VITE_DEMO_ACCOUNT_ENABLED='true'
├─ .env.production                   # VITE_API_BASE='/api'、VITE_DEMO_ACCOUNT_ENABLED='false'（正式部署不出现演示账号）
├─ .env                              # 公共项；**不含**任何 demo.* 配置（D28：后端不引入该配置项）
├─ public/
└─ src/
   ├─ main.ts                        # 挂 Pinia / Router / EP 全局 size / 图标白名单 / 样式入口
   ├─ App.vue                        # <router-view> + <el-config-provider :size="'default'">
   ├─ env.d.ts                       # *.vue shim + ImportMetaEnv 声明
   │
   ├─ api/                           # 与后端 Controller 一一对应；只发请求，不做业务判断
   │  ├─ auth.ts  dashboard.ts  category.ts  product.ts
   │  ├─ supplier.ts  customer.ts
   │  ├─ inbound.ts  outbound.ts  stocktake.ts
   │  ├─ inventory.ts  alert.ts  report.ts
   │  ├─ user.ts  role.ts  log.ts
   │  ├─ request.ts                  # Axios 实例 + 拦截器 + get/post/put/del 四个语法糖（**统一放 `src/api/` 下，与 api/*.ts 同目录**）
   │
   ├─ assets/
   │  ├─ login-hero.svg              # 480×360 登录主视觉
   │  ├─ empty-box.svg               # 200×160 通用空箱
   │  └─ empty-ok.svg                # 96×96 圆 #E7F6EF + 48×48 对勾 #12B76A（预警空态专用）
   │
   ├─ components/                    # 进入门槛：被 ≥2 个页面用到
   │  ├─ search-bar/index.vue        # 自适应换行筛选区
   │  ├─ pro-table/index.vue         # 表格 + 分页 + 空态 + 骨架 + 加载遮罩
   │  ├─ pro-table/types.ts          # ProColumn（含 priority: 0|1|2 列优先级）
   │  ├─ status-tag/index.vue        # 四态 / 业务状态 / 流水类型统一标签
   │  ├─ status-tag/map.ts           # 状态 → 文案/色/class 映射（状态色唯一出处）
   │  ├─ kpi-card/index.vue          # 112px 指标卡
   │  ├─ page-drawer/index.vue       # 720px 抽屉壳
   │  ├─ form-dialog/index.vue       # 480/520/720/880px 弹窗壳
   │  ├─ confirm-dialog/index.vue    # design-spec §5.6.2 的 EsConfirmDialog（四预设）
   │  ├─ delete-confirm-dialog/index.vue
   │  ├─ order-step-bar/index.vue    # 草稿→待审核→已完成；已冲销时替换第 4 节点
   │  ├─ goods-select-dialog/index.vue
   │  ├─ audit-dialog/index.vue      # 审核通过确认 / 驳回（带意见）双模式
   │  ├─ page-header/index.vue       # H1 + 副标题 + 右操作区（保证每页唯一 <h1>）
   │  ├─ empty-state/index.vue       # 通用 / 搜索无结果 / 绿色对勾 三形态
   │  ├─ alert-bar/index.vue         # 44px 顶部提示条（危险/警告/信息）
   │  ├─ num-text/index.vue          # .es-num 格式化输出（tabular-nums 唯一出口）
   │  ├─ order-form-drawer/          # 主子表单据抽屉（入库/出库/盘点共用）
   │  │  ├─ index.vue
   │  │  ├─ OrderItemTable.vue       # 明细表：行内输入 + 行级校验 + 汇总条
   │  │  └─ useOrderItems.ts         # 明细行增删改 + 整数化金额运算
   │  ├─ order-detail-drawer/index.vue
   │  └─ charts/
   │     ├─ EChart.vue               # 统一定壳：init('es') / resize / dispose / aria / loading
   │     ├─ TrendChart.vue           # 折线（+面积渐变）
   │     ├─ BarRankChart.vue         # 横向排行单色柱
   │     ├─ PieChart.vue             # 环形
   │     ├─ ProfitComboChart.vue     # 柱（毛利）+ 线（毛利率）双轴 320px
   │     └─ useChart.ts              # init + ResizeObserver 120ms 防抖 + dispose
   │
   ├─ composables/                   # == site-spec §7.1 的 hooks/
   │  ├─ useTableQuery.ts  useOrderPage.ts  usePermission.ts
   │  ├─ useDict.ts  useBreakpoint.ts  useFormDialog.ts  useDebounce.ts
   │
   ├─ directives/
   │  └─ permission.ts               # v-permission：无权限直接移除 DOM（不置灰）
   │
   ├─ layouts/BasicLayout/
   │  ├─ index.vue                   # 三区骨架
   │  ├─ Sidebar.vue                 # 240 / 64px，含 CollapseToggle
   │  ├─ SidebarMenu.vue             # 由 permissionStore.menus 渲染两级
   │  ├─ Topbar.vue
   │  ├─ TopBreadcrumb.vue
   │  ├─ UserDropdown.vue            # 修改密码 / 退出登录
   │  ├─ ChangePasswordDialog.vue    # 520px → PUT /api/auth/password
   │  └─ ContentArea.vue             # 独立滚动容器 + keepAlive 出口
   │
   ├─ router/
   │  ├─ index.ts                    # createRouter + 静态路由表
   │  ├─ routes.ts                   # 15 条业务路由元信息（§3；**原写 16 条是把已删除的操作日志页算进去了，D41**）
   │  ├─ guard.ts                    # beforeEach / afterEach
   │  └─ dynamic.ts                  # menus(MenuTreeVO) → 前端组件映射
   │
   ├─ stores/
   │  └─ user.ts  permission.ts  app.ts  dict.ts  alert.ts
   │
   ├─ styles/
   │  ├─ tokens.css                  # §1.6 全文 + §1.7 EP 覆盖（**色值唯一真源**）
   │  ├─ base.scss                   # reset、字体族、页面底色、链接、细滚动条
   │  ├─ utilities.scss              # .es-card / .es-num / .es-row--warn / .es-tag* / focus-visible
   │  ├─ element-override.scss       # 控件 34px、form error static、danger #D92D20、表格变量
   │  └─ index.scss                  # 按序 @use 上面四个（main.ts 中排在 EP 样式之后）
   │
   ├─ theme/
   │  └─ palette.ts                  # ES_PALETTE + registerTheme()（**第二处色值真源**：JS 读不到 CSS 变量）
   │
   ├─ types/
   │  ├─ common.ts                   # R<T>、PageQuery、PageResult<T>、Option、TreeOption
   │  ├─ auth.ts  base.ts  partner.ts  order.ts  stock.ts  alert.ts  report.ts  system.ts
   │  └─ index.ts                    # 统一 re-export
   │
   ├─ utils/
   │  ├─ storage.ts                  # localStorage 读写（LOCAL_KEYS 收口）
   │  ├─ format.ts                   # money / qty / percent / dateTime
   │  ├─ calc.ts                     # accAdd / accSub / accMul（金额整数化）
   │  ├─ validate.ts                 # 通用校验器（数量、金额、少于 5 字等）
   │  ├─ debounce.ts  tree.ts  cleanParams.ts
   │  └─ download.ts                 # Excel 导出用，**P2 冻结不启用**（见 C3）
   │
   ├─ constants/
   │  ├─ dict.ts                     # 静态字典：单位、状态、bizType、alertType、groupBy、日期档
   │  ├─ menu.ts                     # permCode → icon + component loader 映射
   │  └─ business.ts                 # 状态按钮矩阵、科目/单据类型常量
   │
   ├─ plugins/
   │  ├─ echarts.ts                  # 按需注册图表/组件 + 主题 'es'
   │  ├─ icons.ts                    # 图标白名单全局注册（~30 个）
   │  └─ nprogress.ts
   │
   └─ views/                         # 每页一个目录 + index.vue
      ├─ login/index.vue
      ├─ dashboard/index.vue
      ├─ error/404.vue  error/403.vue
      ├─ base/product/index.vue      base/category/index.vue
      ├─ base/supplier/index.vue     base/customer/index.vue
      ├─ purchase/inbound/
      │  ├─ index.vue                # Tab：待入库 / 入库记录
      │  └─ InboundRecordTab.vue     # 独立成页时直接注册为路由组件（C4 预案）
      ├─ sale/outbound/
      │  ├─ index.vue                # Tab：待出库 / 出库记录
      │  └─ OutboundRecordTab.vue
      ├─ inventory/stock/index.vue
      ├─ inventory/alert/index.vue
      ├─ inventory/stocktaking/
      │  ├─ index.vue
      │  └─ StocktakeWizard.vue      # 四步骤
      ├─ inventory/transaction/index.vue
      ├─ report/sales/index.vue
      ├─ report/profit/index.vue
      └─ system/
         ├─ user/index.vue           # Tab：用户 / 角色权限
         ├─ user/UserTab.vue
         ├─ user/RoleTab.vue
         └─ log/index.vue
```

**目录级硬规则**

1. `views/**` **不允许**互相 import 组件；跨页复用必须先下沉到 `components/`（防循环依赖与打包怪味）。
2. `api/**` 不允许在模块顶层 import store（会形成 store ↔ api 循环）；token 由 `utils/request.ts` 在**拦截器函数体内**懒引用 `useUserStore()`。
3. `types/**` 只放类型，不允许出现运行时常量。
4. 新增颜色需求一律改 `tokens.css`；`.vue` 的 `<style>` 中出现 `#RRGGBB` 视为 CI 失败（见 §13.3）。

---

## 3. 路由表（**15 条业务路由 + 登录 + 403 + 404**）
> ⚠ 本节标题原本写「16 条业务路由」，是 D41 删除操作日志页之前的旧数；**表体 15 行是正确的**，以表体为准。

### 3.1 总表

`roles` 取 `site-spec` §2.2；`perm` 取 §5.2。菜单可见性以**后端返回的 `menus`** 为准，本表 perm 用于 menues 未下发时的兜底与面包屑反查。

| # | 页面（content-plan 编号） | path | name | 组件文件 | 可访问角色 | meta.title | meta.icon | meta.perm | keepAlive |
|:--:|---|---|---|---|---|---|---|---|:--:|
| 1 | P01 登录 | `/login` | Login | `views/login/index.vue` | 匿名（已登录跳 `/dashboard`） | 登录 | — | — | ✘ |
| 2 | P02 工作台 | `/dashboard` | Dashboard | `views/dashboard/index.vue` | ADMIN / WAREHOUSE / SALES | 工作台 | `Odometer` | `dashboard:view` | ✔ |
| 3 | P03 商品管理 | `/base/product` | Product | `views/base/product/index.vue` | ADMIN / WAREHOUSE / SALES(只读) | 商品管理 | `Goods` | `product:list` | ✔ |
| 4 | P04 商品分类 | `/base/category` | Category | `views/base/category/index.vue` | 全部 | 商品分类 | `Menu` | `category:list` | ✘ |
| 5 | P05 供应商管理 | `/base/supplier` | Supplier | `views/base/supplier/index.vue` | ADMIN / WAREHOUSE | 供应商管理 | `Shop` | `supplier:list` | ✔ |
| 6 | P06 客户管理 | `/base/customer` | Customer | `views/base/customer/index.vue` | ADMIN / SALES | 客户管理 | `User` | `customer:list` | ✔ |
| 7 | P07 采购入库 | `/purchase/inbound` | Inbound | `views/purchase/inbound/index.vue` | ADMIN / WAREHOUSE | 采购入库 | `ShoppingCart` | `inbound:list` | ✔ |
| 8 | P09 销售出库 | `/sale/outbound` | Outbound | `views/sale/outbound/index.vue` | ADMIN / SALES | 销售出库 | `Sell` | `outbound:list` | ✔ |
| 9 | P11 实时库存 | `/inventory/stock` | Stock | `views/inventory/stock/index.vue` | 全部（SALES 只读） | 实时库存 | `Box` | `inventory:view` | ✔ |
| 10 | P12 库存预警 | `/inventory/alert` | WarningFilled | `views/inventory/alert/index.vue` | ADMIN / WAREHOUSE / SALES(只读) | 库存预警 | `WarningFilled` | `alert:view` | ✔ |
| 11 | P13 库存盘点 | `/inventory/stocktaking` | Stocktaking | `views/inventory/stocktaking/index.vue` | ADMIN / WAREHOUSE | 库存盘点 | `Finished` | `stocktake:list` | ✘ |
| 12 | P14 库存流水 | `/inventory/transaction` | Transaction | `views/inventory/transaction/index.vue` | ADMIN / WAREHOUSE | 库存流水 | `Tickets` | `transaction:view` | ✔ |
| 13 | P15 销量报表 | `/report/sales` | ReportSales | `views/report/sales/index.vue` | ADMIN / SALES / WAREHOUSE(R) | 销量报表 | `Histogram` | `report:sales` | ✘ |
| 14 | P16 利润报表 | `/report/profit` | ReportProfit | `views/report/profit/index.vue` | **仅 ADMIN**（D10） | 利润报表 | `TrendCharts` | `report:profit` | ✘ |
| 15 | P17 用户管理 | `/system/user` | SystemUser | `views/system/user/index.vue` | 仅 ADMIN | 用户管理 | `UserFilled` | `user:list` | ✔ |
| — | 无权限 | `/403` | Forbidden | `views/error/403.vue` | 已登录 | 无权限 | — | — | ✘ |
| — | 未找到 | `/:pathMatch(.*)*` | NotFound | `views/error/404.vue` | 全部 | 页面不存在 | — | — | ✘ |

`/` → `redirect: '/dashboard'`。

> ⛔ **本表 15 行 = P01 登录 + 14 个业务页**。**没有 `/system/log`**：操作日志本期不做页面（D5），见 §8.15 的占位说明。
> ✅ **反验收 R-9（升级版，D41）**：三条同时成立才叫通过——① 侧边导航与顶栏下拉**都不出现「操作日志」**；② 全站**不存在** `/system/log` 路由与 `views/system/log/` 目录（`ls src/views/system/` 只有 `user/`）；③ 后端 `menus` **不下发** `log:view`，前端 `constants/menu-fallback.ts` 兜底菜单也不含它。**演示第 13 步的可追溯证明改用库存流水**（§8.11），不是操作日志页。

### 3.2 一级菜单分组（按 `menus.parentId` 渲染）

| 一级 | icon | 二级叶子 |
|---|---|---|
| 工作台 | `Odometer` | 无二级，直接叶子 |
| 基础档案 | `Files` | 商品管理 / 商品分类 / 供应商管理 / 客户管理 |
| 采购管理 | `ShoppingCartFull` | 采购入库（页内 Tab：待入库 / 入库记录） |
| 销售管理 | `SoldOut` | 销售出库（页内 Tab：待出库 / 出库记录） |
| 库存管理 | `Box` | 实时库存 / 库存预警 / 库存盘点 / 库存流水 |
| 报表中心 | `DataAnalysis` | 销量报表 / 利润报表 |
| 系统管理 | `Setting` | 用户管理（**仅此一项**；操作日志本期不做，不挂菜单 —— D5 / D41） |

### 3.3 角色守卫实现（`router/guard.ts` · `beforeEach` 六步）

| 步 | 条件 | 动作 |
|:--:|---|---|
| 1 | 目标 `/login` 且已有 token | `next('/dashboard')` |
| 2 | 无 token 且目标 ≠ `/login` | `next({ path:'/login', query:{ redirect: encodeURIComponent(to.fullPath) } })` |
| 3 | 有 token 但 `userStore.loaded === false` | **await** `userStore.fetchUserInfo()`（#2）→ 失败清 token 走第 2 步；成功后 `await permissionStore.ensureMenus()` |
| 4 | `to.meta.roles` 存在且不含当前 `roleCode` | `next('/403')`（**不是 404**），并 Toast `当前角色无此操作权限，请联系系统管理员` |
| 5 | 未匹配到任何路由记录 | `next('/404')` |
| 6 | 其余 | `next()`；`afterEach` 设 `document.title = ${meta.title} · 存易通 · 小微企业进销存管理系统`（design-spec §9-13） |

`beforeEach` 开头 `NProgress.start()`，`afterEach` 结尾 `NProgress.done()`；守卫内任何 `await` 期间路由是阻塞的，因此要把 NProgress 放在第一步之前，避免白屏无反馈。

### 3.4 菜单与路由的关系

- `menus` 来自登录响应（`MenuTreeVO = { id, parentId, permName, permCode, permType, path, icon, sort, children }`），由 `permissionStore` 持有。
- **不做 `addRoute` 动态注入**：15 条路由在 `routes.ts` 静态注册完毕，`menus` 只负责决定**渲染哪些菜单项**与父子关系。理由有三：① 静态注册能在编译期发现组件路径写错；② 动态注入一旦 `path` 与后端 `sys_permission.path` 对不上就白屏且难查；③ site-spec §7.3 要求两者一字不差，那么「查得到就渲染、查不到就跳过」是等价且更安全的实现。
- 容错：`menu.path` 在静态表里找不到时**跳过该项**并 `console.warn`，不影响其他菜单，避免一个脏数据导致整条菜单空白。
- 路由 → 组件映射集中在 `constants/menu.ts`：`'/base/product': () => import('@/views/base/product/index.vue')`。

### 3.5 keepAlive 策略

- **开缓存**：dashboad、四个档案列表、单据两个列表、实时库存、库存预警、库存流水、用户管理——这些页有筛选条件，返回时应保留。
- **关缓存**：商品分类（树形，数据小）、库存盘点（Wizard 有步骤状态，缓存会串页）、两个报表（依赖 URL 日期参数，缓存易产生「换了日期图没变」的误会）、403/404/登录。
- 缓存页的统一刷新规则：在 `onActivated` 中判断 `Date.now() - lastLoadAt > 30_000` 才**静默刷新**（走 `refreshSilently()`，不加遮罩、不弹 Toast），避免每次切回都看到 loading 闪烁，也避免数据停在 10 分钟前。

### 3.6 懒加载写法（一行示意）

```ts
{ path: '/base/product', name: 'Product',
  component: () => import('@/views/base/product/index.vue'),
  meta: { title: '商品管理', icon: 'Goods', perm: 'product:list', roles: ['ADMIN','WAREHOUSE','SALES'], keepAlive: true } }
```

---

## 4. 布局设计（BasicLayout）

### 4.1 骨架与尺寸（全部取自 design-spec §5.7.1 / §4.2）

> ⚠ **主理人裁定（顶栏位置）**：下方 ASCII 骨架图只是**示意**，**以本节表格数值为准**。
> 判据：内容区写了 `margin-left: 240px; padding-top: 56px` —— 需要 `padding-top: 56px` 避开顶栏，说明**顶栏是全宽压在顶部**的；
> 若顶栏在侧栏右侧，内容区就不需要这个 padding-top。
> 正确实现：顶栏 `fixed; top:0; left:0; right:0; height:56px; z-index:1000`；侧栏 `fixed; top:56px; left:0; bottom:0; width:240px`；
> 内容区 `margin-left:240px; padding-top:56px`（折叠时 margin-left 跟随过渡）；移动端档位顶栏仍全宽、侧栏改抽屉。

```
┌──────────┬────────────────────────────────────────────────────┐
│ 侧边栏   │ 顶栏 56px  [☰] 基础档案 / 商品管理      [🔔][王刚▾] │ ← #FFFFFF + 底部 1px #E4E7EC，fixed，z-1000
│ 240px    ├────────────────────────────────────────────────────┤
│ (64 折叠)│ 内容区 #F5F7FA  padding 16/24px  独立滚动           │
│ #FFFFFF  │ ┌────────────────────────────────────────────────┐ │
│ 右侧 1px │ │ 卡片（14px 圆角 / 1px #E4E7EC / 微投影 / 16px 距）│ │
│ #E4E7EC  │ └────────────────────────────────────────────────┘ │
└──────────┴────────────────────────────────────────────────────┘
```

| 区域 | 规格 |
|---|---|
| 顶栏 | 高 **56px**，底 `var(--es-gray-0)`，底部 1px `var(--es-border)`，`position: fixed`，`z-index: 1000` |
| 侧边栏 | 宽 **240px**（折叠 **64px**），底 `#FFFFFF`，右侧 1px `#E4E7EC`，`position: fixed`，`z-index: 1001`；宽度过渡 `transition: width .22s cubic-bezier(.4,0,.2,1)` |
| 内容区 | `margin-left: 240px`（折叠 64px，同步过渡）；`padding-top: 56px`；左右内边距 **24px**（≤1279px 时 16px）；上 16/24px、下 24px；底 `#F5F7FA`；`min-height: 100vh` |
| 滚动 | **只有内容区滚动**：`height: calc(100vh - 56px); overflow-y: auto; overscroll-behavior: contain`。顶栏与侧边栏永不滚动 |
| 侧栏↔图表 | 侧栏宽度变化必须触发图表 `resize()`（ResizeObserver），否则折叠后右侧留白 176px（§7.2 第 3 条） |

### 4.2 侧边栏（Sidebar.vue / SidebarMenu.vue）

| 区块 | 规格 |
|---|---|
| Logo 区 | 高 **56px**（与顶栏同高构成 T 字骨架），`padding-left: 20px`；24×24 图标 + 「存易通」16px/600 `#1D2939`，间距 **8px** |
| 菜单项 | 高 **40px**，外边距 `4px 12px`，内边距 `0 12px`，圆角 **8px**，图标 18×18 与文字间距 8px |
| 一级文字 | 14px / 22px / **500** |
| 二级文字 | 14px / 22px / 400，左侧额外缩进 20px |
| 分组箭头 | 16×16 `#98A2B3`，展开旋转 180°，`transition .2s` |
| 无权限 | **不渲染**（`v-if`，不做置灰——design-spec §9-15） |

状态三档（底 / 文字 / 图标）：默认 透明 / `#475467` / `#667085`；悬停 `#F2F4F7` / `#1D2939` / `#475467`；**选中（当前路由）** `#EAF1FF` / `#175CD3`（500）/ `#2563EB`。选中且展开的父级：透明底 + `#175CD3` 文字。

**折叠态（64px）**：Logo 区只留 24×24 图标居中；一级菜单图标居中于 40×40 圆角 8px 容器；hover 弹 Tooltip（底 `#1D2939`，文字 12px `#FFFFFF`，圆角 6px，`6px 10px`，`placement="right"`，偏移 8px）；hover 二级菜单浮出子面板（圆角 10px、`shadow-pop`、宽 180px）。

**响应式三条**（design-spec §7.2）：

| 断点 | 形态 |
|---|---|
| ≥1280px | 默认**展开 240px** |
| 1024–1279px | 默认**折叠 64px**，用户手动选择记入 `localStorage[es:sidebar]` |
| <1024px | 改为**抽屉**：顶栏 ☰ 从左滑出 240px 遮罩层（`--es-mask`），点击遮罩或选中菜单项后自动收起 |

### 4.3 顶栏（Topbar.vue）

```
[☰ 32×32]   面包屑：基础档案 / 商品管理                    [🔔 32×32] [ 王刚▾ ]
 距左 20px                                                  右侧元素间距 8px，最右距边 24px
```

| 元素 | 规格与行为 |
|---|---|
| 折叠按钮 | 32×32 图标按钮，圆角 8px，图标 18px `#475467`，hover 底 `#F2F4F7`，距左 20px；<1024px 时语义变为「打开抽屉」 |
| 面包屑 | 父级 13px `#667085`，分隔符 `/` 13px `#98A2B3`，当前页 14px/500 `#344054`，段间 8px；一级取自侧栏分组名，二级取 `meta.title` |
| 通知铃铛 | 32×32 图标按钮，`alertStore.pendingCount > 0` 时右上角 8×8 红点 `#F04438` + 1px 白描边；点击跳 `/inventory/alert`（无独立消息接口，不做下拉面板） |
| 头像 | **32×32 圆形**；无照片时取姓名首字，色块底 `#EAF1FF` 文字 `#175CD3`；姓名 14px `#344054`；右侧箭头 16px |
| 用户下拉 | 宽 200px，`shadow-pop`，圆角 10px，padding 8px；菜单项「修改密码」「退出登录」每项 36px 高、圆角 8px、`0 12px`、图标 16px、hover 底 `#F2F4F7`，中间 1px `#E4E7EC` 分割线（上下 margin 4px） |

> **补一处冲突（C9）**：`content-plan` §2.1 要求下拉含「个人中心 / 修改密码 / 退出登录」**三项**，而 `design-spec` §5.7.3 明确下拉只有「修改密码 / 退出登录」**两项**，并注明 D5 冻结「个人中心不设独立路由，改密放进下拉」。我按 **design-spec 的两项**实现——因为「个人中心」在 D5 下既没有路由也没有内容，放上去只能点到一个空页面。若主理人要保留该项，请给出它的内容定义（目前 §5 契约里没有任何对应接口，仅 `#4 PUT /api/auth/password` 可用）。
| 修改密码 | 520px `el-dialog`，→ `PUT /api/auth/password`（#4）；新旧密码均 `show-password`；成功 Toast `密码已修改，下次登录请使用新密码` 并清 token 跳登录 |
| 退出登录 | `POST /api/auth/logout`（#3）→ 无论成败都清本地 `es:token` / `es:user`，`router.replace('/login')` |
| 身份切换 | **本期不做**（design-spec §5.7.3 标 P1，且后端无「切换视角签发 token」接口）。已在 §14 登记 |

### 4.4 内容区容器（ContentArea.vue）

| 项 | 值 |
|---|---|
| 背景 | `var(--es-page-bg)` = `#F5F7FA` |
| 最大宽 | **不限宽**（用户要求填满）；仅「报表说明段落」这类纯文字容器 `max-width: 960px` |
| 内边距 | 左右 **24px**（≤1279px 时 16px）；顶 16px（首屏含 KPI 卡）/ 24px（无 KPI 卡）；底 24px |
| 区块间距 | 卡片 ↔ 卡片 **16px**；大区块（KPI 区 → 图表区）**24px** |
| 卡片 | `background:#FFFFFF; border-radius:14px; border:1px solid #E4E7EC; box-shadow: 0 1px 2px rgba(16,24,40,.05); overflow:hidden; padding:16px`（KPI 卡 20px） |
| 表格/图片 | 放在卡片内，**自身不加圆角与外框**，只保留行间 1px `#E4E7EC`；禁止在表格卡上再画一遍边框（§10「最容易做走样第 1 点」） |
| 滚动条 | 4px，`#E4E7EC` 滑块，轨道透明 |

**每页标准骨架**（所有列表页必须长这样，禁止各页自创）：

```
PageHeader（H1 20px/600 + 副标题 13px + 右侧主按钮）
   ↓ 16px
[可选] AlertBar 44px 提示条
   ↓ 16px
工具栏卡（SearchBar + 右上主操作）  ← Tab 页这里是 segmented + 筛选
   ↓ 16px
表格卡（ProTable + 分页）
```

- 页内 `<h1>` 有且仅有一个，由 `PageHeader` 组件产出；卡片标题一律 `<h2>`；弹窗/抽屉标题 `<h3>`（§9-7）。
- 所有可交互元素继承 `.el-button:focus-visible { box-shadow: 0 0 0 3px rgba(37,99,235,.24) }`，禁止裸写 `outline:none`。

---

## 5. 状态管理（Pinia）

### 5.0 通用约定（四个 store 全部遵守）

| 项 | 约定 |
|---|---|
| 写法 | 一律 setup store：`defineStore('user', () => { ... })`，不用 options store（类型推导更好） |
| 持久化 | **手写**，不装 `pinia-plugin-persistedstate`；读写经 `utils/storage.ts` 的 `read<T>()` / `persist()`，`JSON.parse` 必须 try-catch，解析失败视为未登录 |
| 键集中 | 全部 key 来自 `LOCAL_KEYS = { TOKEN:'es:token', USER:'es:user', SIDEBAR:'es:sidebar' }`，禁止散落字符串 |
| UI 解耦 | store 内**不调用** `ElMessage`；Toast 由页面或拦截器负责，store 只返回结果/抛错 |
| 单向依赖 | `permission`/`app`/`dict`/`alert` 只读 `user`，`user` 不反向引用其他 store |

### 5.1 `stores/user.ts`（认证 + 权限）

| 类别 | 成员 | 说明 |
|---|---|---|
| state | `token: string` | 存 `localStorage[es:token]` |
| state | `tokenType: string` | 登录后填 `"Bearer"`（后端 #1 返回） |
| state | `expiresIn: number` / `expireAt: number` | `expireAt = Date.now() + expiresIn*1000`；**不做自动续期**（无 refresh 接口），到期即按 401 处理 |
| state | `userInfo: UserInfo \| null` | `{ id, username, realName, roleCode, roleName }`（#1/#2 的 `userInfo`） |
| state | `permissions: string[]` | 后端返回的权限码全集，按钮级唯一依据 |
| state | `menus: MenuTreeVO[]` | 菜单树（交给 permissionStore 消费） |
| state | `loaded: boolean` | 本次会话是否已用 #2 校验过 token |
| getter | `isLogin` | `!!token && !!userInfo` |
| getter | `isAdmin` / `roleCode` / `roleLabel` | `roleLabel` 优先取后端 `roleName`，为空时用 `ROLE_LABELS` 兜底为「系统管理员 / 仓管员 / 销售员」（术语 #24，界面一律中文全称） |
| getter | `displayName` / `initial` | 头像首字用 `realName` 首字符 |
| getter | `hasPermission(code)` / `hasAny(codes)` / `hasAll(codes)` | 按钮级核心 |
| action | `login(dto)` | → #1；写入 token/userInfo/permissions/menus 并持久化，`loaded = true` |
| action | `fetchUserInfo()` | → #2；刷新后校验 token；失败抛错由守卫转 `/login` |
| action | `logout()` | → #3；**无论成败**都清本地三项，`router.replace('/login')` |
| action | `updatePassword(dto)` | → #4；成功后清 token 并跳登录 |
| action | `reset()` | 清全部 state + localStorage |

> **刷新恢复流程**（App.vue `onMounted`）：读 `es:token` 与 `es:user` 写回内存 → 守卫第 3 步 `await fetchUserInfo()` 用真实服务端数据覆盖本地缓存。**本地缓存只用于消闪屏，永不作为权限判断依据**——防止有人手工改 localStorage 越权看到菜单（真越权仍被后端 403 拦）。

### 5.2 `stores/permission.ts`（菜单树）

| 类别 | 成员 | 说明 |
|---|---|---|
| state | `menus: MenuTreeVO[]` / `loaded: boolean` | |
| getter | `menuTree` | 按 `sort` 升序、仅保留 `permType ∈ {1,2}`、path 能在 `constants/menu.ts` 查到的一律保留、查不到 warn 后跳过 |
| getter | `breadcrumbMap: Record<string, string[]>` | `path → [一级名, 二级名]`，顶栏面包屑直接取 |
| action | `setMenus(menus)` | 由 userStore 登录后调用 |
| action | `ensureMenus()` | 为空时用 #2 补拉一次（解决 F5 刷新时 menus 丢失） |

### 5.3 `stores/app.ts`（界面状态）

| 类别 | 成员 | 说明 |
|---|---|---|
| state | `collapsed: boolean` | 初始读 `es:sidebar`，缺省 `false` |
| state | `breakpoint: 'xs'\|'sm'\|'md'\|'lg'\|'xl'` | 由 App.vue 唯一的 resize 监听写入 |
| state | `drawerVisible: boolean` | <1024px 时侧栏抽屉开合 |
| getter | `isHandheld` | `breakpoint === 'xs'` |
| action | `toggleCollapse()` / `setCollapsed(v)` | ≥1024px 时持久化用户选择；<1024px 不持久化（无意义） |
| action | `setViewport(width)` | 内部按 §7.1 断点计算 breakpoint，并推导 `collapsed` 默认值（1024–1279 默认 true） |

> `setViewport` 只在 `breakpoint` 变化时才写 store，避免 resize 风暴（配合 120ms 防抖）。

### 5.4 `stores/dict.ts`（下拉字典 + 静态常量）

| 类别 | 成员 |
|---|---|
| state | `categories: Option[]`（#7 `GET /api/categories/select`）、`lastLoadedAt: Record<string, number>` |
| getter | `categoryName(id)` |
| action | `load(key, force?)`（TTL **5 分钟**，过期重拉）、`invalidate(key)`、`clear()` |
| **不进 store** | 单位、单据状态、bizType、alertType、groupBy、日期档等**静态字典**放 `constants/dict.ts`（无 IO，不需要缓存），由 `useDict` 统一出口对外提供，调用方感知不到差别 |

静态字典清单（`constants/dict.ts`）：

| key | 值 |
|---|---|
| `UNIT_OPTIONS` | 常用 `个/箱/本/支/提/盒/罐/条/卡/kg`；控件开 `filterable allow-create`，允许自填（单位在库里是 `varchar(20)`） |
| `ORDER_STATUS_OPTIONS` | **4 项**：`{0:草稿, 1:待审核, 2:已完成, 3:已冲销}`（C6） |
| `BIZ_TYPE_OPTIONS` | `INBOUND→采购入库`、`OUTBOUND→销售出库`、`STOCKTAKE_PROFIT/STOCKTAKE_LOSS→盘点调整`、`REVERSE→单据冲销` |
| `ALERT_TYPE_OPTIONS` | `LOW→低于下限`、`HIGH→高于上限` |
| `GROUP_BY_OPTIONS` | `PRODUCT→按商品`、`CATEGORY→按分类`、`CUSTOMER→按客户`、`MONTH→按月` |
| `ROLE_LABELS` | `ADMIN→系统管理员`、`WAREHOUSE→仓管员`、`SALES→销售员` |

### 5.5 `stores/alert.ts`（顶栏预警角标）

| 类别 | 成员 | 说明 |
|---|---|---|
| state | `pendingCount: number \| null` / `lastSyncAt: number` | `null` = 未取过，不用 0 冒充（避免红点闪一下又消失） |
| action | `refresh()` | `GET /api/alerts` 传 `{ pageNum:1, pageSize:1, status:0 }`，取 `data.total`（#54）——不新增接口 |
| action | `decrement()` / `sync(n)` / `reset()` | 处理成功后本地减 1；dashboard 页加载后 `sync(alertPendingCount)` 复用同一份数据 |

> 三个角色都有 `alert:view`（§2.2），可安全调用；`pendingCount === 0` 时不渲染红点。

---

## 6. API 层设计

### 6.1 `src/api/request.ts`：实例与拦截器（**位置已统一，旧文 `utils/request.ts` 作废**）

**实例配置**

| 项 | 值 |
|---|---|
| `baseURL` | `import.meta.env.VITE_API_BASE \|\| '/api'`（Vite proxy → `http://localhost:8080`，对齐 §5.1） |
| `timeout` | 15000 |
| 默认 header | `Content-Type: application/json;charset=utf-8` |
| `withCredentials` | 不设（走 Bearer，不用 cookie） |

**请求拦截器（`fulfilled` 四件事，顺序固定）**

1. 注入认证：`config.headers.Authorization = \`${tokenType} ${token}\``（登录接口本身无 token 时不注入）；
2. **清洗 `params`**：`cleanParams()` 剔除 `undefined / null / ''`，避免 MyBatis-Plus 把空字符串当有效条件查出空列表（**高频踩坑点**）；
3. 若调用方传了 `signal`，透传给 axios（用于 `useTableQuery` 的竞态取消）；
4. `import.meta.env.DEV` 下打印 `method / url / params / body`。

**响应拦截器**

```
HTTP 非 2xx           → 网络层错误分支
取 data 作为 R<T>      → { code, message, data }
code === 0            → resolve(data)
code !== 0            → reject(new ApiError(code, message, data))
```

**错误码处理表**（照抄 §5.1，文案取 content-plan §2.5）

| code | 默认处理 | 展示文案 |
|:--:|---|---|
| `0` | 正常渲染 | — |
| `400` | `ElMessage.error(message)` | 后端 message（含首个错误字段描述） |
| `401` | 清 token → `router.replace('/login?redirect=' + encodeURIComponent(fullPath))` | `登录已过期，请重新登录` |
| `403` | `ElMessage.error` | `当前角色无此操作权限，请联系系统管理员` |
| `404` | `ElMessage.error(message)` | 后端 message |
| `409` | `ElMessage.warning(message)` | **后端 message 原样展示**（业务冲突必须是人话：库存不足要点名商品、编码重复要说哪个码） |
| `500` | `console.error` + `ElMessage.error` | `系统繁忙，请稍后再试` |
| 超时/断网 | `ElMessage.error` | `加载失败，请检查网络后重试` |

- Toast 规格按 design-spec §5.8.4：成功 3s；**错误 4.5s 且 `showClose: true`**；`grouping: true`，同时最多 3 条。
- **401 去重**：模块级 `isRedirecting` 标志，并发多个 401 只跳一次；跳前必须 `userStore.reset()`。

**局部接管开关**（`ApiRequestConfig` 扩展字段，这是让「全局统一」不与「例外场景」打架的关键）

| 字段 | 作用 | 典型场景 |
|---|---|---|
| `silentError?: boolean` | 全局不弹 Toast，错误交给调用方 | 出库审核的 409「库存不足」必须弹带「去采购入库」按钮的 Modal（content-plan P8） |
| `showSuccess?: string \| false` | 成功 Toast 文案；`false` 表示不弹 | 查询类接口一律不弹；写操作必带单号/对象名 |
| `loadingFlag?: Ref<boolean>` | 自动托管 loading，finally 置回 | 按钮 loading 与列表刷新统一写法 |

### 6.2 统一分页与响应类型（`types/common.ts`）

```ts
export interface R<T> { code: number; message: string; data: T }
export interface PageQuery { pageNum: number; pageSize: number }
export interface PageResult<T> { records: T[]; total: number; pageNum: number; pageSize: number; pages: number }
export interface Option<T = number> { id: T; label: string }        // 下拉项，统一包一层
export interface TreeOption { id: number; parentId: number; label: string; children?: TreeOption[] }
```

- 数组字段**固定叫 `records`**（§5.1，`ProTable` 只认这一个名字）；
- 默认 `pageSize = 20`，可选 `[10, 20, 50, 100]`（design-spec §5.4.7）；这与 §5.1 约定「默认 10」不一致处，**以 design-spec 为准**（分页控件默认 20），因为列表页 10 行太短。

### 6.3 api 文件清单（方法名 / 编号 / 出入参）

> 每个方法必须带 JSDoc 标注对应的 §5 编号（site-spec §7.3 要求），格式：`/** #31 新建入库单 */`。

| 文件 | 方法名 | HTTP + 路径 | §5# | 入参 | 出参 `data` |
|---|---|---|:--:|---|---|
| `auth.ts` | `login` | `POST /api/auth/login` | 1 | `{ username, password }` | `{ token, tokenType, expiresIn, userInfo{ id, username, realName, roleCode, roleName, permissions[], menus[] } }` |
| | `getUserInfo` | `GET /api/auth/userInfo` | 2 | — | 同 `userInfo` |
| | `logout` | `POST /api/auth/logout` | 3 | — | `null` |
| | `updatePassword` | `PUT /api/auth/password` | 4 | `{ oldPassword, newPassword }` | `null` |
| `dashboard.ts` | `getSummary` | `GET /api/dashboard/summary` | 5 | — | `DashboardVO`（见下） |
| `category.ts` | `getTree` | `GET /api/categories/tree` | 6 | `{ q? }` | `CategoryTreeVO[]` |
| | `getSelect` | `GET /api/categories/select` | 7 | — | `{ id, categoryName }[]` |
| | `create` / `update` / `remove` | `POST` / `PUT {id}` / `DELETE {id}` | 8/9/10 | `CategoryDTO` | `id` / `null` / `null` |
| `product.ts` | `getPage` | `GET /api/products` | 11 | `{ pageNum, pageSize, categoryId?, keyword?, status?, alertOnly? }` | `PageResult<ProductVO>` |
| | `getSelect` | `GET /api/products/select` | 12 | `{ keyword }` | `ProductSelectVO[]`（限 20 条） |
| | `getDetail` | `GET /api/products/{id}` | 13 | `id` | `ProductVO` |
| | `create` / `update` / `remove` | 14/15/16 | | `ProductDTO` | `id` / `null` / `null` |
| `supplier.ts` | `getPage` / `getSelect` / `getDetail` / `create` / `update` / `remove` | 17–22 | | `SupplierDTO` | `PageResult<SupplierVO>` 等 |
| `customer.ts` | 同上六个方法 | 23–28 | | `CustomerDTO` | `PageResult<CustomerVO>` 等 |
| `inbound.ts` | `getPage` | `GET /api/inbound-orders` | 29 | `{ pageNum,pageSize,status?,supplierId?,keyword?,startDate?,endDate? }` | `PageResult<InboundVO>`（**不含 items**） |
| | `getDetail` | `GET /api/inbound-orders/{id}` | 30 | `id` | `InboundVO`（**含 items**） |
| | `create` / `update` / `remove` | 31/32/33 | | `InboundDTO` | `id` / `null` / `null` |
| | `submit` | `POST /api/inbound-orders/{id}/submit` | 34 | `id` | `null` |
| | `audit` | `POST /api/inbound-orders/{id}/audit` | 35 | `{ pass, remark? }` | `null` |
| | `reverse` | `POST /api/inbound-orders/{id}/reverse` | 36 | `{ reason }` | `null` |
| `outbound.ts` | `getPage` / `getDetail` / `create` / `update` / `remove` / `submit` / `audit` / `reverse` | 37–44 | | `OutboundDTO` / `{pass,remark}` / `{reason}` | 37 含 `costAmount`/`grossProfit`（非 ADMIN 为 `null`） |
| `stocktake.ts` | `getPage` | `GET /api/stocktakes` | 45 | 分页 + `status,keyword,startDate,endDate` | `PageResult<StocktakeVO>`（不含 items） |
| | `create` | `POST /api/stocktakes` | 46 | `{ categoryId?, remark? }` | `id`（后端按商品生成明细） |
| | `getDetail` | `GET /api/stocktakes/{id}` | 47 | `id` | `StocktakeVO`（含 items） |
| | `saveItems` | `PUT /api/stocktakes/{id}` | 48 | `{ items:[{ id, quantity, remark? }] }` | `null` |
| | `remove` / `submit` / `audit` | 49/50/51 | | `{ pass, remark? }` | `null` |
| `inventory.ts` | `getStocks` | `GET /api/inventory/stocks` | 52 | `{ pageNum,pageSize,categoryId?,keyword?,alertOnly? }` | `PageResult<StockVO>` |
| | `getTransactions` | `GET /api/inventory/transactions` | 53 | `{ pageNum,pageSize,productId?,bizType?,startDate?,endDate? }` | `PageResult<TransactionVO>` |
| `alert.ts` | `getPage` | `GET /api/alerts` | 54 | `{ pageNum,pageSize,status?,alertType?,keyword? }` | `PageResult<AlertVO>` |
| | `handle` | `POST /api/alerts/{id}/handle` | 55 | `{ handleRemark }` | `null` |
| | `scan` | `POST /api/alerts/scan` | 56 | — | `{ scanned, added }` |
| `report.ts` | `getSalesSummary` | `GET /api/reports/sales/summary` | 57 | `{ startDate, endDate, groupBy?, pageNum?, pageSize? }` | `PageResult<SalesSummaryVO>` |
| | `getSalesTrend` | `GET /api/reports/sales/trend` | 58 | `{ startDate, endDate, type }` | `{ date, value }[]` |
| | `getProfitSummary` | `GET /api/reports/profit/summary` | 59 | `{ startDate, endDate }` | `ProfitSummaryVO` |
| | `getProfitList` | `GET /api/reports/profit/list` | 60 | `{ pageNum,pageSize,startDate,endDate,groupBy?, **trendGroupBy?('DAY'\|'MONTH')** }` | `PageResult<ProfitVO>`；**传 `trendGroupBy` 时额外返回 `trend: [{ groupKey, salesAmount, costAmount, grossProfit, grossProfitRate }]`** |
| `user.ts` | `getPage` / `create` / `update` / `remove` / `updateStatus` | 61–65 | | `UserDTO` / `{ status }` | `PageResult<UserVO>` 等 |
| `role.ts` | `getRoles` / `getPermissionTree` / `getRolePermissions` / `updateRolePermissions` | 66–69 | | `{ permissionIds[] }` | 见 §5.15 |
| `log.ts` | `getPage` | `GET /api/logs` | 70 | `{ pageNum,pageSize,username?,module?,success?,startDate?,endDate? }` | `PageResult<LogVO>` |

### 6.4 金额与数量的类型约定（易错点）

| 项 | 约定 |
|---|---|
| 类型 | 后端 `decimal` → JSON **number**，前端一律 `number`（不用 string，避免处处 `Number()`） |
| 展示 | 统一经 `utils/format.ts`：`money(1234.5) → '¥1,234.50'`（`¥` 与数字间不留空格）、`qty(100,'箱') → '100 箱'`、`percent(0.3083) → '30.83%'` |
| 负号 | 负数一律 **U+2212 `−`**（盘亏 `−3 箱`、缺口 `−7 箱`），不是连字符（design-spec §3.4） |
| 本地计算 | 明细行金额必须用 `utils/calc.ts` 的 `accMul/accAdd`（先 ×100 取整再除），**禁止** `18.9 * 3` 这种浮点相乘 |
| 合计口径 | **展示用后端返回的 `totalAmount`，不信任前端累加**；前端累加只用于录入时的即时反馈，提交后以列表/详情接口返回值为准——避免答辩时前端合计数与详情对不上 |
| `null` 安全 | `monthProfit` / `costAmount` / `grossProfit` 非 ADMIN 返回 `null`（§5.4 / §5.10），组件必须判空，UI 上**整张卡不渲染**，不是显示 `¥0.00` |

---

## 7. 通用组件清单

> 命名与 `: size` 全部走 `ElConfigProvider :size="'default'"` 全局注入，组件内部不再写 `size`（design-spec §5 开篇约定）。

### 7.1 `SearchBar`（筛选区）

| 项 | 内容 |
|---|---|
| 位置 | `components/search-bar/index.vue` |
| 用途 | 所有列表页顶部筛选，替代每页手写 `el-row/el-form` |
| Props | `modelValue: Record<string, any>`（双向筛选值）、`fields: SearchField[]`、`loading?: boolean`、`span?: number`（默认 6） |
| Emits | `update:modelValue`、`search`、`reset` |
| Slots | `actions`（右侧按钮槽，组件自带「搜索 / 重置」，额外按钮如「导出」放这里） |

字段定义（≤10 行）：

```ts
export type SearchFieldType = 'input' | 'select' | 'date' | 'date-range' | 'number';
export interface SearchField {
  prop: string; type: SearchFieldType; span?: number;
  label: string;                 // 不显示，只作为 placeholder 与 aria-label 来源
  options?: Option[];            // select 专用；远程 select 由页面自行传 Filterable Select
  placeholder?: string;          // 缺省由 label 生成
  clearable?: boolean;           // 默认 true
}
```

要点：
- 栅格 `el-row :gutter="16"`，每项 `el-col :xs="24" :sm="12" :md="8" :lg="6"`，日期范围项 `:sm="24" :md="12" :lg="8"`（对应 §7.2 的 1/2/3/4 项每行）；
- **不显示 label**，全部用 placeholder（§5.5.1）；
- 输入型字段在**失焦或回车**时触发；`input` 型还额外挂 300ms 防抖自动搜索（§12.4）；回车触发优先级最高；
- 重置不仅清空值，还要把 `date-range` 的数组清干净，并立即触发一次 `search`。

### 7.2 `ProTable`（表格 + 分页 + 空态 + 加载）

| 项 | 内容 |
|---|---|
| Props | `columns: ProColumn[]`、`request: (params: P & PageQuery) => Promise<PageResult<T>>`、`query?: Record<string, any>`（外部筛选值变化会自动回到第 1 页）、`rowKey?: string`（默认 `'id'`）、`selectable?: boolean`、`density?: 'default'\|'compact'`（列表页 default=48px 行高，明细区 compact=40px）、`autoLoad?: boolean`（默认 true）、`pageSizes?: number[]`（默认 `[10,20,50,100]`）、`defaultPageSize?: number`（默认 20） |
| Emits | `selection-change(rows)`、`loaded(result)`、`row-click(row)` |
| Slots | `toolbar`（表格上方左侧，放 Tab/segmented/主按钮）、`empty`、`operation`（操作列，自动 `fixed="right"`）、`<col-prop>` 自定义单元格 |
| 内部集成 | ① 首次进页骨架（延迟 300ms 才显示，防闪，§5.4.6）；② 翻页/搜索用 `v-loading` 遮罩 `rgba(255,255,255,.65)`；③ 空态保留表头、区高 200px；④ 分页 `background small layout="total,sizes,prev,pager,next,jumper"`，右对齐，`border-top: 1px #E4E7EC`，`padding: 12px 16px` |

`ProColumn`（在原生 `el-table-column` 属性之外新增两个）：

| 字段 | 说明 |
|---|---|
| `priority: 0 \| 1 \| 2` | 对应 design-spec §7.3：`1` 在 <1280px 隐藏，`2` 在 <1440px 隐藏，`0` 永不隐藏。由 `useBreakpoint` 计算 `visibleCols`，**用 `v-if` 而非 CSS `display:none`**（固定的宽度计算会错乱，§7.3 注） |
| `num?: boolean` | 数量/金额类置 true：自动右对齐 + `align="right"` + `.es-num` + 字重 600 |

> **排序能力说明（重要）**：§5.1 的分页入参**不含排序字段**（只有 `pageNum/pageSize`），因此 `ProTable` **默认关闭 `sortable`**。仅在「报表排行类」里对后端已排好序的列（如 `rank`、`amount` 降序）给视觉上的排序箭头但不发请求，且列名旁加 tooltip 说明排序口径。若需要真排序，见 §14-B1。

### 7.3 `StatusTag`（状态标签）

| 项 | 内容 |
|---|---|
| Props | `status: 0\|1\|2\|3`（单据）或 `value: string`（其他业务）、`kind: 'order' \| 'enable' \| 'stock' \| 'alert' \| 'biz'`、`text?: string`（最高优先级，覆盖一切）、**`label?: string`（接后端下发的 `statusLabel`）** |
| Emits / Slots | 无 / 无 |
| 依据 | 色值取自 `components/status-tag/map.ts` 一张映射表，design-spec §2.1 + §2.3 + §5.8.2 |

映射表内容：

| kind | value | 文案 | class | 圆点 | 文字 | 底 | 描边 |
|---|---|---|---|---|---|---|---|
| order | 0 | 草稿 | `es-tag--draft` | `#98A2B3` | `#475467` | `#F2F4F7` | `#D0D5DD` |
| order | 1 | 待审核 | `es-tag--pending` | `#F79009` | `#B54708` | `#FDF3E7` | `#F9C77D` |
| order | 2 | **已完成** | `es-tag--done` | `#12B76A` | `#067647` | `#E7F6EF` | `#9AE6B4` |
| order | 3 | 已冲销 | `es-tag--revoked` | `#F04438` | `#B42318` | `#FEE4E2` | `#FCA5A0` |
| enable | 1 / 0 | 启用 / 停用 | done / draft | | | | |
| stock | NORMAL / LOW / HIGH | 正常 / 预警 / 库存不足 | done / pending / revoked | | | | |
| alert | 0 / 1 | 未处理 / 已处理 | pending / done | | | | |
| biz | INBOUND 等 | 采购入库 / 销售出库 / 盘点调整 / 单据冲销 | §5.8.2 四行 | | | | |

规格：高 24px、padding `0 8px`、圆角 6px、12px/18px/500、`inline-flex`、圆点 6×6 与文字间距 6px。

**文案取值优先级（N1 落地，重要）**

| 序 | 来源 | 场景 |
|:--:|---|---|
| 1 | `props.text` | 页面明确要改写时（如库存状态单元格要写「积压」） |
| 2 | **`props.label`（后端 `statusLabel`）** | 单据列表渲染 `<StatusTag :status="row.status" :label="row.statusLabel" />` |
| 3 | `map.ts` 本地映射 | VO 没下发 `statusLabel` 时的回落（如 mock 数据、早期联调） |

> **口径保证**：无论走哪一级，status=2 的文案都是「已完成」、色都为绿 `#12B76A`；本地映射**不会**输出「已审核」，也不存在第五态。因此即使后端 `statusLabel` 暂未下发（§14.3-A18 未回写），界面依然符合 D7，**不会出现「后端字段还没下发就没有文案」的空窗期**。
> 色值**永不由后端下发**：颜色只由前端 `status → class` 映射决定，`statusLabel` 只影响文字。这样后端文案改了不会把配色带歪。

**硬约束（沿用）**：必须「色 + 文字」同时出现，**禁止**只用一个圆点；全站禁止在各页手写 `<el-tag :color>`（§5.8.1 / §9-2）。
**硬约束**：必须「色 + 文字」同时出现，**禁止**只用一个圆点；全站禁止在各页手写 `<el-tag :color>`（§5.8.1 / §9-2）。

### 7.4 `KpiCard`（112px 指标卡）

| Props | 说明 |
|---|---|
| `title: string` | 13px/20 `#667085` |
| `value: number \| string \| null` | 28px/36/600，`letter-spacing -0.4px`，强制 `.es-num`；`null` 时不渲染整卡（不是 0） |
| `prefix?: '¥'` / `suffix?: string` / `unit?: string` | 金额用 `¥`；单位 12px `#667085` |
| `tone: 'blue'\|'green'\|'orange'\|'purple'\|'cyan'` | 决定 40×40 圆角 10px 图标块底色与图标色、以及数值颜色（§5.3） |
| `icon?: Component` | 20×20 |
| `trend?: { value: number; label: string }` | `↑ 12.4%` 绿 `#067647` / `↓ 8.2%` 红 `#B42318`，箭头 12px，与文字 4px，后接 `#98A2B3` 说明 |
| `clickable?: boolean` | hover `shadow-card-hover` + `translateY(-1px)` |
| Emits | `click`（`clickable` 时卡片 `role="button"`、`tabindex="0"`、支持回车） |

四卡默认配色（§5.3）：蓝 `#2563EB`/`#EAF1FF`、绿 `#12B76A`/`#E7F6EF`、橙 `#F79009`/`#FDF3E7`、紫 `#7A5AF8`/`#F4F0FF`、青 `#06AED4`/`#E5F7FB`。

### 7.5 `PageDrawer`（720px 抽屉壳）

| 项 | 内容 |
|---|---|
| Props | `modelValue: boolean`、`title: string`、`width?: number`（720 默认 / 筛选类 480）、`loading?: boolean`、`footer?: boolean`、`confirmText?`、`cancelText?`、`destroyOnClose?: boolean`（默认 true，保证表单态不串页） |
| Emits | `update:modelValue`、`confirm`、`closed` |
| Slots | `default`（body）、`header-extra`（标题右侧，放状态标签）、`footer` |
| 规格 | `direction="rtl"`，左侧两角 14px，Header `20px 24px` + 下边线，Body `24px` 可滚动，Footer `16px 24px` + 上边线右对齐，遮罩 `--es-mask` |
| 无障碍 | `aria-labelledby` 指向标题节点；依赖 EP 默认 `trap-focus`；关闭后焦点回到触发元素（§9-10） |

### 7.6 `FormDialog`（480/520/720/880px 弹窗壳）

| 项 | 内容 |
|---|---|
| Props | `modelValue`、`title`、`width?: 480\|520\|720\|880`（用途见 §5.6.1 档位表）、`submitting?: boolean`、`confirmText?`（默认 `保存`）、`cancelText?`（默认 `取消`）、`closeOnClickModal?: boolean`（**表单类默认 false**，防误关）、`showFooter?: boolean` |
| Emits | `update:modelValue`、`confirm`、`cancel` |
| Slots | `default`、`footer` |
| 规格 | 圆角 14px `overflow:hidden`；Header `20px 24px`，关闭按钮 32×32；Body `0 24px 24px`，`max-height: calc(100vh - 280px)` 超出滚动；Footer `16px 24px` 上边线右对齐，按钮间距 8px |
| 按钮顺序 | 从右到左：`主操作 → 取消`（content-plan §2.2） |
| 职责边界 | 组件**不含表单**，只管壳 + `submitting` 时的按钮 loading；校验由调用方拿到 `el-form` ref 做，成功后自行关闭（`v-model` 由父组件控制） |

### 7.7 `OrderStepBar`（单据状态流转条）

| 项 | 内容 |
|---|---|
| Props | `status: 0\|1\|2\|3`、`orderNo?: string` |
| 节点 | `草稿 → 待审核 → 已完成`（C1 四态）；`status===3` 时**第 3 个节点替换为红色「已冲销」**并终止后续（对齐 design-spec §8.2 说明） |
| 计算 | `active = status === 3 ? 2 : status`；`finish-status="success"`；`align-center` |
| 规格 | 圆点 28×28 字号 13px/500；未完成 `#F2F4F7` + `#D0D5DD` 边 + `#667085` 字；进行中底 `#2563EB` 白字；已完成底 `#EAF1FF` `#175CD3` 14×14 对勾；连线 2px（已完成 `#2563EB` / 未完成 `#E4E7EC`）；标题当前步 `#175CD3` 600 / 已过 `#344054` 500 / 未到 `#98A2B3` 400 |

### 7.8 `GoodsSelectDialog`（商品远程搜索选择）

| 项 | 内容 |
|---|---|
| Props | `modelValue: boolean`、`multiple?: boolean`（默认 true，支持批量加行）、`excludeIds?: number[]`（已在明细里的商品置灰，防重复行）、`title?: string`（默认 `选择商品`） |
| Emits | `update:modelValue`、`confirm(rows: ProductSelectVO[])` |
| 数据 | `GET /api/products/select?keyword`（#12，后端限 20 条）；**keyword 输入防抖 300ms**；首次打开默认拉空关键词前 20 条 |
| 交互 | 弹窗 **720px**，内嵌 5 行表格；选中行高亮，支持多选 `type="selection"`；**回车选中当前行并把焦点移到下一行的数量输入框**（明细录入提速关键点，site-spec §8 摩擦点）；双击行直接确认 |
| 显示列 | 商品编码（`.es-num`）/ 商品名称 / 规格 / 单位 / 销售单价 / 账面库存（`quantity`，库存不足或低于阈值时着色） |
| 空态 | `没有找到匹配的商品` + 「换个关键词试试」（不在 content-plan §2.4 清单内时用通用搜索无结果版文案） |

### 7.9 `AuditDialog`（审核通过 / 驳回）

| 项 | 内容 |
|---|---|
| Props | `modelValue`、`mode: 'pass' \| 'reject'`、`orderNo: string`、`bizLabel: '入库单' \| '出库单' \| '盘点单'`、`submitting?: boolean` |
| Emits | `update:modelValue`、`confirm(payload: { pass: boolean; remark?: string })` |
| pass 模式 | 480px，`确认审核通过？` + 后果说明 + 主按钮 `审核通过` / 次按钮 `再看看`（content-plan §2.2） |
| reject 模式 | 480px，必填**驳回意见** textarea（min 5 字）、主按钮 `驳回`（危险色文字按钮）/ 次按钮 `取消`；意见为空或过短拦截文案照抄 content-plan §2.2 |
| 硬要求 | 意见框与驳回按钮**同在一个弹窗**，不做二次跳转；提交成功后不需要 Toast，由列表刷新体现；驳回原因必须能在详情抽屉的审批记录区看到（后端 `auditRemark` + `auditByName` + `auditTime` 渲染） |

### 7.10 `ConfirmDialog` / `DeleteConfirmDialog`（二次确认）

| Props | `modelValue`、`variant: 'delete' \| 'reverse' \| 'execute' \| 'adjust'`、`title: string`、`consequence: string`、`confirmText`、`cancelText`、`submitting?` |
|---|---|
| Emits | `update:modelValue`、`confirm`、`cancel` |
| 规格 | 480px；正文前 40×40 圆形警示块：删除/冲销 `#FEE4E2` 底 + `#F04438` 感叹号；执行类 `#EAF1FF` 底 + `#2563EB` 对勾 |
| 三要素（content-plan §2.5 硬要求） | ① 操作对象名 ② 会发生什么 ③ 是否可撤销，缺一不可 |
| 次按钮文案 | 删除/冲销 → `取消`；入库/出库执行 → `返回修改`；盘点 → `再核对一下` |
| `DeleteConfirmDialog` | 薄封装：接收 `name` 与后果说明自动生成标题 `删除「xxx」？`，主按钮 `确认删除`（`#D92D20` 实心） |

### 7.11 `EChart`（图表统一壳）

| 项 | 内容 |
|---|---|
| Props | `option: EChartsOption`、`height?: number`（默认 280，利润组合图 320）、`loading?: boolean`、`ariaLabel?: string` |
| 内部 | `echarts.init(el, 'es')`（主题在 `plugins/echarts.ts` 注册，`ES_PALETTE` 主题色写在 `theme/palette.ts`）；`ResizeObserver` + 120ms 防抖 `resize()`；`onBeforeUnmount` 必 `dispose()` |
| 深合并 | `option` 变化时用 `setOption(option, true)`（`notMerge: true`），避免上一次的数据结构残留导致脏图 |
| 无障碍 | 容器 `role="img"` + `aria-label`（§9-5）；`prefers-reduced-motion` 时 `animation: false` |
| 空数据 | **由页面用 `v-if` 控制**：无数据不渲染 `EChart`，改渲染空态引导卡（§6.8-1） |

### 7.12 辅助组件（同样必须抽，否则 15 页会各写一遍）

| 组件 | 用途 | 关键 props |
|---|---|---|
| `PageHeader` | H1 + 副标题 + 右侧操作区；**唯一产出 `<h1>` 的地方** | `title`、`subtitle?`、slot `actions` |
| `AlertBar` | 44px 顶部提示条 | `variant: 'danger'\|'warning'\|'info'`、`closable?`、slot `action`（「查看全部」） |
| `EmptyState` | 三形态空态：`generic`（通用）/ `search`（搜索无结果）/ `ok`（绿色对勾：预警页、待审核列表） | `variant`、`title`、`desc`、`hint?`、`actionText?`；Emits `action` |
| `NumText` | 金额/数量/百分比/成本格式化输出，**唯一出口**，自动 `.es-num` | `value`、`kind: 'money'\|'qty'\|'percent'\|'cost'`、`unit?`、`positiveClass?`（正负着色）；`'cost'` 为 §10.2.1 A 档（4 位展示），其余见同表 |
| `PermissionTreeTransfer` | 角色权限勾选（用户管理 Tab2） | `tree: PermissionTreeVO[]`、`modelValue: number[]`、`disabled?`；内部 `el-tree` `show-checkbox` `node-key="id"` |

---

## 8. 页面级设计（15 页逐个：P01 登录 + 14 个业务页；§8.15 是「不做页」的占位说明）

### 8.0 通用约定（后面每页只写差异，重复内容一律引本节）

#### 8.0.1 列表页标准组件树

```
<PageHeader :title :subtitle>            ← 唯一 <h1>
  <template #actions> 主按钮（新增 xx）  ← v-permission="xxx:edit"
<AlertBar v-if="需要提示" />              ← 仅预警页、被驳回单据详情
<el-card>
  <SearchBar v-model :fields @search @reset>
    <template #actions> 额外按钮 </template>
  </SearchBar>
</el-card>
<el-card>
  <ProTable :columns :request :query>
    <template #toolbar> segmented Tab / 批量操作 </template>
    <template #operation="{ row }"> 行操作按钮组 </template>
  </ProTable>
</el-card>
<FormDialog | PageDrawer>                ← 新建/编辑/详情
<ConfirmDialog>                          ← 删除、冲销
```

- 页头副标题通常是「共 N 条，其中 M 条待处理」这类口径说明（content-plan 各页有明确句子）。
- 行操作列**永远 `fixed="right"`**；宽度 2 个按钮 140px / 3 个 200px / 4 个 260px（§5.4.4）。
- 操作按钮超过 3 个时，把次要项收进「更多 ▾」下拉，保证 ≤1280px 不溢出。

#### 8.0.2 单据主子表（`order-form-drawer`，入库 / 出库 / 盘点共用 880×640）

```
╔ 新建入库单 ─────────────────────────────────────── [×] ╗   Header 56px
║ ┌ 基本信息 ─────────────────────────────────────────┐  ║
║ │ 单据号(只读 #F9FAFB 底) │ 往来对象* │ 单据日期* │ 制单人(只读) │ el-col span=6 ×4
║ └───────────────────────────────────────────────────┘  ║
║ ┌ 商品明细 ─────────────────── [＋ 添加商品] ───────┐  ║   OrderItemTable：表头 40 / 行高 56 / 斑马 #F9FAFB
║ │ …行内输入…                                        │  ║
║ │ ＋ 添加商品（全宽虚线按钮 40px，#A9C6FB 虚线）     │  ║
║ ├ 合计 3 种商品 · 总数量 128 · 总金额 ¥2,304.00 ────┤  ║   汇总条 56px，底 #F9FAFB
║ └───────────────────────────────────────────────────┘  ║
║ 备注 [textarea 80px]                                   ║
╠═════════════════════════════════════════════════════════╣
║              [保存草稿] [提交审核] [取消]   ← 右对齐 64px║
╚═════════════════════════════════════════════════════════╝
```

| 差异项 | 采购入库 | 销售出库 | 库存盘点 |
|---|---|---|---|
| 往来对象 | 供应商（#18 select + 「＋ 新建」内联） | 客户（#24 select + 「＋ 新建」） | 无（显示「盘点范围」只读） |
| 明细对象来源 | `GoodsSelectDialog`（#12） | 同左 | **后端按商品自动生成，不可增删**（#46/#47） |
| 可用库存列 | 无 | **有**（只读，来自 `quantity`） | 账面数列（只读 `bookQuantity`） |
| 单价列默认 | `purchasePrice` | `salePrice` | 参考进货价（只读） |
| 数量输入意义 | 采购数量 | 出库数量 | **实盘数** |
| 差异列 | 无 | 无 | `diffQuantity`（自动算，± 着色） |
| 底部主按钮 | `保存草稿` + `提交审核` | 同左 | `保存实盘数` / `下一步` |
| 提交接口 | #31/#32、#34 | #39/#40、#42 | #46、#48、#50 |

**明细行输入控件**（统一规定）：
数量 → `el-input-number`，`:controls-position="'right'"`，`:precision="3"`，`:min="0.001"`，步进 1；
单价 → 同款，`:precision="2"`，`:min="0"`，`:step="0.5"`。
**为什么不放在控件里显示 ¥ 与单位**：EP `el-input-number` 没有 prefix/suffix 插槽，硬塞会产生 1px 抖动与对齐错误。因此 **¥ 与单位写在 label/表头**（「采购单价（¥）」「数量（箱）」），对外（userName 列展示）才用 `NumText` 带符号。这是本设计的一处明确取舍。

#### 8.0.3 单据按钮状态机（`biz_order.status` × 角色）

| status | ADMIN | WAREHOUSE | SALES | 禁用时的 `title` 说明 |
|:--:|---|---|---|---|
| **0 草稿** | 编辑 / 删除 / 提交审核（入库+出库） | 仅**入库**：编辑 / 删除 / 提交审核；出库无此权限 | 仅**出库**：编辑 / 删除 / 提交审核；入库无此权限 | — |
| **1 待审核** | 查看详情 / 审核通过 / 驳回 | 详情；**出库**：审核通过 / 驳回；入库：无操作权 | 详情；无审核权（按钮不渲染） | `待审核单据不可编辑，请先驳回后再修改` |
| **2 已完成** | 查看详情 / **冲销** | 查看详情 | 查看详情 | `已完成单据不可编辑，如需变更请冲销后重新开单` |
| **3 已冲销** | 查看详情 | 查看详情 | 查看详情 | 整行 `#98A2B3` 文字 + `#F9FAFB` 底（§5.4.3） |

配套约束：
1. 编辑/删除**只对 status=0**开放；审核动作**只对 status=1**；冲销**只对 status=2**（§4.6，后端同样强校验）。
2. **动作失败一律以后端 409 为准**，成功后立刻刷新列表并回写行状态。

> **D30 · 冲销的 409 优先级与文案（P07 采购入库 / P09 销售出库通用）**
> 后端按此顺序判，前端**两条都直出 `ElMessage.error(res.message)`，不自己拼文案、不做条件分支改文案**：
> | 顺序 | 规则 | 后端 message 原文 |
> |:--:|---|---|
> | **先** | **BR-RV-03** | `冲销将导致库存为负，请先处理相关出库单据` |
> | **后** | **BR-RV-07** | `单据数据异常，冲销已终止，请联系管理员核查（差异 X.XXXX）` |
>
> 两条文案**必须可区分**（现场能听出是哪条）。前端侧的唯一义务是**别把两条揉成一句**——`ConfirmDialog` 里那句通用的 `确定冲销这张单据吗？` 是**事前确认文案**，与 409 的**事后错误文案**是两个位置，不要互相套用。

> 🚨 **演示第 12 步的两幕冲销：顺序固定，不能反（detail-design / arch 发现）**
> **先冲销入库单（预期 409）→ 再冲销出库单（预期成功）。**
>
> | 幕 | 动作 | 预期 | 命中规则 |
> |:--:|---|---|---|
> | **第 1 幕** | 冲销**入库单**（`admin`） | **409** | **BR-RV-03** `冲销将导致库存为负，请先处理相关出库单据` |
> | **第 2 幕** | 冲销**出库单**（`admin`） | **成功** + 产生 `+185` REVERSE 流水 | — |
>
> **反过来做会静默错**：若先冲销出库单，库存先被顶回 198，则 `Q_B = 198 − 100 = 98 ≥ 0`，**BR-RV-03 不命中**，改由 **BR-RV-07** 报 `单据数据异常，冲销已终止，请联系管理员核查（差异 X.XXXX）`——**两条都还是 409、页面上都显示"操作失败"，但话术与画面完全对不上**。
> **这是最难发现的一类错**：状态码对、错误态对、刷新逻辑对，只有**文案串了**；不看文案根本发现不了，而答辩现场恰恰是照着文案讲的。
> 前端侧的自保动作：第 12 步的 Toast 文案**逐字按上表核对**，出现「数据异常」时立刻意识到顺序反了，而不是以为系统有问题。

3. content-plan §3.1 提到的「撤回」**本期不做**——§5 契约里没有撤回接口。
4. 「仓管员不能改账单金额」（§2.2 原则 2）：本设计不需要额外开关——WAREHOUSE 没有 `outbound:edit`、SALES 没有 `inbound:edit`，交叉场景在权限层已不存在。
5. 审核通过 / 冲销按钮必须加 `loading` + 提交期间 `disabled`，**双击重复过账由后端 `UPDATE ... WHERE status=1` 兜底**（§6.3）。

#### 8.0.4 角色 × 权限码速查（按钮渲染的唯一依据）

| 能力 | 权限码 | ADMIN | WAREHOUSE | SALES |
|---|:--:|:--:|:--:|:--:|
| 商品 CRUD | `product:create/update/delete` | ✔ | ✔ | ✘（只有 `product:list`） |
| 分类编辑 | `category:edit` | ✔ | ✘ | ✘ |
| 供应商编辑 | `supplier:edit` | ✔ | ✔ | ✘ |
| 客户编辑 | `customer:edit` | ✔ | ✘ | ✔ |
| 入库制单 | `inbound:edit` / `inbound:submit` | ✔ | ✔ | ✘ |
| 入库审核 / 冲销 | `inbound:audit` / `inbound:reverse` | ✔ | ✘ | ✘ |
| 出库制单 | `outbound:edit` / `outbound:submit` | ✔ | ✘ | ✔ |
| 出库审核 | `outbound:audit` | ✔ | ✔ | ✘ | **BR-OUT-10 / D16** |
| 出库冲销 | `outbound:reverse` | ✔ | ✘ | ✘ | **冲销仅 ADMIN（D16）** |
| **盘点建单 / 录实盘数** | `stocktake:edit` | ✔ | ✔ | ✘ | 含 `#46` 建单、`#48` 保存、`#49` 删草稿、`#50` 提交 |
| **盘点审核 / 驳回** | `stocktake:audit` | ✔ | **✘（D19）** | ✘ | **已收紧**：原 §5.2 授权给 ADMIN+WAREHOUSE，D19 收回为仅 ADMIN，防「自己盘自己审」 |
| **预警手动扫描** | `alert:scan` | ✔ | ✔ | ✘ | ⚠️ **不受 D19 影响，别跟着收窄**。D19 只动盘点审核权；扫描是仓管的日常动作，收窄会让 WAREHOUSE 拿不到「手动扫描」按钮 |
| 库存查看 / 流水 | `inventory:view` / `transaction:view` | ✔ | ✔ | ✔（只读）/ ✘ |
| 预警处理 / 扫描 | `alert:handle` / `alert:scan` | ✔ | ✔ | ✘（只有 `alert:view`） |
| 报表 | `report:sales` / `report:profit` | ✔ / ✔ | R / ✘ | ✔ / ✘ |
| 系统 | `user:list/edit`、`role:edit`、`log:view` | ✔ | ✘ | ✘ |

#### 8.0.5 明细行校验通用规则

| 场景 | 规则 | 文案 |
|---|---|---|
| 明细为空 | 提交前拦截 | `请至少添加 1 个商品` |
| 数量为空 / ≤0 | 失焦即校验 | `数量必须大于 0` |
| 数量精度 | 小数位 ≤3（`decimal(14,3)`）；单位为「个/箱」这类整数单位时自动取 0 位小数（按商品档案 `unit` 判定） | `数量最多保留 3 位小数` |
| 单价为空 | 商品选中后自动带出，若清空 | **`单价不能为空`**（D21 标准文案）；content-plan P6/P8 的「请输入采购单价 / 请输入销售单价」改作 **placeholder 与空态引导**，不再作为校验错误文案 |
| 单价 < 0 | | **`单价不能为负数`**（D21 标准文案） |
| **单价 = 0** | **允许**（D21） | 不拦截、不报错，用于赠品入库 / 0 元出库。**任何地方都不得出现「单价必须大于 0」的文案或校验**——会误伤这两个场景 |
| 同一商品重复行 | 加商品时按 `excludeIds` 置灰；手工改选重名时 | `该商品已在明细中，请直接修改数量` |
| 出库数量 > 可用库存 | 输入框即时错误态 + 下方 12px 红字（提交不拦截，由后端最终判决） | `可用库存仅 87 箱`（design-spec §5.5.4） |

> 行金额 `amount = unitPrice × quantity` 用 `accMul` 计算并 `toFixed(2)`；**提交后以接口返回的 `totalAmount` 为准**，不信任前端累加（§6.4）。

#### 8.0.6 三态文案默认模板

| 态 | 默认表现 | 文案来源 |
|---|---|---|
| 加载中 | 首次：骨架（>300ms 才显示）；翻页/搜索：`v-loading` 遮罩 | — |
| 空（未搜过） | `EmptyState variant="generic"` | content-plan §2.4 每页一行，**照抄不许自造** |
| 空（搜过无结果） | `EmptyState variant="search"` | `没有找到匹配的结果` / `换个关键词，或点「重置」看全部` / 按钮 `重置` |
| 空（好消息） | `EmptyState variant="ok"` | 库存预警、待审核列表专用（96×96 绿圈对勾） |
| 错误 | 卡片内错误块 + 次按钮 `重试` | `加载失败，请检查网络后重试` |

#### 8.0.7 明细提交语义（D11：这套最容易写混）

`biz_order_item` **没有 `del_flag`**（D11），明细不做行级软删除。但**三类单据的 DTO 长得不一样**，抽屉虽然是同一个，提交时必须按类型分两种写法：

| 单据 | item DTO | 是否带 `id` | 后端行为 | 前端写法 |
|---|---|:--:|---|---|
| 采购入库 / 销售出库 | `{ productId, quantity, unitPrice, remark }`（§5.9/§5.10） | **不带**（§5 的 `InboundItemDTO`/`OutboundItemDTO` 明确无 id 字段） | `DELETE FROM biz_order_item WHERE order_id=?` 后整批 insert | 每次提交**整份当前明细数组**，不带 `deleted/isDeleted` 之类的标记字段；「删除行」= 本地数组 `splice`，无需、也不能靠标记字段表达 |
| 库存盘点 | `{ id, quantity, remark }`（§5.11 #48） | **带** | 按 id 逐行 update | 明细必须先由 `#46/#47` 拿到带 `id` 的 items，原样回填 id 后提交；**不可增删行**（后端按商品生成） |

由此产生三条硬规则，写进 `order-form-drawer/useOrderItems.ts`：

1. **编辑单据一律走「详情 → 变更 → 整份提交」**：不能用列表行数据（`InboundVO` 列表**不含 items**，§5.9 #29），否则 PUT 会把明细提交成空数组，单据被改空。
2. **序列化的 items 必须是纯净化后的对象**：入库/出库剥离 `id/productName/spec/unit/amount` 等 VO 仅有字段（只留 DTO 四字段），盘点剥离 `bookQuantity/diffQuantity/productName`。**多传字段本身无害，但漏传 `id`（盘点）或误传 `id`（入库出库）会直接踩坑**——所以宁可显式 map 出 DTO，不要 `{...row}` 一把梭。
3. **行序即 `sort`**：后端按数组顺序写 `sort`，前端保持用户在界面上的行顺序（盘点单尤其重要——盘点表是按商品顺序打印的）。

---

### 8.1 P01 登录页 `/login`

**① 组件树**
```
views/login/index.vue
├─ LoginHero（左，480×360 插画 + 「存易通」+ EasyStock + slogan）
└─ LoginPanel（右）
   ├─ h1 / h3 账号登录
   ├─ el-form（账号 / 密码）
   ├─ el-button 登录（large 40px）
   └─ DemoAccountBar（三个一键填充文字按钮 + 说明）
      └─ v-if="import.meta.env.VITE_DEMO_ACCOUNT_ENABLED === 'true'"   ← **D28：整块控制渲染**
```

> **页面顶部注释（必须原样保留，删了就是缺陷）**
> ```html
> <!-- 演示环境专用，正式部署需移除 ——
>      关闭方式：.env.production 设 VITE_DEMO_ACCOUNT_ENABLED=false 后重新构建。
>      纯前端能力：只把已知账号密码填进表单，不调用任何后端接口；后端不引入 demo.* 配置（D28）。 -->
> ```

**② 接口**：`#1 POST /api/auth/login`（响应含 token / userInfo / permissions / menus）。
刷新后恢复会话：`#2 GET /api/auth/userInfo`（在路由守卫第 3 步）。

**③ 交互与按钮**

| 元素 | 行为 |
|---|---|
| 三个演示账号按钮 | 点击同时填 `username` + `password`，焦点落到密码框并 Toast `已填入「王刚」的账号，请输入密码登录` |
| **一键填充的开关键名（D28）** | `v-if="import.meta.env.VITE_DEMO_ACCOUNT_ENABLED === 'true'"`，**整块控制渲染**——关闭后三个按钮在 DOM 里整体消失，**不是置灰、不是 `disabled`**。~~`VITE_ENABLE_DEMO_ACCOUNT`~~ 旧键名作废 |
| 登录按钮 | loading 文案 `登录中…`；成功后 `await login()` → `await permissionStore.ensureMenus()` → `router.replace(redirect \|\| '/dashboard')` |
| 忘记密码 | **不提供**（本期无找回流程，避免点了没反应） |

**④ 校验**：`username` 必填，4–20；`password` 必填，6–20；失焦即校验。

**⑤ 三态**：按钮 loading；登录失败展示后端 message（401/403/409 统一走拦截器）；网络错误 `加载失败，请检查网络后重试`。

**⑥ 易错点**
1. **必须先 await 完 menus 再跳转**，否则动态菜单未就绪会渲染出空侧栏。
2. content-plan 要求「账号或密码错误，还可尝试 4 次」以及「5 次锁定 10 分钟」——**§5 契约的响应体里没有剩余次数字段**。本期把后端 `message` 原样展示，兜底默认文案 `账号或密码错误`。若要做计数，需后端补字段（§14-A3）。
3. token 存 `localStorage`（8 小时有效期，§5.3），不用 sessionStorage——答辩会频繁切账号，session 会被标签页隔离误伤。
4. `<html lang="zh-CN">`、`title` 与 Logo 三处必须同为「存易通」（content-plan §1.1 自查点）。
5. **D28 的三条硬约束**：① 键名必须是 `VITE_DEMO_ACCOUNT_ENABLED`（dev=true / prod=false），**环境变量是字符串**，判断要写 `=== 'true'` 而不是 `=== true` 或 `!!`（`'false'` 会被判为真，这是最常见的一处踩坑）；② `env.d.ts` 的 `ImportMetaEnv` 必须显式声明该键，否则 `vue-tsc` 会报类型错误；③ **后端不引入任何 `demo.*` 配置项**——一键填充只做「把已知账号密码填进表单」，不调用任何后端接口，D9 已定不预置数据，三个演示账号是页面上由管理员录入的，后端无从「提供」账号，加后端开关只会多一处答辩时要解释的死配置（D28 原文理由）。

---

### 8.2 P02 工作台 `/dashboard`

**① 组件树**
```
PageHeader?（无 H1 边框约束，直接用 WelcomeBar 替代）
├─ WelcomeBar 1152×64     「下午好，王刚」+ 当日提示
├─ KpiCard ×4              el-row gutter16 + el-col span6（≤1279 时 span12 变 2×2）
├─ el-row：TrendChart 图卡(col 16) + TopProductBar(col 8)
└─ el-row：AlertListCard(col 14) + TodoTaskCard(col 10)
```

**② 接口**：`#5 GET /api/dashboard/summary` 一次性拿全：`todaySalesAmount`、`todayOrderCount`、`monthSalesAmount`、`monthProfit`、`stockTotalAmount`、`alertPendingCount`、`pendingAuditCount`、`trend[]`（近 7 日）、`topProducts[]`（近 30 日 TOP5）、`todoList[]`。

**③ 四张卡的角色裁剪**

| 卡位 | ADMIN | WAREHOUSE | SALES |
|---|---|---|---|
| 1 | 本月销售金额 `monthSalesAmount`（蓝，可跳销量报表） | 今日库存总值 `stockTotalAmount`（蓝） | 本月销售金额（蓝） |
| 2 | 本月毛利 `monthProfit`（绿，副文毛利率） | 今日销售额 `todaySalesAmount`（青 `#06AED4`） | 我的销售单 `todayOrderCount`（紫） |
| 3 | 库存预警 `alertPendingCount`（橙，可跳 `/inventory/alert`） | 同 ADMIN | 同 ADMIN（只读） |
| 4 | 待审核单据 `pendingAuditCount`（紫，可跳对应单据列表） | 同 ADMIN | 隐藏（SALES 无审核权） |

> **与设计稿的偏离必须说明**：design-spec §5.3 给 WAREHOUSE 的「本月销售数量 / 待入库采购单」两项，**§5.4 的响应体里没有对应字段**（无销售数量、无待入库计数）。我不自造字段，改用同样来自 `#5` 的 `stockTotalAmount` / `todaySalesAmount` 顶替，语义仍然贴合仓管。若确需原设计，请后端补两个字段（§14-A2）。
> 另需后端确认：`#5` 对 SALES 是否按 D10「仅本人单据」过滤（我方按过滤实现，不会在前端加查询参数）。

**④ 图表**：`trend` → 折线带面积渐变 280px（单系列固定 `#2563EB`，`smooth:false`）；`topProducts` → 横向单色柱 280px。**空数据不渲染图表**，改渲染引导卡（<code>本月暂无销售数据 / 有出库记录后才能统计销量 / 去开第一张销售单</code>，照抄 content-plan §2.4 销量报表行）。

**⑤ 三态**：整页首次骨架；单区块单独空态；`#5` 失败时整页错误块 + `重试`（重发同一请求）。

**⑥ 易错点**
1. `monthProfit` 在非 ADMIN 下为 `null`（§5.4）——**整张卡不渲染**，不是显示 `¥0.00`。
2. KPI 卡数字必须 `.es-num`（tabular-nums），否则 demo 时数量从 100 跳到 13 会横向抖动 2–3px（design-spec 收尾第 2 点）。
3. `todoList[].url` 直接用于 `router.push`，需做白名单校验（`url` 必须以 `/` 开头且存在于静态路由表），防脏数据把用户带到 404。

---

### 8.3 P03 商品管理 `/base/product`

**① 组件树**：标准列表页 + `FormDialog`(720px 两列) + `ConfirmDialog`(delete) + `PageDrawer`(查看流水，**复用 §5.6.3 的 TransactionDrawer 结构**)。

**② 接口**：`#11` 分页、`#12` 明细选商品、`#13` 详情、`#14/#15/#16` 写、`#6/#7` 分类树与下拉、`#53` 查看流水。

**③ 列与角色**

| 列 | ADMIN / WAREHOUSE | SALES（只读） | 优先级 |
|---|---|---|:--:|
| 商品编码 / 商品名称 / 账面库存 / 状态 / 操作 | ✔ | ✔ | P0 |
| 分类 / 销售单价 / 预警阈值 | ✔ | ✔ | P1（<1280 隐藏） |
| 单位 / **采购单价** | ✔ | **隐藏**（content-plan P2 明确要求） | P2（<1440 隐藏） |
| 操作：编辑 / 删除 / 查看流水 | `v-permission product:update/delete` | 仅「查看流水」 | — |

- 主按钮 `新增商品`（`product:create`），SALES 不渲染。
- 行操作「查看流水」→ `PageDrawer` 720px，内含该商品的 `#53` 流水表（8 列、行高 48px、顶部商品名 + SKU + 当前账面库存大字 20px，结构照 design-spec §5.6.3）。

**④ 校验规则**

| 字段 | 规则 | 文案 |
|---|---|---|
| `productCode` | 必填（`商品编码`） | `请输入商品编码` |
| `productName` | 必填 | `请输入商品名称，如：A4复印纸 70g` |
| `categoryId` | 必填（TreeSelect，`check-strictly`，只允许选到二级） | `请选择商品分类` |
| `unit` | 必填（可自填，允许 `allow-create`） | `请选择或输入单位` |
| `purchasePrice` / `salePrice` | 必填，`≥0`，`precision=2` | `请输入采购单价` / 不能为负 |
| `minStock` | 必填 `≥0` | `请输入预警阈值` |
| `maxStock` | 选填；填了必须 `> minStock` | `安全库存上限必须大于预警阈值` |
| `status` | 单选：1 在售 / 0 停售 | — |

**⑤ 三态**：空态 `还没有商品档案` / `先录入第一个商品，之后才能开入库单和销售出库单` / 按钮 `新增商品`；删除确认标题 `删除「A4复印纸 70g」？` + content-plan P2 的正文（**三要素齐全**）。

**⑥ 易错点**
1. **`ProductVO` 不返回 `barcode` 与 `imageUrl`**（§5.6 的 VO 字段清单里没有），因此编辑回填时这两项拿不到值 → 本期表单**不提供**这两个字段（宁可少录一项，也不要编辑后出现「保存后条码被清空」的数据事故）。见 §14-A4。
2. 删除 `#16` 遇到**已产生历史单据明细**返回 `409` → 弹窗里提示「该商品已有出入库记录，建议改为『停售』」，并在行操作保留「编辑」供改状态。
3. `alertOnly` 筛选钩子：列表页筛选区加一个「仅看预警商品」开关（`el-switch`），直接传 `alertOnly=true`。
4. 低于阈值行：账面库存列文字 `#B54708` + 600，整行左侧 3px 橙条；`alertFlag==='HIGH'` 同理用「积压」语义但复用橙。

---

### 8.4 P04 商品分类 `/base/category`

**① 组件树**：标准列表页 + TreeTable（`el-table` + `row-key="id"` + `tree-props="{children:'children'}"` + `default-expand-all`）+ `FormDialog`(520px 单列)。

**② 接口**：`#6` 树、`#7` 下拉、`#8/#9/#10` 写。

**③ 列与角色**：`分类名称 / 商品数量 / 排序 / 状态 / 创建时间 / 操作`（content-plan P3）。
- `category:edit` 仅 ADMIN → WAREHOUSE/SALES 只看到表格，`新增分类` 与行操作**不渲染**。
- 层级限制：**最多两级**（C7）。二级行的工具条不出现「新增子分类」，只有「编辑 / 删除」。
- 首页表头 tooltip 用 content-plan P3 的副标题。

**④ 校验**：`categoryName` 必填（≤100）；`categoryCode` 必填且唯一（`编码重复返回 409`）；`parentId` 顶级传 `0`；`sort` 整数 ≥0。

**⑤ 三态**：空态 `还没有商品分类` / `建议先按「办公耗材 / 饮品 / 打印耗材」建 3 个分类` / `新增分类`。
删除：`#10` 在**有子分类或已关联商品时返回 409** → 弹窗正文照 content-plan P3：「该分类下还有 N 个商品，请先将它们移动到其他分类。」，且**主按钮禁用**（不是点了才报错）。

**⑥ 易错点**
1. 树形表格的行操作按钮要在每一级都可用，注意 `row-key` 必须是 `id` 且不重复，否则展开/收起会串行。
2. 删除前无法预先知道子节点数：用 `#6` 返回的本地树判断 `children.length`，有则前端拦截；「已关联商品」只能等后端 409。
3. 分类编辑时 **`parentId` 不可改**（§5.5 #9 明确「不含 parentId 变更时可不传」）——编辑弹窗里不提供「上级分类」控件，避免触发跨级移动的未定义行为。

---

### 8.5 P05 供应商管理 `/base/supplier` · P06 客户管理 `/base/customer`

两页结构完全一致，只换主体词与接口，合并说明。

**① 组件树**：标准列表页 + `FormDialog`(520px) + `ConfirmDialog`(删除 / 停用)。

**② 接口**：供应商 `#17–#22`；客户 `#23–#28`（含各自的 `select` 供单据内联「＋ 新建」用）。

**③ 列与角色**

| 页 | ADMIN | WAREHOUSE | SALES |
|---|---|---|:--:|
| 供应商管理 | CRUD + 停用/启用 | CRUD + 停用/启用 | **整页不可见**（无 `supplier:list`） |
| 客户管理 | CRUD + 停用/启用 | **整页不可见** | CRUD + 停用/启用 |

- 列：`名称 / 联系人 / 联系电话 / 地址 / 合作单据数 / 状态 / 操作`。
- 「合作单据数」：§5.7/§5.8 的 VO **不含该字段** → 本期**不放这一列**（content-plan P4 表头里有，但无数据支撑，硬放会显示空列）。见 §14-A5。
- 行操作：`编辑 ｜ 停用 ｜ 启用 ｜ 删除`（停用/启用按当前 `status` 互斥显示）。

**④ 校验**：`supplierCode`/`customerCode` 必填（重复 `409`）；`supplierName`/`customerName` 必填；`email` 格式；`phone` 手机/座机宽松正则；客户的 `level` 选填 1–5。

**⑤ 三态**：空态照 content-plan §2.4 供应商/客户行；停用确认标题 `停用「成都蜀兴纸业有限公司」？` + 正文 `停用后开新入库单时不能选择该供应商，历史单据不受影响。`；删除 `#22/#28` 被单据引用时 `409`。

**⑥ 易错点（高频事故点）**
1. **停用没有专用接口**。`PUT /api/suppliers/{id}`（#21）是**全量字段覆盖**的 PUT。因此点「停用」必须：先 `GET /api/suppliers/{id}`（#19）拿全量 VO → 改 `status` → 再 PUT 提交。**直接 PUT `{status:0}` 会把联系人、地址、银行账号全部清掉。**（客户页同理 #25 + #27；用户页有 #65 专用接口，反而简单。）
2. 单据里的「＋ 新建供应商」内联弹窗提交成功后，要**立即刷新 `dictStore` 或该下拉的数据源**，否则新建的对象选不到。
3. 被停用的档案不再出现在 `#18/#24` 下拉里（后端保证），前端不需要再过滤，但列表里仍要显示「停用」状态。

---

### 8.6 P07 采购入库 `/purchase/inbound`（Tab：待入库 / 入库记录）

**① 组件树**
```
views/purchase/inbound/index.vue
├─ PageHeader（H1 采购入库 + 「共 N 张入库单，其中 M 张待审核」）
├─ el-card 工具区：el-radio-group segmented[Tabs] + 右上 [＋ 新建入库单]
├─ el-card：SearchBar
├─ el-card：ProTable（操作列固定右侧）
├─ OrderFormDrawer 880（主子表）
├─ OrderDetailDrawer 720（含 OrderStepBar）
└─ AuditDialog / ConfirmDialog（删除、冲销）
```

**② Tab 定义与接口**

| Tab | 语义 | 请求参数（#29） |
|---|---|---|
| 待入库 | 尚未生效的入库单 = 草稿 + 待审核 | **`status=0,1`**（D18 已开通逗号分隔多值） |
| 入库记录 | 全部历史 | 不传 `status`（由「状态」下拉筛） |

> ~~已知限制（需后端补参数，§14-A6）~~ **已解决（D18）**：`status` 现支持逗号分隔多值，`status=0,1` 一次请求即可拿到「未生效」集合，**不需要前端发两次请求再合并**（那样会破坏分页正确性，是明确禁止的写法）。
> 「状态」筛选下拉仍是**单值**，与 Tab 的语义不冲突：Tab 决定「大集合」，下拉决定「精确到一个状态」。

其余接口：`#30` 详情、`#31` 新建、`#32` 编辑、`#33` 删除、`#34` 提交、`#35` 审核、`#36` 冲销、`#18` 供应商下拉、`#12` 商品下拉。

**③ 交互与按钮（见 §8.0.3 状态机，此处补角色与本页差异）**

| 按钮 | 权限 | 可用条件 |
|---|---|---|
| `＋ 新建入库单` | `inbound:edit` | 常驻右上 |
| `编辑` / `删除` | `inbound:edit` | 仅 `status=0` |
| `提交审核` | `inbound:submit` | 仅 `status=0` 且明细 ≥1 条 |
| `审核通过` / `驳回` | `inbound:audit`（**仅 ADMIN**） | 仅 `status=1` |
| `冲销` | `inbound:reverse`（**仅 ADMIN**） | 仅 `status=2` |
| `查看详情` | 所有可访问者 | 常驻 |

**④ 校验**（主表 + 明细，明细规则见 §8.0.5）

| 字段 | 规则 | 文案 |
|---|---|---|
| `supplierId` | 必填 | `请先选择供应商` |
| `orderDate` | 必填，默认今天，`value-format="yyyy-MM-dd"` | `请选择入库日期` |
| `items` | 长度 ≥1 | `请至少添加 1 个商品` |
| `items[].quantity` | >0，≤3 位小数 | `数量必须大于 0` |
| `items[].unitPrice` | ≥0，默认带出 `purchasePrice` | `请输入采购单价` |
| `discountAmount` | 选填，默认 0，`≥0` | `整单优惠不能大于总金额` |

**⑤ 三态**
- 列表空态（`InboundRecordTab`）：`还没有入库单` / `第一张入库单由仓管员在「采购入库」开` / `新建入库单`。
- 待入库 Tab 空态：`没有待审核的单据` / `所有提交的单据都已处理完毕` / **绿色对勾插画**。
- 详情抽屉：制单人 / 审核人 / 审核时间 / 审核意见（**驳回过的单据在抽屉顶部加黄色 AlertBar**：`审核未通过：{auditRemark}（审核人 {auditByName} {auditTime}）`，照 content-plan §2.2）。
- 提交/审核 Toast（照抄 content-plan §2.2）：`入库单 RK20250618001 已提交审核，当前状态：待审核`、`入库单 RK20250618001 已审核通过，库存已增加 100 箱`（C1 口径：通过即变动，不再写「等待仓管员确认入库」）。

**⑥ 易错点**
1. **列表不含 items**（#29），详情才含（#30）→ 编辑前必须先拉详情再填充表单，禁止用列表行数据冒充表单初始值（缺字段会被 PUT 覆盖成空）。
2. `discountAmount` 后端默认为 0，**前端必须显式传 0**，传 `undefined` 会被 `cleanParams` 丢掉导致后端用脏值。
3. 单价由商品档案 `purchasePrice` 带出但**允许覆盖**（覆盖值即入库当时的实时议价，也是移动加权平均成本的计算输入）；覆盖后不做二次确认，但要在明细表补一句 12px 灰字说明「修改单价会影响该商品的加权平均成本」。
4. 明细行 Enter 键跳下一行的实现要在行组件内用 ref 数组管理，配合 `GoodsSelectDialog` 的「回车选中」形成连续录入流。

---

### 8.7 P09 销售出库 `/sale/outbound`（Tab：待出库 / 出库记录）

结构、Tab 定义（Tab1 传 **`status=0,1`**，D18 多值）、明细行与状态机均与 8.6 同构，以下只列差异。

**② 接口**：`#37–#44`，往来对象换 `#24 客户下拉`。

**③ 角色差异（与入库相反，务必对照）**

| 动作 | ADMIN | SALES | WAREHOUSE |
|---|:--:|:--:|:--:|
| 新建 / 编辑 / 删除草稿 / 提交审核 | ✔ | ✔ | ✘（按钮不渲染） |
| 审核通过 / 驳回 | ✔ | ✘ | **✔**（`outbound:audit`） |
| 冲销 | ✔ | ✘ | ✘ |
| 查看 | ✔ | ✔ | ✔ |

**金额可见性（D10，按 §11.6 三级降级执行）**：`#37` 列表 VO 的 `costAmount` / `grossProfit` **仅 ADMIN 返回值，其余为 `null`**（detail-design 已确认是 `null` 而不是 `0`）。

| 层级 | 规则 | 目的 |
|---|---|---|
| 列级（角色） | 非 ADMIN **整列不渲染**（`columns` 里标 `adminOnly: true`，`ProTable` 依据 `usePermission().isAdmin` 过滤） | D10 + §9-15：无权限的不渲染，而不是给一整列破折号 |
| 单元格级（判空） | ADMIN 下若某行为 `null`（如未结转成本的极老单据）渲染 `—`，**绝不对 `null` 调 `toFixed(2)`** | N4：防 `.toFixed` 崩溃，且避免显示 `¥NaN` |
| 详情级 | 详情抽屉同理，缺值单元格显示 `—` 并保留列名 | 让用户知道「有这一项，但这条没有」 |

- **明细行的 `unitPrice` 仍是 2 位**（`biz_order_item.unit_price decimal(12,2)`），与 §10.2.1 A 档的成本类 4 位不是一回事，别串台。
- 出库详情抽屉（ADMIN）的明细行**同时**展示「结转成本」`unitCost` 与单据头的「销售成本」`costAmount`，按 **BR-STK-03「乘法因子与乘积同屏 → 因子 4 位」**，该抽屉的 `unitCost` **按 4 位展示**。
  **D24/D25 合并后的演示链路现场画面**（入库组合取 D24，售价取 D25；照此准备答辩口径）：

  | 位置 | 值 | 来源 |
  |---|---|---|
  | 明细行 成交单价 `unitPrice` | `26.00` | 人填（`decimal(12,2)`，**2 位**，D25） |
  | 明细行 结转成本 `unitCost` | `19.0000` | 后端加权算（`decimal(12,4)`，**4 位**） |
  | 明细行 销售金额 `amount` | `4,810.00` | `185 × 26.00` |
  | 单据头 销售成本 `costAmount` | `3,515.00` | `Σ(185 × 19.0000)` |
  | 单据头 毛利 `grossProfit` | `1,295.00` | `4,810.00 − 3,515.00`（毛利率 `26.92%`） |

  ✅ **AC-3.9.10 已由 D33 终裁为整单校验**：`Σ(明细 quantity × unitCost)` 四舍五入到 2 位 **===** 单据头 `costAmount`；**不新增 `OutboundItemVO.costAmount` 字段**。
  起因是我报的缺口：`OutboundVO.items` 只有 `unitCost` 与 `amount`，而 `amount` 是**销售金额**（`unitPrice × quantity`），与成本不是同一条等式，**每行没有成本金额**——按行写法在页面上没有右侧项。整单式三条理由（D33 原文）：① 成本金额**按整单结转**，逐行拆出来在正常业务里没有独立语义，纯属为验收好看而加重明细 VO；② 整单式同屏可验——单据头有 `costAmount`、明细行有 `quantity` 与 `unitCost`，现场做几次乘法就能核对；③ 演示是单商品场景，这条**自然退化成按行可验**：`185 × 19.0000 = 3,515.00`，演示效果零损失。

**④ 校验（差异项）**

> 🚨 **D29（推翻性）：前端不再预判拦截超卖。** 下面的写法是**唯一正确口径**，本页任何「本地算库存够不够」的写法都要删掉。
> 理由：前端拿的是缓存库存，并发下必然误判；超卖的判决权在**后端审核过账那一刻**。

| 场景 | 处理 | 依据 |
|---|---|---|
| 未选客户 | `请先选择客户` | §8.0.5 |
| 数量输入框旁 | **只读显示「可用 N 箱」**（N = 当前账面库存），**仅作参考**；~~数量 > 可用库存时把输入框置错误态 + 红字~~ **作废** | **D29 / BR-49-1** |
| 保存草稿 | **不校验库存**，不弹窗、不阻断 | **D29 / BR-49-2** |
| 提交审核 | **不校验库存**，不弹窗、**不置灰提交按钮** | **D29 / BR-49-2** |
| ~~点审核前先查可用库存，不足则禁用审核按钮 / 弹 ElMessageBox 拦截~~ | **作废**——点审核**直接调接口**，不预判 | **D29** |
| 审核过账返回 **409** | `ElMessage.error(res.message)` **直出后端文案**：`当前账面库存 X 箱，本次出库 Y 箱，缺口 Z 箱` | **D29 / D32 / BR-49-3** |
| ~~409 → `ConfirmDialog variant="execute"` + 「去采购入库」按钮~~ | **作废**。~~`silentError: true` 接管、自拼标题、自己算 `Y − X` 缺口、套自己的文案模板~~ **全部禁止** | **D32** |

> ⚠️ **全系统「库存不够」只有 409 一种状态码**（BR-49-3）：不要弹别的码、不要静默吞掉、不要自己拼文案。
> ⚠️ **`ConfirmDialog` 撤掉后的取舍**：我原来给 409 配了「去采购入库」的恢复路径，交互上是更好的；但 D32 明确要求直出后端 message，且「缺口 Z 箱」这个演示点只有在**原样展示后端整句**时才成立。按 D32 执行，收益是演示点不丢、文案与后端永远一致，代价是少了一个一键跳转的便利。
> 若确实要保留跳转，唯一合规做法是在 409 的 Toast **之外**加一个不改写文案的静态引导，但**本期不做**——理由同 C3：多一个按钮就多一处答辩时要解释的东西。

**⑤ 三态**：空态 `还没有出库单` / `第一张出库单由销售员在「销售出库」开` / `新建出库单`；待出库空态同 8.6 的对勾版本。

**⑥ 易错点**
1. **只有审核通过才动库存**：出库审核 `pass=true` 才会扣库存；驳回只是回到草稿，**不产生任何库存变化**（§5.10）。演示时「出库 185 → 库存 198→13」必须发生在审核通过那一刻，且**售价 26.00**（D25）+ 入库组合 `18.00/20.00`（D24）。
2. 出库成功后 Toast 必须带数量变化：`出库单 CK20250618001 已出库，库存减少 185 箱`（content-plan §2.5；数字按 D24/D25 同步）。
3. **可用库存只是参考值，不是判决依据**：数据来自 `#12` 返回的 `quantity` 或 `#38` 详情，与真实账面可能已不一致（别人刚出库）。所以它**只显示，不拦截、不置灰、不做任何条件判断**（D29）。
4. **D31：出库单的审核人固定是仓管员 `store`，不是 admin。**
   原因：`inv_transaction` 记的是**触发库存变动的审核人**，销售员只制单、从不过账，**流水里永远不会有 `sale`**；若第 7 步也由 admin 审，整条流水从头到尾只有 admin 一个人，第 13 步的「三人留痕」讲不通。
   改由 `store` 审后分工成立：`admin` 留下入库 ×2 / 盘点 / 冲销，`store` 留下出库，`sale` 的痕迹在单据详情的「制单人」字段。
   **同时这一笔把 D16「制单人永远 ≠ 审核人」演出来了**（`sale` 制单、`store` 审核），所以 P09 的审核交互要体现：
   - 审核抽屉里**显示制单人**（`createByName`）；
   - 若当前登录者 === 制单人，审核按钮**不渲染**（`canAudit` 返回 false），且**不做「自己不能审自己」的前端提示弹窗**——直接不渲染，理由同 §9-15「无权限的按钮不渲染」；
   - 演示第 7 步的操作顺序固定为：`sale` 登录开单并提交 → **换 `store` 登录** → 审核通过。
5. SALES 在 WAREHOUSE 审核后会看到状态从「待审核」变「已完成」，可以在列表上做一次「状态变更」的视觉强调（新值 + `627ms` 高亮背景淡出），这是 D2 演示里最能讲清「制单权与审核权分离」的一帧。

---

### 8.8 P11 实时库存 `/inventory/stock`

**① 组件树**：PageHeader + SearchBar + ProTable + `PageDrawer`(720px 流水) + `FormDialog`(480px 调整阈值)。

**② 接口**：`#52` 分页库存、`#53` 该商品流水（抽屉）、`#13` 商品详情（阈值弹窗回填）、`#15` 保存阈值。

**③ 列、角色与可见性**

| 列 | ADMIN | WAREHOUSE | SALES | 优先级 |
|---|:--:|:--:|:--:|:--:|
| 商品编码 / 商品名称 / 账面库存 / 状态 / 操作 | ✔ | ✔ | ✔ | P0 |
| 分类 / 预警阈值 / 更新时间 | ✔ | ✔ | ✔ | P1 |
| 单位 / 库存金额 | ✔ | ✔ | **隐藏** | P2 |
| 加权平均成本（`avgCost`） | ✔ | ✔ | **隐藏** | P2 |

> SALES 隐藏一切成本/单价，与 content-plan P2「销售员视角隐藏采购单价列」保持一致（D10 未单独规定实时库存，此处采纳与之同源的口径）。

- 行操作：`查看流水`（全部角色）｜`调整阈值`（仅 `product:update`，即 ADMIN / WAREHOUSE）。
- 行状态：低于阈值 → 账面库存列 `#B54708` 600 + 整行左 3px 橙条；`alertFlag==='HIGH'`（积压）→ 同样橙条但状态列写「积压」；`NORMAL` → 绿标签「正常」。

**④ 调整阈值弹窗**（480px，标题 `设置「A4复印纸 70g」的预警阈值`）
字段：`minStock`（必填 ≥0，后缀单位）、`maxStock`（选填，>0 才做上限预警，必须 > minStock）。
正文：`当前账面库存 13 箱。当库存 ≤ 阈值时，该商品会出现在库存预警列表中。`（content-plan P10）

**⑤ 三态**：空态 `库存为空` / `入库后这里会实时显示每个商品的账面库存` / **无按钮，展示示意图**（这是 §2.4 里唯一「无按钮」的空态，别自作主张加按钮）。

**⑥ 易错点**
1. **阈值保存是全量 PUT 覆盖**（同 §8.5 易错点 1）：必须先 `#13` 拉详情，合并 `minStock/maxStock` 后 `#15` 提交。
2. **«加权平均成本»列头必须写成 `均价（加权成本，4 位小数）`**（**BR-STK-02 强制**）：不标注的话 4 位小数会被当成显示错误；列宽同步提到 **130px**。
   该列的 formatter **单独写 4 位**，禁止复用全局金额格式化函数；「库存金额」列头 tooltip 口径为「账面库存 × 加权平均成本」（C5，对齐 §4.4 与 D3，**不是** content-plan P10 写的「× 采购单价」）。
   **验收点 AC-3.9.9**：任意一行 `数量 × 均价(4位)` 四舍五入到 2 位，必须与「库存总值」列**完全一致**——**D24 演示数据**：`198 × 19.0000 = 3,762.00` ✓（出库后为 `13 × 19.0000 = 247.00`）。这是答辩现场最容易被拿计算器戳穿的地方。
   ⚠️ **别依赖「正好整除」**：老师随手加一笔 `33@7.77` → 均价 `17.4095`，`233 × 17.4095 = 4,056.41` 成立，截成 `17.41` 会算成 `4,056.53`。
3. 「库存金额」表头 tooltip 的口径是**「账面库存 × 加权平均成本」**，**不是** content-plan P10 写的「账面库存 × 采购单价」（C5，对齐 §4.4 与 D3）。
4. 抽屉里的流水按 `bizType` 用 segmented 过滤（§5.6.3）；`#53` 本身支持 `bizType` 入参，因此**切换筛选走重新请求**而不是本地过滤——否则用户会误以为「这一页就是全部」并据此判断有没有盘点记录。
5. 数字全部 `.es-num` 且金额/数量列右对齐；**成本单价 4 位后列宽会变宽**，这一列的建议宽度从 110px 提到 **130px**，并参与 §7.3 的列优先级（挂 P2，<1440px 隐藏），否则会把商品名挤成省略号。

---

### 8.9 P12 库存预警 `/inventory/alert`

> 演示第 7 步与第 10 步的关键对比画面：**空态必须做好看**（design-spec §5.8.5、content-plan §7 第 5 条）。

**① 组件树**
```
PageHeader（H1 + 「共 3 个商品低于预警阈值，建议尽快安排采购」）
AlertBar variant="danger" v-if="total>0"  「有 3 个商品库存不足…」+ [查看全部]
el-card：一级 segmented[未处理 / 已处理] + 二级 segmented[全部 / 低于下限 / 高于上限] + 右上 [🔄 手动扫描]
el-card：SearchBar（商品 / 分类）
el-card：ProTable
FormDialog 480（处理预警）  FormDialog 480（调整阈值）
```

**② 接口**：`#54` 分页、`#55` 处理、`#56` 手动扫描；「去采购入库」为纯跳转；「调整阈值」同 8.8。

**③ 两组筛选的参数映射**（这是本页唯一有点绕的地方）

| UI 控件 | 参数 |
|---|---|
| 一级 segmented | `status = 0`（未处理）/ `1`（已处理） |
| 二级 segmented | `alertType` 不传（全部）/ `LOW`（低于下限）/ `HIGH`（高于上限） |

- 一级默认「未处理」；切 Tab 时回到第 1 页。
- 「手动扫描」按钮（`alert:scan`，SALES 无此权限 → 不渲染）→ 成功后 Toast `已扫描 {scanned} 个商品，新增 {added} 条预警`，并刷新列表 + `alertStore.refresh()`。

**④ 校验**：处理弹窗的 `handleRemark` 必填，≥5 字（沿用 content-plan §2.2 对否决意见的相同要求），文案 `请填写处理说明（不少于 5 个字）`。

**⑤ 三态**
- 有数据：顶部红色 AlertBar 44px（`#FEE4E2` / `#FCA5A0` / `#B42318` / 左 3px `#F04438`）。
- 无数据：**AlertBar 消失**，H1 副标题改为 `当前没有商品低于预警阈值`，表格区替换为绿色对勾空态（`暂无预警商品` / `所有商品的库存都在预警阈值以上` / 小字 `预警在每次入库、出库、盘点后自动重算，无需手动刷新`）。工具区与扫描按钮**保持可用**。

**⑥ 易错点**
1. 缺口列必须是 **U+2212** 的 `−7 箱`，右对齐 + 600 字重 + `#B42318`；正负数都用 `.es-num`。
   **D24/D25 演示值**：阈值 20、账面库存 13 → 缺口 `−7 箱`（LOW）。这是演示第 10 步的画面，与 P11 的 `13 × 19.0000 = 247.00` 是同一份数据的两个视角。
2. 重复处理返回 `409` → `ElMessage.error` 展示后端文案，并**静默刷新**该行（不要留在旧数据上）。
3. 处理成功后 `alertStore.decrement()`，顶栏红点同步减少，避免「预警已处理但铃铛还亮着」。
4. 表格的左侧 3px 竖条用伪元素 `.es-row--warn td:first-child::before`，**不要用 border-left**（会撑开列宽导致换行）。

---

### 8.10 P13 库存盘点 `/inventory/stocktaking`

**① 组件树**
```
views/inventory/stocktaking/index.vue
├─ 分支 A（无进行中的盘点）：EmptyState + 主按钮「开始盘点」
└─ 分支 B（列表 + Wizard）
   ├─ PageHeader + ProTable（盘点单列表）
   └─ StocktakeWizard（720px Drawer 或整屏 Stepper）
      ├─ el-steps 四步：选择盘点范围 → 录入实盘数 → 确认差异 → 完成调整
      ├─ Step1：单选「全部商品 / 按分类」+ [开始盘点]
      ├─ Step2：明细表（账面库存 / 实盘数输入 / 差异自动算 / 备注）+ [保存实盘数][上一步]
      ├─ Step3：汇总 + [下一步][再核对一下]
      └─ Step4：ConfirmDialog variant="adjust"
```

**② 接口**：`#45` 列表、`#46` 建单（`{ categoryId?, remark? }`，后端生成明细）、`#47` 详情（含 `bookQuantity`）、`#48` 保存实盘数（`{ items:[{id, quantity, remark?}] }`）、`#49` 删除草稿、`#50` 提交、`#51` 审核（`pass=true` 生成调整流水并把 `inv_stock.quantity` 校正为实盘数）。

**③ 交互与按钮（按 D19 分流：建单/录数 WAREHOUSE 可，审核仅 ADMIN）**

| 步骤 | ADMIN 主操作 | WAREHOUSE 主操作 | 次操作 | 说明 |
|---|---|---|---|---|
| 1 选择范围 | `开始盘点` → `#46` | `开始盘点` → `#46` | `取消` | 全盘不传 `categoryId` |
| 2 录入实盘数 | `保存实盘数` → `#48` | `保存实盘数` → `#48` | `上一步` | 仅 `status=0` 可保存 |
| 3 确认差异 | `下一步` | `下一步` | `再核对一下`（回 Step2） | 本地汇总：`本次盘点 20 个商品，盘盈 2 项、盘亏 3 项，合计差异 −8 件` |
| 4 完成调整 | `确认调整`（危险色）→ `#50` 后 `#51` | **无此按钮**，见下方 | `再核对一下` | **D19：仅 ADMIN 可审** |

**WAREHOUSE 走完 Step3 后的第五步 UI（D19 新增，别漏）**：该角色点不了「确认调整」，必须看到明确反馈，而不是按钮消失后一脸茫然：

```
┌ Step4 已提交待审核 ─────────────────────────────────┐
│  ℹ 实盘数已保存，等待系统管理员审核后才能调整库存     │  ← AlertBar variant="info"
│    提交时间 2026-06-30 17:20                         │
│  [ 关闭 ]                                            │  ← 唯一按钮，回列表
└──────────────────────────────────────────────────────┘
```

- 列表页对应 status=1 的行：WAREHOUSE 只看到 `查看详情`（不可改实盘数），ADMIN 看到 `继续审核`（进 Step4）+ `驳回`（#51 `pass=false`）。
- ADMIN 打开一张 `status=1` 的盘点单时，**Wizard 直接停在 Step4**并只读展示差异汇总，不允许再改实盘数（若要改，先驳回到草稿）。
- 状态标签照 §7.3 四态渲染，**UI 上不出现「待审核」以外的第五态**。

> **变更说明**：D19 之前的设计是「ADMIN 与 WAREHOUSE 都能审」（按 §5.2 原 `stocktake:audit` 授权），等于自己盘自己审；D19 把它收回 ADMIN，`stocktake:audit` 权限码**只配给 ADMIN**。前端据此调整后，`usePermission` 的 `can(row,'audit')` 必须区分单据类型（入库 / 出库 / **盘点**三种答案），**禁止**写成统一的 `hasPermission('audit')`。

- 差异列：`diffQuantity = quantity − bookQuantity`，正数绿 `+2 箱`、负数红 `−3 箱`（U+2212）。
- 明细**不可增删**（后端按商品生成），删除行按钮**不渲染**。

**④ 校验**

| 规则 | 文案 |
|---|---|
| 实盘数必须 ≥0 | `库存数量不能为负，请检查实盘数` |
| 至少填 1 行实盘数（否则 `#50` 返回 409） | `请至少录入 1 个商品的实盘数` |
| 未填实盘数的行允许留空（视为未盘），但 Step3 汇总时要在列表里明示「未盘 [N] 项」 | — |

**⑤ 三态**：空态 `还没有盘点单` / `建议每月最后一天做一次全盘` / `开始盘点`；完成后 Toast `盘点完成，盘盈 2 项、盘亏 3 项，账面库存已调整`。

**⑥ 易错点**
1. **`保存实盘数`≠`完成调整`**：`#48` 只保存 data-entry，`#50` submit 后才进待审核，`#51` audit 通过才真正改库存。前端「确认调整」按钮要**串起 #50 → #51 两次请求**，中间任意一步失败都要回到出错前的步骤并展示原因。
2. 由于 WO team 没有单独的「确认调整」接口，我按上述顺序实现；**请后端确认 `#50` + `#51` 连调是允许的、且 `#51` 不需要额外的 `pass=false` 分支**（UI 上不暴露「驳回盘点」）。
3. Step2 提交后重新 `#47` 拉详情拿后端算好的 `diffQuantity`，**不信任前端本地算的差异**。
4. 内控提示：§5.2 里 `stocktake:audit` 对 ADMIN 与 WAREHOUSE 都给了，等于「自己盘自己审」。我在 UI 上照实现，但建议在 §14 里请主理人裁决是否收回为仅 ADMIN（**这条不问清楚，答辩被问到「盘点谁能改库存」会答不上来**）。

---

### 8.11 P14 库存流水 `/inventory/transaction`

**① 组件树**：标准列表页 + `PageDrawer`(720px 详情) 。

**② 接口**：`#53`，参数 `{ pageNum,pageSize,productId,bizType,startDate,endDate }`。

> 🚫 **筛选区固定三项：商品 / 变动类型 / 日期范围。不得有「操作人」下拉（D31 / BR-51-5，出现即为违反，AC-3.9.11 会查这一项）。**
> ~~筛选区新增「操作人」下拉 `createBy`~~ **已撤销**。理由：流水记的是触发库存变动的**审核人**，销售员只制单、从不过账，**补了也筛不出他**——等于放一个「点开必空」的控件，演示时老师第一反应是「这功能坏了」。
> 撤销的连带收益：**没有这个筛选项，就没有那个需要解释的空列表**，我上一版写的「筛 `sale` 命中 0 条的解释型空态」整段作废。
> `#53` 入参**不加 `createBy`**，§14.3 的 A7 同步撤回 P2（不再需要后端配合）。

**③ 列与角色**：ADMIN / WAREHOUSE 可见；SALES 无 `transaction:view`（整页不可见）。
`时间 / 商品 / 变动类型 / 变动前库存 / 变动数量 / 变动后库存 / 单位成本 / 变动金额 / 关联单号 / 操作人`（content-plan P13）。
- 变动类型标签按 §5.8.2 四色：`采购入库` 绿 / `销售出库` 蓝 / `盘点调整` 紫 / **`单据冲销`（`REVERSE`）红**。
- **「单位成本」列按 4 位展示**（**BR-STK-03**）：本页同一行同时有 `unitCost` 与 `amount`，老师现场会算「变动数量 × 单位成本 = 变动金额」，截成 2 位就对不上。列宽提到 **130px**，并挂 P1 参与 §7.3 隐藏。
- 变动数量：`+100 箱` 绿 `#067647` / `−185 箱` 红 `#B42318`（数字按 D24/D25 同步），均为 600 字重 + `.es-num`。
- ⚠️ **`REVERSE` 类型的变动数量是正的 `+185 箱`（绿色），不是负数**：冲销是**产生一条反向流水**——入库单冲销则库存减，**出库单冲销则库存加回来**。第 13 步的第 5 条就是这条 `+185`。**把 `REVERSE` 过滤掉、或一律渲染成红色/负数，会把「冲销不是抹掉原记录」这一帧的关键证据抹掉。**
- **关联单号必须可点击跳转**（**BR-51-2**）：按编号前缀跳详情（`RK*`→采购入库抽屉，`CK*`→销售出库抽屉，`PD*`→盘点详情），前缀映射集中在 `constants/business.ts`。第 13 步**全靠这条路径**进单据详情看「制单人 / 审核人 / 时间」，**做成纯文本就是缺陷**。
- **「操作人」列（`createByName`）必须保留并显示**（BR-51-4），它是本页证明可追溯性的第二支柱（与关联单号并列）。

**③-bis「操作人」列的语义（BR-51-4 + D35，本页最容易被问倒的一条）**

> **列头 tooltip 固定文案：**
> `操作人 = 触发本次库存变动的审核人，不是制单人；销售员恒不出现在这一列。`
>
> 答辩口径照这句答：「销售员只制单、从不过账，所以流水里永远不会有 `sale`。」
> **D35（后端纪律）**：写流水时 `create_by` 必须取**当前审核人**，不得取单据制单人。前端不参与该取值，但**一旦页面上出现 `sale`，说明后端取错了人**——这是前端侧唯一需要知道的判据，也是联调时的快检点。

**③-ter 第 13 步：列表应有 5 条（D34）**

第 13 步放在**第 12 步两幕冲销都演完之后**，所以是 **5 行而不是 4 行**：

| # | 变动数量 | 类型 | 操作人 | 连续性 |
|:--:|---|:--:|:--:|---|
| 1 | `+100` | 采购入库 | `admin` | 0 → 100 |
| 2 | `+100` | 采购入库 | `admin` | 100 → 200 |
| 3 | `−2` | 盘点调整 | `admin` | 200 → 198 |
| 4 | `−185` | 销售出库 | **`store`**（D31） | 198 → 13 |
| 5 | **`+185`** | **单据冲销（`REVERSE`）** | `admin` | 13 → **198** |

> 连续性 `0→100→200→198→13→198` 必须逐行对得上——**「变动前库存 + 变动数量 = 变动后库存」是同行可验的等式**，老师会拿它在流水页上连读验算。
> 第 5 条是「**冲销 = 产生反向流水，不是抹掉原记录**」最关键的那一帧；**按第 12 步之前的版本算只有 4 条，是不对的**。

**④ 校验**：日期范围必须 `startDate ≤ endDate`；跨度超过 366 天提示 `日期跨度不能超过 1 年`（前端友好提示，非后端限制）。

**⑤ 三态**：
- 常规空态：`暂无流水记录` / `入库、出库、盘点调整都会在这里留下记录` / **无按钮**。
- ~~筛 `sale` 命中 0 条时的专属空态~~ **随 D31 撤销筛选控件而作废**（没有筛选控件就没有空列表场景）。

**⑥ 易错点**
1. `quantity` 是**带符号**的（入正出负），不要再做 `Math.abs` 或自己判正负。**唯一例外是 `REVERSE`**：出库单冲销的 `quantity` 是 **+185**（正数），别因为「冲销听起来像减」就取反。
2. 抽屉内的 8 列表格在 ≤1280px 按 §7.3「流水抽屉」优先级隐藏「变动前/后库存」与「关联单号」。
3. 点击关联单号跳转前要校验目标单据存在（404 → Toast `该单据已被清理或不存在`），不能盲目 push。

---

### 8.12 P15 销量报表 `/report/sales`

**① 组件树**
```
PageHeader（H1 + 口径副标题）
el-card：日期 segmented[近7天/近30天/本月/自定义] + 分类下拉 + 商品下拉 + [搜索][重置]
KPI 4 卡（销售数量 / 销售金额 / 出库单 / 客单价）
el-row：TrendChart(col 16) + PieChart(col 8)
el-card：RankTable Top10（#57 groupBy=PRODUCT）
```

**② 接口**：`#57` 明细（默认 `groupBy=PRODUCT`）、`#58` 趋势（`type=AMOUNT|QUANTITY`）；**KPI 四卡的汇总数据来自 `#57` 响应里新增的 `summary` 字段**（D26 终裁，不新增接口）；饼图用 `#57 groupBy=CATEGORY` 取前 8。

**KPI 四卡（D26 终裁：读 `#57` 响应的 `summary`，不新增接口）**

| 卡 | 字段 | 说明 |
|---|---|---|
| 销售数量 | `totalQuantity` | 0 位小数 + 千分位 |
| 销售金额 | `totalAmount` | 2 位 + ¥ |
| 出库单 | `orderCount` | 整数 |
| 客单价 | **`avgOrderAmount`** | ⚠️ 字段名是 `avgOrderAmount` 不是 `avgPrice`，照抄 FR-70 |

> **`getSalesKpi()` 适配器保留为唯一取数点**（D26 终裁已定，注释里必须写死）：
> ```ts
> // 已定（D26）：KPI 汇总由 #57 /api/reports/sales/summary 响应的 data.summary 扩展提供，不新增端点。
> // 保留适配器的唯一目的：把取数位置收口到一处，字段名不变则页面零改动。这不是"两案并行"，不要再改回二选一。
> export function getSalesKpi(res: SalesSummaryPageResult): SalesKpi | null {
>   return res?.data?.summary ?? null   // 缺则整卡不渲染，绝不前端累加
> }
> ```
> 若哪天 `summary` 换了字段名，只改这一个函数，P14 页面一行不动。

四条硬约束（BR-70-1 / AC-3.12.11）：

1. **必须后端聚合**（BR-70-1），前端**禁止**拉明细页求和（越权风险 + 大数据量卡死）；
2. KPI 卡与明细表**共用同一组筛选参数**，保证同条件下口径一致；
3. **WAREHOUSE 的金额字段为 `null` → 隐藏金额类 KPI 卡**（不是显示 `¥0.00`，见 §11.6）；
4. **SALES 只看到本人单据的汇总**——由后端按 `create_by` 过滤，前端**不做任何客户端过滤**（D18）。

**③ 角色与过滤**

| 角色 | 可见性 |
|---|---|
| ADMIN | 全量（金额 + 数量） |
| SALES | 全量（D10：本人口径，由后端过滤） |
| WAREHOUSE | **R：隐藏所有金额列 / 金额卡**，趋势图强制 `type=QUANTITY`，饼图口径改为「按出库数量」 |

- KPI 四卡的字段见 content-plan P14：`销售数量 / 销售金额 / 出库单 / 客单价`。

**④ 日期处理**：默认**近 30 天**（site-spec §8 明确要求「报表首屏必须有图有数，不出现空图表」）；「自定义」用 `el-date-picker type="daterange"`，出参 `startDate/endDate` 必须传且为 `yyyy-MM-dd`（`#57` 两者皆必填）。

**⑤ 三态**：图表空 → 不渲染 EChart，改渲染引导卡（`本月暂无销售数据` / `有出库记录后才能统计销量`）；表格空 → 同文案无按钮。

**⑥ 易错点（本页最大的坑）**
1. ~~**KPI 四张卡的数值 `#57` 的 `PageResult` 里没有**~~ → **已解决（D26）**：`#57` 响应在 `PageResult` 之外多返回一个 `summary` 节点，KPI 四卡读它即可。
   保留原判断作为设计原则：**拒绝**用「把明细拉 1000 条在前端求和」的假办法（分页上限与小数误差会带来可被老师当场算穿的错误数字，且 SALES 会只累加到本人业绩、数字错而难发现）。这也是 §8.12 坚持单点适配器的原因。
2. `groupBy` 切换会改变 `#57` 的数据结构含义（按商品/分类/客户/月份），切换时必须把 `pageNum` 重置为 1，否则跳到第 5 页拿不到数据会显示空态，被误判为「系统没数据」。
3. `#58` 返回「缺失日期补 0」，前端不再二次补点，否则重复；`connectNulls:false` 保留断点语义。
4. 导出按钮**不实现**（C3）。**筛选区只有「搜索 / 重置」两个按钮**，不要留任何导出入口（反向验收 **R-8**）。
5. ⚠️ **销量趋势只有「金额 / 数量」指标切换，没有日 / 月粒度切换**。`trendGroupBy` 是**利润报表 FR-69** 的参数（`§8.13`），**不许挪到销量报表来**——`groupBy=MONTH` 是**排名维度**（按月汇总排名行），不是粒度开关，两者语义不同、不能混用。

**⑦ 演示第 11 步（SRS v1.16 定稿）——控件齐全性核对**

| 演示动作 | 控件 | 期望结果 |
|---|---|---|
| 切换「按商品 / 按客户」两种分组 | 排名维度 `el-radio-group`（`PRODUCT` / `CUSTOMER`，还有 `CATEGORY` / `MONTH`） | 按商品：`A4复印纸 70g`、`quantity=185`、金额 `¥4,810.00`、单数 1；按客户：`groupKey=成都启明图文快印店`、金额仍是 `¥4,810.00` |
| 切换趋势指标（金额 / 数量） | 趋势图上的 `AMOUNT` / `QUANTITY` 切换 | 图表刷新，**上方 KPI 汇总数字不变**（`totalQuantity=185` / `totalAmount=4810.00`）——这是「聚合与展示分离」的验收点 |

> 切换后**汇总数字必须不变**：KPI 走 `#57` 的 `summary`（D26），趋势走 `#58`，两者是两条独立取数链路。**若有人把趋势图的点加一遍再填回 KPI，切换指标时数字就会变**，那属于 BR-70-1 明令禁止的前端累加。

---

### 8.13 P16 利润报表 `/report/profit`

**① 组件树**：口径说明 + 日期卡 + KPI 4 卡 + ProfitComboChart(320px) + 毛利明细 ProTable。
**② 接口**：`#59` summary、`#60` list。**毛利趋势复用 `#60`，不新增接口（D20 终裁）**：`GET /api/reports/profit/list?startDate&endDate&groupBy=PRODUCT&trendGroupBy=DAY&pageNum=1&pageSize=20`。

**趋势图实现（D20 终裁版）**

| 项 | 约定 |
|---|---|
| 请求 | **`trendGroupBy=DAY`**（近 30 天趋势默认用它，出 30 个点）；跨月趋势用 `MONTH`；**不传则不返回 `trend`**，行为与扩展前完全一致 |
| ⚠️ 参数名 | 是 **`trendGroupBy` 不是 `groupBy`**——`groupBy` 已被排名维度（`PRODUCT`/`MONTH`）占用，趋势粒度是正交语义，两个参数可同时使用 |
| 出参 | `trend[]` 每项含 `groupKey`（`DAY` 时为日期）、`salesAmount`、`costAmount`、`grossProfit`、`grossProfitRate`；**一次调用同时出双轴**，不需二次请求 |
| 双轴 | 柱 = `grossProfit`（毛利额，`#2563EB`，左轴）；线 = `grossProfitRate`（毛利率，`#F79009`，右轴），`×100` 后 2 位展示 |
| 补 0 | **D20：缺失日期由后端补 0**，前端直接渲染、**不再自己补点**（也避免与 `#58` 销量趋势的补点逻辑重复） |
| 0 值 | 毛利率为 0 显示 `0.00%`；`format.percent()` 内部对 `0 / null / undefined` 分别处理，**不会出现 NaN** |
| 分页陷阱 | `#60` 本身是分页接口，**趋势数据不受 `pageSize` 影响**（`trend` 是额外的序列字段）；但明细表仍需正常分页 |
| 非 ADMIN | 接口 `report:profit` 鉴权，非 ADMIN 返 403；入口本就不渲染（三条防线见下） |

**③ 权限（最容易做漏的一页）**：
1. `roles: ['ADMIN']` → 非 ADMIN 进 `/report/profit` **直接跳 `/403`**；
2. 菜单不渲染（`menus` 由后端控制 + 前端 `meta.roles` 二次兜底）；
3. 后端 `report:profit` 注解兜底，前端收到 403 时 Toast `当前角色无此操作权限，请联系系统管理员`。
三层都要有，缺一层就会出现「看得到但打不开」或「挂羊头卖狗肉」。

**④ KPI 四卡**（design-spec §8.4）：销售金额（蓝）/ 销售成本（橙）/ 毛利（绿 `#067647`）/ 毛利率（青 `#0B7285`，**<10% 时数值改橙 `#B54708`**）。
明细表：毛利率列 <0 时 `#B42318` + 600；金额四列右对齐 + `.es-num` + 600。

**⑤ 三态**：`#59` `#60` 任一失败 → 整页错误块 + 重试；无数据 → 引导卡（`本月暂无销售数据` / `利润 = 销售金额 − 销售成本，需先有出库记录`）。趋势图**无 `trend` 数据（如未传 `trendGroupBy` 或无区间数据）时不渲染**，留占位说明而不放假数据。

**⑥ 易错点**
1. `grossProfitRate` 后端返回 **0–1 小数**（§5.14），前端必须 ×100 再 `toFixed(2)`。**D24/D25 演示值**：`0.2692… × 100 → 26.92%`（`1295.00 ÷ 4810.00`）。别直接 `toFixed(2)` 显示成 `0.27%`。
2. H1 旁必须有 `?` Tooltip：`销售成本 = 出库数量 × 该商品当期移动加权平均采购单价。毛利率 = 毛利 ÷ 销售金额。`（content-plan P15）——这是被问到「成本怎么算的」时的口头答案。
3. 副标题里的口径句子按 D3 定稿（移动加权平均），不要留 content-plan 里那处【待替换】。
4. 本页 Datepicker 与销量报表共用一套 `useDict`-less 日期常量，别复制两份实现。
5. **演示第 13 步已改到库存流水页**（SRS v1.15）：可追溯性的证明靠 §8.11 的「**关联单号可点击跳转** + **操作人列**」（**不含操作人筛选控件**——D31 已撤销），**不是**本页，也不是操作日志页（R-9：操作日志无导航入口）。本页的演示位置在**利润数据本身**：`4810.00 / 3515.00 / 1295.00 / 26.92%`。

---

### 8.14 P17 用户管理 `/system/user`（Tab：用户 / 角色权限）

**① 组件树**
```
views/system/user/index.vue
├─ el-tabs（用户 / 角色权限）
├─ UserTab：SearchBar + ProTable + FormDialog(520) + ConfirmDialog(删除/停用/重置密码)
└─ RoleTab：角色列表 + PermissionTreeTransfer + [保存]
```

**② 接口**：`#61`–`#65`（用户）、`#66`–`#69`（角色与权限树）。

**③ 列与操作**：`账号 / 姓名 / 角色 / 手机号 / 状态 / 最后登录时间 / 操作`（content-plan P16）。
行操作：`编辑 ｜ 重置密码 ｜ 停用 ｜ 启用 ｜ 删除`（互斥显示停用/启用）。

**④ 校验**：`username` 必填 **4–20**；新建时 `password` 必填 **6–20**，编辑时留空表示不改密码（§5.15 #63）；`realName` 必填；`roleId` 必填（下拉来自 `#66`）；`phone` / `email` 格式宽松校验。

**⑤ 三态**：重置密码确认弹窗 `将「王刚」的密码重置为 123456？` + 正文 `重置后请通知该用户尽快修改密码。`；角色权限保存成功 Toast 为 `{roleName}权限已保存`（content-plan P16 原文形如 `仓管员权限已保存`，其中的角色名必须取当前选中行的真实 `roleName`，禁止写死）。

**⑥ 易错点**
1. **删除自己 / 唯一管理员、停用自己，后端返回 409**（#64/#65）→ 前端不做预判（无法可靠知道「是否唯一管理员」），靠后端 message 弹 warning 即可。
2. `UserVO` **不含 `password`**（§5.15），编辑弹窗的密码框必须 `placeholder="不修改请留空"`，且**提交前把空串剔除**（`'password': ''` 会被后端当作「把密码改成空」还是「不改」取决于实现，这里按 §5.15 注释走，同时在 `cleanParams` 里对明确语义的 `''` 密码特判）。
3. RoleTab 是 P1：本期 Tab 存在但内部显示「功能建设中」占位？**不允许**。我的做法是：Tab 存在，若 `#67` 权限树拉取失败或返回空，显示空态（`还没有可配置的权限项`）；`#69` 是全量覆盖接口，提交前必须二次确认并提示「将覆盖该角色原有全部权限」。
4. `PermissionTreeTransfer` 的取消/半选（父子未全选）语义要用 `getCheckedKeys(false)` + `getHalfCheckedKeys()` 合并（父子半选节点必须提交，否则菜单树会残缺）。

---

### 8.15 操作日志：本期不做（占位说明，无页面）

> **结论先行**：本页**不实现、不建路由、不建文件**。以下是它为什么不在 15 页里，以及验收时怎么替代（决策 D5 / D41）。

- **范围**：FR-67 只做「接口 + 数据层」——AOP 切面写 `sys_operation_log`、`#70 GET /api/logs` 可查。**页面与导航入口都不做**，所以 15 页清单里没有它，`router` 里也没有 `/system/log`。
- **为什么不做**：小微企业内部 3 人 5 角色，审计留痕靠「库存流水 + 单据详情里的制单人 / 审核人 / 时间」已经够用（见 §8.11 第 13 步的演示话术）；再造一个日志查询页只是多一个「能看但不能处置」的表。
- **验收怎么替代（R-9，升级版）**：三条同时成立才算通过——① 侧边导航与顶栏下拉**都不出现「操作日志」**；② 全站**不存在** `/system/log` 路由与 `views/system/log/` 目录；③ 想证明有留痕，用 **Knife4j 调 `#70`** 或直接 `SELECT * FROM sys_operation_log ORDER BY create_time DESC LIMIT 10`（附录 A 给了 SQL）。**演示第 13 步的可追溯证明走库存流水（§8.11），不是本页。**
- **易错点**：① 别"顺手"建一个空壳页占位——它就是「照它写完即违反 D5」的诱因，也是 17 页口径的源头（D39 只认 P01–P17）；② 后端 `menus` 接口**绝不能**下发 `log:view` 这一条（`data.sql` 里它被建为按钮型 `perm_type=3`，天生不进菜单，末尾附了反向验收 SQL）。


---

### 8.16 `/403` 与 `/404`

| 页 | 内容 | 按钮 |
|---|---|---|
| 403 | 30 分钟内这是 RBAC 的「看得见出口」：`当前角色无此页面的访问权限` + 一句解释 `角色权限由系统管理员在「用户管理 · 角色权限」中配置。` | `返回工作台`（主） / `返回上一页`（次） |
| 404 | `页面不存在或已被移除` | `返回工作台` |

两页复用 `EmptyState` 的插画资源，但**必须保留 `<h1>`**（PageHeader 产出）以满足 §9-7。

---

## 9. 组合式函数（`src/composables/`）

### 9.1 `useTableQuery<T, Q>`（分页 + 筛选 + 加载 + 竞态）

| 项 | 内容 |
|---|---|
| 入参 | `{ api: (p: Q & PageQuery) => Promise<PageResult<T>>; defaultQuery?: Partial<Q>; pageSize?: number; autoLoad?: boolean; keepLastQuery?: boolean }` |
| 出参 | `rows: Ref<T[]>`、`total: Ref<number>`、`pageNum`、`pageSize`、`loading: Ref<boolean>`、**`skeleton: Ref<boolean>`**（延迟 300ms 才置 true 的骨架开关）、`error: Ref<ApiError \| null>`、`query: Reactive<Partial<Q>>`、`search()`、`reset()`、`reload()`、`refreshSilently()`、`setParams(patch)` |
| 职责 | ① 页码/页容量变化时自动重新请求；② `query` 变化时**自动回到第 1 页**（避免「筛选后停在第 5 页显示空」的经典 bug）；③ 用自增 `seq` 令牌丢弃过期响应（`await` 乱序回来时旧结果不得覆盖新结果）；④ 卸载时 `abort()` 未完成请求；⑤ 错误时 `rows` 不清空（保留上一次数据 + 顶部错误条），避免闪成空态 |

### 9.2 `useOrderPage<T>`（单据列表页复用：列表 + 状态流转）

| 项 | 内容 |
|---|---|
| 入参 | `{ api: OrderApi`（含 getPage/remove/submit/audit/reverse）、`bizType: 'INBOUND' \| 'OUTBOUND'`、`bizLabel: '入库单' \| '出库单' \| '盘点单'`、`toastTemplates?: Partial<TemplateMap>` } |
| 出参 | 透传 `useTableQuery` 全部 + `can(row, action)`、`actions: { edit, remove, submit, audit, reverse, view }`、`dialogs: { detail, form, audit, confirm }` 的开合状态与当前 row |
| 职责 | ① **按钮矩阵集中一处**：`can()` 同时判断 `status` × 权限码 × 是否制单人（§8.0.3）；② 统一的 Toast 文案生成器（`提交审核中…` / `入库单 RK…001 已提交审核，当前状态：待审核`）；③ 统一承接 409（库存不足 → Modal；状态不允许 → warning + 静默刷新）；④ 动作成功后自动 `reload()` 并 `alertStore` 类副作用；⑤ **按钮必须带 loading + 提交期间 disabled**，杜绝双击重复过账 |

### 9.3 `usePermission()`

| 出参 | 类型 | 说明 |
|---|---|---|
| `has(code)` | `(code: string) => boolean` | 读 `userStore.permissions` |
| `hasAny(codes)` / `hasAll(codes)` | `boolean` | 组合判断 |
| `isAdmin` / `roleCode` / `roleLabel` | `boolean` / `string` | 角色级判断（如隐藏成本列） |
| `canSeeMoney` | `boolean` | ADMIN/SALES true，WAREHOUSE false（D10），用于报表页统一裁列 |
| **`canAudit(bizType)`** | `(bizType: 'INBOUND' \| 'OUTBOUND' \| 'STOCKTAKE') => boolean` | **D16 审核权细分**：在 `has('xxx:audit')` 之上再加一层 `bizType` 兜底。期望真值 —— `INBOUND` 仅 ADMIN；`OUTBOUND` 为 ADMIN + WAREHOUSE；`STOCKTAKE` 为 ADMIN + WAREHOUSE（见 §8.0.4，A13 裁决后同步此表） |
| **`canReverse(bizType)`** | 同签名 | **D16 冲销权：一律仅 ADMIN**（入库 / 出库 / 盘点三类单据相同）。WAREHOUSE 即便持有 `stocktake:audit`，也**不得**看到任何冲销按钮 |
| **`canEditOrder(row, bizType)`** | `boolean` | `row.status === 0` ∧ `has('<domain>:edit')`；入库为 ADMIN + WAREHOUSE，出库为 ADMIN + SALES（§8.0.3） |

配套指令 `v-permission="'inbound:audit'"`（`directives/permission.ts`）：无权限时 `el.remove()` **直接移除 DOM**，不做置灰（design-spec §9-15）。`disableWithTitle` 场景另用 `v-disabled-reason="'请先选择客户后再出库'"`。

**三者同源铁律**：§8.0.3（按钮状态机）是人读版、§8.0.4（权限码速查）是数据版、`canAudit/canReverse/canEditOrder` 是机器版，**改任何一处必须同步另外两处**。页面一律调 `canXxx()`，**禁止**在 15 个页面里散写 `roleCode === 'ADMIN'` 这类硬编码——否则 D16 一旦调整，改动点会从一个变成十六个。

> 为什么 D16 必须下沉到 composable：内控分离（制单人 ≠ 审核人）的规则跨了「单据类型 × 单据状态 × 角色」三个维度，写在页面里必然出现「入库单被仓管审核」这类只在某个组合下才暴露的越权漏洞，而它恰恰是答辩时的高频追问点。

### 9.4 `useDict()`

| 出参 | 说明 |
|---|---|
| `options(key)` | 返回 `Option[]`；静态字典直接返回常量，远程字典（`categories`）触发 `dictStore.load(key)` 并返回可能为空的数组（首帧空数组 → 下拉展示空态，加载完自动填上，不阻塞渲染） |
| `label(key, value)` | 用于表格把 id 翻译成中文（如 `bizType` 转营业文案） |
| `getByKey(key, value)` | 返回整条（含色值 class），供 `StatusTag` 之外的场景使用 |
| `refresh(key)` | 强制失效并重拉（用于「＋ 新建供应商」这类即时新增后） |

### 9.5 `useBreakpoint()`

| 出参 | 说明 |
|---|---|
| `width` / `breakpoint` / `isHandheld` | 断点按 design-spec §7.1 五档 |
| `colsOf(per: number)` | 把「每行放 N 项」翻译成 `el-col` 的 `:xs/:sm/:md/:lg` 值 |
| `visibleCols(columns)` | 按 `priority` 过滤列：**<1280 隐藏 P1、<1440 隐藏 P2**（§7.3） |
| `dialogWidth(px)` | `min(96vw, px)` 等响应式弹窗宽度（§7.2 弹窗行） |

> 全 App **只实例化一次**（在 `App.vue`），结果写入 `appStore`，页面统一从 store 读，避免 15 页挂 15 个 resize 监听。

### 9.6 `useFormDialog<T>()`（新建 / 编辑表单生命周期）

| 出参 | 说明 |
|---|---|
| `visible` / `mode: 'create' \| 'edit'` / `form: Ref<Partial<T>>` / `submitting` | |
| `open(row?: T)` | 编辑模式下 `Object.assign` 一份副本，**不直接绑定表格行对象**（否则取消也会改到列表）；`row` 缺字段时先调详情接口补齐（see §8.6 易错点 1） |
| `close()` | 关闭 + 清表单校验态 + 还原初始值 |
| `ensureFull(row)` | 抽象掉「先拉详情再编辑」这个反复出现的动作（阈值弹窗、供应商编辑、单据编辑都在用） |
| `submit(fn)` | 统一处理：`validate → submitting=true → api → 成功 Toast + close + reload → 失败保留表单错误` |

### 9.7 使用页面对照表（谁在哪个路由用）

| composable | 使用页面（`path` / 组件） | 不用的页面与理由 |
|---|---|---|
| `useTableQuery` | `/base/product`、`/base/supplier`、`/base/customer`、`/purchase/inbound`（两个 Tab 各一个实例）、`/sale/outbound`（同前者）、`/inventory/stocktaking`、`/inventory/stock`、`/inventory/alert`、`/inventory/transaction`、`/report/sales`、`/report/profit`、`/system/user` | `/dashboard`（多接口并行，用独立的 `Promise.allSettled` 编排）、`/login`、`/403`、`/404`（无列表） |
| `useOrderPage` | `/purchase/inbound`（含 `InboundRecordTab`）、`/sale/outbound`（含 `OutboundRecordTab`）、`/inventory/stocktaking`、`/dashboard` 的「待我审核」「我提交的单据」两张卡、`OrderDetailDrawer` | 非单据页一律不用；它的四个 `dialogs` 状态由页面负责挂在模板上 |
| `usePermission` | **全部 15 页** + `BasicLayout`（菜单渲染）+ `directives/permission` + `useOrderPage.can()` 内部 + `router/guard.ts` 第 4 步 | 拦截是本hook的唯一职责，页面不许自己判角色 |
| `useDict` | `/base/product`（单位、分类、状态）、`/purchase/inbound` 与 `/sale/outbound`（往来对象远程字典）、`/inventory/transaction`（`bizType` 翻译成中文）、`/report/sales`（`groupBy`）、`StatusTag`（内部专用） | `/dashboard` 直接读 KPI 数值，不走字典 |
| `useBreakpoint` | **只在 `App.vue` 实例化一次**，结果进 `appStore`；消费方为 `ProTable`（裁列）、`SearchBar`（换行）、`PageDrawer`/`FormDialog`（宽度）、`useBreakpoint.visibleCols()` 调用点 | 任何页面都不得 `new ResizeObserver`——15 页挂 15 个监听是纯浪费 |
| `useFormDialog` | `/base/product`、`/base/category`、`/base/supplier`、`/base/customer`、`/system/user` 的表单弹窗、`/inventory/alert` 的调整阈值弹窗、单据编辑（配 `ensureFull()` 先拉 #30/#38 详情） | `OrderFormDrawer`（主子表，有自己的 `useOrderItems`，不套本 hook） |

---

## 10. 表单与校验规范

### 10.1 校验时机与错误呈现

| 项 | 值 | 依据 |
|---|---|---|
| 触发时机 | **失焦即校验**（`validateOnBlur`），提交时全量校验并 `scrollToFirstError()` | §5.5.3 |
| 错误位置 | 输入框**下方**（`.el-form-item__error` 改为 `position: static` + `padding-top: 4px`） | §5.5.3 |
| 错误文案 | 12px/18 `#B42318` + 前置 12×12 感叹号（间距 4px） | §5.5.3 |
| 句式 | 「哪里错了 + 怎么改」，取 content-plan §2.3 | |
| 不跳动保证 | 错误占用固定 22px 行高（= 18px 文字 + 4px 上间距），与 `margin-bottom: 20px` 配合 | §5.5.3 |
| 错误态描边 | 1px `#F04438` + `0 0 0 3px rgba(240,68,56,.12)` | §5.5.2 |

### 10.2 控件选型（全站唯一答案，别各页自选）

| 数据 | 控件 | 参数 |
|---|---|---|
| 金额（输入） | `el-input-number` | `:precision="2"` `:min="0"` `:step="0.5"` `:controls-position="'right'"`；**¥ 与单位写在 label/表头** |
| 数量（输入） | `el-input-number` | `:precision="3"` `:min="0.001"` `:step="1"`；`:disabled` 时底 `#F9FAFB` 文字 `#475467` |
| 金额（展示） | `NumText kind="money"` | 自动 `¥1,280.00` + `.es-num` + 右对齐 + 600 |
| 数量（展示） | `NumText kind="qty"` | `100 箱`，单位 12px `#667085` |
| 百分比 | `NumText kind="percent"` | 入参 0–1，出参 `30.83%` |
| 日期 | `el-date-picker` | `value-format="yyyy-MM-dd"`（单据日期）/`"yyyy-MM-dd HH:mm:ss"`（日志） |
| 日期范围 | `el-date-picker type="daterange"` | 自带「近 7 天/近 30 天/本月」快捷选项 |
| 单位 | `el-select filterable allow-create` | 允许自填（`varchar(20)`） |
| 分类 | `el-tree-select` | `:data` 来自 `#6`，`check-strictly`，允许选到二级 |
| 往来对象 | `el-select filterable remote` | 远程搜索 `#18/#24`，带内联「＋ 新建」 |

> 输入控件统一高度 34px、圆角 8px、字号 14px；聚焦 `1px #2563EB` + `0 0 0 3px rgba(37,99,235,.12)`（§5.5.2 / §5 开篇）。

#### 10.2.1 金额 / 成本精度分档表（**本节是金额与成本位数的唯一口径**；§10.6 只管数量、百分比、整数等非金额数值）

**一句话规则：成本类（后端算出来的单价）展示 4 位，金额类与人工录入价展示 2 位，中间运算一律不提前截断。**

| 档 | 字段 | 后端类型 | 前端**展示** | 位置举例 | 依据 |
|:--:|---|---|:--:|---|---|
| **A 成本 4 位（D27 / BR-STK-03：按「同屏可验算」判定）** | `avgCost`、`unitCost` | `decimal(12,4)` | **4 位**，但**仅限下面 3 个位置** | 见下方判定式 | D12 + BR-STK-02 + **BR-STK-03** |
| **C-1 成本快照 2 位（默认）** | `unitCost` | `decimal(12,4)`（D23 存储） | **2 位** `¥10.67` | 单独出现、且同屏没有可被它乘出来的金额时 | BR-STK-02 分工表 + **BR-STK-03** |
| **B 录入价 2 位** | `unitPrice`（入库 / 出库明细输入）、`purchasePrice` / `salePrice`（商品档案）、`discountAmount` | 输入侧无 4 位要求 | ¥ 输入框 `:precision="2"`，回显 2 位 | 单据明细表行内输入、商品表单 | §5.9 `InboundItemDTO.unitPrice`（≥0）+ §8.0.2 |
| **C 金额 2 位** | `amount`、`totalAmount`、`payableAmount`、`invStock.totalAmount`、`grossProfit`、`costAmount`、`totalSalesAmount`、`avgPrice` | `decimal(14,4)`（仅 `total_amount`）/ `decimal(12,2)` | `¥1,280.00` | 全部列表金额列、汇总条、KPI 卡 | D15「存储 4 位、展示 2 位」+ design-spec §3 金额格式 |

#### 10.2.2 展示 4 位的判定式（**D27 / BR-STK-03**）

> **通用规则：凡「乘法因子与乘积同屏」的画面，因子一律按存储精度 4 位展示；单独出现时才回落 2 位。**
> 立意：老师会在现场拿计算器做一次乘法。只要屏幕上同时存在「因子」和「乘积」，展示位数就必须让这个等式成立——**这不是 P08 独有的问题，同一类风险也发生在流水页与单据详情里**。

按此规则推到具体位置（**当前共 3 处 4 位**，其余一律 2 位；这 3 处分属下面的白名单两类，**将来若新增第 4 处「同屏有乘积」的视图，它是合法的**——所以判据是白名单而不是固定数字，见第 3 条）：

| 位置 | 同屏的乘积 | 判定 | 依据 |
|---|---|---|:--:|
| **P11 实时库存** 的「均价」列 | 「库存总值」列（`quantity × avgCost`） | **4 位** | BR-STK-02 |
| **P14 库存流水** 的「单位成本」列 | 同一行的「变动金额」`amount`（`quantity × unitCost`） | **4 位** | **BR-STK-03**（`TransactionVO` 同时含 `unitCost` 与 `amount`） |
| **出库详情抽屉**（ADMIN）明细行的「结转成本」 | 同屏单据头的「销售成本」`costAmount`（`Σ quantity × unitCost`） | **4 位** | **BR-STK-03** |
| 其它单独出现 `unitCost` 的位置 | 无乘积同屏 | 2 位 | BR-STK-02 |

> 🚨 **批量误改防区（BR-STK-02 边界，照抄 srs-doc 原文，本项目最容易发生的事故）**
> **只有「成本类」是 4 位**（`avg_cost` / `unit_cost`），且**只有上表 3 处**。
> **业务成交单价 `unit_price`、商品标价 `purchase_price` / `sale_price`、单据金额 `biz_order.total_amount` 一律仍是 `decimal(12,2)`，展示一律 2 位。**
> 看到「成本 4 位」就顺手把所有价格列一起改成 4 位——**改了不报错，只会让金额口径悄悄对不上**（入库单总金额、毛利、客单价会同时失真，且因为不抛异常，联调时极难发现）。**不要全站 4 位，那样反而难看。**
>
> **一句话纪律（D23，来自 detail-design）：看到「4 位」先确认这是成本还是成交价，不要全局替换 2→4。**
> 这条要写进前端文档的原因是它**专治前端的两处静默失真**：① 表单金额输入框的 `:precision` 若跟着从 `2` 改成 `4`，入库单会「保存成功但金额口径对不上」；② 展示侧 `toFixed()` 位数若跟着改，页面照样渲染、照样不抛错，只有对账时才发现。**这类 bug 没有任何红色提示，只能靠纪律 + 自检 #15/#20 拦。**

落到代码上的三条硬约束：
1. 全局金额格式化 `format.money()` **永远 2 位**，永不改成 4 位；4 位只走 `format.cost()` / `NumText kind="cost"`；
2. `el-input-number` 的 `:precision` 对**所有价格与金额输入**固定 `"2"`，成本列是只读展示、不套输入法；
3. **自检 #20 用「白名单 + 条件」而不是「只许 N 处」**（采纳 srs-doc 意见）：`rg 'kind="cost"' src` 的命中位置**必须逐条属于下列白名单**，不在名单里的即为误改：
   - **① P11 实时库存的「均价」列**；
   - **② 同一视图内同时渲染了 `unitCost` 与 `costAmount` 的位置**（当前只有两处：P14 库存流水的单位成本列、出库详情抽屉的结转成本列）。

   > 不能用「命中数恰好为 3」当判据：BR-STK-03 允许的是**一类同屏场景**，不是三个写死的坐标。以后若新增了「同屏有乘积」的视图（例如成本明细报表），**它是合法的第四处**——硬卡数字会把正确实现判成误改，也会逼后来人绕过 `kind="cost"` 手写 `toFixed(4)`，那才是真正的失控。
   > 白名单的**代价**是第 ② 类命中要靠人读代码确认，所以强制一条配套纪律：**每一处 4 位的上/下一行必须写注释，写明同屏的乘积字段**（例：`// 4 位：同屏有 amount = quantity × unitCost（BR-STK-03）`），让 `rg -B1 'kind="cost"'` 可自动核对。

配套四条：

1. **`NumText` 的 `kind` 增第四档 `'cost'`**（对 §7 组件表的一处向后兼容扩展）：`toFixed(4)` + `¥` + 千分位 + `.es-num` + 右对齐 + 600，其余样式与 `money` 一致；`format.money()` 与 `format.cost()` 是两个函数，**禁止互相代用**（§7.12 同口径）。
2. **禁止**在 `computed`、`v-if`、图表 option、详情抽屉里对 A 档字段（`avgCost` / 白名单内的 `unitCost`）做 `toFixed(2)`：一旦四舍五入，「数量 × 均价 = 库存总值」就不再恒等。
   - D24 演示链路（**恰好整除**）：`100@18.00` + `100@20.00` → 均价 `19.0000`，盘亏 2 后 `198 × 19.0000 = 3762.00`，与页面库存总值分毫不差。
   - **但不能靠「正好整除」兜底**（detail-design 提醒）：老师随手加一笔 `33@7.77` → 均价 `17.4095`，`233 × 17.4095 = 4056.41` 成立；截成 `17.41` 会算成 `4056.53`，**差 0.12 当场露馅**。
   所以 4 位展示是**口径要求**而不是「凑巧好看」——演示数字整除只是运气，列口径必须按最坏情况做（D12 + D15 + BR-STK-03）。
3. **同一个抽屉出现两种位数是对的**：明细行显示 2 位的成交单价（报价，人填的），抽屉详情显示 4 位的结转成本（后端算的加权单价）。被问到时照这一句答，不要临时改成统一位数。
4. **缺值优先于格式化**：任何档位字段为 `null` 时渲染 `—` 并**跳过格式化**（三级降级见 §11.6），防止 `null.toFixed()` 崩溃。

> ⚠️ **待回写冲突**：`decisions-g1.md` D12 的理由列原文写「提高到 4 位后……展示仍格式化为 **2 位**」，而 `detail-design.md` §2.1.5「展示口径（重要）」与本文档 §0.3-N2 均为 **4 位**。**本设计按 4 位落地**（理由见上第 2 条）。请主理人回写 D12 的理由列或回写 detail-design，二选一，**否则两份决策文档口径打架**。

### 10.3 必填与无障碍

- 必填靠 label 左侧红色 `*`（`#F04438`，与文字 2px），**不靠 placeholder**（§2.3）；
- 每个必填控件加 `aria-required="true"`，错误时 `aria-invalid="true"` + `aria-describedby="err-{field}"`，错误节点 `id="err-{field}" role="alert"`（§9-3/§9-4）；
- 弹窗/抽屉内统一 `label-position="top"`，标签 13px/20/500 `#344054`，与输入框间距 **4px**（§5.5.1）。

### 10.4 提交前拦截（统一五步，所有写操作必须走）

```
① 提交前锁：submitting = true，按钮变 loading 文案（保存中… / 提交审核中… / 确认出库…）
② 本地校验：await formRef.validate() —— 失败不关弹窗、不解锁，滚到第一个错误
③ 业务前置：明细 ≥1 条、数量 >0、日期合理 —— 不满足直接 return，文案见 §10.5
④ 发请求：成功 → 关闭弹窗 + 成功 Toast（带对象名/单号）+ reload()
⑤ finally：submitting = false（无论成败）；失败时保持弹窗打开、错误保留在表单上
```

### 10.5 错误提示文案总表（前端文案 + 后端 message 展示原则）

| 场景 | 文案 | 来源 |
|---|---|---|
| 必填未填 | `请输入{字段}` / `请选择{字段}` | §2.3 |
| 数量 | `数量必须大于 0` | §2.3 |
| 明细为空 | `请至少添加 1 个商品` | P6 |
| 未选往来对象 | `请先选择供应商` / `请先选择客户` | P6/P8 |
| 编码重复 | 展示**后端 409 的 message**（如 `该商品编码 SKU0001 已存在，请换一个`） | §2.5 |
| 存在关联数据不可删 | 展示后端 message + 引导改「停售」/「移走商品」 | §2.5 |
| 库存不足 | Modal 呈现后端 message + 「去采购入库 / 调整数量」 | P8 |
| 单据状态不允许 | warning + 静默刷新该行 | §4.6 |
| 驳回意见为空 | `请填写驳回意见（不少于 5 个字），制单人需要据此修改单据` | §2.2 |
| 驳回意见过短 | `驳回意见太简短，请至少写 5 个字说明原因` | §2.2 |
| 权限不足 | `当前角色无此操作权限，请联系系统管理员` | §2.5 |
| 网络异常 | `加载失败，请检查网络后重试` + `重试` 按钮 | §2.5 |
| 登录过期 | `登录已过期，请重新登录` | §2.5 |
| 系统异常 | `系统繁忙，请稍后再试` | §5.1 |

### 10.6 非金额数值的显示细则（金额 / 成本的分档请读 §10.2.1，本节不重复）

| 类别 | 字段举例 | 处理 | `NumText` kind |
|---|---|---|---|
| 数量 | `quantity`、`totalQuantity`、`diffQuantity` | ≤3 位小数，**去尾零**（`100.000 → 100`、`10.5 → 10.5`） | `qty` |
| 百分比 | `grossProfitRate` | 后端返回 **0–1**，前端 ×100 后 2 位 → `30.83%`（直接 `toFixed` 会显示成 `0.31%`） | `percent` |
| 整数计数 | `orderCount`、`todayOrderCount`、`rank` | 千分位、0 位小数 | `int` |
| 缺值 | 任一上述字段为 `null` | 渲染 `—`，**跳过格式化**（见 §11.6） | 所有 kind |

**列宽影响**：成本单价（A 档，4 位）比金额宽约 20px，「加权平均成本」列建议 **130px**（而非 110px），并挂 P2 参与 §7.3 的列优先级隐藏，否则会把商品名挤成省略号——宽度优先级表见 design-spec §7.3「实时库存」行。

### 10.7 数值计算

- 明细行金额用 `utils/calc.ts` 的 `accMul`（乘数先 `Math.round(x*100)` 再除回去），**禁止** `18.9 * 3` 这种浮点相乘；
- 汇总条是**录入即时反馈**，列表与详情展示一律用后端 `totalAmount` / `payableAmount`；
- 前端**永不自己计算加权平均成本**——那是后端职责（D3），前端只展示 `avgCost`；同理，不自己算 `grossProfitRate`（毛利率），只用后端返回值 ×100 展示（§5.14 返回 0–1）。

### 10.8 主子表明细行校验（入库 / 出库 / 盘点共用 `OrderItemTable`）

> 本节是 §8.0.5 的**执行版**：那里列的是「文案」，这里列的是「判定式 + 触发时机 + 实现位置」，两者字段一一对应，改一处必须同步。

#### 10.8.1 判定式总表（`validateItems(items, ctx)` 返回值即错误列表）

| # | 规则 | 判定式 | 触发时机 | 文案 | 依据 |
|:--:|---|---|---|---|---|
| R1 | **明细至少 1 行** | `items.length === 0` | 保存草稿 / 提交审核 / 盘点保存三处都拦 | `请至少添加 1 个商品` | §5.9 `items:[...](至少1条)` |
| R2 | **商品必选** | `item.productId == null` | 失焦 + 提交 | `请选择商品` | §5.9 `productId:Long(必填)` |
| R3 | **数量必填且 > 0** | `!(item.quantity > 0)` | 失焦 + 提交 | `数量必须大于 0` | §5.9 `quantity:Number(必填,>0)` + TC-028 |
| R4 | **数量精度 ≤ 3 位** | 小数位 > 3 | 失焦 | `数量最多保留 3 位小数` | `decimal(14,3)` + §8.0.5 |
| R5 | **单价必填且 ≥ 0**（不含负） | `item.unitPrice == null \|\| item.unitPrice < 0` | 失焦 + 提交 | 空 → **`单价不能为空`**（字段名放 placeholder：`请输入采购单价`）；负 → **`单价不能为负数`**；**`unitPrice === 0` 放行（D21）** | §5.9 `unitPrice:Number(必填,>=0)` + **D21** |
| R6 | **同一商品不允许重复行** | `new Set(items.map(i => i.productId)).size !== items.length` | ① 选商品时按 `excludeIds` 置灰（事前）；② 手工改选后立即去重校验（事后） | `该商品已在明细中，请直接修改数量` | §8.0.5 + `GoodsSelectDialog` props |
| ~~R7 出库数量 ≤ 可用库存（软校验）~~ | ~~`item.quantity > item.availableQuantity`~~ | ~~输入即时显示红字，不拦提交~~ | ~~`可用库存仅 {n} 箱`~~ | **D29 作废** |
| **R7（新）· 可用库存只读提示** | 无——**这条不是校验规则，只是一条展示约定** | 数量输入框旁**只读显示「可用 N 箱」**，**仅作参考**；不置错误态、不弹窗、不置灰提交按钮、**不做任何条件判断** | `可用 {n} 箱`（只读灰色 12px，语义从「警告」改为「参考」） | **D29 / BR-49-1~2**（原依据 design-spec §5.5.4 + `#43` 已被 D29 覆盖：判决权在后端审核过账） |
| R8 | **盘点实盘数 ≥ 0** | `item.quantity < 0` | 提交 | `实盘数量不能为负数` | `#48`/`#51` 盘亏不得为负 |

#### 10.8.2 三条实现约定

1. **校验顺序**：先 R1（整体）→ 再逐行 R2–R5 → 最后跨行 R6；错误列表按 `rowIndex` 升序，失败时 `nextTick` 后 `scrollIntoView({ block:'center' })` 到第一行出错的明细行，**并把该行 `productId` 单元格聚焦**（明细表可能超出抽屉可视区）；
2. **去重策略优先事前阻止**：`GoodsSelectDialog` 的 `excludeIds` 必须在每次打开时由 `items.map(i => i.productId)` 现算（不能缓存），否则「选了 A → 删掉 A → 再加 A」这条路径会出现「删了还能加回来但带着旧值」的脏行；
3. **失败不清空、不解锁**：行级错误以 `items[rowIndex].__err` 形式挂在数据上，`OrderItemTable` 渲染红边框 + 行下方 12px 红字；提交按钮保持 `submitting=false` 但表单保持打开。

> ✅ **已裁决（D21）**：单价 **允许 0、拦截负数与空**。~~原「任务要求 单价 > 0 vs 契约 >= 0」的冲突~~已由主理人拍定为 **`>= 0`**（D21），理由是 0 元入账对应赠品入库 / 赠品出库这类真实场景，收紧会把它们误伤成 bug。因此：
> - 校验口径：`unitPrice >= 0`、`unitCost >= 0`、`quantity > 0`；
> - 错误文案统一为 **`单价不能为负数`** / **`单价不能为空`**，**禁止出现「单价必须大于 0」**；
> - content-plan P6/P8 的「请输入采购单价 / 请输入销售单价」降级为 **placeholder 与空态引导**，不再作为校验错误文案；
> - 测试依据：**AC-3.7.15** 已覆盖 0 元单价「保存 + 审核均成功」、`−1` 被拒且**文案必须是「单价不能为负数」**（写成「必须大于 0」判定不通过）、数量 `0` 仍须被拒。~~原「TC-028 建议补 0 元用例」~~——srs-doc 已有该用例，本条作废。前端侧的对应硬约束：**全库禁止出现「单价必须大于 0」**，数量则相反（**数量必须大于 0** 是正确且必须的）。

---

## 11. 三态处理约定（加载 / 空 / 错误）

### 11.1 全局与局部的分工

| 场景 | 归属 | 处理 |
|---|---|---|
| `401` | **全局** | 拦截器统一：清 token → warning → 跳登录 |
| `403` | **全局** | 拦截器统一：error Toast |
| `500` / 网络异常 | **全局** | 拦截器统一：error Toast + `console.error` |
| `400` / `404` | **全局**（除表单） | 拦截器 error Toast |
| `409` | **默认全局直出，三类局部接管** | ① **库存不足 → `ElMessage.error(res.message)` 直出**（D29/D32，**不弹 Modal、不套自己的文案模板、不自算缺口**）；② 编码重复 → 表单**内联错误**（`:prop` 上手动 `setErrors`）；③ 存在关联数据不可删 → Modal 引导改做其它操作；④ 单据状态不允许 → 直出 + 静默刷新行 |
| ~~库存不足 → `ConfirmDialog variant="execute"`（带「去采购入库」按钮）~~ | **作废** | **D29/D32：直出后端 message。**「缺口 Z 箱」这个演示点只有在原样展示后端整句时才成立 |
| 列表查询失败 | **局部** | `ProTable` 保留上一次数据 + 卡片内错误条 + `重试` |

> 接管方式统一通过 `request config` 的 `silentError`（§6.1），**禁止**在各页面自己 try/catch 后重复写一遍 Toast。

#### 11.1.1 错误码 → 提示粒度与文案对照（`src/api/request.ts` 单一实现）

| code | 提示形式 | **文案**（照抄，不许改写） | 副作用 | 依据 |
|:--:|---|---|---|---|
| `0` | 无 | — | 正常渲染 | §5.1 |
| `400` | `ElMessage.error` | 直出后端 `message`（内含首个错误字段描述） | 表单场景由 `silentError` 交给表单内联错误，不弹 Toast | §5.1 |
| `401` | `ElMessage.warning` + 跳转 | `登录已过期，请重新登录` | 清 `es:token` / `es:user` → `router.replace('/login?redirect=…')`，**保留原路径便于登录后跳回** | §5.1 + content-plan §2.5 |
| `403` | `ElMessage.error` | **`你没有该操作权限`** | 无跳转（路由级越权已由 guard 第 4 步进 `/403`） | §5.1 错误码表原句 |
| `404` | `ElMessage.error` | 直出后端 `message` | — | §5.1 |
| `409` | `ElMessage.error` | **直出后端 `message`**（四类业务冲突各有专属文案，**绝不改写成「操作失败」这类笼统文案**） | 见 §11.1 的局部接管 | §5.1 + **D29 / D32 / BR-49-3** |
| `500` / 网络异常 | `ElMessage.error` | `系统繁忙，请稍后再试`（网络类为 `加载失败，请检查网络后重试`） | `console.error` 原始 error | §5.1 + content-plan §2.5 |

**判定顺序硬约束**：`if (err.response)` 先取 HTTP 状态，再取 `data.code`；两者不一致时**以 `data.code` 为准**（后端可能用 200 包业务错误码），这条必须写在拦截器第一行，否则 401 会被当成 500 吃掉。

> ⚠️ **文案冲突待回写（403）**：`site-spec.md` §5.1 错误码表要求 403 提示 **`你没有该操作权限`**，而 `content-plan.md` §2.5 写的是 **`当前角色无此操作权限，请联系系统管理员`**（本文档 §3.3 第 4 步、§10.5 现状均引用后者）。按 §0.1 优先级（§5 管错误码处理），**拦截器统一用 §5.1 的 `你没有该操作权限`**；`content-plan` 那句更长、更适合做 Explain（带处置引导），建议保留在 **guard 第 4 步跳 `/403` 时的 Toast** 上——即「拦截器用短句 /403 页用长句」，两句话各司其职、都不删。请主理人确认后回写 content-plan 的适用范围。

### 11.2 加载三档

| 场景 | 表现 |
|---|---|
| 页面首次进入 | `el-skeleton animated rows=5`（块高 32px、间距 12px）；筛选区用 4 个 `160×34` 圆角块。**请求 <300ms 不显示**（`setTimeout(300)` 后置 `skeleton=true`，防闪） |
| 翻页 / 搜索 / Tab 切换 | `v-loading` 遮罩 `rgba(255,255,255,.65)`，spinner 主色 `#2563EB`；**骨架与 loading 不叠加** |
| 图表首次进入 | 矩形骨架，高度 = 该图实际高度（280 / 320） |
| 按钮 | 文案换进行时态 + EP loading，**宽度锁定**（避免文字变化抖动） |
| 全局 | 写入中 / 提交中的区域加 `aria-busy="true"`（§9-13） |

### 11.3 空状态

- 严格取 content-plan §2.4 表格（照抄，不许自造），每页对应文案见 §8 各页 ⑤；
- 搜索无结果 → `EmptyState variant="search"` + `重置` 按钮；
- 好消息空态（库存预警、待审核列表）→ `variant="ok"`，这是演示第 7 步与第 10 步的对比画面，必须做得干净；
- 空态区 min-height：卡片内 240px、表格内 200px（保留表头）。

### 11.4 错误态

| 层级 | 触发 | 表现 |
|---|---|---|
| 卡片级 | 列表 / 图表请求失败 | 卡片内容区替换：14px 错误图标 + 文案 + 次按钮 `重试`，保留上一次数据时不覆盖内容而是在顶部挂错误条 |
| 整页级 | dashboard / 报表（无主列表可退化） | 整页错误块，`重试` 重发全部请求 |
| 抽屉/弹窗级 | 详情类请求失败 | 抽屉内错误块 + `重试`；不自动关闭 |

### 11.5 表格 vs 图表 vs 抽屉

三者三态**互不共用实现**，但共用同一套文案数据源（`constants/dict.ts` 里的 `EMPTY_TEXT` 常量表），避免 15 页各写一份。

### 11.6 字段级 `null` 的三级降级（detail-design N4 落地）

后端已确认：非 ADMIN 的 `costAmount` / `grossProfit` / `monthProfit` 返回 **`null` 而不是 `0`**。因此所有取数点按三级处理，**不允许出现 `.toFixed` 作用于 `null`**：

| 层级 | 触发 | 处理 | 反例（禁止） |
|---|---|---|---|
| **单元格级** | 同一张表里个别行的值为 `null` | 渲染 `—`（`NumText` 内部判 `value == null` 直接出 `—` 并跳过格式化） | 渲染 `¥0.00` / `NaN` / 空白 |
| **列级（角色）** | 该角色下整列恒为 `null`（如 WAREHOUSE 看出库单的 `costAmount`） | **整列不渲染**（`columns[].adminOnly` + `ProTable` 依据 `usePermission().isAdmin` 过滤） | 给整列渲染一堆 `—` |
| **容器级** | 整张卡片的主数值为 `null`（如 WAREHOUSE 的 `monthProfit` 卡） | **不渲染整张卡**（`KpiCard` 的 `value === null` 时 `v-if` 掉整卡） | 渲染一张写着 `—` 的空壳卡 |

> ⚠️ **与 detail-design 的分歧已解决**：对方 N4 原口径是「判空展示 `—`」，经沟通后**对方认可并采纳本三级分法**（其文档已按此改写）。理由保留备查：D10 + design-spec §9-15「无权限的按钮与菜单不渲染」；且一张破折号 KPI 卡会被误读成「系统取数失败」。
> **SRS 侧已固化（NFR-46 / BR-12-1 / BR-17-1 / BR-70-3）**：列级 / 卡片级**不渲染**（DOM 中不存在，禁止占位成「无权限查看」「—」「¥0.00」）；单元格级才显示 `—`。验收点 **AC-3.12.14**（SALES 看商品列表 → 采购单价列整列消失；WAREHOUSE 看销量报表 → 金额类 KPI 卡整卡消失、成本列整列消失）。
> **同源坑（AC-3.12.12）**：金额为 `null` 时**禁止回落成 `0`**。`0` 会渲染成「毛利 ¥0.00」，同样是泄露且比 `—` 更难发现——`utils/format.ts` 的 `money()` 遇到 `null` 必须返回 `—`，**不允许** `?? 0`。
>
> 🔗 **后端侧对称纪律（detail-design 已立，与上面这条配成一对）**：所有按角色隔离的字段（采购单价 `purchasePrice`、`avgCost`、成本额 `costAmount`、`totalAmount`、`grossProfit`）对无权限角色**一律返回 `null`，VO 层直接不填充**，禁止 `BigDecimal.ZERO` / `0` / `""` 兜底。
> **为什么必须两头堵**：只要后端把 `null` 填成 `0`，前端的 `—` 就根本不会触发，页面照样是「毛利 ¥0.00」；反之前端写一次 `?? 0`，后端的 `null` 也白给。**缺任何一边，都会被另一边的「善意兜底」抵消。**
> 🔍 **验证必须抓原始 JSON，不能只看页面**（自检 #22）：页面若已被某处 `?? 0` 污染，看页面是看不出来的。验收动作是——SALES 打开销量报表 → Network 面板看 `#57` 响应体 → 确认是 `"grossProfit":null` 而不是 `"grossProfit":0`。

---

## 12. 性能约定

### 12.1 Element Plus 按需引入（C8 偏离后的落地与坑）

```ts
// vite.config.ts
Components({ resolvers: [ElementPlusResolver({ importStyle: 'sass' })] }),
```

**三个必须知道的坑（否则会漏样式，且只在某个弹窗上暴露）**

1. **非组件式调用**的 `ElMessage` / `ElMessageBox` / `ElNotification` / `ElLoading` 不会被自动引入样式 → 在 `main.ts` 显式补：
   `import 'element-plus/es/components/message/style/css'`（及其余三个）。
2. `importStyle: 'sass'` 需要项目能编译 EP 的 scss 变量；若配置出错会退化为无样式，因此 `styles/tokens.css` 的 `:root` 覆盖**必须与 EP 的 CSS 变量同名**（§1.7 已给出清单），且不依赖编译顺序。
3. `ElConfigProvider :size="'default'"` 必须在 `App.vue` 根层包裹，否则每个组件回落到 EP 默认 32px，与 §5 开篇「统一 34px」冲突。

收益：15 个页面实际用到的 EP 组件约 30 个，产物体积显著小于全量引入；代价是新增组件时忘了白名单会「没样式」，因此把上述四条写进 §13 自检。

### 12.2 图标

- `plugins/icons.ts` **显式注册白名单**（约 30 个），不 `* as Icons` 全量注册（全量是 ~1200 个组件，白白进包）。
- 业务图标与 KPI 图标同用 `@element-plus/icons-vue`，`stroke-width` 保持 1.5；**不引第二套图标库**（§6.1 硬约束 4）。

### 12.3 路由懒加载与缓存

- 全部 `.vue` 页面 `() => import(...)`；`vite.config.ts` 里按域手动分包：`ManualChunks` 把 `echarts`、`element-plus`、`vue-vendor` 分成三个长效缓存 chunk，业务代码按 views 目录自然分块。
- `unplugin-auto-import` 只自动导入 Vue/Pinia/Router 的组合式 API，业务模块一律显式 import（可追踪，也避免重构改名时自动导入没跟上）；
- keepAlive 策略见 §3.5（13 开 / 6 关）。

### 12.4 防抖 300ms（三处）

| 位置 | 内容 |
|---|---|
| `GoodsSelectDialog` 关键词 | 300ms 防抖后再请求 `#12`，并丢弃过期响应 |
| `SearchBar` 输入型字段 | 300ms 自动搜索 + 回车立即搜索（回车优先） |
| `useBreakpoint` / 图表 resize | resize 120ms 防抖；断点写入额外做「仅变化时写 store」 |

### 12.5 ECharts 按需引入、销毁与主题

```ts
// plugins/echarts.ts 只注册用得到的
use([LineChart, BarChart, PieChart, GridComponent, TooltipComponent, LegendComponent, TitleComponent, CanvasRenderer]);
echarts.registerTheme('es', ES_THEME);   // 主题色来自 theme/palette.ts
```

- 组件 `onBeforeUnmount` 必须 `chart.dispose()`，**否则答辩时切几次页面就卡**（§6.8-3）；
- `option` 变化用 `setOption(option, true)`（`notMerge: true`），避免上一份数据的 series 残留；
- 首帧 `animationDuration: 600`，更新 300；`prefers-reduced-motion` 时 `animation: false`（§9-12）；
- 色只写两处：`theme/palette.ts`（`ES_PALETTE` 8 色）与 `tokens.css`，图表 option 里**禁止出现色值字符串**。

### 12.6 表格不做虚拟滚动（明确结论 + 理由）

| 理由 | 说明 |
|---|---|
| 数据量根本不够 | 契约强制分页，`pageSize` 上限 100，单页最多 100 行 × 48px ≈ 4800px，浏览器完全吃得消 |
| 主子表明细表容不下虚拟滚动 | 明细行内嵌 `el-input-number` 与行级校验，虚拟滚动会复用 DOM 导致**输入过程中失焦、值串到下一行** |
| 与 `fixed` / 树形 / 展开行冲突 | 四个页面（商品、分类、单据、实时库存）需要固定列与树形，`el-table-v2` 的能力不对等 |
| 收益 < 风险 | 引入后能省的那点渲染时间，远小于「明细行丢值」这类致命 bug 的风险 |

替代优化（已足够）：`ProTable` 用 `v-if` 按断点隐藏次要列（§7.3）、`v-memo` 不做、`lazy` 不用于树表（两级数据一次性拉完）。

### 12.7 图片与字体

| 项 | 约定 |
|---|---|
| 字体 | 只用系统字体族（§1.6 `--es-font-sans`），**不下载 webfont**（本地部署无 CDN，下载反而增加首屏） |
| 数字字体 | `--es-font-num: Inter, "SF Pro Text", "Segoe UI", ..., sans-serif` + `.es-num` 的 `font-variant-numeric: tabular-nums`；Windows 兜底见遗留问题 B1 |
| 插画 | 全部 SVG（`login-hero.svg` 480×360、`empty-box.svg` 200×160、`empty-ok.svg` 96×96），内联或 `<img loading="lazy" alt>`；装饰性插画 `alt="" aria-hidden="true"`，**空态文字必须在 DOM 里可读**（§9-6） |
| 商品图 | **本期不提供上传控件**（无文件上传接口，见 §14-A10）；若后续补接口，规格为 ≤200KB、`webp/jpg`、≤400×400、列表非首屏 `loading="lazy"` |

### 12.8 体积预算

| chunk | 目标（gzip 后） |
|---|---|
| `vue-vendor`（vue/router/pinia） | < 60KB |
| `element-plus` | < 220KB |
| `echarts` | < 180KB（懒加载，只有 dashboard 与报表页才会请求） |
| 单个业务页 chunk | < 30KB |
| 首屏（登录 + layout + dashboard） | < 420KB |

---

## 13. 开发顺序与自检清单

### 13.1 开发顺序（先骨架后业务，先通用后个性）

| 阶段 | 内容 | 交付标准 |
|:--:|---|---|
| M0 工程地基 | Vite + TS + 别名 + proxy；`tokens.css` 与三项样式落地；`App.vue` + `ElConfigProvider`；空白 Layout | `npm run type-check` 通过；页面背景 `#F5F7FA`、控件 34px、按钮主色 `#2563EB` 肉眼可见 |
| M1 API 与类型 | `src/api/request.ts` + `types/**` + 14 个 `api/*.ts`（JSDoc 标编号；**`log.ts` 已随 D44 删除**） | 单测级自测：故意传错 token 能触发 401 跳登录；409 能弹出后端文案 |
| M2 通用组件 | `StatusTag` → `SearchBar` → `ProTable` → `KpiCard` → `PageDrawer`/`FormDialog` → `ConfirmDialog` → `EChart` → `EmptyState`/`AlertBar`/`PageHeader`/`NumText` | 用一个假页面（`/dev-kit`）把它们跑一遍三态 |
| M3 布局闭环 | 登录页 + 路由守卫 + 菜单渲染 + 顶栏下拉 + 改密 + 404/403 | 三个角色登录后菜单不同；手输无权限 URL 走 403 |
| M4 档案四页 | 商品 → 分类 → 供应商 → 客户 | CRUD 全通，409 三类（编码重复/有子节点/被单据引用）都能正确呈现 |
| M5 单据三页 | `OrderFormDrawer` 抽象 → 采购入库 → 销售出库 → 库存盘点 | **四态状态机跑通**：草稿编删、提交、审核通过（库存变）、驳回回草稿（库存不变）、冲销（库存回滚） |
| M6 库存与报表 | 实时库存 → 库存预警（含扫描） → 库存流水 → 销量报表 → 利润报表 | **demo 数字链（D24 入库组合 + D25 售价）**：入库 `100@18.00` → 入库 `100@20.00` → 均价 `19.0000` → 盘亏 2（余 198）→ 出库 `185 @ 26.00`（余 13）→ 阈值 20 触发 LOW（缺口 7）→ 利润 `4810.00` / 成本 `3515.00` / 毛利 `1295.00`（`26.92%`）；~~出库 180 / 售价 28.00 / 余 18 / 5040 / 3420 / 1620 / 32.14%~~ **全部作废** |
| M7 系统管理 | 用户管理 + 角色权限 Tab | ADMIN 两页可见；其它角色菜单无入口<br/>（**「操作日志」已随 D41/D44 彻底删除，原写在此处属过期口径**） |
| M8 打磨 | 三态补齐、无障碍 13 项、125% 缩放、ECharts dispose、CI grep | 见 §13.3 |

### 13.2 每页完成自检（打勾才能进入下一页）

| # | 自检项 | 判定依据 |
|:--:|---|---|
| 1 | 色值全部走 `var(--es-*)`，无硬编码 | `grep` 结果为空 |
| 2 | 状态标签符合 **D7 四态**（草稿灰/待审核橙/已完成绿/已冲销红），且带文字 | design-spec §2.1 |
| 3 | 接口字段名与类型与 §5 完全一致（尤其 `records`、`pageNum/pageSize`） | site-spec §5 |
| 4 | 文案取 content-plan（按钮动词、空态、Toast 三要素），术语 24 条无越界 | content-plan §2/§3 |
| 5 | 角色差异：菜单、按钮、金额列三层都对 | site-spec §2.2 + D10 |
| 6 | 禁用按钮必带 `title` 说明原因 | design-spec §5.1.2 |
| 7 | 审批按钮 loading + 期间 disabled | site-spec §6.3 |
| 8 | 加载 / 空 / 错误三态齐全，且骨架遵守 300ms 延迟 | design-spec §5.4.6 |
| 9 | 金额/数量列右对齐 + `.es-num` + 600 字重；负号是 U+2212 | design-spec §3.3/§3.4 |
| 10 | 卡片 `border-radius:14px; overflow:hidden` 且内部表格无自画边框/圆角 | design-spec 收尾第 1 点 |
| 11 | 每页**唯一 `<h1>`**，卡片 `<h2>`，弹窗 `<h3>`；焦点环可见；所有 `<img>` 有 `alt` | §9 硬项 1/6/7 |
| 12 | 列优先级按 §7.3 表格实现，1440 与 1280 两档各看一遍 | design-spec §7.3 |
| 13 | 图表：无数据不渲染、`dispose()` 已写、侧栏折叠后无留白 | §6.8 |
| **14** | **审核 / 冲销按钮按 D16 区分单据类型**：入库单审核按钮 WAREHOUSE 不可见、出库单审核按钮 ADMIN+WAREHOUSE 可见、**冲销按钮三个角色里只有 ADMIN 可见**；且页面调的是 `usePermission.canAudit/canReverse`，没有 `roleCode === 'ADMIN'` 硬编码 | D16 + §9.3 + §8.0.3/§8.0.4 |
| **15** | **金额位数分档正确**：4 位只出现在 §10.2.2 白名单的 3 处（且每处都带同屏乘积的注释）；**单独出现的 `unitCost`**、`unitPrice` / `purchasePrice` / `salePrice` / 各金额列**一律 2 位**；代码里没有对 A 档字段调用 `toFixed(2)`；**成交价类字段搜不到任何 4 位痕迹** | **§10.2.2 判定式**（D27 / BR-STK-03）+ BR-STK-02 分工表 + **D23** |
| **16** | **状态文案不被前端重写**：单据列表渲染的是 `:label="row.statusLabel"`；临时把后端返回改成缺失字段后，界面仍能显示「已完成」（走 `StatusTag` 回落），且**任何地方都搜不到 `2 → 已审核` 的映射** | §7.3 + §0.3 N1（D7） |
| **17** | **明细提交体正确**：入库 / 出库的 items **不含 `id`、不含 `deleted` 标记**（整份提交）；盘点 items **必须含 `id`**；明细不管哪种单据都**不可出现行删除标记字段** | §8.0.7（D11） |
| **18** | **`null` 不崩、不空洞**：非 ADMIN 打开出库列表与工作台不出现 `NaN` / `¥0.00` / `—` 铺满；`KpiCard` 的 `value=null` 是整卡消失而不是破折号 | §11.6（N4） |
| **19** | **趋势图走 `#60 + trendGroupBy=DAY`，且接口总数不超过契约表定义的 69 个**：代码里搜不到 `profit-trend` / `getProfitTrend`；`groupBy` 与 `trendGroupBy` 不混用 | §8.13（D20） |
| **20** | **4 位走白名单、不按命中数卡**：`rg 'kind="cost"' src` 的每一处命中都能归到 §10.2.2 白名单（① P11 均价列；② 同屏同时有 `unitCost` 与 `costAmount` 的位置），且 `rg -B1 -A1 'kind="cost"' src` **每处都带「同屏乘积字段」注释**；名单外的 4 位一律是误改 | **§10.2.2 第 3 条**（D27 / BR-STK-03）+ AC-3.9.9 |
| **21** | **单价允许 0**：录入单价 `0` 能保存成功（赠品场景）；全库的校验文案里搜不到「大于 0」，只有「不能为空 / 不能为负数」；**数量则相反**——`quantity` 的校验必须有「大于 0」，两条方向相反，禁止顺手统一成一句 | D21 + §10.7.1-R5 |
| **22** | **权限字段真为 `null` 而非 `0`**：以 ADMIN / WAREHOUSE / SALES 各打开报表与出库列表，**在 Network 面板抓原始 JSON**，确认无权限时是 `"grossProfit":null`、`"avgCost":null`、`"unitPrice":null`、`"totalAmount":null`，**而不是 `0` / `0.00` / `""`** | §11.6 + NFR-46 + detail-design 后端对称纪律 |
| **23** | **演示脚本用 D24 入库组合 + D25 售价**：入库 `100@18.00` → `100@20.00` → 均价 `19.0000` → 盘亏 2（余 198）→ **出库 `185` @售价 `26.00`** → 余 **13**、LOW 预警缺口 **7** → 再出库 50 → 后端 409「当前账面库存 13 箱，本次出库 50 箱，缺口 37 箱」→ 利润报表 **4810.00 / 3515.00 / 1295.00 / 26.92%**；演示脚本与 mock 里**搜不到 `10.00` / `12.00` / `28.00`**（前两个是旧算法算例值，第三个是被 D25 作废的售价）；且**不依赖「正好整除」**——临时把某笔改成 `33@7.77` 后，P11 均价列仍 4 位、「数量 × 均价 = 库存总值」仍成立 | **D24 + D25** + §10.2.2 + BR-STK-02 |
| **24** | **出库单成本按整单校验（D33）**：`Σ(明细 quantity × unitCost)` 四舍五入 2 位 === 单据头 `costAmount`；演示为单商品即 `185 × 19.0000 = 3,515.00`。**`OutboundItemVO` 里没有 `costAmount` 字段**——若有人加了这个字段，说明没跟上 D33 | **D33** + §8.7 ③ |
| **25** | **出库开单不做任何库存预判（D29）**：数量输入框旁只有**只读的「可用 N 箱」**；输入框**不会**变红、提交按钮**不会**置灰、「保存草稿」与「提交审核」都**不弹库存提示**；点「审核通过」**直接发请求**，前端不发任何预检查询 | **D29 / BR-49-1~2** + §8.7 ④ + §10.7.1 R7 |
| **26** | **409 直出后端整句（D29 / D32）**：审核过账返回 409 时页面出现的就是 `当前账面库存 X 箱，本次出库 Y 箱，缺口 Z 箱`；代码里**搜不到**自己拼的缺口算式与文案模板，也没有把 409 包成 Modal | **D29 / D32 / BR-49-3** + §11.1.1 |
| **27** | **冲销 409 两条可区分（D30）+ 演示顺序不能反**：`冲销将导致库存为负，请先处理相关出库单据`（BR-RV-03）与 `单据数据异常，冲销已终止，请联系管理员核查（差异 X.XXXX）`（BR-RV-07）各自直出、**没有被前端揉成一句**；第 12 步**先冲销入库单 → 得 BR-RV-03 的 409**，**再冲销出库单 → 成功**；**若第 1 幕弹的是「数据异常」，说明顺序反了**（库存已被顶回 198，BR-RV-03 不再命中） | **D30** + §8.0.3 之 2 + §8.0.3 冲销顺序框 |
| **28** | **登录页演示账号开关（D28）**：`.env.production` 设 `VITE_DEMO_ACCOUNT_ENABLED=false` 重新构建后，三个一键填充按钮在 **DOM 里整体消失**（不是 `disabled`）；dev 下可见；键名与 `=== 'true'` 写法都对 | **D28** + §8.1 |
| **29** | **出库审核人不越权（D31 + D16）**：演示第 7 步由 `store` 审核；以制单人身份打开自己的单据时**审核按钮不渲染**（不是置灰、不弹提示）；流水里筛 `sale` 为 0 条且空态给出解释文案 | **D31 / D16 / BR-51-4** + §8.7 ⑥-4 + §8.11 ⑤ |
| **30** | **库存流水可追溯且筛选区不越权（D31 / D34）**：① 筛选区**只有「商品 / 变动类型 / 日期范围」三项**，**没有「操作人」下拉**（AC-3.9.11）；② **操作人列保留并显示**、列头 tooltip 为「= 审核人，不是制单人」；③ **关联单号可点击跳转**到单据详情；④ 第 13 步列表是 **5 条**且第 5 条为 `+185 REVERSE`（绿色正数） | **D31 / D34 / D35 / BR-51-2 / BR-51-4 / BR-51-5** + §8.11 |
| **31** | **报表页与导航无多余入口（R-8 / R-9）**：两个报表页筛选区**只有「搜索 / 重置」两个按钮**（无导出）；侧边导航**无「操作日志」**，且 `rg "system/log" src` **0 命中**、`ls src/views/system/` **只有 `user/`**；销量趋势**只有金额 / 数量切换，没有日 / 月粒度**（`trendGroupBy` 不出现在销量报表） | **R-8 / R-9** + §8.12 ⑦ + §3.4 |

> **页面编号口径提示（跨文档对齐用）**：本文档用 **site-spec 的页面编号**（P07 = 采购入库、P09 = 销售出库、P14 = 库存流水）；SRS / 主理人消息里用的是**另一套编号**（P06 = 采购入库、P07 = 销售出库、P09 = 库存流水）。**同一条消息里出现两个编号时以语义名称为准，不要按编号数字对号入座。**

### 13.3 全局自检（可作为 npm script）

| 命令 / 动作 | 期望 |
|---|---|
| `npm run type-check`（`vue-tsc --noEmit`） | 0 error |
| `rg '#[0-9A-Fa-f]{6}' src --glob '!styles/tokens.css' --glob '!theme/palette.ts'` | 0 命中（色值只在两处） |
| `rg 'records' src/components` | 只有 `ProTable` 一处消费（防止各页散写） |
| 浏览器 1440×900 全屏 + **125% 缩放**（等效 1152 逻辑宽） | 无横向滚动条；表格不出现横向滚动 |
| 1024×768 最小视口 | 侧栏变抽屉；KPI 2×2 不错位 |
| Tab 键走查每页一次 | 焦点环全程可见，弹窗内焦点不外溢 |
| 三个角色各登录一遍 | 菜单与按钮符合 §2.2；SALES 看不到采购单价与利润报表 |
| `rg "roleCode === 'ADMIN'" src/views` | **0 命中**——一切角色判断必须走 `usePermission`（#14），否则 D16 调整时改动点会从 1 个炸成 16 个 |
| `rg "avgCost" src -l \| xargs rg "toFixed\(2\)"` | **0 命中**——A 档（`avgCost`）禁止降级成 2 位（#15 / §10.2.2）。表格内的 `\|` 渲染后就是竖线，实际敲的命令为 `rg "avgCost" src -l \| xargs rg "toFixed\(2\)"` |
| `rg "toFixed\(4\)" src` | **只 1 处命中**：`utils/format.ts` 的 `cost()`。别的任何地方手写 `toFixed(4)` 都是绕过 `kind="cost"` 白名单的失控点（#20）<br>⚠️ **别把这条与「4 位只许 3 处」混为一谈**：BR-STK-03 落地后 **4 位的合法展示位置有 3 处**（P11 均价列 / P14 流水单位成本列 / 出库详情抽屉结转成本），但它们**都走 `kind="cost"`，不写裸 `toFixed(4)`**。所以「`toFixed(4)` 只许 1 处」与「4 位有 3 处合法位置」**并不矛盾**——前者卡的是**裸函数调用**，后者说的是**组件用量**，两条一起才完整 |
| `rg -B1 'kind="cost"' src` | **每一处命中的上一行**都是「同屏乘积字段」注释（如 `// 4 位：同屏有 amount = quantity × unitCost（BR-STK-03）`），漏注释的按误改处理（#20）。**命中数按白名单判定，不按固定数字**（#20） |
| `rg "unitPrice\|purchasePrice\|salePrice\|totalAmount" src -l \| xargs rg "toFixed\(4\)\|kind=\"cost\""` | **0 命中**——成交价 / 金额类字段绝不允许沾上 4 位（D23 防误伤，#15）。表格内的 `\|` 渲染后就是竖线 |
| `rg "10\.00\|12\.00\|28\.00" src/mock docs/demo* 2>/dev/null` | **0 命中**——演示与 mock 统一用 **D24 入库组合 + D25 售价**的 `18.00 / 20.00 / 19.0000 / 26.00`，`10.00`、`12.00` 是旧算法算例值、`28.00` 是被 D25 作废的售价，三者均不得出现在演示数据与 mock 里（#23）。<br>⚠ **D36 白名单**：`28.00` 允许出现在**决策卡 D25 行与 `test-cases.md` OPEN-03 行**这两处说明文字中（`grep` 全库时），但**不得**出现在本命令扫的 `src/mock` 与 `docs/demo*` 里 |
| `rg "?? 0\|\|\| 0" src/utils/format.ts src/components` | **0 命中**——`money(null)` 必须返回 `—`，禁止 `?? 0` 兜底（#18 / §11.6） |
| `rg "VITE_ENABLE_DEMO_ACCOUNT" src .env* 2>/dev/null` | **0 命中**——旧键名已被 **D28** 作废，现为 `VITE_DEMO_ACCOUNT_ENABLED`（#28） |
| `rg "VITE_DEMO_ACCOUNT_ENABLED\s*===\s*['\"]true['\"]" src` | **恰好 1 处命中**（登录页）。写成 `!!import.meta.env.VITE_DEMO_ACCOUNT_ENABLED` 或 `=== true` 都是错的——**环境变量是字符串，`'false'` 会被判成真**（#28） |
| `rg "availableQuantity" src -l \| xargs rg "disabled\|:error\|MessageBox"` | **0 命中**——可用库存**只作只读展示**，不得驱动任何禁用 / 错误态 / 拦截（**D29**，#25）。表格内的 `\|` 渲染后就是竖线 |
| `rg "缺口\|可用库存仅" src` | **0 命中**——「缺口 Z 箱」是**后端整句**的一部分，前端不许自己拼；旧的 `可用库存仅 {n} 箱` 红字文案随 D29 作废（#25 / #26） |
| `rg "操作失败" src` | **0 命中**——409 不得被拦截器改写成笼统文案（**BR-49-3**，#26） |
| `rg "demo\." src/api` | **0 命中**——后端不引入任何 `demo.*` 配置（**D28**，#28） |
| ADMIN / WAREHOUSE / SALES 各打开同一张**待审核出库单** | 看到完全一致的三种按钮组合：ADMIN「审核通过/驳回」、WAREHOUSE「审核通过/驳回」、SALES「仅详情」；同一张**待审核入库单**则是 ADMIN 有审核按钮、WAREHOUSE 只有详情（D16） |
| 以 `sale` 登录后打开**自己开的**出库单 | **看不到审核按钮**（不置灰、不弹提示）；演示第 7 步的固定顺序是 `sale` 开单并提交 → **换 `store` 登录** → 审核通过（**D31**，#29） |
| 库存流水页看筛选区 | **只有 3 个控件**（商品 / 变动类型 / 日期范围），**搜不到「操作人」下拉**（**D31 / BR-51-5**，#30）。`rg "createBy" src/views/inventory/transaction` 必须 **0 命中** |
| 第 12 步两幕冲销演完后打开库存流水 | 列表**恰好 5 行**，第 5 行是 `+185` 的 `REVERSE`（**绿色正数**），连续性 `0→100→200→198→13→198` 逐行对得上（**D34**，#30） |
| 流水页「操作人」列 | 列内**永不出现 `sale`**；列头 tooltip 文案为「操作人 = 触发本次库存变动的审核人，不是制单人」（**D35 / BR-51-4**，#30） |

---

## 14. 结尾三行

### 14.1 实现中的关键取舍

1. **四态压过五态**（C1）：用 site-spec §4.6 + D7 的四态，砍掉 content-plan 的「已审核 → 仓管确认入库 → 已完成」与「确认入库/确认出库」按钮。代价是与 content-plan P6/P8 的按钮文案冲突（需回写），收益是「审核通过即库存变动」与后端 `#35/#43` 完全一致，答辩时不会出现「前端说还有一步、后端说已经生效」的自相矛盾。
2. **静态路由 + menus 只管渲染**，不用 `addRoute`（§3.4）：牺牲一点点「纯动态」的技术观感，换来编译期组件路径校验与「菜单脏数据不白屏」的容错。
3. **按需引入 EP**（C8）：偏离 site-spec §6.1 的稳妥建议，换取体积与技术深度；配 §12.1 四条兜底把踩坑成本锁死。
4. **`el-input-number` 不放 ¥ 与单位**：EP 没有 prefix/suffix 插槽，硬塞必抖；改为把符号上移到 label 与表头，展示态才用 `NumText` 带符号。
5. **缺接口就缺 UI，不用假数据糊**：销量报表 KPI 卡（§14-A8）、WAREHOUSE 工作台字段（A2）、合作单据数列（A5）三处**宁可不渲染也不前端求和**——加起来后才能被老师当场算穿的数字，是本项目最容易翻车的地方。
6. **局部更新走「全量 GET + 合并 PUT」**：停用档案、调整阈值都没有专用接口，与其要求后端加 PATCH，不如在 `useFormDialog.ensureFull()` 里统一兜住（§9.6）。
7. **表格不做排序、不做虚拟滚动**（§12.6）：承认是不完美，但在这个数据量下是性价比最高的选择。
8. **撤掉 409 的 `ConfirmDialog` 引导，改直出后端整句（D29 / D32）**：我原设计里 409 会弹一个带「去采购入库」按钮的弹窗，交互上更友好，但 D32 要求直出后端 message，且「缺口 Z 箱」这个演示点**只有在原样展示后端整句时才成立**。收益是演示点不丢、文案与后端永远一致（后端改口径前端零改动）；代价是少了一个一键跳转的便利，**且把所有恢复路径留给使用者自己走**。
9. **超卖不做前端预判（D29）**：放弃「录入时即时标红」这个看起来更贴心的体验。理由是前端拿的是缓存库存，并发下必然误判——把判决权交回后端审核过账那一刻，代价是用户要等到审核才知道超卖，收益是**不会出现「前端说够、后端说不够」的自相矛盾**。
10. **`kind="cost"` 用白名单判据而非「命中数恰好为 3」**：多一条注释纪律（每处 4 位都要写明同屏乘积字段）换来「合法的第四处不被误杀」与「有人手写 `toFixed(4)` 绕过时被抓到」。
11. **演示数字按决策来源分工，不合并成一个数字**：D24 管入库组合（`18.00/20.00` → 均价 `19.0000`），D25 管售价（`26.00`）。两份决策各管一段，我按来源拼出完整链路 `185 @ 26.00`，而不是挑一个全用——**冲突时不擅自取舍，按来源划界**。

### 14.2 我知道但没解决的遗留问题

| # | 问题 | 现状与兜底 |
|:--:|---|---|
| B1 | Windows 上 `tabular-nums` 的实际效果依赖本机字体（Segoe UI / Arial 对 `tnum` 特性支持不一致），不引 webfont 时可能达不到 design-spec 期待的「完全不抖」 | 兜底：金额/数量列**固定列宽 + 右对齐**，即便数字不等宽也不会推动布局；M8 阶段必须在 Windows 答辩机实测一次 |
| B2 | ~~16 页 vs 17 页未最终裁决（C4）~~ | **已裁决（D39 + D41）：15 页 = P01 登录 + 14 个业务页**，操作日志不做页面、P08/P10 为 Tab 保留号；已按 15 路由实现，两个 Tab 抽成独立组件。原 C4 条目作废 |动量接近零 |
| B3 | 「待入库 / 待出库」Tab 是否包含草稿态没有定义 | 现实现：Tab1 取 `status=1`；**建议**后端把 `status` 支持多值（A6） |
| B4 | 成功 Toast 需要「库存增加/减少 N 箱」，但 `#34/#35/#43` 响应是 `null`，前端只能用列表行的 `totalQuantity` 拼 | 数字来自同一份数据，一般对得上；但严格讲还是有偏差风险（A17） |
| B5 | 无 refresh token：8 小时后必须重登 | 已知并接受（本地部署、单次答辩 12 分钟内） |
| B6 | 角色「身份切换」（design-spec §5.7.3）无后端支持 | 本期不做；已登记 A12 |
| B7 | `prefers-reduced-motion` 与 ECharts 动画的开关系尚未在 CI 中验证 | M8 手工走查项 |
| B8 | content-plan §2.8「筛选下拉必须 5 项」与四态冲突（C6） | 前端只给 4 项；需回写 content-plan，否则联调时会被当成 bug |
| ~~**B9**~~ | ~~SRS AC-3.9.10 按行写法验收不了~~ | ✅ **已由 D33 终裁为整单校验并关闭**：`Σ(quantity × unitCost)` 四舍五入 2 位 === 单据头 `costAmount`，**不新增 `OutboundItemVO.costAmount` 字段**。保留条目作备查（§8.7 ③ 演示链路 + 自检 #24） |

### 14.3 需要后端配合的接口项

> 优先级：**阻塞** = 不做则该页核心演示不成立；P1 = 影响体验但不阻塞闭环；**P2 已裁决** = D18 明确本期不实现，实现时见备注中的回退方案。

**裁决状态一览（D18）**

| 状态 | 条目 | 说明 |
|:--:|---|---|
| ✅ **已解决（D26：读 `#57` 的 `summary`，注意 A8 曾由 D18 定过接口名，已被 D26 取代）** | A8 销量 KPI | 对应 SRS FR-70（FR-70 不绑端点，无需改），见 §0.4 ② |
| ✅ **已解决（D20 复用，非新增）** | A1 毛利趋势 | 走 `#60 + trendGroupBy=DAY`，接口总数不变（见下方 A1 行） |
| ✅ **已解决（D18 参数/口径）** | A6 `status` 多值、A15 SALES 本人口径 | Tab 改 `status=0,1`；前端不做任何客户端过滤 |
| ✅ **已解决（D19）** | A13 盘点审核权 | 收回为仅 ADMIN，`stocktake:audit` 只配 ADMIN |
| ✅ **已解决（D22）** | A18 `statusLabel` | 后端随 VO 下发；前端有则直渲、无则回落（§7.3） |
| ✅ **已解决（D23）** | A19 `unit_cost` 精度 | §3.4 统一为 `decimal(12,4)`（架构师修正），前端展示口径不变 |
| ⏸ **撤销（D31 / BR-51-5，不需要后端配合）** | **A7 流水按操作人筛** | 筛选控件整个撤销，`#53` **不加 `createBy`**；改为保留操作人**列**与关联单号**跳转**（§8.11）。**若后端已把 `createBy` 加进 §5，请撤回** |
| ⏸ **本期不实现（已知缺口，P2）** | A2、A3、A4、A5、A9、A10、A11、A12、A14、A16、A17 | 共 11 项，逐个在下方标注回退方案，**联调时不实现即不算缺陷** |

| # | 优先级 | 需求 | 为什么必须要 |
|:--:|:--:|---|---|
| A1 | ✅ **已解决（三方终裁 D20：复用，不新增）** | 毛利趋势走 **`#60 /api/reports/profit/list?...&trendGroupBy=DAY`**，缺日期**后端补 0**（D20） | ~~原「新增 `profit-trend` 阻塞项」~~ → **D20 撤销该缺口**，接口总数维持 **70**；team-lead / detail-design / srs-doc 三方口径已一致（FR-69 从不绑 URL）。~~A1 的按月回退预案~~**已删除**——那版是为 `groupBy=MONTH` 准备的，`DAY` 出来后问题不存在。鉴权、403、错误处理、补 0 **全部复用现有报表请求封装**，改动确实只有调用处一处 |
| A2 | ⏸ **P2 不实现** | ~~补 `monthSalesQuantity` / `pendingInboundCount`~~ | 采纳 detail-design 建议：**不补字段**。WAREHOUSE 两张卡改用 `#5` 已有的 `stockTotalAmount` / `todaySalesAmount`（§8.2），已是最终实现 |
| A3 | P1 | `#1` 登录失败时返回剩余尝试次数 / 锁定时长（或由后端拼好 message） | content-plan P01 要求「账号或密码错误，还可尝试 4 次」「账号已锁定 10 分钟」 |
| A4 | P1 | `ProductVO` 补 `barcode`、`imageUrl`；并确认 `#12` 是否只返回 `status=1` 的在售商品 | 否则商品编辑会丢失这两个字段的值（现实现已把这两项移出表单） |
| A5 | P1 | `SupplierVO` / `CustomerVO` 补 `orderCount`（合作单据数） | content-plan P4/P5 表头有这一列，当前无数据源（已移除该列） |
| A6 | ✅ **已解决（D18）** | `status` 支持**逗号分隔多值**（`status=0,1`） | Tab「待入库 / 待出库」已改 `status=0,1`（§8.6/§8.7） |
| A7 | ⏸ **撤销（D31）** | ~~`#53` 增加 `createBy`（操作人）筛选参数~~ | **已撤销**：流水记的是触发库存变动的**审核人**，销售员只制单从不过账，**补了也筛不出他**——等于放一个点开必空的控件。改为：`createByName` **列保留显示** + 关联单号可点击跳转（BR-51-2）。**后端无需加该参数** |
| A8 | ✅ **已解决（D26：读 `#57` 的 `summary`）** | 销量 KPI 汇总挂在现有 **`#57 /api/reports/sales/summary`** 响应的 `summary` 字段上 → `{ totalQuantity, totalAmount, orderCount, avgOrderAmount }` | ~~D18 曾定新增 `GET /api/reports/sales-summary`~~ → **D26 取代，接口总数维持 70**。必须后端聚合（BR-70-1），前端禁拉明细求和；WAREHOUSE 金额 `null` → 隐藏金额卡。SRS FR-70 不需改（本就不绑端点） |
| A9 | P1 | `LogVO` 是否补 `role`（角色名）与操作对象 | content-plan P16 表头有这两列，当前 VO 只有 `username/realName/module/operation` |
| A10 | P1 | 文件上传接口 `POST /api/files/upload` | 商品档案的 `image_url` 字段目前无法通过 UI 赋值 |
| A11 | ⏸ **P2 不实现（已裁决）** | ~~导出接口~~ | **主理人裁决：不写**（C3 已定案）。本期零导出按钮、零导出实现；content-plan 演示脚本第 14 步相应删除 |
| A12 | P1 | 「身份切换 / 视角预览」的 token 重签接口 | design-spec §5.7.3 的 ADMIN 视角切换，后端无对应能力 |
| A13 | ✅ **已解决（D19）** | 盘点**仅 ADMIN 可审核**，WAREHOUSE 只能建单与录实盘数 | `stocktake:audit` **只配给 ADMIN**（§8.0.4）；串联仍是 `#50 submit` → `#51 audit`（§8.10 ③）；WAREHOUSE 走完 Step3 渲染「已提交待审核」页 |
| A14 | P1 | 明确 `#18`/`#24` select 返回项是否排除 `status=0` 的停用档案 | 影响是否需要前端二次过滤 |
| A15 | ✅ **已解决（D18）** | SALES 的工作台与报表**只返回本人单据**，由后端按 `create_by` 过滤 | **前端一行过滤代码都不写**；毛利相关字段为 `null` 而非 0，页面按 §11.6 三级降级处理 |
| A16 | P1 | `#19`/`#25`（详情）确认返回全量字段，供「停用」合并 PUT 使用 | 现有 `#21`/`#27` 是全量覆盖式 PUT |
| A17 | P1 | `#34/#35/#43/#44` 的响应改为返回 `{ orderNo, quantityDelta }`（或至少 orderNo） | 让成功 Toast 能精确写成「入库单 RK…001 已入库，库存增加 100 箱」（content-plan §2.5 硬要求） |
| **A18** | ✅ **已解决（D22）** | 后端随 VO 下发 **`statusLabel`**（`0→草稿 / 1→待审核 / 2→已完成 / 3→已冲销`），并回写进 §5 字段表 | 前端 **§7.3** 已实现：优先渲染 `statusLabel` → 回落本地 D7 映射 → `props.text` 覆盖；**色值永不下发**，status=2 的文案是「已完成」不是「已审核」 |
| **A19** | ✅ **已解决（D23）** | `biz_order_item.unit_cost` 与 `inv_transaction.unit_cost` 统一 **`decimal(12,4)`**，已派架构师修正 §3.4 | 前端展示口径**不变**（§10.2.1）：`avgCost`/`unitCost` 4 位，其余金额 2 位。理由与 D23 一致——存 2 位会在 `SUM(quantity × unit_cost)` 时把 D12 消灭的尾差放回来 |

> A18 / A19 都不是「求新功能」，而是**把已经口头定好的决策落到契约文本里**；按 D18 归为 P2（本期不回写），前端按本文档 §0.3 / §7.3 的回落方案实现，任何一边先改都不会白屏。

**⏸ 本期不实现（已知缺口）的回退方案一览**——联调时「没做」不等于「有缺陷」：

| 条目 | 前端最终做法（已写进对应页面章节） |
|---|---|
| A3 登录剩余次数 | 后端 message 原样展示，兜底 `账号或密码错误`；不计数、不显示锁定倒计时 |
| A4 `barcode` / `imageUrl` | 商品表单**不放**这两个字段，避免编辑后被清空（§8.3 易错点 1） |
| A5 合作单据数 | 供应商/客户列表**不渲染**该列（无数据源宁缺） |
| ~~A7 流水按操作人筛~~ | **已撤销（D31）**：筛选区**无此控件**（§8.11 ②），改为保留**操作人列** + **关联单号跳转** |
| A9 日志角色/操作对象 | 不渲染这两列，`LogVO` 现有字段已够用 |
| A10 文件上传 | 商品图表单控件不提供（同时取消 webp/懒加载相关约定，见 §12.7） |
| A12 身份切换 | 顶栏不做切换入口（§4.3） |
| A14 select 排除停用档案 | 前端不做二次过滤，按后端返回原样渲染 |
| A16 详情全量字段 | 「停用」走 `useFormDialog.ensureFull()` 先拉详情再合并 PUT（§9.6） |
| A17 审核返回变动数 | Toast 用列表行已知的 `totalQuantity` 拼接（§14.2 B4） |
| A18 `statusLabel` | `StatusTag` 有则直渲、无则回落本地映射（§7.3） |
| A19 `unit_cost` 精度 | 存储按 D23 统一 `(12,4)`；展示按 **BR-STK-03 判定式**：同屏有乘积的 **3 处** 4 位（P11 均价列 / P14 流水单位成本列 / 出库详情抽屉结转成本），单独出现 2 位（§10.2.2）。~~A 档 4 位严格只给 P08 的 `avgCost`~~ → 该口径已被 BR-STK-03 取代 |

---

> **本文档的三句话总结**
> 1. **字段不许造**：所有字段名照抄 §5，缺字段宁可不渲染也不用前端算法糊。
> 2. **色值不许抄硬**：只有 `tokens.css` 与 `theme/palette.ts` 两处能写颜色，其余一律 `var(--es-*)`。
> 3. **状机只有一个**：四态（草稿 / 待审核 / 已完成 / 已冲销）+ 三级权限（菜单 → 按钮 → 后端鉴权），三层的依据都写在同一张表（§8.0.3 / §8.0.4）里，改一处三方同步。

