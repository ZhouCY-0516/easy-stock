<!--
  views/report/profit/index.vue —— P16 利润报表 `/report/profit`（仅 ADMIN）

  接口：#59 利润汇总（KPI 唯一取数点）、#60 利润排名 + trendGroupBy（毛利趋势，D20 终裁）。

  硬约束：
  - KPI 四卡直接读 #59 的整包 summary，严禁拉 #60 分页明细累加（BR-70-1）。
  - 毛利率 0–1 小数 → percent() 自己 ×100 展示 26.92%；页面不做任何除法。
  - 趋势复用 #60 的 `trend` 字段：`trendGroupBy` 是时间粒度、`groupBy` 是排名维度，
    **两个参数正交**（D20），不新增接口、不自己补 0 点。
  - 非 ADMIN 三层防线：菜单不渲染 + 路由 meta.roles 跳 /403 + 接口 report:profit 403。
  - H1 旁 Tooltip 写死口径：「销售成本 = …移动加权平均…；毛利率 = 毛利 ÷ 销售金额。」
-->
<template>
  <div class="pf-page">
    <header class="page-head">
      <div>
        <h1 class="page-head__title">
          利润报表
          <el-tooltip content="销售成本 = Σ(明细数量 × 该商品当期移动加权平均成本)；毛利率 = 毛利 ÷ 销售金额。" placement="right">
            <span class="pf-help" tabindex="0" aria-label="口径说明">?</span>
          </el-tooltip>
        </h1>
        <p class="page-head__sub">毛利 = 销售金额 − 销售成本；销售成本按移动加权平均成本计算（D3）</p>
      </div>
      <el-tag type="info" effect="light" disable-transitions>仅系统管理员可见</el-tag>
    </header>

    <section class="es-card pf-filter">
      <div class="pf-filter__line">
        <el-radio-group v-model="dateMode" size="small" @change="onDateModeChange">
          <el-radio-button value="30">近 30 天</el-radio-button>
          <el-radio-button value="month">本月</el-radio-button>
          <el-radio-button value="custom">自定义</el-radio-button>
        </el-radio-group>
        <el-date-picker
          v-if="dateMode === 'custom'"
          v-model="customRange"
          type="daterange"
          value-format="YYYY-MM-DD"
          start-placeholder="开始日期"
          end-placeholder="结束日期"
          unlink-panels
        />
        <span v-else class="pf-filter__range">{{ range[0] }} ~ {{ range[1] }}</span>
        <div class="pf-filter__spacer" />
        <div class="pf-filter__group">
          <span class="pf-filter__label">排名维度</span>
          <el-radio-group v-model="groupBy" size="small" @change="onGroupChange">
            <el-radio-button value="PRODUCT">按商品</el-radio-button>
            <el-radio-button value="MONTH">按月份</el-radio-button>
          </el-radio-group>
        </div>
        <div class="pf-filter__group">
          <span class="pf-filter__label">趋势粒度</span>
          <el-radio-group v-model="trendGroupBy" size="small">
            <el-radio-button value="DAY">按天</el-radio-button>
            <el-radio-button value="MONTH">按月</el-radio-button>
          </el-radio-group>
        </div>
        <div class="pf-filter__actions">
          <el-button type="primary" :loading="loading" @click="reloadAll">搜索</el-button>
          <el-button @click="resetFilters">重置</el-button>
        </div>
      </div>
    </section>

    <div v-if="loadError" class="es-card pf-error">
      <p>加载失败，请检查网络后重试</p>
      <el-button @click="reloadAll">重试</el-button>
    </div>

    <template v-else>
      <KpiCards :cards="kpiCards" />

      <section class="es-card pf-chart">
        <div class="rp-card__head">
          <div>
            <h2 class="rp-card__title">毛利趋势</h2>
            <p class="rp-card__sub">按天统计毛利，柱线组合图（柱=毛利，线=毛利率）</p>
          </div>
        </div>
        <EChart v-if="trendRows.length" :option="trendOption" height="320px" aria-label="毛利趋势双轴图" />
        <div v-else class="pf-chart__empty">当前区间暂无毛利趋势数据</div>
      </section>

      <section class="es-card pf-table">
        <div class="rp-card__head">
          <div>
            <h2 class="rp-card__title">毛利明细</h2>
            <p class="rp-card__sub">与 #59 汇总同口径 · 分页只影响榜单，不影响趋势</p>
          </div>
        </div>
        <el-table v-loading="loading" :data="rankRows" row-key="groupKey">
          <el-table-column label="排名" width="70" align="center">
            <template #default="{ row }"><span class="pf-rank">{{ asRow(row).rank }}</span></template>
          </el-table-column>
          <el-table-column label="名称" min-width="170" show-overflow-tooltip>
            <template #default="{ row }"><span class="pf-name">{{ asRow(row).groupKey }}</span></template>
          </el-table-column>
          <el-table-column label="销售数量" width="100" align="right">
            <template #default="{ row }"><span class="es-num">{{ qty(asRow(row).quantity, 3) }}</span></template>
          </el-table-column>
          <el-table-column label="销售金额" width="110" align="right">
            <template #default="{ row }"><span class="es-num">{{ money(asRow(row).salesAmount) }}</span></template>
          </el-table-column>
          <el-table-column label="销售成本" width="110" align="right">
            <template #default="{ row }"><span class="es-num">{{ money(asRow(row).costAmount) }}</span></template>
          </el-table-column>
          <el-table-column label="毛利" width="110" align="right">
            <template #default="{ row }">
              <span class="es-num" :class="asRow(row).grossProfit < 0 ? 'pf-negative' : ''">
                {{ money(asRow(row).grossProfit) }}
              </span>
            </template>
          </el-table-column>
          <el-table-column label="毛利率" width="100" align="right">
            <template #default="{ row }">
              <span class="es-num" :class="asRow(row).grossProfitRate < 0 ? 'pf-negative' : ''">
                {{ percent(asRow(row).grossProfitRate, 2) }}
              </span>
            </template>
          </el-table-column>
          <template #empty>
            <div class="pf-empty">
              <p class="pf-empty__title">本月暂无销售数据</p>
              <p class="pf-empty__sub">利润 = 销售金额 − 销售成本，需先有出库记录</p>
            </div>
          </template>
        </el-table>
        <div class="pf-pager">
          <el-pagination
            v-model:current-page="page.pageNum"
            v-model:page-size="page.pageSize"
            :total="total"
            :page-sizes="[10, 20, 50]"
            background
            small
            layout="total, sizes, prev, pager, next"
            @size-change="onSizeChange"
            @current-change="onPageChange"
          />
        </div>
      </section>
    </template>
  </div>
