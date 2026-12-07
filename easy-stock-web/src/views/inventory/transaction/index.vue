<!--
  views/inventory/transaction/index.vue —— P14 库存流水 `/inventory/transaction`

  接口：#53 流水分页；关联单号跳转再用 #29/#30（RK）、#37/#38（CK）、#45/#47（PD）取详情。

  硬约束：
  - 【D37】quantity 有符号：入库正 / 出库负 / 冲销反向。REVERSE 的 +185 必须是**绿色正数**，
    不能当成负数或过滤掉——它是「冲销不是抹掉原记录」的关键证据。
  - 【BR-STK-03】本页同一行同时有 unitCost 与 amount，单位成本**必须 4 位**，
    现场要能心算「数量 × 单位成本 = 变动金额」。
  - 【D31 / BR-51-5】筛选区固定三项：商品 / 变动类型 / 日期范围，**没有操作人下拉**。
  - 【BR-51-4】「操作人」列保留：那是触发变动的审核人，不是制单人；表头 tooltip 固定文案。
    页面一旦出现 sale，说明后端把 create_by 取成了制单人（前端侧的快检点）。
  - 关联单号可点击进详情，详情里能看到制单人 / 审核人 / 时间。
-->
<template>
  <div class="tx-page">
    <header class="page-head">
      <div>
        <h1 class="page-head__title">库存流水</h1>
        <p class="page-head__sub">每一笔库存变动都留痕，入库、出库、盘点调整、冲销都可追溯</p>
      </div>
    </header>

    <KpiCards :cards="kpiCards" />

    <section class="es-card tx-filter">
      <el-row :gutter="16">
        <el-col :xs="24" :sm="12" :md="8">
          <el-select
            v-model="query.productId"
            filterable
            clearable
            placeholder="全部商品"
            :loading="productLoading"
            class="tx-field__full"
          >
            <el-option
              v-for="p in productOptions"
              :key="p.id"
              :label="p.productName"
              :value="p.id"
            />
          </el-select>
        </el-col>
        <el-col :xs="24" :sm="12" :md="8">
          <el-select v-model="query.bizType" clearable placeholder="全部变动类型" class="tx-field__full">
            <el-option label="采购入库" value="INBOUND" />
            <el-option label="销售出库" value="OUTBOUND" />
            <el-option label="盘点调整" value="STOCKTAKE_PROFIT,STOCKTAKE_LOSS" />
            <el-option label="单据冲销" value="REVERSE" />
          </el-select>
        </el-col>
        <el-col :xs="24" :sm="12" :md="8">
          <el-date-picker
            v-model="query.dateRange"
            type="daterange"
            value-format="YYYY-MM-DD"
            start-placeholder="开始日期"
            end-placeholder="结束日期"
            unlink-panels
            class="tx-field__full"
          />
        </el-col>
      </el-row>
      <div class="tx-filter__actions">
        <el-button type="primary" :loading="listLoading" @click="search">搜索</el-button>
        <el-button @click="resetQuery">重置</el-button>
      </div>
    </section>

    <section class="es-card tx-table">
      <div class="tx-table__head">
        <h2 class="tx-table__title">流水台账</h2>
        <span class="tx-table__hint">共 {{ total }} 条 · 流水只追加，不修改、不删除</span>
      </div>
      <el-skeleton v-if="!listLoaded && listLoading && !listError" animated :rows="6" />
      <div v-else-if="listError" class="tx-error">
        <p>加载失败，请检查网络后重试</p>
        <el-button @click="loadRows">重试</el-button>
      </div>
      <template v-else>
        <el-table v-loading="listLoading" :data="rows" row-key="id">
          <el-table-column label="时间" width="150">
            <template #default="{ row }"><span class="tx-dim">{{ asRow(row).createTime }}</span></template>
          </el-table-column>
          <el-table-column label="商品名称" min-width="150" show-overflow-tooltip>
            <template #default="{ row }">
              <span class="tx-name">{{ asRow(row).productName }}</span>
            </template>
          </el-table-column>
          <el-table-column label="变动类型" width="100">
            <template #default="{ row }">
              <el-tag :type="bizTone(asRow(row).bizType)" effect="light" disable-transitions>
                {{ bizLabel(asRow(row).bizType) }}
              </el-tag>
            </template>
          </el-table-column>
          <el-table-column v-if="showP1" label="变动前" width="88" align="right">
            <template #default="{ row }"><span class="es-num">{{ qty(asRow(row).beforeQuantity, 3) }}</span></template>
          </el-table-column>
          <el-table-column label="变动数量" width="96" align="right">
            <template #default="{ row }">
              <span class="es-num" :class="numTone(asRow(row).quantity)">{{ signedQty(asRow(row).quantity) }}</span>
            </template>
          </el-table-column>
          <el-table-column v-if="showP1" label="变动后" width="88" align="right">
            <template #default="{ row }"><span class="es-num">{{ qty(asRow(row).afterQuantity, 3) }}</span></template>
          </el-table-column>
          <!-- 同屏乘积字段：变动金额（amount），故按 BR-STK-03 展示 4 位 -->
          <el-table-column label="单位成本" width="130" align="right">
            <template #default="{ row }"><span class="es-num">{{ cost(asRow(row).unitCost) }}</span></template>
          </el-table-column>
          <el-table-column v-if="showP2" label="变动金额" width="96" align="right">
            <template #default="{ row }"><span class="es-num">{{ money(asRow(row).amount) }}</span></template>
          </el-table-column>
          <el-table-column label="关联单号" width="130">
            <template #default="{ row }">
              <el-button link type="primary" class="tx-link" @click="openLinked(asRow(row))">
                {{ asRow(row).bizOrderNo || '—' }}
              </el-button>
            </template>
          </el-table-column>
          <el-table-column v-if="showP1" width="86">
            <template #header>
              <el-tooltip content="操作人 = 触发本次库存变动的审核人，不是制单人；销售员恒不出现在这一列。" placement="top">
                <span>操作人</span>
              </el-tooltip>
            </template>
            <template #default="{ row }">{{ asRow(row).createByName || '—' }}</template>
          </el-table-column>
          <template #empty>
            <div class="tx-empty">
              <p class="tx-empty__title">暂无流水记录</p>
              <p class="tx-empty__sub">入库、出库、盘点、冲销过账后会自动留痕</p>
            </div>
          </template>
        </el-table>
        <div class="tx-pager">
          <el-pagination
            v-model:current-page="page.pageNum"
            v-model:page-size="page.pageSize"
            :total="total"
            :page-sizes="[10, 20, 50, 100]"
            background
            small
            layout="total, sizes, prev, pager, next, jumper"
            @size-change="onSizeChange"
            @current-change="onPageChange"
          />
        </div>
      </template>
    </section>

    <!-- 关联单据详情：制单人 / 审核人 / 时间 -->
    <el-drawer
      v-model="linkedVisible"
      :title="`${linked?.orderNo || '关联单据'} · 单据详情`"
      :size="isMobile ? '100%' : '560px'"
    >
      <el-skeleton v-if="linkedLoading" animated :rows="8" />
      <div v-else-if="linked" class="linked">
        <dl class="linked__grid">
          <div><dt>单据编号</dt><dd class="linked__mono">{{ linked.orderNo }}</dd></div>
          <div><dt>单据状态</dt><dd>{{ linked.statusLabel }}</dd></div>
          <div><dt>制单人</dt><dd>{{ linked.createByName || '—' }}</dd></div>
          <div><dt>审核人</dt><dd>{{ linked.auditByName || '—' }}</dd></div>
          <div><dt>制单时间</dt><dd>{{ linked.createTime }}</dd></div>
          <div><dt>审核时间</dt><dd>{{ linked.auditTime || '—' }}</dd></div>
          <div><dt>数量合计</dt><dd class="es-num">{{ qty(linked.totalQuantity, 3) }}</dd></div>
          <div><dt>金额</dt><dd class="es-num">{{ money(linked.amount) }}</dd></div>
        </dl>
        <p class="linked__note">备注：{{ linked.remark || '—' }}</p>
        <el-alert type="info" :closable="false" show-icon>
          制单人与审核人是两个字段：销售员只制单、从不过账，所以流水「操作人」列不会出现销售员。
        </el-alert>
      </div>
    </el-drawer>
  </div>
