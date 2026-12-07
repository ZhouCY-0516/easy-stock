<!--
  views/inventory/stock/index.vue —— P11 实时库存 `/inventory/stock`

  接口：#52 实时库存分页、#53 该商品流水（抽屉）、#5 工作台汇总（KPI）、
        #18 分类下拉、#13 商品详情 + #15 商品修改（阈值弹窗）。

  硬约束落地：
  - 【D45】avgCost / totalAmount 对 SALES 是 null → **整列不渲染**（不是 0 / 破折号占位）；
    角色有值时按白名单口径展示：均价 4 位（同屏有「库存金额」这个乘积），金额 2 位。
  - 【BR-STK-02】均价列头必须写「均价（加权成本，4 位小数）」，否则现场会把 4 位当 bug。
  - 状态文案不用 statusLabel（StockVO 没有这个字段），按 alertFlag 取后端下发的枚举渲染：
    NORMAL / LOW / HIGH —— 这是枚举字段不是自由文案，颜色按用户偏好蓝 / 红 / 橙。
  - 预警缺口由后端下发（#54 的 diffQuantity），页面**不算** minStock − 当前库存。
  - 阈值保存走 #13 全量回填 + #15 PUT 覆盖（不漏 barcode / imageUrl 等字段，D53）。
-->
<template>
  <div class="stk-page">
    <header class="page-head">
      <div>
        <h1 class="page-head__title">实时库存</h1>
        <p class="page-head__sub">数据来源于入库、出库、盘点调整，随单据生效实时更新</p>
      </div>
      <el-tag v-if="lowCount" type="danger" effect="light" disable-transitions>
        {{ lowCount }} 个商品库存不足
      </el-tag>
    </header>

    <KpiCards :cards="kpiCards" />

    <!-- 筛选 -->
    <section class="es-card stk-filter">
      <el-row :gutter="16">
        <el-col :xs="24" :sm="12" :md="8">
          <el-input
            v-model="query.keyword"
            placeholder="商品名称 / 编码"
            maxlength="50"
            clearable
            @keyup.enter="search"
          />
        </el-col>
        <el-col :xs="24" :sm="12" :md="6">
          <el-select v-model="query.categoryId" clearable placeholder="全部分类" :loading="categoryLoading">
            <el-option
              v-for="c in categoryOptions"
              :key="c.id"
              :label="c.categoryName"
              :value="c.id"
            />
          </el-select>
        </el-col>
        <el-col :xs="24" :sm="12" :md="6">
          <el-select v-model="query.alertOnly" clearable placeholder="全部库存状态">
            <el-option label="仅看预警商品" value="true" />
          </el-select>
        </el-col>
      </el-row>
      <div class="stk-filter__actions">
        <el-button type="primary" :loading="listLoading" @click="search">搜索</el-button>
        <el-button @click="resetQuery">重置</el-button>
      </div>
    </section>

    <!-- 表格 -->
    <section class="es-card stk-table">
      <div class="stk-table__head">
        <h2 class="stk-table__title">库存明细</h2>
        <span class="stk-table__hint">共 {{ total }} 个商品 · 金额按移动加权成本口径</span>
      </div>

      <el-skeleton v-if="!listLoaded && listLoading && !listError" animated :rows="6" />
      <div v-else-if="listError" class="stk-error">
        <p>加载失败，请检查网络后重试</p>
        <el-button @click="loadRows">重试</el-button>
      </div>
      <template v-else>
        <el-table v-loading="listLoading" :data="rows" row-key="productId" :row-class-name="rowClass">
          <el-table-column label="商品编码" width="120" show-overflow-tooltip>
            <template #default="{ row }">
              <span class="stk-mono">{{ asRow(row).productCode }}</span>
            </template>
          </el-table-column>
          <el-table-column label="商品名称" min-width="170" show-overflow-tooltip>
            <template #default="{ row }">
              <span class="stk-name">{{ asRow(row).productName }}</span>
              <span v-if="asRow(row).spec" class="stk-spec"> · {{ asRow(row).spec }}</span>
            </template>
          </el-table-column>
          <el-table-column v-if="showP1" label="分类" width="100" show-overflow-tooltip>
            <template #default="{ row }">{{ asRow(row).categoryName || '—' }}</template>
          </el-table-column>
          <el-table-column v-if="showP1" label="预警阈值" width="110" align="right">
            <template #default="{ row }">
              <span class="es-num">{{ qty(asRow(row).minStock) }}</span>
              <span class="stk-dim"> / {{ asRow(row).maxStock ? qty(asRow(row).maxStock) : '—' }}</span>
            </template>
          </el-table-column>
          <el-table-column v-if="showP2" label="单位" width="64">
            <template #default="{ row }">{{ asRow(row).unit || '—' }}</template>
          </el-table-column>
          <el-table-column label="账面库存" width="100" align="right">
            <template #default="{ row }">
              <span class="es-num stk-qty" :class="qtyTone(asRow(row))">
                {{ qty(asRow(row).quantity, 3) }}
              </span>
            </template>
          </el-table-column>
          <!-- 同屏乘积字段：库存金额（totalAmount），故按 BR-STK-02 展示 4 位 -->
          <el-table-column
            v-if="showP2 && showCostCols"
            label="均价（加权成本，4 位小数）"
            width="130"
            align="right"
          >
            <template #default="{ row }">
              <span class="es-num">{{ cost(asRow(row).avgCost) }}</span>
            </template>
          </el-table-column>
          <el-table-column v-if="showP2 && showCostCols" width="104" align="right">
            <template #header>
              <el-tooltip content="账面库存 × 加权平均成本" placement="top">
                <span>库存金额</span>
              </el-tooltip>
            </template>
            <template #default="{ row }">
              <span class="es-num">{{ money(asRow(row).totalAmount) }}</span>
            </template>
          </el-table-column>
          <el-table-column label="状态" width="100" align="center">
            <template #default="{ row }">
              <el-tag :type="flagTone(asRow(row).alertFlag)" effect="light" disable-transitions>
                {{ flagLabel(asRow(row).alertFlag) }}
              </el-tag>
            </template>
          </el-table-column>
          <el-table-column label="操作" width="132" fixed="right">
            <template #default="{ row }">
              <div class="stk-ops">
                <el-button link type="primary" @click="openTransactions(asRow(row))">查看流水</el-button>
                <template v-if="canUpdateProduct">
                  <span class="stk-divider" />
                  <el-button link type="primary" @click="openThreshold(asRow(row))">调整阈值</el-button>
                </template>
              </div>
            </template>
          </el-table-column>
          <template #empty>
            <div class="stk-empty">
              <el-icon :size="36"><Box /></el-icon>
              <p class="stk-empty__title">库存为空</p>
              <p class="stk-empty__sub">入库后这里会实时显示每个商品的账面库存</p>
            </div>
          </template>
        </el-table>
        <div class="stk-pager">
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

    <!-- 商品流水抽屉（#53）：切筛选走重新请求，不做本地过滤 -->
    <el-drawer v-model="txVisible" :title="`${txProduct?.productName || ''} · 库存流水`" :size="isMobile ? '100%' : '720px'">
      <div class="tx-panel">
        <el-radio-group v-model="txBizType" class="tx-panel__filter" @change="loadTransactions">
          <el-radio-button value="">全部</el-radio-button>
          <el-radio-button value="INBOUND">采购入库</el-radio-button>
          <el-radio-button value="OUTBOUND">销售出库</el-radio-button>
          <el-radio-button value="STOCKTAKE_PROFIT,STOCKTAKE_LOSS">盘点调整</el-radio-button>
          <el-radio-button value="REVERSE">单据冲销</el-radio-button>
        </el-radio-group>
        <el-table v-loading="txLoading" :data="txRows" size="small" class="tx-panel__table">
          <el-table-column label="时间" width="150">
            <template #default="{ row }"><span class="stk-dim">{{ asTx(row).createTime }}</span></template>
          </el-table-column>
          <el-table-column label="类型" width="100">
            <template #default="{ row }">
              <el-tag
                :type="bizTone(asTx(row).bizType)"
                :class="asTx(row).bizType.startsWith('STOCKTAKE') ? 'stk-tag--purple' : ''"
                effect="light"
                disable-transitions
              >
                {{ bizLabel(asTx(row).bizType) }}
              </el-tag>
            </template>
          </el-table-column>
          <el-table-column label="变动数量" width="96" align="right">
            <template #default="{ row }">
              <span class="es-num" :class="numTone(asTx(row).quantity)">{{ signedQty(asTx(row).quantity) }}</span>
            </template>
          </el-table-column>
          <!-- 同屏乘积字段：变动金额（amount），故按 BR-STK-03 展示 4 位 -->
          <el-table-column label="单位成本" width="130" align="right">
            <template #default="{ row }"><span class="es-num">{{ cost(asTx(row).unitCost) }}</span></template>
          </el-table-column>
          <el-table-column label="变动金额" width="100" align="right">
            <template #default="{ row }"><span class="es-num">{{ money(asTx(row).amount) }}</span></template>
          </el-table-column>
          <el-table-column label="操作人" width="90">
            <template #default="{ row }">{{ asTx(row).createByName || '—' }}</template>
          </el-table-column>
          <template #empty><div class="stk-empty__sub">暂无流水记录</div></template>
        </el-table>
      </div>
    </el-drawer>

    <!-- 调整阈值（#13 回填 + #15 全量 PUT） -->
    <el-dialog
      v-model="thresholdVisible"
      :title="`设置「${thresholdRow?.productName || ''}」的预警阈值`"
      :width="isMobile ? '92%' : '480px'"
      align-center
      :close-on-click-modal="false"
      @closed="resetThreshold"
    >
      <p class="th-tip">
        当前账面库存 <b class="es-num">{{ qty(thresholdRow?.quantity, 3) }}</b>
        {{ thresholdRow?.unit || '件' }}。当库存 ≤ 阈值时，该商品会出现在库存预警列表中。
      </p>
      <el-form label-position="top" @submit.prevent>
        <el-form-item label="库存下限" required>
          <el-input-number v-model="thresholdForm.minStock" :min="0" :precision="3" class="th-field" />
        </el-form-item>
        <el-form-item label="库存上限（选填，0 表示不预警）">
          <el-input-number v-model="thresholdForm.maxStock" :min="0" :precision="3" class="th-field" />
        </el-form-item>
      </el-form>
      <template #footer>
        <el-button @click="thresholdVisible = false">取消</el-button>
        <el-button type="primary" :loading="thresholdSaving" @click="saveThreshold">保存</el-button>
      </template>
    </el-dialog>
  </div>