</template>

<script setup lang="ts">
import { computed, onMounted, reactive, ref, watch } from 'vue'
import KpiCards from '@/components/KpiCards.vue'
import type { KpiCard } from '@/components/kpi'
import EChart from '@/components/EChart.vue'
import { fetchProfitList, fetchProfitSummary } from '@/api/report'
import type {
  ProfitPageResult,
  ProfitRowVO,
  ProfitSummaryVO,
  ProfitTrendVO,
} from '@/api/types'
import { money, moneyCn, percent, qty } from '@/utils/format'
import { reportLastNDays, reportThisMonth } from '@/utils/report-date'

function asRow(row: unknown): ProfitRowVO {
  return row as ProfitRowVO
}

/* ---------------- 筛选 ---------------- */
const dateMode = ref<'30' | 'month' | 'custom'>('30')
const customRange = ref<string[]>([])
const range = computed<[string, string]>(() => {
  if (dateMode.value === 'custom') return [customRange.value[0] || '', customRange.value[1] || '']
  if (dateMode.value === 'month') return reportThisMonth()
  return reportLastNDays(30)
})
/** 排名维度（PRODUCT / MONTH）与趋势时间粒度（DAY / MONTH）正交，D20 明确不许混用 */
const groupBy = ref<'PRODUCT' | 'MONTH'>('PRODUCT')
const trendGroupBy = ref<'DAY' | 'MONTH'>('DAY')

const page = reactive({ pageNum: 1, pageSize: 10 })
const rankRows = ref<ProfitRowVO[]>([])
const trendRows = ref<ProfitTrendVO[]>([])
const summary = ref<ProfitSummaryVO | null>(null)
const total = ref(0)
const loading = ref(false)
const loadError = ref(false)