</template>

<script setup lang="ts">
import { computed, onBeforeUnmount, onMounted, reactive, ref } from 'vue'
import KpiCards from '@/components/KpiCards.vue'
import type { KpiCard } from '@/components/kpi'
import { fetchTransactions } from '@/api/inventory'
import { fetchProductOptions } from '@/api/product'
import { fetchInboundDetail, fetchInboundPage } from '@/api/inbound'
import { fetchOutboundDetail, fetchOutboundPage } from '@/api/outbound'
import { fetchStocktakeDetail, fetchStocktakes } from '@/api/stocktake'
import { BIZ_TYPE_LABEL, orderKindOf } from '@/constants/business'
import type { TransactionVO } from '@/api/types'
import { cost, money, qty } from '@/utils/format'

const viewportWidth = ref(window.innerWidth)
const showP1 = computed(() => viewportWidth.value >= 1280)
const showP2 = computed(() => viewportWidth.value >= 1440)
const isMobile = computed(() => viewportWidth.value < 768)
function syncViewport(): void {
  viewportWidth.value = window.innerWidth
}
function asRow(row: unknown): TransactionVO {
  return row as TransactionVO
}

/* ---------------- 筛选（固定三项，无操作人） ---------------- */
const query = reactive({ productId: '', bizType: '', dateRange: [] as string[] })
const page = reactive({ pageNum: 1, pageSize: 10 })
const rows = ref<TransactionVO[]>([])
const total = ref(0)
const listLoading = ref(false)
const listError = ref(false)
const listLoaded = ref(false)

