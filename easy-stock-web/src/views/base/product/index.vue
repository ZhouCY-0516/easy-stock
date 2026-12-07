<!--
  views/base/product/index.vue —— P03 商品管理 `/base/product`
  ---------------------------------------------------------------------------
  ① 接口：#11 分页 / #13 详情 / #14 新增 / #15 修改 / #16 删除，分类下拉走 #7。
  ② 结构：页头 → KPI 概览 4 卡 → 搜索（关键字 / 分类 / 状态）→ 表格 → 新增/编辑弹窗 → 删除确认。
  ③ 【D46】删除被 409 拦（「该商品已产生单据明细，不能删除；如不再销售请改为「停售」」）
     时**原样弹后端文案**，前端不预判、不拼句子；确认弹窗里额外给一句「可改为停售」的引导。
  ④ 【D47】id 一律 string；分类下拉的 value 也是 string。
  ⑤ 权限：`product:create` / `product:update` / `product:delete` 三个按钮码分别控制新增/编辑/删除，
     页面本身由路由 meta.roles + `product:list` 守。
  ⑥ 【精度】价格 2 位、库存与上下限 3 位（qty(x,3)），不做整数化。
  ⑦ 【D53】条码 / 图片地址是 VO 与 DTO 共有字段：表单回填现值、提交一并带上，
     否则「填了就丢」。图片只收 URL 字符串，不做上传控件。
  ⑧ 【D54】进价对 SALES 下发 null：进货价列与表单项按角色 + 空值双条件隐藏。
  ⑨ 【KPI】预警商品数取 #11 `alertOnly=true` 的 total（契约 `$ref: AlertOnly`），不拉全量本地计数。
