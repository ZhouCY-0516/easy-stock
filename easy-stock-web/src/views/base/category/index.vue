<!--
  views/base/category/index.vue —— P04 商品分类 `/base/category`
  ---------------------------------------------------------------------------
  ① 接口：#6 分类树 / #8 新增 / #9 修改 / #10 删除（`/api/categories`，契约 §5.5）。
  ② 结构：树形表格（两级，level-1 → children）+ 关键字搜索 + 新增一级/子分类 + 编辑 + 删除。
  ③ 删除被 409 拦（有子分类 / 已关联商品）时，**原样弹后端文案**（D46），
     前端不做任何本地预判，也不自己拼「不能删除」这类句子。
  ④ D47：所有 id 一律 string（parentId 顶级的字符串形态是 '0'），无 Number(id)。
  ⑤ 按钮级权限用 `category:edit`（权限表里分类只有一个写按钮码）。
  ⑥ 交互易错点：分类树最多两级，二级分类上不再提供「新增子分类」（置灰而非隐藏，按钮仍可见但不响应）。
-->
<template>
  <div class="cat-page">
    <header class="cat-page__head">
      <h1 class="cat-page__title">商品分类</h1>
      <p class="cat-page__sub">两级分类结构，商品建档时按二级分类归档</p>
    </header>

    <!-- 搜索 -->
    <section class="es-card cat-filter">
      <div class="cat-filter__row">
        <el-input
          v-model="keyword"
          class="cat-filter__input"
          placeholder="搜索分类名称或编码"
          maxlength="50"
          clearable
          @keyup.enter="search"
        />
        <el-button type="primary" :loading="loading" @click="search">搜索</el-button>
        <el-button @click="resetQuery">重置</el-button>
      </div>
    </section>

    <!-- 树形表格 -->
    <section class="es-card cat-table">
      <div class="cat-table__head">
        <div>
          <h2 class="es-card__title">分类列表</h2>
          <p class="cat-table__hint">一级分类下可建二级分类；两级之外不再支持建子级</p>
        </div>
        <el-button v-if="canEdit" type="primary" @click="openCreate(null)">＋ 新增一级分类</el-button>
      </div>

      <el-skeleton v-if="firstLoading && !loaded" animated :rows="5" />

      <div v-else-if="loadError" class="cat-error">
        <el-icon :size="32" class="cat-error__icon"><WarningFilled /></el-icon>
        <p class="cat-error__text">分类加载失败，请检查网络后重试</p>
        <el-button @click="loadTree">重试</el-button>
      </div>

      <template v-else>
        <el-table
          v-loading="loading"
          :data="tree"
          row-key="id"
          :tree-props="{ children: 'children' }"
          default-expand-all
        >
          <el-table-column prop="categoryName" label="分类名称" min-width="240" show-overflow-tooltip />
          <el-table-column prop="categoryCode" label="分类编码" width="160" show-overflow-tooltip />
          <el-table-column label="排序" width="90" align="right">
            <template #default="{ row }">
              <span class="es-num cat-table__num">{{ asCategory(row).sort }}</span>
            </template>
          </el-table-column>
          <el-table-column label="状态" width="100" align="center">
            <template #default="{ row }">
              <span
                class="status-tag"
                :class="asCategory(row).status === 1 ? 'status-tag--on' : 'status-tag--off'"
              >
                <span class="status-tag__dot" />
                {{ asCategory(row).status === 1 ? '启用' : '停用' }}
              </span>
            </template>
          </el-table-column>
          <el-table-column v-if="canEdit" label="操作" width="250" fixed="right">
            <template #default="{ row }">
              <div class="cat-table__ops">
                <el-button link type="primary" @click="openCreate(asCategory(row))">新增子分类</el-button>
                <span class="cat-table__divider" />
                <el-button link type="primary" @click="openEdit(asCategory(row))">编辑</el-button>
                <span class="cat-table__divider" />
                <el-button link type="danger" @click="askDelete(asCategory(row))">删除</el-button>
              </div>
            </template>
          </el-table-column>

          <template #empty>
            <div class="cat-table__empty">
              <p class="cat-table__empty-title">还没有分类</p>
              <p class="cat-table__empty-sub">先建一个一级分类（如「办公用品」），再在其下建二级分类</p>
            </div>
          </template>
        </el-table>
      </template>
    </section>

    <!-- 新增 / 编辑 -->
    <el-dialog
      v-model="formVisible"
      :title="formTitle"
      width="520px"
      align-center
      :close-on-click-modal="false"
      @closed="resetFormState"
    >
      <el-form ref="formRef" :model="form" :rules="rules" label-position="top" @submit.prevent>
        <el-form-item label="上级分类">
          <el-input :model-value="parentLabel" disabled />
        </el-form-item>
        <el-form-item label="分类编码" prop="categoryCode">
          <el-input v-model="form.categoryCode" placeholder="如 OFFICE，全站唯一" maxlength="50" />
        </el-form-item>
        <el-form-item label="分类名称" prop="categoryName">
          <el-input v-model="form.categoryName" placeholder="如 办公用品" maxlength="100" />
        </el-form-item>
        <el-form-item label="排序号" prop="sort">
          <el-input-number v-model="form.sort" :min="0" :max="9999" controls-position="right" />
          <p class="cat-form__hint">数字越小越靠前</p>
        </el-form-item>
        <el-form-item label="状态" prop="status">
          <el-radio-group v-model="form.status">
            <el-radio :value="1">启用</el-radio>
            <el-radio :value="0">停用</el-radio>
          </el-radio-group>
        </el-form-item>
        <el-form-item v-if="formMode === 'create'" label="备注" prop="remark">
          <el-input v-model="form.remark" type="textarea" :rows="2" maxlength="255" placeholder="选填" />
        </el-form-item>
      </el-form>
      <template #footer>
        <el-button @click="formVisible = false">取消</el-button>
        <el-button type="primary" :loading="submitting" @click="submitForm">
          {{ submitting ? '保存中…' : '保存' }}
        </el-button>
      </template>
    </el-dialog>

    <!-- 删除确认 -->
    <el-dialog v-model="confirmVisible" :title="confirmTitle" width="480px" align-center>
      <div class="confirm">
        <span class="confirm__icon">
          <el-icon :size="20"><WarningFilled /></el-icon>
        </span>
        <div>
          <p class="confirm__text">{{ confirmText }}</p>
          <p class="confirm__note">
            分类下有子分类或已关联商品时会被系统拦截并提示，可改为「停用」。
          </p>
        </div>
      </div>
      <template #footer>
        <el-button @click="confirmVisible = false">取消</el-button>
        <el-button type="danger" :loading="confirming" @click="runDelete">确认删除</el-button>
      </template>
    </el-dialog>
  </div>
