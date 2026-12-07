# 前端 Mock 接入指南（mock-guide.md）

> 适用对象：把 `easy-stock-web/mock/` 搬进真实 Vue3 工程的人。
> 事实来源：`docs/site-spec.md` §5 接口契约表（69 个接口）；决策依据：`docs/decisions-g1.md` D9 / D43 / D44。
> **红线先说在前面：mock 只服务前端独立开发期，绝不入库，绝不出现在答辩演示与任何截图里。**

---

## 一、目录结构：每个文件负责什么

```
easy-stock-web/mock/
├─ index.ts            # 汇总导出，按模块 import；vite.config 里 mockPath 指向本目录
├─ types.ts            # Result<T> / PageResult<T> 构造器 + 分页与多值筛选参数解析（无接口）
├─ db.ts               # 唯一一份内存数据源（商品/库存/单据/流水/预警/用户/菜单），不注册接口
├─ auth.mock.ts        # #1–#4    登录 / userInfo / 登出 / 改密，三个角色各一个账号
├─ dashboard.mock.ts   # #5       工作台 summary（利润字段按角色裁 null）
├─ base.mock.ts        # #6–#28   分类 5 + 商品 6 + 供应商 6 + 客户 6
├─ order.mock.ts       # #29–#44  采购入库 8 + 销售出库 8（含防超卖 409）
├─ stocktake.mock.ts   # #45–#51  盘点（建单自动带出账面快照）
├─ inventory.mock.ts   # #52–#53  实时库存 + 库存流水
├─ alert.mock.ts       # #54–#56  库存预警 + 手动扫描
├─ report.mock.ts      # #57–#60  销量报表（+summary）与利润报表（+trend）
└─ user.mock.ts        # #61–#69  用户 / 角色 / 权限树 / 角色授权
```

| 文件 | 行数 | 接口数 | 关键行为 |
|---|---|---|---|
| `index.ts` | 47 | 汇总 | 路由顺序说明 + 总数自检常量 `MOCK_COUNT` |
| `types.ts` | 254 | 0 | `ok()` / `fail()` / `bizFail.*` / `toPage()` / `csvNumbers()` / `tailId()` / **`idOf()`（D47）** |
| `db.ts` | 1741 | 0 | 演示数据、移动加权均价 `applyInboundCost()`、菜单按权限裁剪 `filterMenu()` |
| `auth.mock.ts` | 155 | 4 | 三个账号、`token → user` 内存映射、`currentUser()` 供其它 mock 复用 |
| `dashboard.mock.ts` | 104 | 1 | `monthProfit` 非 ADMIN 返回 `null`；`stockTotalAmount` 仅 SALES 返回 `null`（D45） |
| `base.mock.ts` | 544 | 23 | 编码重复 409；有子分类/关联商品/单据引用 409 |
| `order.mock.ts` | 736 | 16 | **出库审核防超卖 409**；审核时按加权均价结转成本；`maskByRole()` 落地 D45 裁剪 |
| `stocktake.mock.ts` | 291 | 7 | 建单带 `bookQuantity`；未填实盘数提交 409；备注仅建单可填（见 10.1） |
| `inventory.mock.ts` | 107 | 2 | `totalAmount = 数量 × 均价`；流水按 `bizType` 多值筛选；成本字段仅 SALES 裁 null（D45） |
| `alert.mock.ts` | 126 | 3 | LOW 缺口 7；重复处理 409；`#56 scan` 可现场造预警 |
| `report.mock.ts` | 231 | 4 | 利润三数 4810.00 / 3515.00 / 1295.00，毛利率 0.2692 |
| `user.mock.ts` | 293 | 9 | 删自己/停自己/清空 ADMIN 基础权限 → 409 |
| **合计** | **4629** | **69** | 与 `site-spec.md` §5 冻结的接口总数一致 |

> `db.ts` 是**唯一数据源**：所有 `*.mock.ts` 一律从这里读写，不在各自文件里另造一份商品/库存，
> 避免「商品管理页改了价格、库存页还是旧价」这种自相矛盾。

---

## 二、三个演示账号（口令统一 `123456`，仅 dev 有效）

