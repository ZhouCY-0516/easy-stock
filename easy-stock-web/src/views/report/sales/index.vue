<!--
  views/report/sales/index.vue —— P15 销量报表 `/report/sales`

  接口：#57 排名分页 + summary（KPI 唯一取数点）、#58 销量趋势、#57 groupBy=CATEGORY 饼图。

  硬约束：
  - 【BR-70-1】KPI 只读 #57 的 data.summary（getSalesKpi 单点适配器），
    **绝不拉分页明细在浏览器里累加**；明细分页、汇总全量，累加必偏小。
  - 【BR-70-4】`summary.salesAmount` / `grossProfit` 为 null 时**整卡不渲染**，不用 0 / 破折号占位。
  - 【D26】切换趋势指标（金额/数量）只刷新 #58 图表，KPI 数字不动——两条独立取数链路。
  - 【D20】`groupBy` 是排名维度，`type` 是趋势指标；本页没有也不需要 trendGroupBy。
  - 删除导出按钮（C3 / R-8）；筛选区只有搜索/重置。
-->
<template>
  <div class="rp-page">
    <header class="page-head">
      <div>
        <h1 class="page-head__title">销量报表</h1>
        <p class="page-head__sub">统计口径：已完成状态的出库单，按出库日期归集</p>
      </div>
      <el-tag type="info" effect="light" disable-transitions>汇总由后端聚合下发</el-tag>
    </header>

    <!-- 筛选 -->
    <section class="es-card rp-filter">
      <div class="rp-filter__line">
        <el-radio-group v-model="dateMode" class="rp-seg" @change="onDateModeChange">
          <el-radio-button value="7">近 7 天</el-radio-button>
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
        <span v-else class="rp-filter__range">{{ range[0] }} ~ {{ range[1] }}</span>
      </div>
      <div class="rp-filter__line rp-filter__line--second">
        <div class="rp-filter__group">
          <span class="rp-filter__label">排名维度</span>
          <el-radio-group v-model="groupBy" size="small" @change="onGroupChange">
            <el-radio-button value="PRODUCT">按商品</el-radio-button>
            <el-radio-button value="CATEGORY">按分类</el-radio-button>
            <el-radio-button value="CUSTOMER">按客户</el-radio-button>
            <el-radio-button value="MONTH">按月份</el-radio-button>
          </el-radio-group>
        </div>
        <div class="rp-filter__actions">
          <el-button type="primary" :loading="loading" @click="reloadAll">搜索</el-button>
          <el-button @click="resetFilters">重置</el-button>
        </div>
      </div>
    </section>

    <div v-if="loadError" class="es-card rp-error">
      <p>加载失败，请检查网络后重试</p>
      <el-button @click="reloadAll">重试</el-button>
    </div>

    <template v-else>
      <KpiCards :cards="kpiCards" />

      <el-row :gutter="16" class="rp-charts">
        <el-col :xs="24" :lg="16">
          <section class="es-card rp-chart">
            <div class="rp-card__head">
              <div>
                <h2 class="rp-card__title">销量趋势</h2>
                <p class="rp-card__sub">按出库日期统计，可切换金额 / 数量两种指标</p>
              </div>
              <el-radio-group v-model="trendType" size="small" @change="loadTrend">
                <el-radio-button value="AMOUNT">金额</el-radio-button>
                <el-radio-button value="QUANTITY">数量</el-radio-button>
              </el-radio-group>
            </div>
            <EChart v-if="trendPoints.length" :option="trendOption" height="300px" aria-label="销量趋势图" />
            <div v-else class="rp-chart__empty">当前区间暂无趋势数据</div>
          </section>
        </el-col>
        <el-col :xs="24" :lg="8">
          <section class="es-card rp-chart">
            <div class="rp-card__head">
              <div>
                <h2 class="rp-card__title">分类构成</h2>
                <p class="rp-card__sub">{{ isWarehouse ? '按出库数量统计' : '按销售金额统计' }}</p>
              </div>
            </div>
            <EChart v-if="piePoints.length" :option="pieOption" height="300px" aria-label="分类构成饼图" />
            <div v-else class="rp-chart__empty">暂无分类数据</div>
          </section>
        </el-col>
      </el-row>

      <section class="es-card rp-table">
        <div class="rp-card__head">
          <div>
            <h2 class="rp-card__title">{{ rankTitle }}</h2>
            <p class="rp-card__sub">Top 10 · 与上方 KPI 共用同一组筛选条件</p>
          </div>
        </div>
        <el-table v-loading="loading" :data="rankRows" row-key="groupKey">
          <el-table-column label="排名" width="70" align="center">
            <template #default="{ row }"><span class="rp-rank">{{ asRow(row).rank }}</span></template>
          </el-table-column>
          <el-table-column label="名称" min-width="200" show-overflow-tooltip>
            <template #default="{ row }"><span class="rp-name">{{ asRow(row).groupKey }}</span></template>
          </el-table-column>
          <el-table-column label="销售数量" width="110" align="right">
            <template #default="{ row }"><span class="es-num">{{ qty(asRow(row).quantity, 3) }}</span></template>
          </el-table-column>
          <el-table-column v-if="!isWarehouse" label="销售金额" width="120" align="right">
            <template #default="{ row }"><span class="es-num">{{ money(asRow(row).amount) }}</span></template>
          </el-table-column>
          <el-table-column label="占比" width="100" align="right">
            <template #default="{ row }"><span class="es-num">{{ shareText(row) }}</span></template>
          </el-table-column>
          <template #empty>
            <div class="rp-empty">
              <p class="rp-empty__title">本月暂无销售数据</p>
              <p class="rp-empty__sub">有出库记录后才能统计销量</p>
            </div>
          </template>
        </el-table>
        <div class="rp-pager">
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
import { fetchSalesSummary, fetchSalesTrend, getSalesKpi } from '@/api/report'
import type {
  SalesSummaryExtendVO,
  SalesSummaryRowVO,
  SalesTrendVO,
} from '@/api/types'
import { useUserStore } from '@/stores/user'
import { money, moneyCn, qty } from '@/utils/format'
import { reportLastNDays, reportThisMonth } from '@/utils/report-date'