-->
<template>
  <div class="prod-page">
    <header class="prod-page__head">
      <h1 class="prod-page__title">商品管理</h1>
      <p class="prod-page__sub">
        商品档案与库存预警阈值；停售商品不可开单，库存与均价在实时库存页维护
        <el-button v-if="statsError" link type="primary" class="prod-page__retry" @click="loadStats">
          概览加载失败，点击重试
        </el-button>
      </p>
    </header>

    <!-- KPI 概览 -->
    <div class="prod-page__kpis">
      <template v-if="statsLoading && !stats">
        <div v-for="n in 4" :key="`kpi-${n}`" class="es-card kpi">
          <el-skeleton animated>
            <template #template>
              <el-skeleton-item variant="text" style="width: 45%" />
              <el-skeleton-item variant="h1" style="width: 60%; margin-top: 12px" />
            </template>
          </el-skeleton>
        </div>
      </template>

      <div v-for="card in kpiCards" :key="card.key" class="es-card kpi" :class="`kpi--${card.tone}`">
        <span class="kpi__icon">
          <el-icon :size="20"><component :is="card.icon" /></el-icon>
        </span>
        <div class="kpi__body">
          <p class="kpi__label">{{ card.label }}</p>
          <p class="kpi__value es-num">{{ card.value }}</p>
          <p class="kpi__hint">{{ card.hint }}</p>
        </div>
      </div>
    </div>

    <!-- 搜索 -->
    <section class="es-card prod-filter">
      <el-row :gutter="16">
        <el-col :xs="24" :sm="12" :md="8">
          <el-input
            v-model="query.keyword"
            placeholder="搜索商品编码或名称"
            maxlength="100"
            clearable
            @keyup.enter="search"
          />
        </el-col>
        <el-col :xs="24" :sm="12" :md="8">
          <el-select v-model="query.categoryId" placeholder="全部分类" clearable :disabled="!categoryOptions.length">
            <el-option v-for="c in categoryOptions" :key="c.id" :label="c.categoryName" :value="c.id" />
          </el-select>
        </el-col>
        <el-col :xs="24" :sm="12" :md="8">
          <el-select v-model="query.status" placeholder="全部状态" clearable>
            <el-option label="在售" value="1" />
            <el-option label="停售" value="0" />
          </el-select>
        </el-col>
      </el-row>
      <div class="prod-filter__actions">
        <el-button type="primary" :loading="listLoading" @click="search">搜索</el-button>
        <el-button @click="resetQuery">重置</el-button>
      </div>
    </section>

    <!-- 表格 -->
    <section class="es-card prod-table">
      <div class="prod-table__head">
        <h2 class="es-card__title">商品列表</h2>
        <el-button v-if="canCreate" type="primary" @click="openCreate">＋ 新增商品</el-button>
      </div>

      <el-skeleton v-if="!listLoaded && listLoading && !listError" animated :rows="5" />

      <div v-else-if="listError" class="prod-error">
        <el-icon :size="32" class="prod-error__icon"><WarningFilled /></el-icon>
        <p class="prod-error__text">加载失败，请检查网络后重试</p>
        <el-button @click="loadList">重试</el-button>
      </div>

      <template v-else>
        <el-table v-loading="listLoading" :data="rows" row-key="id">
          <el-table-column prop="productCode" label="编码" width="130" show-overflow-tooltip />
          <el-table-column prop="productName" label="名称" min-width="180" show-overflow-tooltip />

          <el-table-column v-if="showP1" label="规格" width="150" show-overflow-tooltip>
            <template #default="{ row }">
              <span class="prod-table__dim">{{ asProduct(row).spec || '—' }}</span>
            </template>
          </el-table-column>

          <el-table-column v-if="showP1" label="单位" width="80">
            <template #default="{ row }">
              <span class="prod-table__dim">{{ asProduct(row).unit || '—' }}</span>
            </template>
          </el-table-column>

          <el-table-column label="分类" width="120" show-overflow-tooltip>
            <template #default="{ row }">{{ asProduct(row).categoryName || '未分类' }}</template>
          </el-table-column>

          <el-table-column label="库存" width="120" align="right">
            <template #default="{ row }">
              <span class="es-num prod-table__qty">{{ stockText(asProduct(row).quantity) }}</span>
            </template>
          </el-table-column>

          <el-table-column label="预警" width="110" align="center">
            <template #default="{ row }">
              <span class="alert-tag" :class="alertTone(asProduct(row).alertFlag)">
                {{ alertLabel(asProduct(row).alertFlag) }}
              </span>
            </template>
          </el-table-column>

          <el-table-column v-if="showP1 && showPurchasePrice" label="进货价" width="110" align="right">
            <template #default="{ row }">
              <span class="es-num">{{ money(asProduct(row).purchasePrice) }}</span>
            </template>
          </el-table-column>

          <el-table-column v-if="showP1" label="销售价" width="110" align="right">
            <template #default="{ row }">
              <span class="es-num">{{ money(asProduct(row).salePrice) }}</span>
            </template>
          </el-table-column>

          <el-table-column label="状态" width="100" align="center">
            <template #default="{ row }">
              <span
                class="status-tag"
                :class="asProduct(row).status === 1 ? 'status-tag--on' : 'status-tag--off'"
              >
                <span class="status-tag__dot" />
                {{ asProduct(row).status === 1 ? '在售' : '停售' }}
              </span>
            </template>
          </el-table-column>

          <el-table-column v-if="showP2" label="创建时间" width="180">
            <template #default="{ row }">
              <span class="prod-table__dim prod-table__time">{{ asProduct(row).createTime || '—' }}</span>
            </template>
          </el-table-column>

          <el-table-column
            v-if="canUpdate || canDelete"
            label="操作"
            width="220"
            fixed="right"
          >
            <template #default="{ row }">
              <div class="prod-table__ops">
                <el-button v-if="canUpdate" link type="primary" @click="openEdit(asProduct(row))">
                  编辑
                </el-button>
                <span v-if="canUpdate" class="prod-table__divider" />
                <el-button v-if="canUpdate" link type="primary" @click="askToggle(asProduct(row))">
                  {{ asProduct(row).status === 1 ? '停售' : '恢复在售' }}
                </el-button>
                <span v-if="canDelete" class="prod-table__divider" />
                <el-button v-if="canDelete" link type="danger" @click="askDelete(asProduct(row))">
                  删除
                </el-button>
              </div>
            </template>
          </el-table-column>

          <template #empty>
            <div class="prod-table__empty">
              <p class="prod-table__empty-title">还没有商品</p>
              <p class="prod-table__empty-sub">点右上角「＋ 新增商品」录入第一个商品，库存行会自动创建</p>
            </div>
          </template>
        </el-table>

        <div class="prod-table__pager">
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

    <!-- 新增 / 编辑 -->
    <el-dialog
      v-model="formVisible"
      :title="formTitle"
      width="720px"
      align-center
      :close-on-click-modal="false"
      @closed="resetFormState"
    >
      <el-form ref="formRef" :model="form" :rules="rules" label-position="top" @submit.prevent>
        <el-row :gutter="16">
          <el-col :xs="24" :sm="12">
            <el-form-item label="商品编码" prop="productCode">
              <el-input v-model="form.productCode" placeholder="如 P2025001，全站唯一" maxlength="50" />
            </el-form-item>
          </el-col>
          <el-col :xs="24" :sm="12">
            <el-form-item label="商品名称" prop="productName">
              <el-input v-model="form.productName" placeholder="如 A4 复印纸 70g" maxlength="200" />
            </el-form-item>
          </el-col>
          <el-col :xs="24" :sm="12">
            <el-form-item label="所属分类" prop="categoryId">
              <el-select v-model="form.categoryId" placeholder="请选择分类" :disabled="!categoryOptions.length">
                <el-option v-for="c in categoryOptions" :key="c.id" :label="c.categoryName" :value="c.id" />
              </el-select>
            </el-form-item>
          </el-col>
          <el-col :xs="24" :sm="12">
            <el-form-item label="计量单位" prop="unit">
              <el-input v-model="form.unit" placeholder="个 / 箱 / kg" maxlength="20" />
            </el-form-item>
          </el-col>
          <el-col :xs="24" :sm="12">
            <el-form-item label="规格型号" prop="spec">
              <el-input v-model="form.spec" placeholder="选填，如 A4/70g/500张" maxlength="100" />
            </el-form-item>
          </el-col>
          <el-col :xs="24" :sm="12">
            <el-form-item label="状态" prop="status">
              <el-radio-group v-model="form.status">
                <el-radio :value="1">在售</el-radio>
                <el-radio :value="0">停售</el-radio>
              </el-radio-group>
            </el-form-item>
          </el-col>
          <el-col :xs="24" :sm="12">
            <el-form-item label="商品条码" prop="barcode">
              <el-input v-model="form.barcode" placeholder="选填，扫码枪可读" maxlength="50" />
            </el-form-item>
          </el-col>
          <el-col :xs="24" :sm="12">
            <el-form-item label="图片地址" prop="imageUrl">
              <el-input v-model="form.imageUrl" placeholder="选填，填写图片 URL" maxlength="255" />
            </el-form-item>
          </el-col>
          <el-col v-if="showPurchasePrice" :xs="24" :sm="8">
            <el-form-item label="参考进货价（元）" prop="purchasePrice">
              <el-input-number
                v-model="form.purchasePrice"
                :min="0"
                :precision="2"
                :step="1"
                controls-position="right"
                class="prod-form__num"
              />
            </el-form-item>
          </el-col>
          <el-col :xs="24" :sm="8">
            <el-form-item label="参考销售价（元）" prop="salePrice">
              <el-input-number
                v-model="form.salePrice"
                :min="0"
                :precision="2"
                :step="1"
                controls-position="right"
                class="prod-form__num"
              />
            </el-form-item>
          </el-col>
          <el-col :xs="24" :sm="8">
            <el-form-item label="安全库存下限" prop="minStock">
              <el-input-number
                v-model="form.minStock"
                :min="0"
                :precision="3"
                :step="1"
                controls-position="right"
                class="prod-form__num"
              />
            </el-form-item>
          </el-col>
          <el-col :xs="24" :sm="8">
            <el-form-item label="安全库存上限" prop="maxStock">
              <el-input-number
                v-model="form.maxStock"
                :min="0"
                :precision="3"
                :step="1"
                controls-position="right"
                class="prod-form__num"
              />
              <p class="prod-form__hint">填 0 表示不做上限（积压）预警</p>
            </el-form-item>
          </el-col>
          <el-col :xs="24" :sm="16">
            <el-form-item label="备注" prop="remark">
              <el-input v-model="form.remark" placeholder="选填" maxlength="255" />
            </el-form-item>
          </el-col>
        </el-row>
      </el-form>
      <template #footer>
        <el-button @click="formVisible = false">取消</el-button>
        <el-button type="primary" :loading="submitting" @click="submitForm">
          {{ submitting ? '保存中…' : '保存' }}
        </el-button>
      </template>
    </el-dialog>

    <!-- 确认弹窗（删除 / 停售 / 恢复在售共用） -->
    <el-dialog v-model="confirmVisible" :title="confirm.title" width="480px" align-center>
      <div class="confirm">
        <span class="confirm__icon" :class="confirm.danger ? 'confirm__icon--danger' : 'confirm__icon--warn'">
          <el-icon :size="20"><WarningFilled /></el-icon>
        </span>
        <div>
          <p class="confirm__text">{{ confirm.text }}</p>
          <p class="confirm__note">{{ confirm.note }}</p>
        </div>
      </div>
      <template #footer>
        <el-button @click="confirmVisible = false">取消</el-button>
        <el-button
          :type="confirm.danger ? 'danger' : 'primary'"
          :loading="confirming"
          @click="runConfirm"
        >
          {{ confirm.okText }}
        </el-button>
      </template>
    </el-dialog>
  </div>