async function loadSummary(): Promise<void> {
  // KPI 唯一取数点：#59 整包结果，绝不累加 #60 的分页明细
  summary.value = await fetchProfitSummary({ startDate: range.value[0], endDate: range.value[1] })
}
async function reloadList(): Promise<void> {
  const res: ProfitPageResult = await fetchProfitList({
    startDate: range.value[0],
    endDate: range.value[1],
    groupBy: groupBy.value,
    // ★ 参数名是 trendGroupBy；groupBy 已被排名维度占用（D20）
    trendGroupBy: trendGroupBy.value,
    pageNum: page.pageNum,
    pageSize: page.pageSize,
  })
  rankRows.value = res.records
  total.value = res.total
  // trend 只有传了 trendGroupBy 才有；缺失日期后端已补 0，前端不二次补点
  trendRows.value = res.trend ?? []
}
async function reloadAll(): Promise<void> {
  if (dateMode.value === 'custom' && (!range.value[0] || !range.value[1])) {
    ElMessage.warning('请选择完整的日期区间')
    return
  }
  loading.value = true
  loadError.value = false
  try {
    await Promise.all([loadSummary(), reloadList()])
  } catch {
    loadError.value = true
  } finally {
    loading.value = false
  }
}
function onDateModeChange(): void {
  page.pageNum = 1
  void reloadAll()
}
function onGroupChange(): void {
  page.pageNum = 1
  void reloadList()
}
function resetFilters(): void {
  dateMode.value = '30'
  customRange.value = []
  groupBy.value = 'PRODUCT'
  trendGroupBy.value = 'DAY'
  page.pageNum = 1
  void reloadAll()
}
function onSizeChange(size: number): void {
  page.pageSize = size
  page.pageNum = 1
  void reloadList()
}
function onPageChange(num: number): void {
  page.pageNum = num
  void reloadList()
}

/* ---------------- KPI（#59 后端汇总） ---------------- */
const kpiCards = computed<KpiCard[]>(() => {
  const s = summary.value
  if (!s) return []
  return [
    {
      label: '销售金额',
      value: moneyCn(s.totalSalesAmount),
      sub: '销售额 = Σ 出库明细金额',
      tone: 'blue',
      icon: 'coin',
    },
    {
      label: '销售成本',
      value: moneyCn(s.totalCostAmount),
      sub: '按移动加权成本结转',
      tone: 'orange',
      icon: 'box',
    },
    {
      label: '毛利',
      value: moneyCn(s.grossProfit),
      sub: '销售额 − 成本额',
      tone: 'green',
      icon: 'trend',
    },
    {
      label: '毛利率',
      value: percent(s.grossProfitRate, 2),
      // design-spec §8.4：<10% 时数值改橙，正常用青色
      tone: s.grossProfitRate < 0.1 ? 'orange' : 'cyan',
      sub: '后端下发 0–1 小数',
      icon: 'finished',
    },
  ]
})

/* ---------------- 毛利趋势双轴（柱=毛利 / 线=毛利率） ---------------- */
const trendOption = computed(() => ({
  backgroundColor: 'transparent',
  tooltip: { trigger: 'axis' },
  legend: { top: 0, textStyle: { color: '#475467' } },
  grid: { left: 56, right: 56, top: 40, bottom: 36 },
  xAxis: {
    type: 'category',
    data: trendRows.value.map((p) => p.date),
    axisLabel: { fontSize: 11, color: '#667085' },
  },
  yAxis: [
    {
      type: 'value',
      name: '毛利（元）',
      axisLabel: { fontSize: 11, color: '#667085' },
      splitLine: { lineStyle: { color: '#E4E7EC' } },
    },
    {
      type: 'value',
      name: '毛利率',
      axisLabel: { fontSize: 11, color: '#667085', formatter: '{value}%' },
      splitLine: { show: false },
    },
  ],
  series: [
    {
      name: '毛利',
      type: 'bar',
      barMaxWidth: 26,
      data: trendRows.value.map((p) => p.grossProfit),
      itemStyle: { color: '#2563EB', borderRadius: [4, 4, 0, 0] },
    },
    {
      name: '毛利率',
      type: 'line',
      yAxisIndex: 1,
      smooth: true,
      symbolSize: 6,
      // 后端给 0–1 小数，这里只做展示缩放 ×100，不自己派生毛利率
      data: trendRows.value.map((p) => Number(p.grossProfitRate) * 100),
      itemStyle: { color: '#F79009' },
      lineStyle: { color: '#F79009', width: 2 },
    },
  ],
}))