| 账号 | 姓名 | 角色 | 能看到的菜单差异 |
|---|---|---|---|
| `admin` | 系统管理员 | ADMIN | 全部菜单，含利润报表、用户管理 |
| `store` | 陈仓管 | WAREHOUSE | 无客户管理、无利润报表；能审出库单、盘点、处理预警 |
| `sale` | 刘销售 | SALES | 无供应商、无盘点、无库存流水、无利润报表 |

- `permissions` 共 34 个权限码，按 `site-spec.md` §2.2 权限矩阵分配（制单权与审核权分离）。
- **D44**：已删除的操作日志接口与其权限码**不出现在本目录任何位置**（含注释）。

---

## 二之一、ID 序列化：Long 一律字符串（**D47**）

与 `docs/api/openapi.yaml` 的 D47 口径**完全一致**，mock 层已把全部 `Long` 型 ID 改成字符串收发。

**已被串化的（必须是 `string`）**

| 类别 | 字段 |
|---|---|
| 主键 | 各实体的 `id`（商品 / 分类 / 供应商 / 客户 / 用户 / 角色 / 单据 / 明细 / 流水 / 预警 / 权限树） |
| 外键 / 引用 | `parentId`、`productId`、`categoryId`、`supplierId`、`customerId`、`roleId` |
| 集合元素 | `permissionIds` 的元素、`userInfo.permissions` 的元素（权限码本就是字符串） |
| 新建返回值 | `#8 / #14 / #20 / #26 / #31 / #39 / #46 / #62` 的 `Result.data`（新记录主键） |
| 路径参数 | `pathId()` / `tailId()` 的返回值；取不到时返回**空字符串**（等价旧 `NaN` 语义，永不与真实 id 相等） |

顶级菜单 / 一级分类的 `parentId` 是 **`'0'`（字符串）**，不要再写 `parentId === 0`。

**仍然必须是数字的（禁止串化）**

`quantity` / `beforeQuantity` / `afterQuantity` / `bookQuantity` / `diffQuantity` /
`minStock` / `maxStock` / `currentQuantity` / `unitPrice` / `unitCost` / `avgCost` /
`amount` / `totalAmount` / `costAmount` / `salesAmount` / `grossProfit` /
`grossProfitRate` / `avgPrice` / `status` / `sort` / `pageNum` / `pageSize` / `total` /
`pages` / `rank` / `orderCount` / `level`（客户等级 1-5）/ `permType`（1 目录 / 2 菜单 / 3 按钮）。

**落地细节**

- `types.ts` 提供 `idOf(value)`，统一替代原来的 `Number(x ?? 0) || 0`。它把 `0` / `'0'` /
  空串 / undefined **一律归一化成空串**，因此调用方的 `if (!id)` 与改动前的 `if (!numId)`
  判定结果**完全一致**（这条已逐分支实测：`categoryId: 0`、`'0'`、缺失、`supplierId: ''` 编辑，
  返回的 code 与改动前相同）。业务代码不要自行 `Number(id)`。
- `db.ts` 里的 `seq` 自增**计数器仍是 `number`**（只为了 `++` 方便），但对外暴露的
  `nextId.*()` **一律返回 `String(...)`**。计数器不是下发的 ID，无需串化。

### ⚠ 权限 id 是「下标派生」的简化，不要当真雪花用

`permissionTree` 的**叶子节点 id** 与 `rolePermissionIds` 的元素，都由
`ALL_PERMISSIONS` 的下标 +1 派生（`id = String(i + 1)`），**不是雪花 ID**：

```ts
ALL_PERMISSIONS.forEach((code, i) => {
  dir.children.push({ id: String(i + 1), permCode: code, ... })
})
rolePermissionIds['1'] = ALL_PERMISSIONS.map((_, i) => String(i + 1))   // ADMIN 全选 34 个
```

**联调时必须注意**：真后端接上以后，`#68 / #69` 要按**真实的 `sys_permission.id`** 存取，
不要沿用这个「下标 +1」口径。`user.mock.ts` #69 里那段「折成 1-based 序号做合法性过滤
（`n > 0 && n <= ALL_PERMISSIONS.length`）」是**为这个简化服务的**，真实 id 下应改为
「校验 id 是否存在于权限表」或直接原样存取。

---

## 三、`vite.config.ts` 挂载方式（可直接抄）