</template>

<script setup lang="ts">
import { computed, onBeforeUnmount, onMounted, reactive, ref } from 'vue'
import type { FormInstance, FormRules } from 'element-plus'
import { vLoading } from 'element-plus/es/components/loading/index'
import 'element-plus/es/components/loading/style/css'
import {
  createProduct,
  deleteProduct,
  fetchProductPage,
  updateProduct,
} from '@/api/product'
import { fetchCategoryOptions } from '@/api/category'
import type { AlertFlag, CategoryOptionVO, ProductDTO, ProductVO } from '@/api/types'
import { useUserStore } from '@/stores/user'
import { money, qty } from '@/utils/format'

const userStore = useUserStore()
const canCreate = computed(() => userStore.hasPerm('product:create'))
const canUpdate = computed(() => userStore.hasPerm('product:update'))
const canDelete = computed(() => userStore.hasPerm('product:delete'))

/**
 * 【D54】进价是商业敏感数据：后端对 SALES 把 `purchasePrice` 下发成 null。
 * 列 / 表单项的显隐取「当前角色是否可能拿到进价」，单元格再按值兜底一次
 * —— 万一后端对别的角色也裁剪了，界面不会把 null 渲染成 0.00。
 *
 * ⚠ 政策源是 D54，**权威判断在后端**（后端对 SALES 下发 null）。
 * 前端按角色隐藏只是为了避免「请求回来才闪一下」，不是第二套策略源：
 * 将来哪个角色能看见进价，只改后端一处即可，这里不要另立规则。
 */
