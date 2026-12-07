<!--
  views/inventory/alert/index.vue —— P12 库存预警 `/inventory/alert`

  接口：#54 分页、#55 处理、#56 手动扫描、#5 工作台汇总（KPI 对照）。

  硬约束：
  - 【缺口来自后端】`diffQuantity` 是扫描那一刻落库的缺口量，页面只渲染，**不算**
    minStock − currentQuantity；展示用 U+2212 真减号（`−7 箱`）。
  - 【D50】手动扫描按钮按 `alert:scan` 隐藏（WAREHOUSE / SALES 不渲染，不是置灰）。
  - 【D32】重复处理 409 的 message 由后端原样弹，catch 里不写第二遍 toast；
    成功后静默刷新该行，pending 计数同步减少。
  - 预警是**快照**，不拿它和实时库存做一致性校验（mock/alert.mock.ts 顶部说明）。
-->
<template>
  <div class="alt-page">
    <header class="page-head">
      <div>
        <h1 class="page-head__title">库存预警</h1>
        <p class="page-head__sub">
          {{ pendingTotal ? `共 ${pendingTotal} 个商品低于预警阈值，建议尽快安排采购` : '当前没有商品低于预警阈值' }}
        </p>
      </div>
      <el-button v-if="canScan" type="primary" :loading="scanning" @click="doScan">
        <el-icon><Refresh /></el-icon>
        手动扫描
      </el-button>
    </header>

    <KpiCards :cards="kpiCards" />

    <div v-if="pendingTotal && alertStatus === '0'" class="alt-bar" role="status">
      <span>有 {{ pendingTotal }} 个商品库存不足，继续缺货将影响销售出库</span>
      <el-button link type="primary" @click="gotoStock">查看全部库存 →</el-button>
    </div>

    <!-- 一级 / 二级 segmented + 搜索 -->
    <section class="es-card alt-filter">
      <div class="alt-filter__line">
        <el-radio-group v-model="alertStatus" class="alt-seg" @change="onTabChange">
          <el-radio-button value="0">未处理</el-radio-button>
          <el-radio-button value="1">已处理</el-radio-button>
        </el-radio-group>
        <el-radio-group v-model="alertType" class="alt-seg" @change="onTabChange">
          <el-radio-button value="">全部</el-radio-button>
          <el-radio-button value="LOW">低于下限</el-radio-button>
          <el-radio-button value="HIGH">高于上限</el-radio-button>
        </el-radio-group>
        <div class="alt-filter__search">
          <el-input
            v-model="query.keyword"
            placeholder="商品名称"
            maxlength="50"
            clearable
            @keyup.enter="search"
          />
          <el-button type="primary" :loading="listLoading" @click="search">搜索</el-button>
          <el-button @click="resetQuery">重置</el-button>
        </div>
      </div>
    </section>

    <section class="es-card alt-table">
      <template v-if="listError">
        <div class="alt-error">
          <p>加载失败，请检查网络后重试</p>
          <el-button @click="loadRows">重试</el-button>
        </div>
      </template>
      <template v-else-if="!rows.length && listLoaded">
        <div class="alt-empty">
          <span class="alt-empty__icon" aria-hidden="true">
            <el-icon :size="30"><CircleCheckFilled /></el-icon>
          </span>
          <p class="alt-empty__title">暂无预警商品</p>
          <p class="alt-empty__sub">所有商品的库存都在预警阈值以上</p>
          <p class="alt-empty__hint">预警在每次入库、出库、盘点后自动重算，无需手动刷新</p>
        </div>
      </template>
      <template v-else>
        <el-table v-loading="listLoading" :data="rows" row-key="id" :row-class-name="rowClass">
          <el-table-column label="商品" width="90">
            <template #default="{ row }"><span class="alt-mono">{{ asRow(row).productId }}</span></template>
          </el-table-column>
          <el-table-column label="商品名称" min-width="170" show-overflow-tooltip>
            <template #default="{ row }"><span class="alt-name">{{ asRow(row).productName }}</span></template>
          </el-table-column>
          <el-table-column label="账面库存" width="100" align="right">
            <template #default="{ row }">
              <span class="es-num">{{ qty(asRow(row).currentQuantity, 3) }}</span>
            </template>
          </el-table-column>
          <el-table-column label="预警阈值" width="120" align="right">
            <template #default="{ row }">
              <span class="es-num">{{ qty(asRow(row).minStock) }}</span>
              <span class="alt-dim"> / {{ asRow(row).maxStock ? qty(asRow(row).maxStock) : '—' }}</span>
            </template>
          </el-table-column>
          <el-table-column label="缺口" width="90" align="right">
            <template #default="{ row }">
              <span class="es-num alt-gap" :class="asRow(row).alertType === 'LOW' ? 'alt-gap--low' : 'alt-gap--high'">
                {{ gapText(asRow(row)) }}
              </span>
            </template>
          </el-table-column>
          <el-table-column label="状态" width="100" align="center">
            <template #default="{ row }">
              <el-tag :type="asRow(row).alertType === 'LOW' ? 'danger' : 'warning'" effect="light" disable-transitions>
                {{ asRow(row).alertType === 'LOW' ? '库存不足' : '积压' }}
              </el-tag>
            </template>
          </el-table-column>
          <el-table-column label="触发时间" width="156">
            <template #default="{ row }"><span class="alt-dim">{{ asRow(row).createTime }}</span></template>
          </el-table-column>
          <el-table-column label="操作" width="160" fixed="right">
            <template #default="{ row }">
              <div class="alt-ops">
                <el-button link type="primary" @click="gotoPurchase">去采购入库</el-button>
                <template v-if="asRow(row).status === 0">
                  <span class="alt-divider" />
                  <el-button v-if="canHandle" link type="primary" @click="openHandle(asRow(row))">处理</el-button>
                </template>
                <span v-else class="alt-dim alt-handled">已处理 · {{ asRow(row).handleByName || '—' }}</span>
              </div>
            </template>
          </el-table-column>
        </el-table>
        <div class="alt-pager">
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

    <!-- 处理预警 -->
    <el-dialog
      v-model="handleVisible"
      title="处理库存预警"
      :width="isMobile ? '92%' : '480px'"
      align-center
      :close-on-click-modal="false"
      @closed="resetHandle"
    >
      <p class="alt-dialog__tip">
        商品 <b>{{ handleRow?.productName || '—' }}</b> · 缺口
        <b class="es-num">{{ handleRow ? gapText(handleRow) : '—' }}</b>
      </p>
      <el-form label-position="top" @submit.prevent>
        <el-form-item label="处理说明" required>
          <el-input
            v-model="handleRemark"
            type="textarea"
            :rows="3"
            maxlength="255"
            show-word-limit
            placeholder="例如：已向供应商下单补货，预计 3 天到货"
          />
        </el-form-item>
      </el-form>
      <template #footer>
        <el-button @click="handleVisible = false">取消</el-button>
        <el-button type="primary" :loading="handling" @click="doHandle">确认处理</el-button>
      </template>
    </el-dialog>
  </div>
