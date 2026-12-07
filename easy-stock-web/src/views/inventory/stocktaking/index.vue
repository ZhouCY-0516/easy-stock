<!--
  views/inventory/stocktaking/index.vue —— P13 库存盘点 `/inventory/stocktaking`

  接口：#45 分页 / #46 建单 / #47 详情 / #48 保存实盘数 / #49 删草稿 /
        #50 提交审核 / #51 审核（通过后校正库存并写调整流水）。

  硬约束：
  - 【D19 审核权分离】建单与录数 ADMIN + WAREHOUSE（stocktake:edit），确认调整**仅 ADMIN**
    （stocktake:audit）。WAREHOUSE 的审核按钮**不渲染**，并给出明确的信息态说明，
    不是置灰、也不复用其它单据的权限开关。
  - 【D48】建单 DTO **不传 orderDate**，后端取当天。
  - 【D13】盘盈不重算均价：本页只展示后端下发的 unitPrice / 差异，前端不做「重新平均」。
  - 【D22】状态文案一律读后端 statusLabel，前端不写 status → 文案映射。
  - 【D32】#50 / #51 的 409 message 原样弹，catch 不写第二遍 toast。
  - 明细不可增删（后端按商品生成）；差异由 #48 后端算，Step2 本地只做「录入值」的合法性校验。
  - 已完成的盘点单操作列只留「查看详情」。