const showPurchasePrice = computed(() => userStore.roleCode !== 'SALES')

/** el-table 的 row 是 DefaultRow，统一在这里收口成 ProductVO（模板里不写 as） */
function asProduct(row: unknown): ProductVO {
  return row as ProductVO
}

/** 库存/阈值展示：3 位小数（decimal(12,3)），不做整数化 */
function stockText(v: number | null): string {
  return qty(v, 3)
}

/** alertFlag 三色标签：LOW 缺口（红）/ HIGH 积压（橙）/ NORMAL 正常（灰） */
function alertTone(flag: AlertFlag): string {
  if (flag === 'LOW') return 'alert-tag--low'
  if (flag === 'HIGH') return 'alert-tag--high'
  return 'alert-tag--normal'
}

function alertLabel(flag: AlertFlag): string {
  if (flag === 'LOW') return '缺口'
  if (flag === 'HIGH') return '积压'
  return '正常'
}

/* ---------------- 响应式列 ---------------- */
const viewportWidth = ref(window.innerWidth)
const showP1 = computed(() => viewportWidth.value >= 1280)
const showP2 = computed(() => viewportWidth.value >= 1440)
function syncViewport(): void {
  viewportWidth.value = window.innerWidth
}

/* ---------------- 分类下拉 ---------------- */
const categoryOptions = ref<CategoryOptionVO[]>([])

async function loadCategoryOptions(): Promise<void> {
  try {
    categoryOptions.value = await fetchCategoryOptions()
  } catch {
    // 分类下拉只是筛选/表单的可选项，失败不阻塞列表（提示已由 request.ts 弹出）
    categoryOptions.value = []
  }
}

/* ---------------- 列表 ---------------- */
const query = reactive({ keyword: '', categoryId: '', status: '' })
const page = reactive({ pageNum: 1, pageSize: 20 })
const total = ref(0)
const rows = ref<ProductVO[]>([])
const listLoading = ref(false)
const listLoaded = ref(false)
const listError = ref(false)