async function loadRows(): Promise<void> {
  listLoading.value = true
  listError.value = false
  try {
    const res = await fetchTransactions({
      pageNum: page.pageNum,
      pageSize: page.pageSize,
      productId: query.productId || undefined,
      bizType: query.bizType || undefined,
      startDate: query.dateRange[0] || undefined,
      endDate: query.dateRange[1] || undefined,
    })
    rows.value = res.records
    total.value = res.total
    listLoaded.value = true
  } catch {
    listError.value = true
  } finally {
    listLoading.value = false
  }
}
function search(): void {
  page.pageNum = 1
  void loadRows()
}
function resetQuery(): void {
  query.productId = ''
  query.bizType = ''
  query.dateRange = []
  page.pageNum = 1
  void loadRows()
}
function onSizeChange(size: number): void {
  page.pageSize = size
  page.pageNum = 1
  void loadRows()
}
function onPageChange(num: number): void {
  page.pageNum = num
  void loadRows()
}

const productOptions = ref<Array<{ id: string; productName: string }>>([])
const productLoading = ref(false)
async function loadProducts(): Promise<void> {
  productLoading.value = true
  try {
    productOptions.value = await fetchProductOptions()
  } catch {
    productOptions.value = []
  } finally {
    productLoading.value = false
  }
}

/* ---------------- KPI（本页口径，label 明说是本页，不冒充全量） ---------------- */
const kpiCards = computed<KpiCard[]>(() => [
  { label: '本页流水笔数', value: String(rows.value.length), sub: `全量共 ${total.value} 条`, tone: 'blue', icon: 'tickets' },
  {
    label: '本页入库量',
    value: qty(rows.value.filter((r) => r.bizType === 'INBOUND').reduce((s, r) => s + r.quantity, 0), 3),
    sub: '仅当前页 INBOUND',
    tone: 'green',
    icon: 'box',
  },
  {
    label: '本页出库量',
    value: qty(
      Math.abs(rows.value.filter((r) => r.bizType === 'OUTBOUND').reduce((s, r) => s + r.quantity, 0)),
      3,
    ),
    sub: '取绝对值 · 当前页',
    tone: 'orange',
    icon: 'trend',
  },
  {
    label: '本页冲销笔数',
    value: String(rows.value.filter((r) => r.bizType === 'REVERSE').length),
    sub: 'REVERSE 不抹原记录',
    tone: 'purple',
    icon: 'refresh',
  },
])

/* ---------------- 展示口径 ---------------- */
function bizLabel(type: string): string {
  return BIZ_TYPE_LABEL[type] || type
}
function bizTone(type: string): 'success' | 'primary' | 'danger' | 'info' {
  if (type === 'INBOUND') return 'success'
  if (type === 'OUTBOUND') return 'primary'
  if (type === 'REVERSE') return 'danger'
  return 'info'
}
function numTone(n: number): string {
  if (n > 0) return 'tx-num--plus'
  if (n < 0) return 'tx-num--minus'
  return ''
}
/** D37：有符号数量；负数用 U+2212 真减号 */
function signedQty(n: number): string {
  const v = Number(n || 0)
  return v < 0 ? `−${qty(Math.abs(v), 3)}` : `+${qty(v, 3)}`
}

/* ---------------- 关联单据详情 ---------------- */
interface LinkedDetail {
  orderNo: string
  statusLabel: string
  createByName: string | null
  auditByName: string | null
  createTime: string
  auditTime: string | null
  totalQuantity: number
  amount: number
  remark: string | null
}
const linkedVisible = ref(false)
const linkedLoading = ref(false)
const linked = ref<LinkedDetail | null>(null)

