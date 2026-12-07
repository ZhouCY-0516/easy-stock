/** KpiCards 的入参类型（单独放 .ts：script setup 里不能写 export interface） */
export interface KpiCard {
  label: string
  value: string
  sub?: string
  tone: 'blue' | 'green' | 'orange' | 'purple' | 'red' | 'cyan'
  icon: 'box' | 'warning' | 'tickets' | 'finished' | 'coin' | 'trend' | 'refresh'
}