async function loadList(): Promise<void> {
  listLoading.value = true
  listError.value = false
  try {
    const res = await fetchProductPage({
      pageNum: page.pageNum,
      pageSize: page.pageSize,
      keyword: query.keyword.trim() || undefined,
      categoryId: query.categoryId || undefined,
      status: query.status || undefined,
    })
    rows.value = res.records
    total.value = res.total
    listLoaded.value = true
  } catch {
    listError.value = true
    rows.value = []
    total.value = 0
  } finally {
    listLoading.value = false
  }
}

function search(): void {
  page.pageNum = 1
  void loadList()
}

function resetQuery(): void {
  query.keyword = ''
  query.categoryId = ''
  query.status = ''
  page.pageNum = 1
  void loadList()
}

function onSizeChange(size: number): void {
  page.pageSize = size
  page.pageNum = 1
  void loadList()
}

function onPageChange(num: number): void {
  page.pageNum = num
  void loadList()
}

/* ---------------- KPI ---------------- */
interface Stats {
  total: number
  onSale: number
  offSale: number
  /** 预警商品数（#11 带 alertOnly=true 的 total，服务端过滤） */
  alert: number
}

const stats = ref<Stats | null>(null)
const statsLoading = ref(false)
const statsError = ref(false)

interface KpiCard {
  key: string
  label: string
  value: string
  hint: string
  icon: string
  tone: 'blue' | 'green' | 'orange' | 'purple'
}

const kpiCards = computed<KpiCard[]>(() => {
  const s = stats.value
  if (!s) return []
  return [
    { key: 'total', label: '商品总数', value: String(s.total), hint: '含停售商品', icon: 'Goods', tone: 'blue' },
    { key: 'onSale', label: '在售', value: String(s.onSale), hint: '可正常开单', icon: 'CircleCheck', tone: 'green' },
    { key: 'offSale', label: '停售', value: String(s.offSale), hint: '停售不可开单', icon: 'SoldOut', tone: 'purple' },
    { key: 'alert', label: '预警商品', value: String(s.alert), hint: '低于下限或高于上限', icon: 'WarningFilled', tone: 'orange' },
  ]
})

/**
 * KPI 取值口径：四格全部来自 #11 的 `total`，四个轻量请求（pageSize=1 只为拿 total）
 *   商品总数      = 不带筛选
 *   在售 / 停售   = status=1 / status=0
 *   预警商品数    = alertOnly=true
 *     —— 依据 site-spec 525 行，openapi 转写时漏了这个参数，已裁定补入。
 *        不再「拉全量本地计数」，因此没有 pageSize 上限的问题。
 */
async function loadStats(): Promise<void> {
  statsLoading.value = true
  statsError.value = false
  try {
    const [all, onSale, offSale, alert] = await Promise.all([
      fetchProductPage({ pageNum: 1, pageSize: 1 }),
      fetchProductPage({ pageNum: 1, pageSize: 1, status: '1' }),
      fetchProductPage({ pageNum: 1, pageSize: 1, status: '0' }),
      fetchProductPage({ pageNum: 1, pageSize: 1, alertOnly: true }),
    ])
    stats.value = {
      total: all.total,
      onSale: onSale.total,
      offSale: offSale.total,
      alert: alert.total,
    }
  } catch {
    statsError.value = true
  } finally {
    statsLoading.value = false
  }
}

/* ---------------- 新增 / 编辑 ---------------- */
type FormMode = 'create' | 'edit'

interface ProductFormModel {
  productCode: string
  productName: string
  categoryId: string
  spec: string
  unit: string
  barcode: string
  imageUrl: string
  purchasePrice: number
  salePrice: number
  minStock: number
  maxStock: number
  status: 0 | 1
  remark: string
}

const EMPTY_FORM: ProductFormModel = {
  productCode: '',
  productName: '',
  categoryId: '',
  spec: '',
  unit: '',
  barcode: '',
  imageUrl: '',
  purchasePrice: 0,
  salePrice: 0,
  minStock: 0,
  maxStock: 0,
  status: 1,
  remark: '',
}

const formVisible = ref(false)
const formMode = ref<FormMode>('create')
const submitting = ref(false)
const formRef = ref<FormInstance>()
const editingRow = ref<ProductVO | null>(null)
const form = reactive<ProductFormModel>({ ...EMPTY_FORM })