</template>

<script setup lang="ts">
import { computed, onBeforeUnmount, onMounted, reactive, ref } from 'vue'
import { Box } from '@element-plus/icons-vue'
import KpiCards from '@/components/KpiCards.vue'
import type { KpiCard } from '@/components/kpi'
import { fetchStocks, fetchTransactions } from '@/api/inventory'
import { fetchDashboardSummary } from '@/api/dashboard'
import { fetchCategoryOptions } from '@/api/category'
import { fetchProductDetail, updateProduct } from '@/api/product'
import type {
  AlertFlag,
  DashboardSummaryVO,
  ProductDTO,
  StockVO,
  TransactionVO,
} from '@/api/types'
import { useUserStore } from '@/stores/user'
import { cost, money, moneyCn, qty } from '@/utils/format'

const userStore = useUserStore()
const canUpdateProduct = computed(() => userStore.hasPerm('product:update'))

/* ---------------- 响应式列（与 P07/P09 同一套断点口径） ---------------- */
const viewportWidth = ref(window.innerWidth)
const showP1 = computed(() => viewportWidth.value >= 1280)
const showP2 = computed(() => viewportWidth.value >= 1440)
const isMobile = computed(() => viewportWidth.value < 768)
function syncViewport(): void {
  viewportWidth.value = window.innerWidth
}

