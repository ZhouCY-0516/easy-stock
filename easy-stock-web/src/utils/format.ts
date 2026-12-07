/**
 * src/utils/format.ts
 * ---------------------------------------------------------------------------
 * 展示层格式化：金额 / 数量 / 百分比 / 金额带 ¥ 符号。
 *
 * 【D45 · 无权限字段是 null 不是 0】
 *   `money(null)` 返回 `'—'`，**不是** `'0.00'`，也不用空值合并 / 短路把 null 兜成 0
 *   （frontend-design §13.3 自检 #18：`money(null)` 必须返回 `—`）。
 *   真正决定「看不见」的是**页面整块消失**（`v-if="x !== null"`），
 *   不是这里塞一个占位符 —— 本函数只是最后一道保险。
 *
 * 【§9 硬项 9】金额 / 数量一律右对齐 + tabular-nums（`.es-num`），
 *   数字字体见 styles/index.scss，本文件只管数值转字符串。
 * ---------------------------------------------------------------------------
 */

/** 金额：2 位小数 + 千分位。null → '—'（不兜底成 0） */
export function money(value: number | null | undefined): string {
  if (value === null || value === undefined) return '—'
  return value.toLocaleString('zh-CN', {
    minimumFractionDigits: 2,
    maximumFractionDigits: 2,
  })
}

/**
 * 成本单价：**固定 4 位小数**（BR-STK-02 / BR-STK-03 / D27 白名单口径）。
 *
 * 【为什么单独一个函数】全工程 `toFixed(4)` **只允许出现在本文件这一处**：
 * 「乘法因子与乘积同屏」的视图（P11 均价列 / P14 流水单位成本列 / 出库详情结转成本）
 * 统一用它，才能现场心算 `数量 × 单价 = 金额`；其余金额一律 2 位。
 * 调用方需要在注释里写明「同屏乘积字段」，便于白名单自检。
 */
export function cost(value: number | null | undefined): string {
  if (value === null || value === undefined) return '—'
  return `¥${value.toFixed(4)}`
}

/** 金额带 ¥ 符号。null → '—' */
export function moneyCn(value: number | null | undefined): string {
  if (value === null || value === undefined) return '—'
  return `¥${money(value)}`
}

/** 数量：按需保留小数（默认取整展示），null → '—' */
export function qty(value: number | null | undefined, digits = 0): string {
  if (value === null || value === undefined) return '—'
  return value.toLocaleString('zh-CN', {
    minimumFractionDigits: digits,
    maximumFractionDigits: digits,
  })
}

/**
 * 百分比：入参是 0-1 的小数（契约里 grossProfitRate 即 0.2692）。
 * null → '—'（分母为 0 时后端返回 0，不返回 null，D20）
 */
export function percent(value: number | null | undefined, digits = 2): string {
  if (value === null || value === undefined) return '—'
  return `${(value * 100).toFixed(digits)}%`
}

/** 该字段是否有值：给页面做「整块 UI 消失」判断用（D45 唯一推荐的判空写法） */
export function hasValue(value: number | null | undefined): boolean {
  return value !== null && value !== undefined
}