const formTitle = computed(() => (formMode.value === 'create' ? '新增商品' : '编辑商品'))

const rules: FormRules = {
  productCode: [
    { required: true, message: '请输入商品编码', trigger: 'blur' },
    { max: 50, message: '商品编码不超过 50 个字符', trigger: 'blur' },
  ],
  productName: [
    { required: true, message: '请输入商品名称', trigger: 'blur' },
    { max: 200, message: '商品名称不超过 200 个字符', trigger: 'blur' },
  ],
  categoryId: [{ required: true, message: '请选择所属分类', trigger: 'change' }],
  unit: [{ required: true, message: '请输入计量单位', trigger: 'blur' }],
  purchasePrice: [{ required: true, message: '请输入参考进货价', trigger: 'change' }],
  salePrice: [{ required: true, message: '请输入参考销售价', trigger: 'change' }],
  minStock: [{ required: true, message: '请输入安全库存下限', trigger: 'change' }],
}

function openCreate(): void {
  formMode.value = 'create'
  editingRow.value = null
  Object.assign(form, EMPTY_FORM, { categoryId: categoryOptions.value[0]?.id ?? '' })
  formVisible.value = true
}

function openEdit(row: ProductVO): void {
  formMode.value = 'edit'
  editingRow.value = row
  Object.assign(form, {
    productCode: row.productCode,
    productName: row.productName,
    categoryId: row.categoryId,
    spec: row.spec ?? '',
    unit: row.unit ?? '',
    // D53：回填 VO 现值，否则「进编辑框直接保存」会把条码/图片洗成空
    barcode: row.barcode ?? '',
    imageUrl: row.imageUrl ?? '',
    // D54：SALES 拿到的是 null；表单只为有 product:update 的角色打开，
    // 这里按 0 兜底是为了不让 el-input-number 绑到 null 变成空值框
    purchasePrice: row.purchasePrice ?? 0,
    salePrice: row.salePrice,
    minStock: row.minStock,
    maxStock: row.maxStock ?? 0,
    status: row.status,
    remark: row.remark ?? '',
  })
  formVisible.value = true
}

function resetFormState(): void {
  Object.assign(form, EMPTY_FORM)
  editingRow.value = null
  formRef.value?.clearValidate()
}

/** 组装 DTO。D53：barcode / imageUrl 一并提交（VO 已有现值，空串按契约转 null） */
function toDTO(src: ProductFormModel): ProductDTO {
  return {
    productCode: src.productCode.trim(),
    productName: src.productName.trim(),
    categoryId: src.categoryId,
    spec: src.spec.trim() || null,
    unit: src.unit.trim(),
    barcode: src.barcode.trim() || null,
    imageUrl: src.imageUrl.trim() || null,
    purchasePrice: src.purchasePrice,
    salePrice: src.salePrice,
    minStock: src.minStock,
    maxStock: src.maxStock > 0 ? src.maxStock : null,
    status: src.status,
    remark: src.remark.trim() || null,
  }
}

async function submitForm(): Promise<void> {
  const el = formRef.value
  if (!el) return
  try {
    await el.validate()
  } catch {
    return
  }

  submitting.value = true
  try {
    if (formMode.value === 'create') {
      await createProduct(toDTO(form))
      ElMessage.success('商品已创建，库存行已同步生成')
    } else {
      const id = editingRow.value?.id
      if (!id) return
      await updateProduct(id, toDTO(form))
      ElMessage.success('商品已保存')
    }
    formVisible.value = false
    await Promise.all([loadList(), loadStats()])
  } catch {
    // 409（编码重复）/ 400 的文案由 request.ts 原样弹出（D46）
  } finally {
    submitting.value = false
  }
}

/* ---------------- 删除 / 启停 ---------------- */
interface ConfirmState {
  kind: 'delete' | 'toggle'
  title: string
  text: string
  note: string
  okText: string
  danger: boolean
  row: ProductVO | null
}

const confirmVisible = ref(false)
const confirming = ref(false)
const confirm = reactive<ConfirmState>({
  kind: 'delete',
  title: '',
  text: '',
  note: '',
  okText: '',
  danger: true,
  row: null,
})