```ts
import { defineConfig, loadEnv } from 'vite'
import vue from '@vitejs/plugin-vue'
import { fileURLToPath, URL } from 'node:url'

export default defineConfig(async ({ mode }) => {
  // 第三个参数传 '' → 读取全部 VITE_ 前缀变量
  const env = loadEnv(mode, process.cwd(), '')

  // ★ 双保险之一：只有「非生产 且 开关为 true」才启用 mock
  const useMock = env.VITE_USE_MOCK === 'true' && mode !== 'production'

  const plugins = [vue()]

  if (useMock) {
    // ★ 双保险之二：动态 import。生产构建时这个分支整体不执行，
    //   vite-plugin-mock 与 mock/ 都不会被打进产物（D43 硬约束 3）
    const { viteMockServe } = await import('vite-plugin-mock')
    plugins.push(
      viteMockServe({
        mockPath: 'mock', // 相对项目根目录，即 easy-stock-web/mock/
        supportTs: true, // mock 用 TypeScript 编写
        localEnabled: true, // dev 生效
        prodEnabled: false, // ★ 生产构建关闭
        injectCode: '', // 不在生产注入任何 mock 引导代码
        logger: true, // 控制台打印命中的 mock 路由，方便排查
      }),
    )
  }

  return {
    plugins,
    resolve: {
      alias: { '@': fileURLToPath(new URL('./src', import.meta.url)) },
    },
    server: {
      port: 5173,
      // mock 中间件注册在 proxy 之前：命中 mock 路由就直接返回，不会转发到 8080
      proxy: {
        '/api': {
          target: env.VITE_PROXY_TARGET || 'http://localhost:8080',
          changeOrigin: true,
        },
      },
    },
  }
})
```

依赖：`npm i -D vite-plugin-mock`（建议 `^2.9`）。若 `mockPath: 'mock'` 扫不到，
改成显式引用：`viteMockServe({ mockPath: fileURLToPath(new URL('./mock', import.meta.url)), supportTs: true })`。

---

## 四、环境变量

### `.env.development`

```dotenv
VITE_APP_TITLE=存易通 EasyStock
# 前端统一走同源 /api，由 Vite proxy 转发；联调后端时无需改业务代码
VITE_API_BASE=/api
# ★ dev 打开 mock
VITE_USE_MOCK=true
# 关掉 mock 做联调时，指向真实后端
VITE_PROXY_TARGET=http://localhost:8080
# 登录页「演示账号一键填充」按钮开关（答辩切号演示用，D28）
VITE_DEMO_ACCOUNT_ENABLED=true
```

### `.env.production`

```dotenv
VITE_APP_TITLE=存易通 EasyStock
VITE_API_BASE=/api
# ★ 生产必须为 false（D43）。生产环境由 Nginx 把 /api 反代到后端，不再需要 proxy
VITE_USE_MOCK=false
# 演示账号一键填充同样必须关掉——它是答辩演示功能，绝不能进生产（D28 / D43）
VITE_DEMO_ACCOUNT_ENABLED=false
```

> `package.json` 的 scripts 保持常规：`"dev": "vite"`、`"build": "vue-tsc --noEmit && vite build"`。
> **主理人裁定：`mock/` 不进主 `tsconfig.json` 的 `include`**。理由：① `mock/` 是 dev 期假数据，让它阻塞 `npm run build` 不合理；
> ② D43 要求生产产物不含 mock，让生产构建依赖 dev 数据的类型正确性，方向是反的。
> 做法：另建 `tsconfig.mock.json` 只 include `mock/**/*.ts`，并加一条 `"type-check:mock": "vue-tsc --noEmit -p tsconfig.mock.json"` —— 类型问题仍可单独查，但不挡生产构建。

---

## 五、接入步骤

1. `npm i -D vite-plugin-mock`。
2. 把 `easy-stock-web/mock/` 整个目录拷进前端工程根目录（与 `src/` 同级）。
3. 按第三节改 `vite.config.ts`；按第四节建两个 `.env` 文件。
4. `src/api/request.ts`（**注意不是 `src/utils/request.ts`，位置已统一**）的 `baseURL` 用 `import.meta.env.VITE_API_BASE`；
   拦截器按「先判 HTTP 状态 → 再解包 `data` → 再按 `code` 分支」写（见第六节）。