-->
<template>
  <div class="tk-page">
    <header class="page-head">
      <div>
        <h1 class="page-head__title">库存盘点</h1>
        <p class="page-head__sub">按分类或全盘清点实盘数，与账面库存比对后生成盘盈盘亏记录</p>
      </div>
      <el-button v-if="canEdit" type="primary" @click="openWizardNew">＋ 开始盘点</el-button>
    </header>

    <KpiCards :cards="kpiCards" />

    <section class="es-card tk-filter">
      <el-row :gutter="16">
        <el-col :xs="24" :sm="12" :md="8">
          <el-input v-model="query.keyword" placeholder="盘点单号" maxlength="50" clearable @keyup.enter="search" />
        </el-col>
        <el-col :xs="24" :sm="12" :md="6">
          <el-select v-model="query.status" multiple collapse-tags collapse-tags-tooltip placeholder="全部状态">
            <el-option label="草稿" value="0" />
            <el-option label="待审核" value="1" />
            <el-option label="已完成" value="2" />
          </el-select>
        </el-col>
        <el-col :xs="24" :sm="12" :md="6">
          <el-date-picker
            v-model="query.dateRange"
            type="daterange"
            value-format="YYYY-MM-DD"
            start-placeholder="开始日期"
            end-placeholder="结束日期"
            unlink-panels
            class="tk-field__full"
          />
        </el-col>
      </el-row>
      <div class="tk-filter__actions">
        <el-button type="primary" :loading="listLoading" @click="search">搜索</el-button>
        <el-button @click="resetQuery">重置</el-button>
      </div>
    </section>

    <section class="es-card tk-table">
      <div class="tk-table__head">
        <h2 class="tk-table__title">盘点单列表</h2>
        <span class="tk-table__hint">共 {{ total }} 张盘点单</span>
      </div>
      <el-skeleton v-if="!listLoaded && listLoading && !listError" animated :rows="5" />
      <div v-else-if="listError" class="tk-error">
        <p>加载失败，请检查网络后重试</p>
        <el-button @click="loadRows">重试</el-button>
      </div>
      <template v-else>
        <el-table v-loading="listLoading" :data="rows" row-key="id">
          <el-table-column label="盘点单号" width="150" show-overflow-tooltip>
            <template #default="{ row }"><span class="tk-mono">{{ asRow(row).orderNo }}</span></template>
          </el-table-column>
          <el-table-column label="实盘数量" width="100" align="right">
            <template #default="{ row }"><span class="es-num">{{ qty(asRow(row).totalQuantity, 3) }}</span></template>
          </el-table-column>
          <el-table-column label="差异总额" width="110" align="right">
            <template #default="{ row }">
              <span class="es-num" :class="numTone(asRow(row).totalAmount)">{{ money(asRow(row).totalAmount) }}</span>
            </template>
          </el-table-column>
          <el-table-column label="状态" width="100" align="center">
            <template #default="{ row }">
              <el-tag :type="statusTone(asRow(row).status)" effect="light" disable-transitions>
                {{ asRow(row).statusLabel }}
              </el-tag>
            </template>
          </el-table-column>
          <el-table-column label="制单人" width="96">
            <template #default="{ row }">{{ asRow(row).createByName || '—' }}</template>
          </el-table-column>
          <el-table-column label="创建时间" width="156">
            <template #default="{ row }"><span class="tk-dim">{{ asRow(row).createTime }}</span></template>
          </el-table-column>
          <el-table-column label="备注" min-width="178" show-overflow-tooltip>
            <template #default="{ row }">{{ asRow(row).remark || '—' }}</template>
          </el-table-column>
          <el-table-column label="操作" width="150" fixed="right">
            <template #default="{ row }">
              <div class="tk-ops">
                <el-button link type="primary" @click="openWizard(asRow(row))">查看详情</el-button>
                <template v-if="asRow(row).status === 0 && canEdit">
                  <span class="tk-divider" />
                  <el-button link type="primary" @click="openWizard(asRow(row))">继续盘点</el-button>
                  <span class="tk-divider" />
                  <el-button link type="danger" @click="askDelete(asRow(row))">删除</el-button>
                </template>
                <!-- D19：待审核行仅 ADMIN 有审核入口；WAREHOUSE 这里只有「查看详情」 -->
                <template v-if="asRow(row).status === 1 && canAudit">
                  <span class="tk-divider" />
                  <el-button link type="primary" @click="openWizard(asRow(row), 3)">审核</el-button>
                </template>
              </div>
            </template>
          </el-table-column>
          <template #empty>
            <div class="tk-empty">
              <p class="tk-empty__title">还没有盘点单</p>
              <p class="tk-empty__sub">建议每月最后一天做一次全盘</p>
              <el-button v-if="canEdit" type="primary" @click="openWizardNew">开始盘点</el-button>
            </div>
          </template>
        </el-table>
        <div class="tk-pager">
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

    <!-- 盘点向导 -->
    <el-drawer
      v-model="wizardVisible"
      :title="wizardTitle"
      :size="isMobile ? '100%' : '720px'"
      :close-on-click-modal="false"
      @closed="resetWizard"
    >
      <el-steps :active="step" align-center finish-status="success" class="tk-steps">
        <el-step title="选择范围" />
        <el-step title="录入实盘数" />
        <el-step title="确认差异" />
        <el-step title="完成调整" />
      </el-steps>

      <!-- Step 1 选择范围 -->
      <div v-show="step === 0" class="tk-step">
        <el-radio-group v-model="scopeMode" class="tk-scope">
          <el-radio value="all">全部商品</el-radio>
          <el-radio value="category">按分类盘点</el-radio>
        </el-radio-group>
        <el-select
          v-if="scopeMode === 'category'"
          v-model="scopeCategoryId"
          clearable
          placeholder="请选择分类"
          class="tk-field__full"
        >
          <el-option v-for="c in categoryOptions" :key="c.id" :label="c.categoryName" :value="c.id" />
        </el-select>
        <p class="tk-tip">系统将按所选范围生成明细，并自动带出建单那一刻的账面库存快照；明细不可增删。</p>
        <div class="tk-step__actions">
          <el-button @click="wizardVisible = false">取消</el-button>
          <el-button type="primary" :loading="wizardSaving" @click="createOrder">开始盘点</el-button>
        </div>
      </div>

      <!-- Step 2 录入实盘数 -->
      <div v-show="step === 1" class="tk-step">
        <p class="tk-tip">
          盘点调整按当前加权平均成本结转，<b>不重算均价</b>（D13）。差异由后端在保存时计算，页面只录实盘数。
        </p>
        <el-table :data="detailRows" size="small" class="tk-diff-table" row-key="id">
          <el-table-column label="商品名称" min-width="160" show-overflow-tooltip>
            <template #default="{ row }">
              <span>{{ asItem(row).productName }}</span>
              <span class="tk-dim"> · {{ asItem(row).unit || '件' }}</span>
            </template>
          </el-table-column>
          <el-table-column label="账面库存" width="100" align="right">
            <template #default="{ row }"><span class="es-num">{{ qty(asItem(row).bookQuantity, 3) }}</span></template>
          </el-table-column>
          <el-table-column label="实盘数" width="120" align="right">
            <template #default="{ row }">
              <el-input-number
                :model-value="asItem(row).quantity"
                :min="0"
                :precision="3"
                :step="1"
                controls-position="right"
                class="tk-qty-input"
                @update:model-value="(v: number | undefined) => onQtyInput(asItem(row), v)"
              />
            </template>
          </el-table-column>
          <el-table-column label="差异" width="90" align="right">
            <template #default="{ row }">
              <span class="es-num" :class="numTone(asItem(row).diffQuantity)">{{ diffText(asItem(row).diffQuantity) }}</span>
            </template>
          </el-table-column>
          <el-table-column label="备注" min-width="120">
            <template #default="{ row }">
              <el-input v-model="asItem(row).remark" maxlength="255" placeholder="选填" />
            </template>
          </el-table-column>
        </el-table>
        <div class="tk-step__actions">
          <el-button @click="step = 0">上一步</el-button>
          <el-button type="primary" :loading="wizardSaving" @click="saveQuantities">保存实盘数</el-button>
        </div>
      </div>

      <!-- Step 3 确认差异 -->
      <div v-show="step === 2" class="tk-step">
        <div class="tk-summary">
          <p class="tk-summary__lead">
            本次盘点 {{ detailRows.length }} 个商品，盘盈 {{ profitCount }} 项、盘亏 {{ lossCount }} 项，
            合计差异 <b :class="numTone(diffSum)">{{ diffText(diffSum) }}</b> 件
          </p>
          <p v-if="unfilledCount" class="tk-summary__warn">未盘 {{ unfilledCount }} 项（未填实盘数的行不参与调整）</p>
        </div>
        <el-table :data="detailRows" size="small" class="tk-diff-table">
          <el-table-column label="商品名称" min-width="180" show-overflow-tooltip>
            <template #default="{ row }">{{ asItem(row).productName }}</template>
          </el-table-column>
          <el-table-column label="账面库存" width="100" align="right">
            <template #default="{ row }"><span class="es-num">{{ qty(asItem(row).bookQuantity, 3) }}</span></template>
          </el-table-column>
          <el-table-column label="实盘数" width="100" align="right">
            <template #default="{ row }"><span class="es-num">{{ qty(asItem(row).quantity, 3) }}</span></template>
          </el-table-column>
          <el-table-column label="差异" width="100" align="right">
            <template #default="{ row }">
              <span class="es-num" :class="numTone(asItem(row).diffQuantity)">{{ diffText(asItem(row).diffQuantity) }}</span>
            </template>
          </el-table-column>
          <el-table-column label="单位成本" width="110" align="right">
            <template #default="{ row }"><span class="es-num">{{ cost(asItem(row).unitPrice) }}</span></template>
          </el-table-column>
        </el-table>
        <div class="tk-step__actions">
          <el-button @click="step = 1">再核对一下</el-button>
          <el-button type="primary" :loading="wizardSaving" @click="submitOrder">提交审核</el-button>
        </div>
      </div>

      <!-- Step 4 完成调整 / 等待审核 -->
      <div v-show="step === 3" class="tk-step">
        <template v-if="canAudit && detail?.status === 1">
          <div class="tk-summary">
            <p class="tk-summary__lead">
              本次盘点 {{ detailRows.length }} 个商品，盘盈 {{ profitCount }} 项、盘亏 {{ lossCount }} 项，
              合计差异 <b :class="numTone(diffSum)">{{ diffText(diffSum) }}</b> 件
            </p>
          </div>
          <el-alert type="warning" :closable="false" show-icon class="tk-alert">
            确认调整后不可撤销：差异行将写入库存流水，账面库存会被校正为实盘数。
          </el-alert>
          <div class="tk-step__actions">
            <el-button @click="step = 2">再核对一下</el-button>
            <el-button type="danger" :loading="wizardSaving" @click="auditDialogVisible = true">
              审核通过（确认调整）
            </el-button>
          </div>
        </template>
        <template v-else-if="detail?.status === 2">
          <el-alert type="success" :closable="false" show-icon class="tk-alert">
            盘点已完成，账面库存已按实盘数调整，差异行已写入库存流水。本单不可撤销。
          </el-alert>
          <p class="tk-tip">审核人 {{ detail.auditByName || '—' }} · 审核时间 {{ detail.auditTime || '—' }}</p>
          <div class="tk-step__actions">
            <el-button @click="wizardVisible = false">关闭</el-button>
          </div>
        </template>
        <template v-else>
          <el-alert type="info" :closable="false" show-icon class="tk-alert">
            实盘数已保存，等待系统管理员审核后才能调整库存
          </el-alert>
          <p class="tk-tip">提交时间 {{ detail?.auditTime || detail?.createTime || '—' }}</p>
          <div class="tk-step__actions">
            <el-button @click="wizardVisible = false">关闭</el-button>
          </div>
        </template>
      </div>
    </el-drawer>

    <!-- 删除草稿 -->
    <el-dialog v-model="deleteVisible" title="删除盘点单" :width="isMobile ? '92%' : '440px'" align-center @closed="deleteRow = null">
      <p>确定删除盘点单 <b class="tk-mono">{{ deleteRow?.orderNo || '—' }}</b> 吗？仅草稿可删，删除后不可恢复。</p>
      <template #footer>
        <el-button @click="deleteVisible = false">取消</el-button>
        <el-button type="danger" :loading="deleting" @click="doDelete">确认删除</el-button>
      </template>
    </el-dialog>

    <!-- 确认调整 -->
    <el-dialog
      v-model="auditDialogVisible"
      title="完成盘点并调整账面库存？"
      :width="isMobile ? '92%' : '520px'"
      align-center
      :close-on-click-modal="false"
    >
      <p class="tk-dialog__text">
        盘盈 {{ profitCount }} 项、盘亏 {{ lossCount }} 项，共 {{ detailRows.length }} 个商品的账面库存将被调整为实盘数，并写入库存流水。
        盘点完成后不可撤销，如有误请新建一次盘点。
      </p>
      <template #footer>
        <el-button @click="auditDialogVisible = false">再看看</el-button>
        <el-button type="danger" :loading="wizardSaving" @click="doAudit">确认调整</el-button>
      </template>
    </el-dialog>
  </div>