function askDelete(row: ProductVO): void {
  confirm.kind = 'delete'
  confirm.row = row
  confirm.danger = true
  confirm.title = `删除商品「${row.productName}」？`
  confirm.text = `删除后该商品及其库存行将被移除，商品编码 ${row.productCode} 可被重新使用。`
  confirm.note = '已产生单据明细的商品会被系统拦截；如只是不再销售，请改用「停售」。'
  confirm.okText = '确认删除'
  confirmVisible.value = true
}

function askToggle(row: ProductVO): void {
  const stopping = row.status === 1
  confirm.kind = 'toggle'
  confirm.row = row
  confirm.danger = false
  confirm.title = `${stopping ? '停售' : '恢复在售'}「${row.productName}」？`
  confirm.text = stopping
    ? `停售后商品 ${row.productCode} 不可开单，已产生的单据与库存不受影响。`
    : `恢复在售后商品 ${row.productCode} 可以重新开单。`
  confirm.note = stopping ? '停售可随时恢复，不需要重建商品。' : '价格与库存阈值保持原样。'
  confirm.okText = stopping ? '确认停售' : '确认恢复'
  confirmVisible.value = true
}

async function runConfirm(): Promise<void> {
  const row = confirm.row
  if (!row) return
  confirming.value = true
  try {
    if (confirm.kind === 'delete') {
      await deleteProduct(row.id)
      ElMessage.success('商品已删除')
    } else {
      // 启停走 #15：契约没有独立的商品启停接口，用同一条 DTO 覆盖 status
      await updateProduct(row.id, {
        productCode: row.productCode,
        productName: row.productName,
        categoryId: row.categoryId,
        spec: row.spec,
        unit: row.unit ?? '',
        // D53：整份覆盖时必须把条码/图片带上，否则启停一次就把它们洗成空了
        barcode: row.barcode ?? null,
        imageUrl: row.imageUrl ?? null,
        // D54：@15 要求整份 DTO，进价必传。null 只可能出现在「进价被裁剪的角色」身上，
        // 而那种角色没有 product:update 权限、进不到这里，故兜底为 0 不会洗掉真实数据
        purchasePrice: row.purchasePrice ?? 0,
        salePrice: row.salePrice,
        minStock: row.minStock,
        maxStock: row.maxStock,
        status: row.status === 1 ? 0 : 1,
        remark: row.remark,
      })
      ElMessage.success(row.status === 1 ? '已停售' : '已恢复在售')
    }
    confirmVisible.value = false
    await Promise.all([loadList(), loadStats()])
  } catch {
    // 409 原文由 request.ts 弹出，弹窗保持打开
  } finally {
    confirming.value = false
  }
}

onMounted(() => {
  window.addEventListener('resize', syncViewport)
  void loadCategoryOptions()
  void loadStats()
  void loadList()
})

onBeforeUnmount(() => {
  window.removeEventListener('resize', syncViewport)
})
</script>

<style scoped>
.prod-page {
  max-width: 1440px;
}

.prod-page__head {
  margin-bottom: var(--es-space-4);
}

.prod-page__title {
  font-size: 20px;
  line-height: 28px;
  font-weight: 600;
  color: var(--es-gray-700);
}

.prod-page__sub {
  margin-top: var(--es-space-1);
  font-size: 13px;
  line-height: 20px;
  color: var(--es-gray-400);
}

.prod-page__retry {
  margin-left: var(--es-space-2);
  font-size: 13px;
}

.prod-page__kpis {
  display: grid;
  grid-template-columns: repeat(4, minmax(0, 1fr));
  gap: var(--es-space-4);
  margin-bottom: var(--es-space-4);
}

.kpi {
  display: flex;
  align-items: flex-start;
  gap: var(--es-space-4);
  min-height: 112px;
  padding: var(--es-space-5);
}

.kpi__icon {
  flex: none;
  display: inline-flex;
  align-items: center;
  justify-content: center;
  width: 40px;
  height: 40px;
  border-radius: 10px;
}

.kpi--blue .kpi__icon {
  background: var(--es-primary-bg);
  color: var(--es-primary);
}

.kpi--green .kpi__icon {
  background: var(--es-accent-green-bg);
  color: var(--es-accent-green);
}

.kpi--orange .kpi__icon {
  background: var(--es-accent-orange-bg);
  color: var(--es-accent-orange);
}

.kpi--purple .kpi__icon {
  background: var(--es-accent-purple-bg);
  color: var(--es-accent-purple);
}

.kpi__body {
  min-width: 0;
}