</template>

<script setup lang="ts">
import { computed, onMounted, reactive, ref } from 'vue'
import type { FormInstance, FormRules } from 'element-plus'
import { vLoading } from 'element-plus/es/components/loading/index'
import 'element-plus/es/components/loading/style/css'
import { createCategory, deleteCategory, fetchCategoryTree, updateCategory } from '@/api/category'
import type { CategoryDTO, CategoryTreeVO } from '@/api/types'
import { useUserStore } from '@/stores/user'

const userStore = useUserStore()
const canEdit = computed(() => userStore.hasPerm('category:edit'))

/** el-table 的插槽 row 被标注为 DefaultRow，统一在这里收口成 CategoryTreeVO（模板里不写 as） */
function asCategory(row: unknown): CategoryTreeVO {
  return row as CategoryTreeVO
}

/* ---------------- 列表 ---------------- */
const keyword = ref('')
const tree = ref<CategoryTreeVO[]>([])
const loading = ref(false)
const firstLoading = ref(false)
const loaded = ref(false)
const loadError = ref(false)

async function loadTree(): Promise<void> {
  if (!loaded.value) firstLoading.value = true
  loading.value = true
  loadError.value = false
  try {
    tree.value = await fetchCategoryTree(keyword.value.trim() || undefined)
    loaded.value = true
  } catch {
    // 401 / 403 / 网络错误的提示由 request.ts 统一弹出（D46）
    loadError.value = true
    tree.value = []
  } finally {
    loading.value = false
    firstLoading.value = false
  }
}

function search(): void {
  void loadTree()
}

function resetQuery(): void {
  keyword.value = ''
  void loadTree()
}

/* ---------------- 新增 / 编辑 ---------------- */
type FormMode = 'create' | 'edit'

