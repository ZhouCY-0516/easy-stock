/**
 * mock/types.ts
 * ---------------------------------------------------------------------------
 * 对应契约：docs/site-spec.md §5.1「通用约定」（统一响应体 / 分页出参 / 错误码表）
 *
 * 本文件不直接注册任何接口，只提供三类工具：
 *   1. 统一响应体  Result<T>  —— { code: 0, message: '操作成功', data: T }
 *   2. 分页构造器  PageResult<T> —— records / total / pageNum / pageSize / pages
 *   3. 查询参数解析 —— 分页入参（pageNum / pageSize）与 D18③/D20 的逗号分隔多值筛选
 *
 * 【本目录全局红线 · D43】
 *   - 这里的假数据只在 dev 生效，绝不入库、绝不出现在答辩演示与任何截图里；
 *   - 示例值一律使用 D24/D25 口径（100@18.00 / 100@20.00 / 均价 19.0000 / 售价 26.00 /
 *     利润 4810.00 / 3515.00 / 1295.00 / 26.92%），
 *     不得出现 D25 已作废的三个价格数字；
 *   - D44：操作日志接口与其权限码已一并删除，本目录任何位置都不得出现这两个字符串。
 *   - D47：Long 型 ID（主键 / 外键 `xxxId` / `permissionIds` 元素 / 新建接口返回的主键）
 *     一律以**字符串**收发，`pathId()` / `tailId()` 也返回字符串，禁止 `Number()` 转换。
 *     例外：数量、金额、状态、排序、分页仍是数字。
 *
 * 【HTTP 状态码口径（重要，前端按此写拦截器）】
 *   mock 与后端 `@RestControllerAdvice` 保持一致：业务错误一律 **HTTP 200**，
 *   错误码放在响应体的 `code` 字段里（400 / 401 / 403 / 404 / 409 / 500）。
 *   只有真正的网络层错误才会出现非 200 状态码。
 *   因此 axios 拦截器必须写成「先判 HTTP、再解包 data、再按 code 分支」，
 *   不要用 HTTP 状态码去判 409 —— 409 在 body 里。
 * ---------------------------------------------------------------------------
 */

/** 统一响应体。所有接口一律包装，包括登录（§5.1） */
export interface Result<T = unknown> {
  code: number
  message: string
  data: T
}

/**
 * 分页出参。数组字段固定叫 `records`（对齐 MyBatis-Plus IPage），
 * 前端 ProTable 只认这一个名字，禁止改成 list / rows / items。
 */
export interface PageResult<T = unknown> {
  records: T[]
  total: number
  pageNum: number
  pageSize: number
  pages: number
}

/** 成功：code = 0 */
export function ok<T>(data: T, message = '操作成功'): Result<T> {
  return { code: 0, message, data }
}

/** 失败：code 取 §5.1 错误码表，data 固定为 null */
export function fail(code: number, message: string): Result<null> {
  return { code, message, data: null }
}

/** 常用错误码的快捷方法，避免各文件手写魔法数字 */
export const bizFail = {
  /** 400 参数校验失败：message 内含首个错误字段描述 */
  badRequest: (message: string) => fail(400, message),
  /** 401 未登录 / Token 过期：前端清空 token → router.replace('/login') */
  unauthorized: (message = '登录已过期，请重新登录') => fail(401, message),
  /** 403 无权限：前端统一提示「你没有该操作权限」 */
  forbidden: (message = '你没有该操作权限') => fail(403, message),
  /** 404 资源不存在 */
  notFound: (message = '记录不存在或已被删除') => fail(404, message),
  /**
   * 409 业务冲突（库存不足 / 单据状态不允许 / 编码重复 / 存在关联数据不可删）。
   * message 必须是一句人话，前端用 ElMessage.warning 直接原样展示给用户。
   */
  conflict: (message: string) => fail(409, message),
  /** 500 系统异常：前端提示「系统繁忙，请稍后再试」并 console.error */
  error: (message = '系统繁忙，请稍后再试') => fail(500, message),
}

