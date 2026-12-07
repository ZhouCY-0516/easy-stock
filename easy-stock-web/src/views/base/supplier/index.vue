<!--
  views/base/supplier/index.vue —— P05 供应商管理 `/base/supplier`
  ---------------------------------------------------------------------------
  ① 接口：#17 分页 / #20 新增 / #21 修改 / #22 删除（`/api/suppliers`，契约 §5.7）。
  ② 结构：页头 → 搜索（关键字 / 状态）→ 表格 → 新增/编辑弹窗 → 删除 / 启停确认。
  ③ 【D46】删除被 409 拦（「该供应商已存在采购入库单引用，不能删除；如不再合作请改为「停用」」）
     时**原样弹后端文案**；前端不预判引用关系，也不拼「不能删除」。
  ④ 启停没有独立接口 → 复用 #21 覆盖 status（契约如此，接口数守 69）。
  ⑤ 【D47】id 一律 string。
  ⑥ 权限：`supplier:edit` 控制新增/编辑/启停/删除；页面本身由路由 meta.roles 守（ADMIN / WAREHOUSE）。
-->
<template>
  <div class="sup-page">
    <header class="sup-page__head">
      <h1 class="sup-page__title">供应商管理</h1>
      <p class="sup-page__sub">采购入库单选供应商的唯一来源；停用后不再出现在下拉里</p>
    </header>

    <!-- 搜索 -->
    <section class="es-card sup-filter">
      <el-row :gutter="16">
        <el-col :xs="24" :sm="14" :md="10">
          <el-input
            v-model="query.keyword"
            placeholder="搜索名称 / 编码 / 联系人 / 电话"
            maxlength="100"
            clearable
            @keyup.enter="search"
          />
        </el-col>
        <el-col :xs="24" :sm="10" :md="7">
          <el-select v-model="query.status" placeholder="全部状态" clearable>
            <el-option label="启用" value="1" />
            <el-option label="停用" value="0" />
          </el-select>
        </el-col>
      </el-row>
      <div class="sup-filter__actions">
        <el-button type="primary" :loading="listLoading" @click="search">搜索</el-button>
        <el-button @click="resetQuery">重置</el-button>
      </div>
    </section>

    <!-- 表格 -->
    <section class="es-card sup-table">
      <div class="sup-table__head">
        <h2 class="es-card__title">供应商列表</h2>
        <el-button v-if="canEdit" type="primary" @click="openCreate">＋ 新增供应商</el-button>
      </div>

      <el-skeleton v-if="!listLoaded && listLoading && !listError" animated :rows="5" />

      <div v-else-if="listError" class="sup-error">
        <el-icon :size="32" class="sup-error__icon"><WarningFilled /></el-icon>
        <p class="sup-error__text">加载失败，请检查网络后重试</p>
        <el-button @click="loadList">重试</el-button>
      </div>

      <template v-else>
        <el-table v-loading="listLoading" :data="rows" row-key="id">
          <el-table-column prop="supplierCode" label="编码" width="140" show-overflow-tooltip />
          <el-table-column prop="supplierName" label="供应商名称" min-width="220" show-overflow-tooltip />

          <el-table-column v-if="showP1" label="联系人" width="110">
            <template #default="{ row }">
              <span class="sup-table__dim">{{ asSupplier(row).contact || '—' }}</span>
            </template>
          </el-table-column>

          <el-table-column v-if="showP1" label="联系电话" width="150">
            <template #default="{ row }">
              <span class="sup-table__dim sup-table__num">{{ asSupplier(row).phone || '—' }}</span>
            </template>
          </el-table-column>

          <el-table-column v-if="showP2" label="邮箱" min-width="200" show-overflow-tooltip>
            <template #default="{ row }">
              <span class="sup-table__dim">{{ asSupplier(row).email || '—' }}</span>
            </template>
          </el-table-column>

          <el-table-column v-if="showP2" label="地址" min-width="220" show-overflow-tooltip>
            <template #default="{ row }">
              <span class="sup-table__dim">{{ asSupplier(row).address || '—' }}</span>
            </template>
          </el-table-column>

          <el-table-column label="状态" width="100" align="center">
            <template #default="{ row }">
              <span
                class="status-tag"
                :class="asSupplier(row).status === 1 ? 'status-tag--on' : 'status-tag--off'"
              >
                <span class="status-tag__dot" />
                {{ asSupplier(row).status === 1 ? '启用' : '停用' }}
              </span>
            </template>
          </el-table-column>

          <el-table-column v-if="canEdit" label="操作" width="200" fixed="right">
            <template #default="{ row }">
              <div class="sup-table__ops">
                <el-button link type="primary" @click="openEdit(asSupplier(row))">编辑</el-button>
                <span class="sup-table__divider" />
                <el-button link type="primary" @click="askToggle(asSupplier(row))">
                  {{ asSupplier(row).status === 1 ? '停用' : '启用' }}
                </el-button>
                <span class="sup-table__divider" />
                <el-button link type="danger" @click="askDelete(asSupplier(row))">删除</el-button>
              </div>
            </template>
          </el-table-column>

          <template #empty>
            <div class="sup-table__empty">
              <p class="sup-table__empty-title">还没有供应商</p>
              <p class="sup-table__empty-sub">点右上角「＋ 新增供应商」录入第一条档案</p>
            </div>
          </template>
        </el-table>

        <div class="sup-table__pager">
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
      width="620px"
      align-center
      :close-on-click-modal="false"
      @closed="resetFormState"
    >
      <el-form ref="formRef" :model="form" :rules="rules" label-position="top" @submit.prevent>
        <el-row :gutter="16">
          <el-col :xs="24" :sm="12">
            <el-form-item label="供应商编码" prop="supplierCode">
              <el-input v-model="form.supplierCode" placeholder="如 S2025001，全站唯一" maxlength="50" />
            </el-form-item>
          </el-col>
          <el-col :xs="24" :sm="12">
            <el-form-item label="供应商名称" prop="supplierName">
              <el-input v-model="form.supplierName" placeholder="如 成都晨光纸业有限公司" maxlength="100" />
            </el-form-item>
          </el-col>
          <el-col :xs="24" :sm="12">
            <el-form-item label="联系人" prop="contact">
              <el-input v-model="form.contact" placeholder="选填" maxlength="50" />
            </el-form-item>
          </el-col>
          <el-col :xs="24" :sm="12">
            <el-form-item label="联系电话" prop="phone">
              <el-input v-model="form.phone" placeholder="选填" maxlength="20" />
            </el-form-item>
          </el-col>
          <el-col :xs="24" :sm="12">
            <el-form-item label="邮箱" prop="email">
              <el-input v-model="form.email" placeholder="选填" maxlength="100" />
            </el-form-item>
          </el-col>
          <el-col :xs="24" :sm="12">
            <el-form-item label="银行账号" prop="bankAccount">
              <el-input v-model="form.bankAccount" placeholder="选填，用于付款备注核对" maxlength="50" />
            </el-form-item>
          </el-col>
          <el-col :span="24">
            <el-form-item label="地址" prop="address">
              <el-input v-model="form.address" placeholder="选填" maxlength="200" />
            </el-form-item>
          </el-col>
          <el-col :xs="24" :sm="12">
            <el-form-item label="状态" prop="status">
              <el-radio-group v-model="form.status">
                <el-radio :value="1">启用</el-radio>
                <el-radio :value="0">停用</el-radio>
              </el-radio-group>
            </el-form-item>
          </el-col>
          <el-col :span="24">
            <el-form-item label="备注" prop="remark">
              <el-input v-model="form.remark" type="textarea" :rows="2" maxlength="255" placeholder="选填" />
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

    <!-- 删除 / 启停确认 -->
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
  createSupplier,
  deleteSupplier,
  fetchSupplierPage,
  updateSupplier,
} from '@/api/supplier'
import type { SupplierDTO, SupplierVO } from '@/api/types'
import { useUserStore } from '@/stores/user'

