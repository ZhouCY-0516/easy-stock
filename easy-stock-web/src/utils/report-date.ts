/**
 * P15 / P16 共用的报表日期口径（frontend-design §8.13 易错点 4：不复制两份实现）。
 * 所有出参均为 yyyy-MM-dd，符合 #57 / #58 / #59 / #60 的 startDate / endDate 参数格式。
 */
function pad(n: number): string {
  return String(n).padStart(2, '0')
}

/** 本地日期（不用 toISOString：那会转成 UTC，东八区会差一天） */
export function reportDateStr(d: Date): string {
  return `${d.getFullYear()}-${pad(d.getMonth() + 1)}-${pad(d.getDate())}`
}

/** 含今天的近 n 天区间 */
export function reportLastNDays(n: number): [string, string] {
  const end = new Date()
  const start = new Date(end.getFullYear(), end.getMonth(), end.getDate() - n + 1)
  return [reportDateStr(start), reportDateStr(end)]
}

/** 本月 1 号到今天 */
export function reportThisMonth(): [string, string] {
  const now = new Date()
  return [`${now.getFullYear()}-${pad(now.getMonth() + 1)}-01`, reportDateStr(now)]
}