/** 分页入参解析结果 */
export interface PageQuery {
  pageNum: number
  pageSize: number
}

/** 分页入参默认值：pageNum=1、pageSize=10（§5.1） */
export function readPage(query?: Record<string, unknown>): PageQuery {
  const pageNum = Number(query?.pageNum ?? 1)
  const pageSize = Number(query?.pageSize ?? 10)
  return {
    pageNum: Number.isFinite(pageNum) && pageNum > 0 ? Math.floor(pageNum) : 1,
    pageSize: Number.isFinite(pageSize) && pageSize > 0 ? Math.floor(pageSize) : 10,
  }
}

/**
 * 分页构造器。
 * @param list  已筛选、已排序的完整列表（内存里全量切片，模拟 MySQL LIMIT）
 * @param q     分页入参
 * @param extra 仅 #57（summary）与 #60（trend）会用到：在 PageResult 之外追加字段（D20）
 */
export function toPage<T>(
  list: T[],
  q: PageQuery,
  extra?: Record<string, unknown>,
): Result<PageResult<T> & Record<string, unknown>> {
  const total = list.length
  const pages = Math.max(1, Math.ceil(total / q.pageSize))
  // 页码越界时返回最后一页，而不是空数组 —— 与 MyBatis-Plus 分页插件行为一致
  const safePageNum = Math.min(q.pageNum, pages)
  const start = (safePageNum - 1) * q.pageSize
  const records = list.slice(start, start + q.pageSize)
  const data = {
    records,
    total,
    pageNum: safePageNum,
    pageSize: q.pageSize,
    pages,
    ...(extra ?? {}),
  }
  return ok(data)
}

/** 把 query 参数统一成字符串（vite-plugin-mock 的 query 可能是 string | string[]） */
export function str(value: unknown): string {
  if (value === undefined || value === null) return ''
  return Array.isArray(value) ? String(value[0] ?? '') : String(value)
}

/**
 * D18③ / D20 逗号分隔多值筛选：
 *   status=1,2     → [1, 2]      表示状态为 1 或 2（后端生成 IN 占位符）
 *   status=1       → [1]         单值写法行为不变、向后兼容
 *   不传           → null        不做该条件过滤
 */
export function csvNumbers(value: unknown): number[] | null {
  const raw = str(value).trim()
  if (!raw) return null
  const arr = raw
    .split(',')
    .map((s) => Number(s.trim()))
    .filter((n) => Number.isFinite(n))
  return arr.length ? arr : null
}

/** 同上，字符串版：bizType=INBOUND,OUTBOUND / alertType=LOW,HIGH */
export function csvStrings(value: unknown): string[] | null {
  const raw = str(value).trim()
  if (!raw) return null
  const arr = raw
    .split(',')
    .map((s) => s.trim())
    .filter(Boolean)
  return arr.length ? arr : null
}

/** 关键字模糊匹配：命中「名称 或 编码」任一即算命中，空关键字返回 true */
export function likeKeyword(keyword: unknown, ...fields: unknown[]): boolean {
  const kw = str(keyword).trim().toLowerCase()
  if (!kw) return true
  return fields.some((f) => str(f).toLowerCase().includes(kw))
}

/** 数值区间筛选（金额 / 数量 / 日期字符串都适用，日期用 yyyy-MM-dd 字典序比较即可） */
export function between(value: unknown, start?: unknown, end?: unknown): boolean {
  const s = str(start).trim()
  const e = str(end).trim()
  const v = str(value)
  if (s && v < s) return false
  if (e && v > e) return false
  return true
}

/**
 * 取路径参数中的 Long id：/api/products/{id}
 * D47：一律返回**字符串**。mock 的 id 是雪花/自增 Long 的字符串形态，
 * 端到端都按字符串比较，任何地方都不要 `Number(id)` —— 超过 2^53 会丢精度。
 * 取不到时返回空字符串（与 row.id 永不相等，等价于旧的 NaN 语义）。
 */