</template>

<script setup lang="ts">
import { computed, onBeforeUnmount, onMounted, reactive, ref } from 'vue'
import { useRouter } from 'vue-router'
import { CircleCheckFilled, Refresh } from '@element-plus/icons-vue'
import KpiCards from '@/components/KpiCards.vue'
import type { KpiCard } from '@/components/kpi'
import { fetchAlerts, handleAlert, scanAlerts } from '@/api/alert'
import type { AlertVO } from '@/api/types'
import { useUserStore } from '@/stores/user'
import { qty } from '@/utils/format'

const router = useRouter()
const userStore = useUserStore()
const canScan = computed(() => userStore.hasPerm('alert:scan'))
const canHandle = computed(() => userStore.hasPerm('alert:handle'))
const isMobile = ref(window.innerWidth < 768)
function syncViewport(): void {
  isMobile.value = window.innerWidth < 768
}
function asRow(row: unknown): AlertVO {
  return row as AlertVO
}

/* ---------------- 两组筛选 ---------------- */
const alertStatus = ref('0')
const alertType = ref('')
const query = reactive({ keyword: '' })
const page = reactive({ pageNum: 1, pageSize: 10 })
const rows = ref<AlertVO[]>([])
const total = ref(0)
const pendingTotal = ref(0)
const handledTotal = ref(0)
const listLoading = ref(false)
const listError = ref(false)
const listLoaded = ref(false)