interface CategoryFormModel {
  parentId: string
  categoryCode: string
  categoryName: string
  sort: number
  status: 0 | 1
  remark: string
}

const EMPTY_FORM: CategoryFormModel = {
  parentId: '0',
  categoryCode: '',
  categoryName: '',
  sort: 1,
  status: 1,
  remark: '',
}

const formVisible = ref(false)
const formMode = ref<FormMode>('create')
const submitting = ref(false)
const formRef = ref<FormInstance>()
const editingRow = ref<CategoryTreeVO | null>(null)
/** 新增时的上级分类名（null 表示一级） */
const parentRow = ref<CategoryTreeVO | null>(null)
const form = reactive<CategoryFormModel>({ ...EMPTY_FORM })

const formTitle = computed(() => {
  if (formMode.value === 'edit') return '编辑分类'
  return parentRow.value ? `新增子分类 · ${parentRow.value.categoryName}` : '新增一级分类'
})

const parentLabel = computed(() => {
  if (formMode.value === 'edit') {
    const pid = editingRow.value?.parentId ?? '0'
    if (pid === '0') return '（顶级分类，父级不可修改）'
    return `${parentRow.value?.categoryName ?? '上级分类'}（父级不可修改）`
  }
  return parentRow.value ? parentRow.value.categoryName : '（顶级分类）'
})

const rules: FormRules = {
  categoryCode: [
    { required: true, message: '请输入分类编码', trigger: 'blur' },
    { max: 50, message: '分类编码不超过 50 个字符', trigger: 'blur' },
  ],
  categoryName: [
    { required: true, message: '请输入分类名称', trigger: 'blur' },
    { max: 100, message: '分类名称不超过 100 个字符', trigger: 'blur' },
  ],
  sort: [{ required: true, message: '请输入排序号', trigger: 'change' }],
}

/** 新增：parent 为 null → 一级分类（parentId 传 '0'）；否则为其子分类 */
function openCreate(parent: CategoryTreeVO | null): void {
  // 分类只支持两级：二级分类上不允许再建子级（不静默失败，给一句人话）
  if (parent && parent.parentId !== '0') {
    ElMessage.warning('分类只支持两级，二级分类下不能再建子分类')
    return
  }
  formMode.value = 'create'
  editingRow.value = null
  parentRow.value = parent
  Object.assign(form, EMPTY_FORM, {
    parentId: parent ? parent.id : '0',
    sort: parent ? (parent.children?.length ?? 0) + 1 : 1,
  })
  formVisible.value = true
}

function openEdit(row: CategoryTreeVO): void {
  formMode.value = 'edit'
  editingRow.value = row
  parentRow.value = row.parentId === '0' ? null : findNode(tree.value, row.parentId)
  Object.assign(form, {
    parentId: row.parentId,
    categoryCode: row.categoryCode,
    categoryName: row.categoryName,
    sort: row.sort,
    status: row.status,
    // CategoryTreeVO 不含 remark（openapi 就这么定义的），所以编辑时不回填、也不提交
    remark: '',
  })
  formVisible.value = true
}

/** 在树里按 id 找节点（只用 id 字符串比较，不涉及任何数值转换） */
function findNode(nodes: CategoryTreeVO[], id: string): CategoryTreeVO | null {
  for (const n of nodes) {
    if (n.id === id) return n
    const hit = findNode(n.children ?? [], id)
    if (hit) return hit
  }
  return null
}

function resetFormState(): void {
  Object.assign(form, EMPTY_FORM)
  editingRow.value = null
  parentRow.value = null
  formRef.value?.clearValidate()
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
      const payload: CategoryDTO = {
        parentId: form.parentId,
        categoryCode: form.categoryCode.trim(),
        categoryName: form.categoryName.trim(),
        sort: form.sort,
        status: form.status,
        remark: form.remark.trim() || null,
      }
      await createCategory(payload)
      ElMessage.success('分类已创建')
    } else {
      const id = editingRow.value?.id
      if (!id) return
      // 修改时不变动父级：契约允许不传 parentId；remark 不在 VO 里，因此也不提交（避免洗掉原值）
      const payload: CategoryDTO = {
        categoryCode: form.categoryCode.trim(),
        categoryName: form.categoryName.trim(),
        sort: form.sort,
        status: form.status,
      }
      await updateCategory(id, payload)
      ElMessage.success('分类已保存')
    }
    formVisible.value = false
    await loadTree()
  } catch {
    // 409（编码重复 / 非法父级）等文案由 request.ts 原样弹出（D46）
  } finally {
    submitting.value = false
  }
}