export function pathId(url: unknown, index = 0): string {
  const seg = String(url ?? '')
    .split('?')[0]
    .split('/')
    .filter(Boolean)
  // /api/products/1001 → ['api', 'products', '1001']，倒数第 (index+1) 段需要是纯数字
  const ids: string[] = []
  for (let i = seg.length - 1; i >= 0; i -= 1) {
    if (/^\d+$/.test(seg[i])) ids.push(seg[i])
    else break
  }
  return ids[index] ?? ''
}

/**
 * 取路径最后一段数字 id（用于 /api/inbound-orders/{id}/submit 这类复合路径）。
 * 与 pathId 的区别：它取的是「倒数第一个数字段」，不受动作后缀影响。
 * D47：返回**字符串**；取不到返回空字符串。
 *
 * 入参**为什么是 unknown 而不是 string**：vite-plugin-mock 把回调入参声明成
 * `url: Recordable`（= `Record<string, any>`），而运行时传进来的就是字符串。
 * 若 handler 里标注 `url: string`，TS 会因「Recordable 不能赋给 string」报 TS2322
 * （全量 32 处）。handler 改成 `url: Record<string, any>` 后，传进这里用 String() 归一化即可。
 */
export function tailId(url: unknown): string {
  const seg = String(url ?? '')
    .split('?')[0]
    .split('/')
    .filter(Boolean)
  for (let i = seg.length - 1; i >= 0; i -= 1) {
    if (/^\d+$/.test(seg[i])) return seg[i]
  }
  return ''
}

/**
 * D47：把 query / body 里的 id 参数统一成**字符串**，替代原来的 `Number(x ?? 0) || 0`。
 *
 * 归一化规则与旧写法**完全同义**：`0` / `'0'` / 空串 / undefined 一律归成空串，
 * 这样调用方的 `if (!id)` 与改动前的 `if (!numId)` 判定结果一致
 * （`Number('0') || 0 === 0` 是假值，字符串版必须同样落到空串才不会漏掉这个分支）。
 * 其余情况原样返回 trim 后的字符串，**不做 `Number()` 转换**。
 */
export function idOf(value: unknown): string {
  const raw = str(value).trim()
  return raw === '0' ? '' : raw
}

/** 生成形如 yyyy-MM-dd HH:mm:ss 的时间字符串（§5.1 命名规范） */
export function now(d: Date = new Date()): string {
  const p = (n: number) => String(n).padStart(2, '0')
  return `${d.getFullYear()}-${p(d.getMonth() + 1)}-${p(d.getDate())} ${p(d.getHours())}:${p(
    d.getMinutes(),
  )}:${p(d.getSeconds())}`
}

/** 生成形如 yyyy-MM-dd 的日期字符串 */
export function today(d: Date = new Date()): string {
  const p = (n: number) => String(n).padStart(2, '0')
  return `${d.getFullYear()}-${p(d.getMonth() + 1)}-${p(d.getDate())}`
}

/** 近 n 日日期数组（含今天，升序），供趋势图「缺失日期补 0」使用 */
export function lastDays(n: number): string[] {
  const out: string[] = []
  const base = new Date()
  for (let i = n - 1; i >= 0; i -= 1) {
    const d = new Date(base.getTime() - i * 24 * 60 * 60 * 1000)
    out.push(today(d))
  }
  return out
}

/** 金额保留 2 位（金额单位「元」返回数字，前端 toFixed(2) 展示） */
export function money(n: number): number {
  return Math.round(n * 100) / 100
}

/** 成本单价保留 4 位（D12：avg_cost / unit_cost 为 decimal(12,4)，防结转尾差） */
export function cost4(n: number): number {
  return Math.round(n * 10000) / 10000
}

/** 毛利率：除零返回 0（D20 明确规定），返回 0-1 之间的小数 */
export function rate(profit: number, sales: number): number {
  if (!sales) return 0
  return Math.round((profit / sales) * 10000) / 10000
}