onMounted(() => void reloadAll())
// 趋势粒度切换要刷新带 trend 的那次请求，但不重复拉 KPI
watch(trendGroupBy, () => void reloadList())
</script>

<style scoped>
.page-head {
  display: flex;
  flex-wrap: wrap;
  gap: var(--es-space-3);
  align-items: center;
  justify-content: space-between;
  margin-bottom: var(--es-space-4);
}
.page-head__title {
  display: inline-flex;
  gap: var(--es-space-2);
  align-items: center;
  margin: 0;
  font-size: 20px;
  line-height: 30px;
  font-weight: 600;
  color: var(--es-gray-900);
}
.pf-help {
  display: inline-flex;
  align-items: center;
  justify-content: center;
  width: 18px;
  height: 18px;
  font-size: 12px;
  font-weight: 600;
  color: var(--es-primary-text);
  background: var(--es-primary-bg);
  border: 1px solid var(--es-primary-border);
  border-radius: 50%;
  cursor: help;
}
.page-head__sub {
  margin: var(--es-space-1) 0 0;
  font-size: 13px;
  color: var(--es-gray-400);
}
.pf-filter {
  margin-bottom: var(--es-space-4);
}
.pf-filter__line {
  display: flex;
  flex-wrap: wrap;
  gap: var(--es-space-3);
  align-items: center;
}
.pf-filter__spacer {
  flex: 1 1 auto;
}
.pf-filter__group {
  display: flex;
  gap: var(--es-space-2);
  align-items: center;
}
.pf-filter__label {
  font-size: 13px;
  color: var(--es-gray-500);
}
.pf-filter__range {
  font-size: 13px;
  color: var(--es-gray-400);
  font-variant-numeric: tabular-nums;
}
.pf-filter__actions {
  display: flex;
  gap: var(--es-space-2);
}
.pf-chart {
  padding: var(--es-space-4);
  margin-bottom: var(--es-space-4);
}
.pf-chart__empty {
  display: flex;
  align-items: center;
  justify-content: center;
  height: 320px;
  font-size: 13px;
  color: var(--es-gray-400);
}
.rp-card__head {
  display: flex;
  flex-wrap: wrap;
  gap: var(--es-space-3);
  align-items: baseline;
  justify-content: space-between;
  margin-bottom: var(--es-space-3);
}
.rp-card__title {
  margin: 0;
  font-size: 16px;
  line-height: 24px;
  font-weight: 600;
  color: var(--es-gray-700);
}
.rp-card__sub {
  margin: 2px 0 0;
  font-size: 12px;
  color: var(--es-gray-400);
}
.pf-table {
  padding: var(--es-space-4);
}
.pf-rank {
  display: inline-flex;
  align-items: center;
  justify-content: center;
  width: 26px;
  height: 26px;
  font-size: 12px;
  font-weight: 600;
  color: var(--es-primary-text);
  background: var(--es-primary-bg);
  border-radius: 50%;
}
.pf-name {
  font-weight: 600;
  color: var(--es-gray-700);
}
.pf-negative {
  font-weight: 600;
  color: var(--es-danger-text);
}
.pf-pager {
  display: flex;
  justify-content: flex-end;
  margin-top: var(--es-space-3);
}
.pf-error {
  padding: var(--es-space-8);
  text-align: center;
  color: var(--es-gray-400);
}
.pf-empty {
  padding: var(--es-space-8) 0;
  text-align: center;
}
.pf-empty__title {
  margin: 0;
  font-size: 14px;
  font-weight: 600;
  color: var(--es-gray-500);
}
.pf-empty__sub {
  margin: var(--es-space-1) 0 0;
  font-size: 12px;
  color: var(--es-gray-400);
}
</style>