5. `npm run dev` → 用 `admin / 123456` 登录，走通「登录 → 工作台 → 商品 → 出库单审核」。
6. **联调切换**：只把 `.env.development` 的 `VITE_USE_MOCK` 改成 `false` 即可切到真实后端，
   `mock/` 一行都不用删。建议按模块逐步停用（先停 `base`、`dashboard`，再停 `order`）。

---

## 六、与 mock 对齐的三条前端约定

1. **统一响应体**：所有接口（含登录）都是 `{ code: 0, message: '操作成功', data }`。
   分页 `data = { records, total, pageNum, pageSize, pages }`，**数组字段固定叫 `records`**。
2. **错误码在 body 里，不在 HTTP 状态码上**：mock 与后端 `@RestControllerAdvice` 一致，
   业务错误一律 **HTTP 200**，`code` 放在响应体。
   ⚠ 所以 **不要用 `error.response.status === 409` 判断超卖**，409 在 `data.code` 里。
   只有 401 这类网络层问题才会出现非 200。
3. **无权限字段返回 `null` 而不是 `0`**（全库硬约定）：
   `monthProfit` / `costAmount` / `grossProfit` / `summary.grossProfit` / `summary.salesAmount` /
   `StockVO.avgCost` / `stockTotalAmount` / `items[].unitCost` 等，
   为 `null` 时前端**整卡或整列隐藏**，不得用 `0`、破折号、`--` 占位，也不得留空白格。

### 6.1 字段裁剪口径速查（§5.4 / §5.10 / §5.12 / D10 / D20 / **D45**）

| 字段 | ADMIN | WAREHOUSE | SALES | 依据 |
|---|---|---|---|---|
| `#5 dashboard.monthProfit` | 数值 | `null` | `null` | §5.4 利润字段 |
| `#5 dashboard.stockTotalAmount` | 数值 | 数值 | **`null`** | **D45**（成本，只裁 SALES） |
| `#52 StockVO.avgCost` / `totalAmount` | 数值 | 数值 | **`null`** | **D45** |
| `OutboundVO.costAmount` / `grossProfit` | 数值 | `null` | `null` | §5.10 利润口径（仍按契约，不在 D45 调整范围） |
| `OutboundVO.items[].unitCost` | 数值 | 数值 | **`null`** | **D45** |
| `#53 TransactionVO.unitCost` / `amount` | 数值 | 数值 | `null`（不可达） | SALES 无 `transaction:view`，在 #53 上先被 403 |
| `#57 summary.grossProfit` | 数值 | `null` | `null` | D20 / BR-70-3 |
| `#57 summary.salesAmount` 与 `records[].amount` / `avgPrice` | 数值 | **`null`** | 数值（仅本人口径） | D20「WAREHOUSE 隐藏金额列」 |
| `#59 / #60` 利润报表 | 数值 | **403** | **403** | §5.14 契约原文 |

> **D45 的一句话理由（答辩要能说出来）**：D10 保护的是「**利润**」不是「**成本**」。
> 实时库存是仓管员的核心作业页（§2.2 WAREHOUSE = ✔），盘点与成本核算都要看均价，
> 一刀切裁掉会让仓管没法干活；销售员只管卖货，成本对他无意义且属敏感数据，故**只裁 SALES**。

落地位置（改口径只改这三处）：

| 位置 | 变量 / 函数 |
|---|---|
| `dashboard.mock.ts` | `const hideCost = user.roleCode === 'SALES'` → `stockTotalAmount` |
| `inventory.mock.ts` | `const hideCost = user.roleCode === 'SALES'` → `avgCost` / `totalAmount` |
| `order.mock.ts` | `maskByRole(order, roleCode)` → `items[].unitCost` |

---

## 七、验收判据（照着跑一遍）