const userStore = useUserStore()
const isWarehouse = computed(() => userStore.roleCode === 'WAREHOUSE')
const isAdmin = computed(() => userStore.roleCode === 'ADMIN')

function asRow(row: unknown): SalesSummaryRowVO {
  return row as SalesSummaryRowVO
}
/* ---------------- 筛选 ---------------- */
const dateMode = ref<'7' | '30' | 'month' | 'custom'>('30')
const customRange = ref<string[]>([])
const range = computed<[string, string]>(() => {
  if (dateMode.value === 'custom') {
    return [customRange.value[0] || '', customRange.value[1] || '']
  }
  if (dateMode.value === 'month') return reportThisMonth()
  return reportLastNDays(Number(dateMode.value))
})
const groupBy = ref<'PRODUCT' | 'CATEGORY' | 'CUSTOMER' | 'MONTH'>('PRODUCT')
const trendType = ref<'AMOUNT' | 'QUANTITY'>('AMOUNT')
// D20 / §8.12：WAREHOUSE 不展示金额，趋势强制按数量
watch(
  isWarehouse,
  (v) => {
    if (v) trendType.value = 'QUANTITY'
  },
  { immediate: true },
)

const page = reactive({ pageNum: 1, pageSize: 10 })
const rankRows = ref<SalesSummaryRowVO[]>([])
const pieRows = ref<SalesSummaryRowVO[]>([])
const trendPoints = ref<SalesTrendVO[]>([])
const summary = ref<SalesSummaryExtendVO | null>(null)
const total = ref(0)
const loading = ref(false)
const loadError = ref(false)