.kpi__label {
  font-size: 13px;
  line-height: 20px;
  color: var(--es-gray-400);
}

.kpi__value {
  margin-top: var(--es-space-3);
  font-size: 28px;
  line-height: 36px;
  font-weight: 600;
  color: var(--es-gray-900);
  text-align: left;
}

.kpi__hint {
  margin-top: var(--es-space-2);
  font-size: 12px;
  line-height: 18px;
  color: var(--es-gray-400);
}

.prod-filter {
  padding: var(--es-space-4) var(--es-card-pad) 0;
  margin-bottom: var(--es-space-4);
}

.prod-filter :deep(.el-col) {
  margin-bottom: var(--es-space-4);
}

.prod-filter__actions {
  display: flex;
  gap: var(--es-space-2);
  padding-bottom: var(--es-space-4);
}

.prod-table {
  padding: var(--es-space-4);
}

.prod-table__head {
  display: flex;
  align-items: center;
  justify-content: space-between;
  margin-bottom: var(--es-space-4);
}

.prod-table :deep(.el-table th.el-table__cell) {
  height: 44px;
  padding: 0 var(--es-space-4);
  font-size: 13px;
  font-weight: 500;
  color: var(--es-gray-500);
}

.prod-table :deep(.el-table td.el-table__cell) {
  padding: 12px var(--es-space-4);
}

.prod-table__dim {
  color: var(--es-gray-400);
}

.prod-table__time {
  font-size: 13px;
  font-variant-numeric: tabular-nums;
}

.prod-table__qty {
  color: var(--es-gray-700);
}

.prod-table__ops {
  display: flex;
  align-items: center;
  gap: var(--es-space-1);
}

.prod-table__divider {
  width: 1px;
  height: 12px;
  background: var(--es-gray-100);
  margin: 0 var(--es-space-1);
}

.prod-table__pager {
  display: flex;
  justify-content: flex-end;
  padding-top: var(--es-space-3);
}

.prod-table__empty {
  padding: var(--es-space-10) 0;
  text-align: center;
}

.prod-table__empty-title {
  font-size: 14px;
  font-weight: 600;
  color: var(--es-gray-600);
}

.prod-table__empty-sub {
  margin-top: var(--es-space-2);
  font-size: 13px;
  color: var(--es-gray-400);
}

/* 状态 / 预警标签样式已统一到 styles/index.scss §8（全局唯一真源），此处不再重复定义 */

.prod-form__num {
  width: 100%;
}

.prod-form__hint {
  margin-top: var(--es-space-1);
  font-size: 12px;
  color: var(--es-gray-400);
}

.confirm {
  display: flex;
  align-items: flex-start;
  gap: var(--es-space-3);
}

.confirm__icon {
  flex: none;
  display: inline-flex;
  align-items: center;
  justify-content: center;
  width: 40px;
  height: 40px;
  border-radius: var(--es-radius-pill);
}

.confirm__icon--warn {
  background: var(--es-info-bg);
  color: var(--es-info);
}

.confirm__icon--danger {
  background: var(--es-danger-bg);
  color: var(--es-danger);
}

.confirm__text {
  font-size: 14px;
  line-height: 22px;
  color: var(--es-gray-600);
}

.confirm__note {
  margin-top: var(--es-space-2);
  font-size: 13px;
  line-height: 20px;
  color: var(--es-gray-400);
}

.prod-error {
  display: flex;
  flex-direction: column;
  align-items: center;
  gap: var(--es-space-3);
  padding: var(--es-space-10) var(--es-space-6);
  text-align: center;
}

.prod-error__icon {
  color: var(--es-warning);
}

.prod-error__text {
  color: var(--es-gray-500);
}

@media (max-width: 1279px) {
  .prod-page__kpis {
    grid-template-columns: repeat(2, minmax(0, 1fr));
  }
}

@media (max-width: 767px) {
  .prod-page__kpis {
    grid-template-columns: repeat(2, minmax(0, 1fr));
    gap: var(--es-space-3);
  }

  .kpi {
    padding: var(--es-space-4);
    min-height: 96px;
  }

  .kpi__value {
    font-size: 22px;
    line-height: 30px;
  }
}

@media (max-width: 479px) {
  .prod-page__kpis {
    grid-template-columns: minmax(0, 1fr);
  }
}
</style>