| # | 判据 | 命令 / 操作 | 期望 |
|---|---|---|---|
| 1 | dev 下断网仍能走通登录到工作台 | 把 `VITE_PROXY_TARGET` 改成一个**不存在**的端口，`npm run dev`，登录 `admin / 123456` | 登录成功、工作台有数；Network 里 `/api/auth/login` 返回 200 且 `code: 0` |
| 2 | 生产构建产物搜不到假数据 | `npm run build && grep -r "A4复印纸" dist/` | **0 命中** |
| 3 | 生产产物搜不到 mock 令牌 | `grep -r "mock-token" dist/` | **0 命中** |
| 4 | `log:view` 零命中（D44） | `grep -rn 'log:view' easy-stock-web/mock/ \| wc -l` | **0** |
| 5 | 操作日志路径零命中（D44） | `grep -rn 'api/logs' easy-stock-web/mock/ \| wc -l` | **0** |
| 6 | 三个已作废价格数字零命中（D43） | `grep -rnE '\b(1[02]\|28)\.00\b' easy-stock-web/mock/ \| wc -l` | **0** |
| 7 | 出库超卖必须 409 | 以 `admin` 审核出库单 `OUT20241110001`（50 箱 vs 账面 13 箱） | `code: 409`，message 含「当前账面库存 13 箱，本次出库 50 箱，缺口 37 箱」；刷新实时库存**仍是 13** |
| 8 | 权限裁剪 | `sale` 登录后调 `GET /api/reports/profit/summary` | `code: 403`；工作台 `monthProfit` 为 `null` |
| 9 | 盘点未填实盘数 | 提交盘点单 `ST20241110001` | `code: 409`，message 点名第几行哪个商品未填 |
| 10 | 利润三数 | `admin` 调 `GET /api/reports/profit/summary` | `4810.00 / 3515.00 / 1295.00`，`grossProfitRate = 0.2692` |

> ⚠ **判据 6 必须带词边界 `\b`**：D25 强制的销售额 `4810.00` 里本身就含有已作废数字的子串，
> 不加 `\b` 会把「必须存在的演示数字」误判成违规。这条已上报主理人。

---

## 八、红线：mock 不入库、不参与答辩（D43）

| | Mock 数据 | 演示数据（D9） |
|---|---|---|
| 存在位置 | `easy-stock-web/mock/`，前端工程内 | 数据库，由页面录入 |
| 生效环境 | **仅 dev**（`VITE_USE_MOCK=true`） | 全环境 |
| 是否入库 | **绝不入库**，只在 Node 进程内存里返回，dev server 重启即重置 | 真实落库 |
| 是否参与答辩 | **禁止**出现在演示与任何答辩截图 | 唯一的演示数据来源 |
| 谁维护 | 前端开发期自维护，联调后逐步停用 | 演示者现场录入 |

三条硬约束：

1. 内存态：**不写 localStorage、不写 IndexedDB、不调任何写库接口**。所有状态在 `db.ts` 的数组里，重启归零。
2. 不伪造逻辑：出库超卖必须返回 409 且**库存一分不动**；不提供「点了就成功」的假象
   （`order.mock.ts` 的 `#43` 是先全单校验、再一次性扣减）。
3. 生产隔离：`prodEnabled: false` + 动态 `import()` 双重保险，构建产物里搜不到任何假数据字符串。

---

## 九、mock 的已知简化（联调时必须与后端对齐）

| 项 | mock 行为 | 联调注意 |
|---|---|---|
| 登录 token | `mock-token-<userId>-<ts>`，内存 Map | 真实是 JWT，401 由后端拦截器产生 |
| 工作台 / 报表数字 | **定格值**（D24/D25 演示链路），不做实时聚合 | 后端需真实聚合；BR-70-1 严禁前端算 `summary` |
| 库存流水 | 只造了演示窗口内的 5 条，不保证账套闭合 | 正式数据由审核/冲销/盘点真实产生 |
| 预警 | 是**扫描那一刻的快照**，与实时库存不一致属正常 | 前端不要拿预警数量与库存表做一致性校验 |
| 分页越界 | 返回最后一页（对齐 MyBatis-Plus） | 与后端分页插件行为保持一致 |
| 时间字段 | 固定 `2024-11-xx` + 运行时 `now()` 混用 | 联调后以数据库时间为准 |

---

## 十、已知缺口与易踩的坑

### 10.1 盘点单备注没有编辑接口（不新增接口，守 69）

`remark` **只能在 `#46` 建单时填写**。`#48 PUT /api/stocktakes/{id}` 的入参只有 `items`，
改不了备注；草稿态也没有「改备注」接口。**为此不新增接口**（D44 锁定 69 个）。

前端处理：编辑盘点单页面**不渲染备注输入框**，或渲染为禁用态并提示「备注仅在建单时填写」。

### 10.2 ⚠ mock 初始态 ≠ 演示终态