</template>

<script setup lang="ts">
import { computed, onBeforeUnmount, onMounted, reactive, ref } from 'vue'
import KpiCards from '@/components/KpiCards.vue'
import type { KpiCard } from '@/components/kpi'
import {
  auditStocktake,
  createStocktake,
  deleteStocktake,
  fetchStocktakeDetail,
  fetchStocktakes,
  saveStocktakeResult,
  submitStocktake,
} from '@/api/stocktake'
import { fetchCategoryOptions } from '@/api/category'
import type { OrderStatus, StocktakeItemVO, StocktakeVO } from '@/api/types'
import { useUserStore } from '@/stores/user'
import { cost, money, qty } from '@/utils/format'

const userStore = useUserStore()
/** D19：制单/录数 ADMIN + WAREHOUSE；审核仅 ADMIN（stocktake:audit 只配给 ADMIN） */
const canEdit = computed(() => userStore.hasPerm('stocktake:edit'))
const canAudit = computed(() => userStore.hasPerm('stocktake:audit'))

const isMobile = ref(window.innerWidth < 768)
function syncViewport(): void {
  isMobile.value = window.innerWidth < 768
}
function asRow(row: unknown): StocktakeVO {
  return row as StocktakeVO
}
function asItem(row: unknown): StocktakeItemVO {
  return row as StocktakeItemVO
}