async function loadSummary(): Promise<void> {
  const res = await fetchSalesSummary({
    startDate: range.value[0],
    endDate: range.value[1],
    groupBy: groupBy.value,
    pageNum: page.pageNum,
    pageSize: page.pageSize,
  })
  rankRows.value = res.records
  total.value = res.total
  // 唯一取数点：KPI 只来自 #57 的 summary 扩展，绝不累加分页明细
  summary.value = getSalesKpi(res)
}
async function loadPie(): Promise<void> {
  const res = await fetchSalesSummary({
    startDate: range.value[0],
    endDate: range.value[1],
    groupBy: 'CATEGORY',
    pageNum: 1,
    pageSize: 8,
  })
  pieRows.value = res.records
}
async function loadTrend(): Promise<void> {
  trendPoints.value = await fetchSalesTrend({
    startDate: range.value[0],
    endDate: range.value[1],
    type: trendType.value,
  })
}
async function reloadAll(): Promise<void> {
  if (dateMode.value === 'custom' && (!range.value[0] || !range.value[1])) {
    // ElMessage 由自动导入提供
    ElMessage.warning('请选择完整的日期区间')
    return
  }
  loading.value = true
  loadError.value = false
  try {
    await Promise.all([loadSummary(), loadPie(), loadTrend()])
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
  // groupBy 换了含义，必须回到第 1 页，否则会跳到空页（frontend-design §8.12 易错点 2）
  page.pageNum = 1
  void reloadAll()
}
function resetFilters(): void {
  dateMode.value = '30'
  customRange.value = []
  groupBy.value = 'PRODUCT'
  trendType.value = isWarehouse.value ? 'QUANTITY' : 'AMOUNT'
  page.pageNum = 1
  void reloadAll()
}
function onSizeChange(size: number): void {
  page.pageSize = size
  page.pageNum = 1
  void loadSummary()
}
function onPageChange(num: number): void {
  page.pageNum = num
  void loadSummary()
}

/* ---------------- KPI（BR-70-1 / BR-70-4） ---------------- */
const orderAverage = computed<string | null>(() => {
  const s = summary.value
  if (!s || s.salesAmount === null || !s.orderCount) return null
  return moneyCn(s.salesAmount / s.orderCount)
})
const kpiCards = computed<KpiCard[]>(() => {
  const s = summary.value
  if (!s) return [] // summary 缺失 → 整组不渲染，不用 0 顶上
  const cards: KpiCard[] = [
    { label: '销售数量', value: qty(s.totalQuantity, 0), sub: '后端汇总 #57', tone: 'blue', icon: 'box' },
  ]
  if (s.salesAmount !== null) {
    cards.push({
      label: '销售金额',
      value: moneyCn(s.salesAmount),
      sub: orderAverage.value ? `客单价 ${orderAverage.value}` : undefined,
      tone: 'green',
      icon: 'coin',
    })
  }
  cards.push({
    label: '出库单',
    value: String(s.orderCount),
    sub: '已完成单据数',
    tone: 'purple',
    icon: 'tickets',
  })
  // BR-70-3：毛利仅 ADMIN 有值；SALES / WAREHOUSE 收到 null → 整卡不渲染
  if (s.grossProfit !== null && isAdmin.value) {
    cards.push({
      label: '毛利',
      value: moneyCn(s.grossProfit),
      sub: '仅 ADMIN 可见',
      tone: 'orange',
      icon: 'trend',
    })
  } else if (orderAverage.value) {
    cards.push({
      label: '客单价',
      value: orderAverage.value,
      sub: '销售金额 ÷ 单数',
      tone: 'orange',
      icon: 'coin',
    })
  }
  return cards
})

/* ---------------- 图表 ---------------- */
const trendOption = computed(() => ({
  backgroundColor: 'transparent',
  tooltip: { trigger: 'axis' },
  grid: { left: 48, right: 20, top: 24, bottom: 36 },
  xAxis: {
    type: 'category',
    data: trendPoints.value.map((p) => p.date),
    axisLabel: { fontSize: 11, color: '#667085' },
  },
  yAxis: {
    type: 'value',
    axisLabel: { fontSize: 11, color: '#667085' },
    splitLine: { lineStyle: { color: '#E4E7EC' } },
  },
  series: [
    {
      name: trendType.value === 'AMOUNT' ? '销售金额' : '销售数量',
      type: 'line',
      smooth: true,
      symbolSize: 6,
      data: trendPoints.value.map((p) => p.value),
      itemStyle: { color: '#2563EB' },
      lineStyle: { color: '#2563EB', width: 2 },
      areaStyle: { color: 'rgba(37,99,235,0.12)' },
    },
  ],
}))

const piePoints = computed(() =>
  pieRows.value.map((r) => ({
    name: r.groupKey,
    value: isWarehouse.value || r.amount === null ? r.quantity : r.amount,
  })),
)
const pieOption = computed(() => ({
  backgroundColor: 'transparent',
  tooltip: { trigger: 'item' },
  legend: { bottom: 0, type: 'scroll', textStyle: { color: '#475467' } },
  series: [
    {
      type: 'pie',
      radius: ['42%', '68%'],
      center: ['50%', '44%'],
      label: { formatter: '{b}\n{d}%', fontSize: 11 },
      data: piePoints.value,
      color: ['#2563EB', '#12B76A', '#F79009', '#7A5AF8', '#06AED4'],
    },
  ],
}))

function shareText(row: unknown): string {
  const r = asRow(row)
  const s = summary.value
  if (!s) return '—'
  if (isWarehouse.value || r.amount === null) {
    if (!s.totalQuantity) return '—'
    return `${((r.quantity / s.totalQuantity) * 100).toFixed(2)}%`
  }
  if (s.salesAmount === null || !s.salesAmount) return '—'
  return `${((r.amount / s.salesAmount) * 100).toFixed(2)}%`
}

const rankTitle = computed(
  () =>
    ({
      PRODUCT: '商品销量排名',
      CATEGORY: '分类销量排名',
      CUSTOMER: '客户销量排名',
      MONTH: '月度销量排名',
    })[groupBy.value],
)

onMounted(() => void reloadAll())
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
  margin: 0;
  font-size: 20px;
  line-height: 30px;
  font-weight: 600;
  color: var(--es-gray-900);
}
.page-head__sub {
  margin: var(--es-space-1) 0 0;
  font-size: 13px;
  color: var(--es-gray-400);
}
.rp-filter {
  margin-bottom: var(--es-space-4);
}
.rp-filter__line {
  display: flex;
  flex-wrap: wrap;
  gap: var(--es-space-3);
  align-items: center;
  justify-content: space-between;
}
.rp-filter__line--second {
  margin-top: var(--es-space-3);
}
.rp-filter__group {
  display: flex;
  flex-wrap: wrap;
  gap: var(--es-space-2);
  align-items: center;
}
.rp-filter__label {
  font-size: 13px;
  color: var(--es-gray-500);
}
.rp-filter__range {
  font-size: 13px;
  color: var(--es-gray-400);
  font-variant-numeric: tabular-nums;
}
.rp-filter__actions {
  display: flex;
  gap: var(--es-space-2);
}
.rp-charts {
  margin-bottom: var(--es-space-4);
}
.rp-chart {
  height: 100%;
  padding: var(--es-space-4);
}
.rp-card__head {
  display: flex;
  flex-wrap: wrap;
  gap: var(--es-space-3);
  align-items: flex-start;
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
.rp-chart__empty {
  display: flex;
  align-items: center;
  justify-content: center;
  height: 300px;
  font-size: 13px;
  color: var(--es-gray-400);
}
.rp-table {
  padding: var(--es-space-4);
}
.rp-rank {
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
.rp-name {
  font-weight: 600;
  color: var(--es-gray-700);
}
.rp-pager {
  display: flex;
  justify-content: flex-end;
  margin-top: var(--es-space-3);
}
.rp-error {
  padding: var(--es-space-8);
  text-align: center;
  color: var(--es-gray-400);
}
.rp-empty {
  padding: var(--es-space-8) 0;
  text-align: center;
}
.rp-empty__title {
  margin: 0;
  font-size: 14px;
  font-weight: 600;
  color: var(--es-gray-500);
}
.rp-empty__sub {
  margin: var(--es-space-1) 0 0;
  font-size: 12px;
  color: var(--es-gray-400);
}
</style>