mock 里的初始数据是「演示链路跑完之后」的一张**静态快照**：

- A4复印纸停在 **13 箱**、LOW 预警**缺口 7** —— 这是「出库 185 之后」的瞬间；
- 同时流水里又有 `+185 REVERSE`（冲销回滚）—— 那是「再冲销之后」的瞬间。

这两个状态在真实演示里是**先后关系、不是并存关系**，静态快照无法同时表达，
所以 mock 把 `+185 REVERSE` 放在第二个商品（人体工学办公椅 20 → 205）上，
让 dev 期既能看到「1001 库存 13 + LOW 缺口 7」，又能看到 REVERSE 类型的流水。

**不要误以为 mock 里的 13 箱就是演示终态。** 演示数据一律按 **D9 由页面 CRUD 录入**，
**mock 绝不入库、绝不参与答辩（D43）**。

### 10.3 自检判据必须带词边界

见第七节判据 6：D25 强制的销售额 `4810.00` 里本身就含有已作废数字的子串，
`grep` 不加 `\b` 会把「必须存在的演示数字」误判成违规。

### 10.4 ⚠ 权限树的模块分组映射必须覆盖全部 34 条权限（静默丢权限）

`db.ts` 的 `PERM_MODULE` 把每个权限码映射到 `permissionTree` 的二级目录：

```ts
const PERM_MODULE: Record<string, string> = {
  'dashboard:view': '工作台',   // ← 少这一条就会出事
  'product:list': '商品',
  // ...必须覆盖 ALL_PERMISSIONS 的每一条（当前 34 条）
}
```

**故障链条**：`PERM_MODULE` 漏一条 → `ALL_PERMISSIONS.forEach` 里 `permissionTree.find(...)`
找不到目录就 `return`，该权限**永远不生成叶子节点** → `rolePermissionIds` 里的 id 在树上
**找不到对应节点** → el-tree 的 `setCheckedKeys` 遇到不存在的 key **静默忽略、不报错** →
管理员打开「角色权限」对话框时该权限显示为**未勾选**，保存后就被**悄悄抹掉**，
且界面上完全没有提示。

> 这个坑真实发生过一次：`dashboard:view` 曾经漏掉，导致管理员保存权限后丢失
> `dashboard:view`，登录后看不到工作台。这正是 D17「冲销快照」那一类
> **不报错、只悄悄失真**的缺陷，必须在 dev 期堵住。

**连带的一条纪律**：目录节点自身的 `permCode` 必须留空。否则树上会出现
「目录 工作台（`permCode: 'dashboard:view'`）+ 子项 dashboard:view」两个同名勾选框，
rolePermissionIds 里存的只是子节点 id，父节点呈现未勾选状态，视觉自相矛盾。

**自检判据（加到 §十二 一起跑）**：`ALL_PERMISSIONS` 的每一条都能在权限树里找到节点，命中数 = **34**；
且每个角色 `permissionIds` 里的**每一个 id 都能在树上找到对应节点**：

```bash
node -e "
const db = require('./out/db.js')
const flat = (l, a = []) => { l.forEach(n => { a.push(n); flat(n.children || [], a) }); return a }
const nodes = flat(db.permissionTree), ids = new Set(nodes.map(n => n.id))
console.log('ALL_PERMISSIONS =', db.ALL_PERMISSIONS.length)
console.log('叶子节点数      =', nodes.filter(n => n.permType === 3).length, '(须 = 34)')
console.log('树中缺失的权限码=', JSON.stringify(db.ALL_PERMISSIONS.filter(c => !nodes.some(n => n.permCode === c))), '(须 = [])')
console.log('落不到节点的 id =', JSON.stringify([...new Set(Object.values(db.rolePermissionIds).flat())].filter(i => !ids.has(i))), '(须 = [])')
"
```

冒烟套件里已有对应的 4 条断言（`67.4` – `67.7`），已验证：**去掉 `PERM_MODULE` 任意一条，这 4 条会全部变红**。

---

## 十一、契约裁定记录（主理人已裁定，勿再自行改动）