const userStore = useUserStore()
const canEdit = computed(() => userStore.hasPerm('supplier:edit'))

/** el-table 的 row 是 DefaultRow，统一收口成 SupplierVO */
function asSupplier(row: unknown): SupplierVO {
  return row as SupplierVO
}

/* ---------------- 响应式列 ---------------- */
const viewportWidth = ref(window.innerWidth)
const showP1 = computed(() => viewportWidth.value >= 1280)
const showP2 = computed(() => viewportWidth.value >= 1440)
function syncViewport(): void {
  viewportWidth.value = window.innerWidth
}

/* ---------------- 列表 ---------------- */
const query = reactive({ keyword: '', status: '' })
const page = reactive({ pageNum: 1, pageSize: 20 })
const total = ref(0)
const rows = ref<SupplierVO[]>([])
const listLoading = ref(false)
const listLoaded = ref(false)
const listError = ref(false)

async function loadList(): Promise<void> {
  listLoading.value = true
  listError.value = false
  try {
    const res = await fetchSupplierPage({
      pageNum: page.pageNum,
      pageSize: page.pageSize,
      keyword: query.keyword.trim() || undefined,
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

/* ---------------- 新增 / 编辑 ---------------- */
type FormMode = 'create' | 'edit'

interface SupplierFormModel {
  supplierCode: string
  supplierName: string
  contact: string
  phone: string
  address: string
  email: string
  bankAccount: string
  status: 0 | 1
  remark: string
}

const EMPTY_FORM: SupplierFormModel = {
  supplierCode: '',
  supplierName: '',
  contact: '',
  phone: '',
  address: '',
  email: '',
  bankAccount: '',
  status: 1,
  remark: '',
}

const formVisible = ref(false)
const formMode = ref<FormMode>('create')
const submitting = ref(false)
const formRef = ref<FormInstance>()
const editingRow = ref<SupplierVO | null>(null)
const form = reactive<SupplierFormModel>({ ...EMPTY_FORM })

const formTitle = computed(() => (formMode.value === 'create' ? '新增供应商' : '编辑供应商'))

const rules: FormRules = {
  supplierCode: [
    { required: true, message: '请输入供应商编码', trigger: 'blur' },
    { max: 50, message: '编码不超过 50 个字符', trigger: 'blur' },
  ],
  supplierName: [
    { required: true, message: '请输入供应商名称', trigger: 'blur' },
    { max: 100, message: '名称不超过 100 个字符', trigger: 'blur' },
  ],
  phone: [{ max: 20, message: '联系电话不超过 20 个字符', trigger: 'blur' }],
  email: [{ pattern: /^([^\s@]+@[^\s@]+\.[^\s@]+)?$/, message: '邮箱格式不正确，或留空', trigger: 'blur' }],
}

function openCreate(): void {
  formMode.value = 'create'
  editingRow.value = null
  Object.assign(form, EMPTY_FORM)
  formVisible.value = true
}

function openEdit(row: SupplierVO): void {
  formMode.value = 'edit'
  editingRow.value = row
  Object.assign(form, {
    supplierCode: row.supplierCode,
    supplierName: row.supplierName,
    contact: row.contact ?? '',
    phone: row.phone ?? '',
    address: row.address ?? '',
    email: row.email ?? '',
    bankAccount: row.bankAccount ?? '',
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

function toDTO(src: SupplierFormModel): SupplierDTO {
  return {
    supplierCode: src.supplierCode.trim(),
    supplierName: src.supplierName.trim(),
    contact: src.contact.trim() || null,
    phone: src.phone.trim() || null,
    address: src.address.trim() || null,
    email: src.email.trim() || null,
    bankAccount: src.bankAccount.trim() || null,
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
      await createSupplier(toDTO(form))
      ElMessage.success('供应商已创建')
    } else {
      const id = editingRow.value?.id
      if (!id) return
      await updateSupplier(id, toDTO(form))
      ElMessage.success('供应商已保存')
    }
    formVisible.value = false
    await loadList()
  } catch {
    // 409（编码重复）等文案由 request.ts 原样弹出（D46）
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
  row: SupplierVO | null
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

function askDelete(row: SupplierVO): void {
  confirm.kind = 'delete'
  confirm.row = row
  confirm.danger = true
  confirm.title = `删除供应商「${row.supplierName}」？`
  confirm.text = `删除后该供应商档案将被移除，采购入库单不能再选它；已产生的入库单不受影响。`
  confirm.note = '已存在采购入库单引用时会被系统拦截；如只是不再合作，请改用「停用」。'
  confirm.okText = '确认删除'
  confirmVisible.value = true
}

function askToggle(row: SupplierVO): void {
  const stopping = row.status === 1
  confirm.kind = 'toggle'
  confirm.row = row
  confirm.danger = false
  confirm.title = `${stopping ? '停用' : '启用'}「${row.supplierName}」？`
  confirm.text = stopping
    ? `停用后该供应商不再出现在开单下拉里，已产生的入库单不受影响。`
    : `启用后该供应商会重新出现在开单下拉里。`
  confirm.note = stopping ? '停用可随时恢复。' : '档案内容保持原样。'
  confirm.okText = stopping ? '确认停用' : '确认启用'
  confirmVisible.value = true
}

async function runConfirm(): Promise<void> {
  const row = confirm.row
  if (!row) return
  confirming.value = true
  try {
    if (confirm.kind === 'delete') {
      await deleteSupplier(row.id)
      ElMessage.success('供应商已删除')
    } else {
      // 启停复用 #21（契约无独立启停接口），把整份档案原样回传、只翻 status
      await updateSupplier(row.id, {
        supplierCode: row.supplierCode,
        supplierName: row.supplierName,
        contact: row.contact,
        phone: row.phone,
        address: row.address,
        email: row.email,
        bankAccount: row.bankAccount,
        status: row.status === 1 ? 0 : 1,
        remark: row.remark,
      })
      ElMessage.success(row.status === 1 ? '已停用' : '已启用')
    }
    confirmVisible.value = false
    await loadList()
  } catch {
    // 409 原文由 request.ts 弹出，弹窗保持打开
  } finally {
    confirming.value = false
  }
}

onMounted(() => {
  window.addEventListener('resize', syncViewport)
  void loadList()
})

onBeforeUnmount(() => {
  window.removeEventListener('resize', syncViewport)
})
</script>

<style scoped>
.sup-page {
  max-width: 1440px;
}

.sup-page__head {
  margin-bottom: var(--es-space-4);
}

.sup-page__title {
  font-size: 20px;
  line-height: 28px;
  font-weight: 600;
  color: var(--es-gray-700);
}

.sup-page__sub {
  margin-top: var(--es-space-1);
  font-size: 13px;
  line-height: 20px;
  color: var(--es-gray-400);
}

.sup-filter {
  padding: var(--es-space-4) var(--es-card-pad) 0;
  margin-bottom: var(--es-space-4);
}

.sup-filter :deep(.el-col) {
  margin-bottom: var(--es-space-4);
}

.sup-filter__actions {
  display: flex;
  gap: var(--es-space-2);
  padding-bottom: var(--es-space-4);
}

.sup-table {
  padding: var(--es-space-4);
}

.sup-table__head {
  display: flex;
  align-items: center;
  justify-content: space-between;
  margin-bottom: var(--es-space-4);
}

.sup-table :deep(.el-table th.el-table__cell) {
  height: 44px;
  padding: 0 var(--es-space-4);
  font-size: 13px;
  font-weight: 500;
  color: var(--es-gray-500);
}

.sup-table :deep(.el-table td.el-table__cell) {
  padding: 12px var(--es-space-4);
}

.sup-table__dim {
  color: var(--es-gray-400);
}

.sup-table__num {
  font-variant-numeric: tabular-nums;
}

.sup-table__ops {
  display: flex;
  align-items: center;
  gap: var(--es-space-1);
}

.sup-table__divider {
  width: 1px;
  height: 12px;
  background: var(--es-gray-100);
  margin: 0 var(--es-space-1);
}

.sup-table__pager {
  display: flex;
  justify-content: flex-end;
  padding-top: var(--es-space-3);
}

.sup-table__empty {
  padding: var(--es-space-10) 0;
  text-align: center;
}

.sup-table__empty-title {
  font-size: 14px;
  font-weight: 600;
  color: var(--es-gray-600);
}

.sup-table__empty-sub {
  margin-top: var(--es-space-2);
  font-size: 13px;
  color: var(--es-gray-400);
}

/* 状态标签样式已统一到 styles/index.scss §8（全局唯一真源），此处不再重复定义 */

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

.sup-error {
  display: flex;
  flex-direction: column;
  align-items: center;
  gap: var(--es-space-3);
  padding: var(--es-space-10) var(--es-space-6);
  text-align: center;
}

.sup-error__icon {
  color: var(--es-warning);
}

.sup-error__text {
  color: var(--es-gray-500);
}

@media (max-width: 767px) {
  .sup-table__head {
    flex-direction: column;
    align-items: flex-start;
    gap: var(--es-space-3);
  }
}
</style>