/* ---------------- 列表 ---------------- */
const query = reactive({ keyword: '', status: [] as string[], dateRange: [] as string[] })
const page = reactive({ pageNum: 1, pageSize: 10 })
const rows = ref<StocktakeVO[]>([])
const total = ref(0)
const listLoading = ref(false)
const listError = ref(false)
const listLoaded = ref(false)

async function loadRows(): Promise<void> {
  listLoading.value = true
  listError.value = false
  try {
    const res = await fetchStocktakes({
      pageNum: page.pageNum,
      pageSize: page.pageSize,
      keyword: query.keyword.trim() || undefined,
      status: query.status.length ? query.status.join(',') : undefined,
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
  query.keyword = ''
  query.status = []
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

const kpiCards = computed<KpiCard[]>(() => [
  { label: '盘点单总数', value: String(total.value), sub: '#45 后端分页 total', tone: 'blue', icon: 'tickets' },
  { label: '本页草稿', value: String(rows.value.filter((r) => r.status === 0).length), sub: '可继续录数', tone: 'purple', icon: 'box' },
  { label: '本页待审核', value: String(rows.value.filter((r) => r.status === 1).length), sub: '仅 ADMIN 可确认调整', tone: 'orange', icon: 'warning' },
  { label: '本页已完成', value: String(rows.value.filter((r) => r.status === 2).length), sub: '库存已按实盘数校正', tone: 'green', icon: 'finished' },
])

function statusTone(s: OrderStatus): 'info' | 'warning' | 'success' | 'danger' {
  if (s === 0) return 'info'
  if (s === 1) return 'warning'
  if (s === 2) return 'success'
  return 'danger'
}
function numTone(n: number): string {
  if (n > 0) return 'tk-num--plus'
  if (n < 0) return 'tk-num--minus'
  return ''
}
/** U+2212 真减号 */
function diffText(n: number | null | undefined): string {
  const v = Number(n ?? 0)
  if (v === 0) return '0'
  return v < 0 ? `−${qty(Math.abs(v), 3)}` : `+${qty(v, 3)}`
}

/* ---------------- 分类下拉 ---------------- */
const categoryOptions = ref<Array<{ id: string; categoryName: string }>>([])
async function loadCategories(): Promise<void> {
  try {
    categoryOptions.value = await fetchCategoryOptions()
  } catch {
    categoryOptions.value = []
  }
}

/* ---------------- 向导 ---------------- */
const wizardVisible = ref(false)
const wizardSaving = ref(false)
const step = ref(0)
const detail = ref<StocktakeVO | null>(null)
const detailRows = computed<StocktakeItemVO[]>(() => detail.value?.items ?? [])
const scopeMode = ref<'all' | 'category'>('all')
const scopeCategoryId = ref('')
const wizardTitle = computed(() =>
  step.value === 0
    ? '新建盘点单 · 选择范围'
    : `${detail.value?.orderNo || '盘点单'} · ${['录入实盘数', '确认差异', '完成调整'][step.value - 1] || '盘点详情'}`,
)

const profitCount = computed(() => detailRows.value.filter((i) => Number(i.diffQuantity) > 0).length)
const lossCount = computed(() => detailRows.value.filter((i) => Number(i.diffQuantity) < 0).length)
const diffSum = computed(() => detailRows.value.reduce((s, i) => s + Number(i.diffQuantity ?? 0), 0))
const unfilledCount = computed(
  () => detailRows.value.filter((i) => i.quantity === null || i.quantity === undefined).length,
)

function resetWizard(): void {
  step.value = 0
  detail.value = null
  scopeMode.value = 'all'
  scopeCategoryId.value = ''
  auditDialogVisible.value = false
}
function openWizardNew(): void {
  detail.value = null
  scopeMode.value = 'all'
  scopeCategoryId.value = ''
  step.value = 0
  wizardVisible.value = true
}
async function openWizard(row: StocktakeVO, targetStep?: number): Promise<void> {
  try {
    detail.value = await fetchStocktakeDetail(row.id)
    // 草稿停在 Step2；待审核 / 已完成停在 Step4（不允许再改实盘数）
    step.value = targetStep ?? (row.status === 0 ? 1 : 3)
    wizardVisible.value = true
  } catch {
    // 404 / 403 已由 request.ts 弹出
  }
}
async function reloadDetail(): Promise<void> {
  if (!detail.value) return
  detail.value = await fetchStocktakeDetail(detail.value.id)
}
async function createOrder(): Promise<void> {
  if (scopeMode.value === 'category' && !scopeCategoryId.value) {
    ElMessage.warning('请选择盘点分类')
    return
  }
  wizardSaving.value = true
  try {
    // D48：不传 orderDate，后端取当天
    const id = await createStocktake({
      categoryId: scopeMode.value === 'category' ? scopeCategoryId.value : undefined,
      remark: null,
    })
    detail.value = await fetchStocktakeDetail(id)
    step.value = 1
    await loadRows()
  } catch {
    // 400 / 403 / 409 由 request.ts 原样弹
  } finally {
    wizardSaving.value = false
  }
}

/** Step2 的本地预览：只更新显示，保存后一律以 #47 返回的后端 diffQuantity 为准 */
function onQtyInput(item: StocktakeItemVO, v: number | undefined): void {
  const q = Number(v ?? 0)
  if (q < 0) return
  item.quantity = q
  item.diffQuantity = Math.round((q - Number(item.bookQuantity ?? 0)) * 1000) / 1000
}
async function saveQuantities(): Promise<void> {
  if (!detail.value) return
  if (!detailRows.value.length) {
    ElMessage.warning('请至少录入 1 个商品的实盘数')
    return
  }
  if (detailRows.value.some((i) => Number(i.quantity) < 0)) {
    ElMessage.warning('库存数量不能为负，请检查实盘数')
    return
  }
  wizardSaving.value = true
  try {
    await saveStocktakeResult(detail.value.id, {
      items: detailRows.value.map((i) => ({
        id: i.id,
        quantity: Number(i.quantity),
        remark: i.remark || null,
      })),
    })
    // 提交后重新拉详情，拿后端算好的 diffQuantity（不信任本地预览值）
    await reloadDetail()
    step.value = 2
    await loadRows()
  } catch {
    // 400 / 409 由 request.ts 原样弹
  } finally {
    wizardSaving.value = false
  }
}
async function submitOrder(): Promise<void> {
  if (!detail.value) return
  wizardSaving.value = true
  try {
    await submitStocktake(detail.value.id)
    await reloadDetail()
    step.value = 3
    await loadRows()
  } catch {
    // 409「尚未填写实盘数」原样弹
  } finally {
    wizardSaving.value = false
  }
}

/* 确认调整（#51 pass=true，ADMIN 专属） */
const auditDialogVisible = ref(false)
async function doAudit(): Promise<void> {
  if (!detail.value) return
  wizardSaving.value = true
  try {
    await auditStocktake(detail.value.id, { pass: true, remark: null })
    ElMessage.success(`盘点完成，盘盈 ${profitCount.value} 项、盘亏 ${lossCount.value} 项，账面库存已调整`)
    auditDialogVisible.value = false
    wizardVisible.value = false
    await loadRows()
  } catch {
    // 409（盘亏导致负库存）原样弹，弹窗保持打开供用户核对
  } finally {
    wizardSaving.value = false
  }
}

/* 删除草稿 */
const deleteVisible = ref(false)
const deleteRow = ref<StocktakeVO | null>(null)
const deleting = ref(false)
function askDelete(row: StocktakeVO): void {
  deleteRow.value = row
  deleteVisible.value = true
}
async function doDelete(): Promise<void> {
  if (!deleteRow.value) return
  deleting.value = true
  try {
    await deleteStocktake(deleteRow.value.id)
    ElMessage.success('盘点单已删除')
    deleteVisible.value = false
    await loadRows()
  } catch {
    // 409（非草稿）由 request.ts 原样弹
  } finally {
    deleting.value = false
  }
}

onMounted(() => {
  window.addEventListener('resize', syncViewport)
  void loadRows()
  void loadCategories()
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
.tk-filter {
  margin-bottom: var(--es-space-4);
}
.tk-filter__actions {
  display: flex;
  gap: var(--es-space-2);
  justify-content: flex-end;
  margin-top: var(--es-space-3);
}
.tk-field__full {
  width: 100%;
}
.tk-table__head {
  display: flex;
  flex-wrap: wrap;
  gap: var(--es-space-2);
  align-items: baseline;
  justify-content: space-between;
  margin-bottom: var(--es-space-3);
}
.tk-table__title {
  font-size: 16px;
  line-height: 24px;
  font-weight: 600;
  color: var(--es-gray-700);
}
.tk-table__hint {
  font-size: 12px;
  color: var(--es-gray-400);
}
.tk-mono {
  font-family: var(--es-font-num);
  color: var(--es-gray-500);
}
.tk-dim {
  color: var(--es-gray-400);
}
.tk-num--plus {
  font-weight: 600;
  color: var(--es-success-text);
}
.tk-num--minus {
  font-weight: 600;
  color: var(--es-danger-text);
}
.tk-ops {
  display: inline-flex;
  gap: var(--es-space-2);
  align-items: center;
  white-space: nowrap;
}
.tk-divider {
  width: 1px;
  height: 12px;
  background: var(--es-gray-200);
}
.tk-pager {
  display: flex;
  justify-content: flex-end;
  margin-top: var(--es-space-3);
}
.tk-empty {
  padding: var(--es-space-10) var(--es-space-4);
  text-align: center;
}
.tk-empty__title {
  margin: 0;
  font-size: 16px;
  font-weight: 600;
  color: var(--es-gray-700);
}
.tk-empty__sub {
  margin: var(--es-space-1) 0 var(--es-space-4);
  font-size: 13px;
  color: var(--es-gray-400);
}
.tk-error {
  padding: var(--es-space-8) 0;
  text-align: center;
  color: var(--es-gray-400);
}
/* ---------- 向导 ---------- */
.tk-steps {
  margin-bottom: var(--es-space-6);
}
.tk-step {
  min-height: 360px;
}
.tk-scope {
  display: flex;
  flex-direction: column;
  gap: var(--es-space-3);
  align-items: flex-start;
  margin-bottom: var(--es-space-4);
}
.tk-tip {
  padding: var(--es-space-3);
  margin: var(--es-space-3) 0;
  font-size: 13px;
  line-height: 20px;
  color: var(--es-gray-500);
  background: var(--es-gray-25);
  border-radius: var(--es-radius-md);
}
.tk-diff-table {
  width: 100%;
}
.tk-qty-input {
  width: 112px;
}
.tk-step__actions {
  display: flex;
  gap: var(--es-space-2);
  justify-content: flex-end;
  margin-top: var(--es-space-5);
}
.tk-summary {
  padding: var(--es-space-4);
  margin-bottom: var(--es-space-4);
  background: var(--es-info-bg);
  border-radius: var(--es-radius-md);
}
.tk-summary__lead {
  margin: 0;
  font-size: 14px;
  line-height: 22px;
  color: var(--es-info-text);
}
.tk-summary__warn {
  margin: var(--es-space-2) 0 0;
  font-size: 12px;
  color: var(--es-warning-text);
}
.tk-alert {
  margin-bottom: var(--es-space-4);
}
.tk-dialog__text {
  font-size: 14px;
  line-height: 22px;
  color: var(--es-gray-600);
}
@media (max-width: 768px) {
  .tk-step__actions {
    flex-wrap: wrap;
  }
}
</style>