| # | 问题 | 裁定 | mock 落地 |
|---|---|---|---|
| 1 | 成本字段是否对非 ADMIN 裁 null | **D45：只裁 SALES**（ADMIN / WAREHOUSE 正常返回） | `dashboard.mock.ts` / `inventory.mock.ts` 的 `hideCost`；`order.mock.ts` 的 `maskByRole` |
| 2 | `OutboundVO.items[].unitCost` 是否裁剪 | 同上，**只裁 SALES**；`costAmount` / `grossProfit` 维持仅 ADMIN | `order.mock.ts` → `maskByRole()` |
| 3 | §2.1「SALES 看利润报表」与 §2.2 矩阵冲突 | 按矩阵与 D10：SALES **无** `report:profit`；§2.1 由契约负责人回写为「看销量报表（仅本人口径）」 | `db.ts` → `ROLE_PERMISSIONS.SALES` |
| 4 | #57「WAREHOUSE 隐藏金额列」未进 §5.14 响应列 | 按 D20 执行，`amount` / `avgPrice` / `summary.salesAmount` 一并裁 null；契约负责人回写 §5.14 | `report.mock.ts` → `maskAmount()` |
| 5 | 错误码走 HTTP 状态码还是 body.code | **HTTP 200 + `body.code`**，HTTP 状态码恒为 200，前后端**只按 body.code 分支**，不写两套 | 全部 mock 统一用 `bizFail.*` |
| 6 | `StocktakeVO` 缺 `categoryId`（#46 入参有） | 补进 VO | `db.ts` / `stocktake.mock.ts` 已在订单对象上带 `categoryId` |
| 7 | 盘点草稿改备注缺接口 | **不新增接口**，见 10.1 | `stocktake.mock.ts` 顶部注释已写明 |

> 3 / 4 / 5 / 6 由负责契约的成员回写 `site-spec.md`；回写完成后需再核对一次 mock 与契约是否一致
> （重点看 `statusLabel` 四态文案、#57 的 `summary` 字段、#60 的 `trendGroupBy` 参数名）。

---

## 十二、自检脚本（可选，随工程一起跑）

把下面这段存成 `easy-stock-web/scripts/check-mock.sh`，CI 或交付前跑一次：

```bash
#!/usr/bin/env bash
set -e
cd "$(dirname "$0")/.."
echo "[1] 作废价格数字（须带词边界）:"
grep -rnE '\b(1[02]|28)\.00\b' mock/ || echo "    0 命中 PASS"
echo "[2] 已删除的操作日志权限码:"
grep -rn 'log:view' mock/ || echo "    0 命中 PASS"
echo "[3] 已删除的操作日志路径:"
grep -rn 'api/logs' mock/ || echo "    0 命中 PASS"
echo "[4] D47: 不应再有把 id 转数字的代码:"
grep -rnE "Number\([a-zA-Z.]*(categoryId|productId|supplierId|customerId|roleId|parentId|permissionIds)" mock/ || echo "    0 命中 PASS"
echo "[5] D47: 业务字段不应被串化:"
grep -rnE "(quantity|minStock|maxStock|unitPrice|unitCost|avgCost|amount|status|sort|level|rank|orderCount): '" mock/ || echo "    0 命中 PASS"
```

### 12.1 权限树完整性自检（10.4 的判据，需先把 mock 编译成 CommonJS）

```bash
# 先编译：npx tsc --strict --module CommonJS --esModuleInterop --skipLibCheck --outDir .tmp-mock mock/index.ts
# 注意：out/db.js 的路径按你的实际产物目录调整
node -e "
const db = require('./out/db.js')
const flat = (l, a = []) => { l.forEach(n => { a.push(n); flat(n.children || [], a) }); return a }
const nodes = flat(db.permissionTree), ids = new Set(nodes.map(n => n.id))
console.log('ALL_PERMISSIONS =', db.ALL_PERMISSIONS.length)
console.log('叶子节点数      =', nodes.filter(n => n.permType === 3).length, '(须 = 34)')
console.log('树中缺失的权限码=', JSON.stringify(db.ALL_PERMISSIONS.filter(c => !nodes.some(n => n.permCode === c))), '(须 = [])')
console.log('落不到节点的 id =', JSON.stringify([...new Set(Object.values(db.rolePermissionIds).flat())].filter(i => !ids.has(i))), '(须 = [])')
"
```

期望：`ALL_PERMISSIONS = 34`、叶子节点 `34`、缺失权限码 `[]`、落不到节点的 id `[]`。