async function loadRows(): Promise<void> {
  listLoading.value = true
  listError.value = false
  try {
    const res = await fetchAlerts({
      pageNum: page.pageNum,
      pageSize: page.pageSize,
      status: alertStatus.value,
      alertType: alertType.value || undefined,
      keyword: query.keyword.trim() || undefined,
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

/** pending / handled 用 pageSize=1 的两个分页请求只读 total，不拉全量 */
async function loadCounts(): Promise<void> {
  try {
    const [pending, handled] = await Promise.all([
      fetchAlerts({ status: '0', pageNum: 1, pageSize: 1 }),
      fetchAlerts({ status: '1', pageNum: 1, pageSize: 1 }),
    ])
    pendingTotal.value = pending.total
    handledTotal.value = handled.total
  } catch {
    // 列表仍可用；KPI 显示 0
  }
}

function onTabChange(): void {
  page.pageNum = 1
  void loadRows()
}
function search(): void {
  page.pageNum = 1
  void loadRows()
}
function resetQuery(): void {
  query.keyword = ''
  alertType.value = ''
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

/* ---------------- KPI ---------------- */
const kpiCards = computed<KpiCard[]>(() => [
  {
    label: '未处理预警',
    value: String(pendingTotal.value),
    sub: '#54 后端分页 total',
    tone: 'red',
    icon: 'warning',
  },
  {
    label: '已处理',
    value: String(handledTotal.value),
    sub: '#54 后端分页 total',
    tone: 'green',
    icon: 'finished',
  },
  {
    label: '本页库存不足',
    value: String(rows.value.filter((r) => r.alertType === 'LOW').length),
    sub: '当前页 LOW 条数',
    tone: 'orange',
    icon: 'box',
  },
  {
    label: '本页超上限',
    value: String(rows.value.filter((r) => r.alertType === 'HIGH').length),
    sub: '当前页 HIGH 条数',
    tone: 'blue',
    icon: 'trend',
  },
])

/* ---------------- 展示口径 ---------------- */
/**
 * 缺口 = 后端下发的 diffQuantity（前端不算）。
 * LOW 展示 U+2212 真减号 `−7 箱`；HIGH 展示 `+5 箱`。
 */
function gapText(row: AlertVO): string {
  const n = Number(row.diffQuantity || 0)
  // 缺口按「有多少位有效小数就显示多少位」：演示口径是 `−7 箱`，
  // 不能因为 qty(...,3) 写成 `−7.000 箱`（content-plan / frontend-design §8.9 的验收文案）。
  const text = Math.abs(n).toLocaleString('zh-CN', { maximumFractionDigits: 3 })
  return row.alertType === 'LOW' ? `−${text} 箱` : `+${text} 箱`
}
function rowClass({ row }: { row: unknown }): string {
  return asRow(row).status === 0 ? 'alt-row--pending' : ''
}
function gotoPurchase(): void {
  void router.push('/purchase/inbound')
}
function gotoStock(): void {
  void router.push('/inventory/stock')
}

/* ---------------- 手动扫描 ---------------- */
const scanning = ref(false)
async function doScan(): Promise<void> {
  scanning.value = true
  try {
    const res = await scanAlerts()
    ElMessage.success(`已扫描 ${res.scanned} 个商品，新增 ${res.added} 条预警`)
    await Promise.all([loadRows(), loadCounts()])
  } catch {
    // 403 / 409 由 request.ts 原样弹出
  } finally {
    scanning.value = false
  }
}

/* ---------------- 处理预警 ---------------- */
const handleVisible = ref(false)
const handleRow = ref<AlertVO | null>(null)
const handleRemark = ref('')
const handling = ref(false)
function openHandle(row: AlertVO): void {
  handleRow.value = row
  handleRemark.value = ''
  handleVisible.value = true
}
function resetHandle(): void {
  handleRow.value = null
  handleRemark.value = ''
}
async function doHandle(): Promise<void> {
  const row = handleRow.value
  if (!row) return
  const remark = handleRemark.value.trim()
  if (remark.length < 5) {
    ElMessage.warning('请填写处理说明（不少于 5 个字）')
    return
  }
  handling.value = true
  try {
    await handleAlert(row.id, { handleRemark: remark })
    ElMessage.success('预警已处理')
    handleVisible.value = false
    // 重复处理 409 由 request.ts 弹；成功才静默刷新并同步铃铛计数
    await Promise.all([loadRows(), loadCounts()])
  } catch {
    // 不在这里弹第二遍
  } finally {
    handling.value = false
  }
}

onMounted(() => {
  window.addEventListener('resize', syncViewport)
  void loadRows()
  void loadCounts()
})
onBeforeUnmount(() => window.removeEventListener('resize', syncViewport))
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
  line-height: 20px;
  color: var(--es-gray-400);
}
/* 红色提示条：44px / 10px 圆角 / 左 3px 实心条，design-spec §1.3 */
.alt-bar {
  display: flex;
  flex-wrap: wrap;
  gap: var(--es-space-3);
  align-items: center;
  justify-content: space-between;
  min-height: 44px;
  padding: var(--es-space-3) var(--es-space-4);
  margin-bottom: var(--es-space-4);
  font-size: 13px;
  color: var(--es-danger-text);
  background: var(--es-danger-bg);
  border: 1px solid var(--es-danger-border);
  border-left: 3px solid var(--es-danger);
  border-radius: var(--es-radius-md);
}
.alt-filter {
  margin-bottom: var(--es-space-4);
}
.alt-filter__line {
  display: flex;
  flex-wrap: wrap;
  gap: var(--es-space-3);
  align-items: center;
  justify-content: space-between;
}
.alt-filter__search {
  display: flex;
  gap: var(--es-space-2);
  flex: 1 1 320px;
  justify-content: flex-end;
}
.alt-filter__search :deep(.el-input) {
  max-width: 260px;
}
.alt-mono {
  font-family: var(--es-font-num);
  color: var(--es-gray-400);
}
.alt-name {
  font-weight: 600;
  color: var(--es-gray-700);
}
.alt-dim {
  color: var(--es-gray-400);
}
.alt-gap {
  font-size: 14px;
  font-weight: 600;
}
.alt-gap--low {
  color: var(--es-danger-text);
}
.alt-gap--high {
  color: var(--es-warning-text);
}
.alt-ops {
  display: inline-flex;
  gap: var(--es-space-2);
  align-items: center;
  white-space: nowrap;
}
.alt-divider {
  width: 1px;
  height: 12px;
  background: var(--es-gray-200);
}
.alt-handled {
  font-size: 12px;
}
.alt-pager {
  display: flex;
  justify-content: flex-end;
  margin-top: var(--es-space-3);
}
.alt-error {
  padding: var(--es-space-8) 0;
  text-align: center;
  color: var(--es-gray-400);
}
.alt-empty {
  padding: var(--es-space-10) var(--es-space-4);
  text-align: center;
}
.alt-empty__icon {
  display: inline-flex;
  align-items: center;
  justify-content: center;
  width: 64px;
  height: 64px;
  color: var(--es-success-text);
  background: var(--es-success-bg);
  border-radius: 50%;
}
.alt-empty__title {
  margin: var(--es-space-3) 0 0;
  font-size: 16px;
  font-weight: 600;
  color: var(--es-gray-700);
}
.alt-empty__sub {
  margin: var(--es-space-1) 0 0;
  font-size: 13px;
  color: var(--es-gray-500);
}
.alt-empty__hint {
  margin: var(--es-space-2) 0 0;
  font-size: 12px;
  color: var(--es-gray-400);
}
:deep(.alt-row--pending td:first-child::before) {
  position: absolute;
  top: 0;
  left: 0;
  width: 3px;
  height: 100%;
  content: '';
  background: var(--es-danger);
}
.alt-dialog__tip {
  padding: var(--es-space-3);
  margin-bottom: var(--es-space-4);
  font-size: 13px;
  color: var(--es-gray-500);
  background: var(--es-gray-25);
  border-radius: var(--es-radius-md);
}
</style>