async function openLinked(row: TransactionVO): Promise<void> {
  const no = String(row.bizOrderNo || '')
  const kind = orderKindOf(no)
  if (!kind) {
    ElMessage.info('该流水没有关联的单据编号')
    return
  }
  linkedVisible.value = true
  linkedLoading.value = true
  linked.value = null
  try {
    if (kind === 'INBOUND') {
      const pageRes = await fetchInboundPage({ keyword: no, pageNum: 1, pageSize: 20 })
      const found = pageRes.records.find((o) => o.orderNo === no)
      if (!found) throw new Error('关联入库单不存在')
      const vo = await fetchInboundDetail(found.id)
      linked.value = {
        orderNo: vo.orderNo,
        statusLabel: vo.statusLabel,
        createByName: vo.createByName,
        auditByName: vo.auditByName,
        createTime: vo.createTime,
        auditTime: vo.auditTime,
        totalQuantity: vo.totalQuantity,
        amount: vo.totalAmount,
        remark: vo.remark,
      }
    } else if (kind === 'OUTBOUND') {
      const pageRes = await fetchOutboundPage({ keyword: no, pageNum: 1, pageSize: 20 })
      const found = pageRes.records.find((o) => o.orderNo === no)
      if (!found) throw new Error('关联出库单不存在')
      const vo = await fetchOutboundDetail(found.id)
      linked.value = {
        orderNo: vo.orderNo,
        statusLabel: vo.statusLabel,
        createByName: vo.createByName,
        auditByName: vo.auditByName,
        createTime: vo.createTime,
        auditTime: vo.auditTime,
        totalQuantity: vo.totalQuantity,
        amount: vo.payableAmount,
        remark: vo.remark,
      }
    } else {
      const pageRes = await fetchStocktakes({ keyword: no, pageNum: 1, pageSize: 20 })
      const found = pageRes.records.find((o) => o.orderNo === no)
      if (!found) throw new Error('关联盘点单不存在')
      const vo = await fetchStocktakeDetail(found.id)
      linked.value = {
        orderNo: vo.orderNo,
        statusLabel: vo.statusLabel,
        createByName: vo.createByName,
        auditByName: vo.auditByName,
        createTime: vo.createTime,
        auditTime: vo.auditTime,
        totalQuantity: vo.totalQuantity,
        amount: vo.totalAmount,
        remark: vo.remark,
      }
    }
  } catch {
    ElMessage.warning('关联单据不存在或已被删除')
    linkedVisible.value = false
  } finally {
    linkedLoading.value = false
  }
}

onMounted(() => {
  window.addEventListener('resize', syncViewport)
  void loadRows()
  void loadProducts()
})
onBeforeUnmount(() => window.removeEventListener('resize', syncViewport))
</script>

<style scoped>
.page-head {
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
  line-height: 20px;
  color: var(--es-gray-400);
}
.tx-field__full {
  width: 100%;
}
.tx-filter {
  margin-bottom: var(--es-space-4);
}
.tx-filter__actions {
  display: flex;
  gap: var(--es-space-2);
  justify-content: flex-end;
  margin-top: var(--es-space-3);
}
.tx-table__head {
  display: flex;
  flex-wrap: wrap;
  gap: var(--es-space-2);
  align-items: baseline;
  justify-content: space-between;
  margin-bottom: var(--es-space-3);
}
.tx-table__title {
  font-size: 16px;
  line-height: 24px;
  font-weight: 600;
  color: var(--es-gray-700);
}
.tx-table__hint {
  font-size: 12px;
  color: var(--es-gray-400);
}
.tx-dim {
  color: var(--es-gray-400);
}
.tx-name {
  color: var(--es-gray-700);
  font-weight: 600;
}
.tx-num--plus {
  font-weight: 600;
  color: var(--es-success-text);
}
.tx-num--minus {
  font-weight: 600;
  color: var(--es-danger-text);
}
.tx-link {
  font-family: var(--es-font-num);
  white-space: nowrap;
}
.tx-pager {
  display: flex;
  justify-content: flex-end;
  margin-top: var(--es-space-3);
}
.tx-error {
  padding: var(--es-space-8) 0;
  text-align: center;
  color: var(--es-gray-400);
}
.tx-empty {
  padding: var(--es-space-8) 0;
  text-align: center;
}
.tx-empty__title {
  margin: 0;
  font-size: 14px;
  font-weight: 600;
  color: var(--es-gray-500);
}
.tx-empty__sub {
  margin: var(--es-space-1) 0 0;
  font-size: 12px;
  color: var(--es-gray-400);
}
.linked {
  padding: var(--es-space-2) 0;
}
.linked__grid {
  display: grid;
  grid-template-columns: repeat(2, minmax(0, 1fr));
  gap: var(--es-space-4);
  margin: 0 0 var(--es-space-5);
}
.linked__grid dt {
  font-size: 12px;
  color: var(--es-gray-400);
}
.linked__grid dd {
  margin: var(--es-space-1) 0 0;
  font-size: 14px;
  color: var(--es-gray-700);
}
.linked__mono {
  font-family: var(--es-font-num);
  font-weight: 600;
}
.linked__note {
  margin-bottom: var(--es-space-4);
  font-size: 13px;
  color: var(--es-gray-500);
}
@media (max-width: 480px) {
  .linked__grid {
    grid-template-columns: 1fr;
  }
}
</style>