/* ---------------- 删除 ---------------- */
const confirmVisible = ref(false)
const confirming = ref(false)
const pendingRow = ref<CategoryTreeVO | null>(null)

const confirmTitle = computed(() => `删除分类「${pendingRow.value?.categoryName ?? ''}」？`)
const confirmText = computed(
  () =>
    `删除后该分类将从分类树中移除，商品建档时不能再选它。${
      (pendingRow.value?.children?.length ?? 0) > 0
        ? '该分类下已有子分类，请先删除子分类。'
        : ''
    }`,
)

function askDelete(row: CategoryTreeVO): void {
  pendingRow.value = row
  confirmVisible.value = true
}

async function runDelete(): Promise<void> {
  const row = pendingRow.value
  if (!row) return
  confirming.value = true
  try {
    await deleteCategory(row.id)
    ElMessage.success('分类已删除')
    confirmVisible.value = false
    await loadTree()
  } catch {
    // 409「该分类下还有 N 个子分类」「该分类已关联 N 个商品」由 request.ts 原样弹出
  } finally {
    confirming.value = false
  }
}

onMounted(loadTree)
</script>

<style scoped>
.cat-page {
  max-width: 1440px;
}

.cat-page__head {
  margin-bottom: var(--es-space-4);
}

.cat-page__title {
  font-size: 20px;
  line-height: 28px;
  font-weight: 600;
  color: var(--es-gray-700);
}

.cat-page__sub {
  margin-top: var(--es-space-1);
  font-size: 13px;
  line-height: 20px;
  color: var(--es-gray-400);
}

.cat-filter {
  padding: var(--es-card-pad);
  margin-bottom: var(--es-space-4);
}

.cat-filter__row {
  display: flex;
  align-items: center;
  gap: var(--es-space-2);
  flex-wrap: wrap;
}

.cat-filter__input {
  width: 280px;
  max-width: 100%;
}

.cat-table {
  padding: var(--es-space-4);
}

.cat-table__head {
  display: flex;
  align-items: flex-start;
  justify-content: space-between;
  gap: var(--es-space-4);
  margin-bottom: var(--es-space-4);
}

.cat-table__hint {
  margin-top: var(--es-space-1);
  font-size: 12px;
  color: var(--es-gray-400);
}

.cat-table :deep(.el-table th.el-table__cell) {
  height: 44px;
  padding: 0 var(--es-space-4);
  font-size: 13px;
  font-weight: 500;
  color: var(--es-gray-500);
}

.cat-table :deep(.el-table td.el-table__cell) {
  padding: 12px var(--es-space-4);
}

.cat-table__num {
  text-align: right;
  color: var(--es-gray-600);
}

.cat-table__dim {
  color: var(--es-gray-400);
}

.cat-table__ops {
  display: flex;
  align-items: center;
  gap: var(--es-space-1);
}

.cat-table__divider {
  width: 1px;
  height: 12px;
  background: var(--es-gray-100);
  margin: 0 var(--es-space-1);
}

.cat-table__empty {
  padding: var(--es-space-10) 0;
  text-align: center;
}

.cat-table__empty-title {
  font-size: 14px;
  font-weight: 600;
  color: var(--es-gray-600);
}

.cat-table__empty-sub {
  margin-top: var(--es-space-2);
  font-size: 13px;
  color: var(--es-gray-400);
}

/* 状态标签样式已统一到 styles/index.scss §8（全局唯一真源），此处不再重复定义 */

.cat-form__hint {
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

.cat-error {
  display: flex;
  flex-direction: column;
  align-items: center;
  gap: var(--es-space-3);
  padding: var(--es-space-10) var(--es-space-6);
  text-align: center;
}

.cat-error__icon {
  color: var(--es-warning);
}

.cat-error__text {
  color: var(--es-gray-500);
}

@media (max-width: 767px) {
  .cat-filter__input {
    width: 100%;
  }

  .cat-table__head {
    flex-direction: column;
  }
}
</style>