function asRow(row: unknown): StockVO {
  return row as StockVO
}
function asTx(row: unknown): TransactionVO {
  return row as TransactionVO
}

/* ---------------- 筛选 + 列表 ---------------- */
const query = reactive({ keyword: '', categoryId: '', alertOnly: '' })
const page = reactive({ pageNum: 1, pageSize: 10 })
const rows = ref<StockVO[]>([])
const total = ref(0)
const listLoading = ref(false)
const listError = ref(false)
const listLoaded = ref(false)

async function loadRows(): Promise<void> {
  listLoading.value = true
  listError.value = false
  try {
    const res = await fetchStocks({
      pageNum: page.pageNum,
      pageSize: page.pageSize,
      keyword: query.keyword.trim() || undefined,
      categoryId: query.categoryId || undefined,
      alertOnly: query.alertOnly === 'true' ? true : undefined,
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
  query.categoryId = ''
  query.alertOnly = ''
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

/* ---------------- 分类下拉 + KPI（数值一律来自接口） ---------------- */
const categoryOptions = ref<Array<{ id: string; categoryName: string }>>([])
const categoryLoading = ref(false)
async function loadCategories(): Promise<void> {
  categoryLoading.value = true
  try {
    categoryOptions.value = await fetchCategoryOptions()
  } catch {
    categoryOptions.value = []
  } finally {
    categoryLoading.value = false
  }
}

const summary = ref<DashboardSummaryVO | null>(null)
const lowCount = computed(() => rows.value.filter((r) => r.alertFlag === 'LOW').length)
/** D45：avgCost / totalAmount 为 null（SALES）时整列不渲染，绝不用 0 / 破折号占位 */
const showCostCols = computed(() => rows.value.some((r) => r.avgCost !== null && r.totalAmount !== null))
const pageQty = computed(() => rows.value.reduce((s, r) => s + r.quantity, 0))

const kpiCards = computed<KpiCard[]>(() => {
  const cards: KpiCard[] = [
    { label: '商品种类', value: String(total.value), sub: '当前筛选结果', tone: 'blue', icon: 'box' },
    { label: '本页库存总量', value: qty(pageQty.value, 3), sub: '本页合计 · 单位随商品', tone: 'purple', icon: 'tickets' },
    { label: '待处理预警', value: String(summary.value?.alertPendingCount ?? 0), sub: '工作台汇总下发', tone: 'orange', icon: 'warning' },
  ]
  // D45：SALES 拿到的是 null → 整张卡不渲染，不能出现「¥0.00」或破折号
  if (summary.value && summary.value.stockTotalAmount !== null) {
    cards.unshift({
      label: '库存总值（成本口径）',
      value: moneyCn(summary.value.stockTotalAmount),
      sub: '#5 后端汇总，前端不计算',
      tone: 'green',
      icon: 'coin',
    })
  }
  return cards.slice(0, 4)
})

/* ---------------- 展示口径 ---------------- */
function flagLabel(flag: AlertFlag): string {
  if (flag === 'LOW') return '库存不足'
  if (flag === 'HIGH') return '积压'
  return '正常'
}
function flagTone(flag: AlertFlag): 'primary' | 'danger' | 'warning' {
  // 用户偏好：蓝 / 橙 / 红区分正常 / 积压 / 库存不足
  if (flag === 'LOW') return 'danger'
  if (flag === 'HIGH') return 'warning'
  return 'primary'
}
function qtyTone(row: StockVO): string {
  if (row.alertFlag === 'LOW') return 'stk-qty--low'
  if (row.alertFlag === 'HIGH') return 'stk-qty--high'
  return ''
}
function rowClass({ row }: { row: unknown }): string {
  const f = asRow(row).alertFlag
  return f === 'LOW' ? 'stk-row--low' : f === 'HIGH' ? 'stk-row--high' : ''
}
const BIZ_LABEL: Record<string, string> = {
  INBOUND: '采购入库',
  OUTBOUND: '销售出库',
  STOCKTAKE_PROFIT: '盘盈',
  STOCKTAKE_LOSS: '盘亏',
  REVERSE: '单据冲销',
}
function bizLabel(type: string): string {
  return BIZ_LABEL[type] || type
}
function bizTone(type: string): 'success' | 'primary' | 'danger' | 'info' {
  if (type === 'INBOUND') return 'success'
  if (type === 'OUTBOUND') return 'primary'
  if (type === 'REVERSE') return 'danger'
  // 盘点调整用 CSS class 上紫色（el-tag 的内置 type 没有 purple）
  return 'info'
}
function numTone(n: number): string {
  if (n > 0) return 'stk-num--plus'
  if (n < 0) return 'stk-num--minus'
  return ''
}
/** U+2212 真减号（不是 ASCII 连字符），与全站负数口径一致 */
function signedQty(n: number): string {
  return n < 0 ? `−${qty(Math.abs(n), 3)}` : `+${qty(n, 3)}`
}

/* ---------------- 商品流水抽屉（#53） ---------------- */
const txVisible = ref(false)
const txProduct = ref<StockVO | null>(null)
const txBizType = ref('')
const txRows = ref<TransactionVO[]>([])
const txLoading = ref(false)
async function loadTransactions(): Promise<void> {
  if (!txProduct.value) return
  txLoading.value = true
  try {
    const res = await fetchTransactions({
      pageNum: 1,
      pageSize: 100,
      productId: txProduct.value.productId,
      bizType: txBizType.value || undefined,
    })
    txRows.value = res.records
  } catch {
    txRows.value = []
  } finally {
    txLoading.value = false
  }
}
function openTransactions(row: StockVO): void {
  txProduct.value = row
  txBizType.value = ''
  txVisible.value = true
  void loadTransactions()
}

/* ---------------- 调整阈值：#13 全量回填 → #15 PUT ---------------- */
const thresholdVisible = ref(false)
const thresholdRow = ref<StockVO | null>(null)
const thresholdForm = reactive({ minStock: 0, maxStock: 0 })
const detail = ref<ProductDTO | null>(null)
const thresholdSaving = ref(false)

async function openThreshold(row: StockVO): Promise<void> {
  thresholdRow.value = row
  thresholdForm.minStock = row.minStock
  thresholdForm.maxStock = row.maxStock ?? 0
  try {
    const vo = await fetchProductDetail(row.productId)
    // #15 是整份覆盖：VO 的所有字段都要回填，别把条码 / 图片 / 售价洗掉（D53）
    detail.value = {
      productCode: vo.productCode,
      productName: vo.productName,
      categoryId: vo.categoryId,
      spec: vo.spec,
      // DTO 的 unit 必填非空；VO 允许 null 时才兜空串（其余字段一律原样回填）
      unit: vo.unit || '',
      barcode: vo.barcode,
      imageUrl: vo.imageUrl,
      purchasePrice: vo.purchasePrice as number,
      salePrice: vo.salePrice,
      minStock: thresholdForm.minStock,
      maxStock: thresholdForm.maxStock || null,
      status: vo.status,
      remark: vo.remark,
    }
    thresholdVisible.value = true
  } catch {
    // 404 / 403 已由 request.ts 弹出
  }
}
function resetThreshold(): void {
  thresholdRow.value = null
  detail.value = null
  thresholdForm.minStock = 0
  thresholdForm.maxStock = 0
}
async function saveThreshold(): Promise<void> {
  if (!detail.value || !thresholdRow.value) return
  if (thresholdForm.maxStock > 0 && thresholdForm.maxStock <= thresholdForm.minStock) {
    ElMessage.warning('库存上限必须大于下限')
    return
  }
  thresholdSaving.value = true
  try {
    await updateProduct(thresholdRow.value.productId, {
      ...detail.value,
      minStock: thresholdForm.minStock,
      maxStock: thresholdForm.maxStock > 0 ? thresholdForm.maxStock : null,
    })
    ElMessage.success('预警阈值已保存')
    thresholdVisible.value = false
    await loadRows()
  } catch {
    // 400 / 409 由 request.ts 原样弹出
  } finally {
    thresholdSaving.value = false
  }
}

onMounted(() => {
  window.addEventListener('resize', syncViewport)
  void loadRows()
  void loadCategories()
  void fetchDashboardSummary()
    .then((vo) => {
      summary.value = vo
    })
    .catch(() => {
      summary.value = null
    })
})
onBeforeUnmount(() => window.removeEventListener('resize', syncViewport))
</script>

<style scoped>
.stk-page {
  min-width: 0;
}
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
.stk-filter {
  margin-bottom: var(--es-space-4);
}
.stk-filter__actions {
  display: flex;
  gap: var(--es-space-2);
  justify-content: flex-end;
  margin-top: var(--es-space-3);
}
.stk-table__head {
  display: flex;
  flex-wrap: wrap;
  gap: var(--es-space-2);
  align-items: baseline;
  justify-content: space-between;
  margin-bottom: var(--es-space-3);
}
.stk-table__title {
  font-size: 16px;
  line-height: 24px;
  font-weight: 600;
  color: var(--es-gray-700);
}
.stk-table__hint {
  font-size: 12px;
  color: var(--es-gray-400);
}
.stk-mono {
  font-family: var(--es-font-num);
  color: var(--es-gray-500);
}
.stk-name {
  font-weight: 600;
  color: var(--es-gray-700);
}
.stk-spec,
.stk-dim {
  color: var(--es-gray-400);
}
.stk-qty {
  font-weight: 600;
  color: var(--es-gray-900);
}
.stk-qty--low {
  color: var(--es-danger-text);
}
.stk-qty--high {
  color: var(--es-warning-text);
}
.stk-num--plus {
  font-weight: 600;
  color: var(--es-success-text);
}
.stk-num--minus {
  font-weight: 600;
  color: var(--es-danger-text);
}
.stk-tag--purple {
  color: var(--es-accent-purple-text);
  background: var(--es-accent-purple-bg);
  border-color: var(--es-accent-purple-bg);
}
.stk-ops {
  display: inline-flex;
  gap: var(--es-space-2);
  align-items: center;
  white-space: nowrap;
}
.stk-divider {
  width: 1px;
  height: 12px;
  background: var(--es-gray-200);
}
.stk-pager {
  display: flex;
  justify-content: flex-end;
  margin-top: var(--es-space-3);
}
.stk-error {
  padding: var(--es-space-8) 0;
  text-align: center;
  color: var(--es-gray-400);
}
.stk-empty {
  padding: var(--es-space-8) 0;
  text-align: center;
  color: var(--es-gray-300);
}
.stk-empty__title {
  margin: var(--es-space-2) 0 0;
  font-size: 14px;
  font-weight: 600;
  color: var(--es-gray-500);
}
.stk-empty__sub {
  margin: var(--es-space-1) 0 0;
  font-size: 12px;
  color: var(--es-gray-400);
}
/* 左侧 3px 竖条用伪元素，不用 border-left（不撑开列宽、不引起折行） */
:deep(.stk-row--low td:first-child::before),
:deep(.stk-row--high td:first-child::before) {
  position: absolute;
  top: 0;
  left: 0;
  width: 3px;
  height: 100%;
  content: '';
}
:deep(.stk-row--low td:first-child::before) {
  background: var(--es-danger);
}
:deep(.stk-row--high td:first-child::before) {
  background: var(--es-warning);
}
.tx-panel__filter {
  margin-bottom: var(--es-space-3);
}
.tx-panel__table {
  width: 100%;
}
.th-tip {
  padding: var(--es-space-3);
  margin-bottom: var(--es-space-4);
  font-size: 13px;
  line-height: 20px;
  color: var(--es-gray-500);
  background: var(--es-gray-25);
  border-radius: var(--es-radius-md);
}
.th-field {
  width: 100%;
}
</style>
