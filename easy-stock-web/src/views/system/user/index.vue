<!--
  views/system/user/index.vue —— P17 用户管理 `/system/user`（仅 ADMIN）
  ---------------------------------------------------------------------------
  页面结构：页头 → KPI 概览 4 卡 → Tabs（用户 / 角色权限）。
  ① 【用户 Tab】搜索（账号 / 姓名 / 角色 / 状态）+ 表格 + 新增/编辑/重置密码弹窗 + 启停 + 删除。
  ② 【角色权限 Tab】角色列表 + el-tree 权限勾选（全量覆盖保存）。

  接口：#61–#65 `/api/users`、#66–#69 `/api/roles` + `/api/permissions`（全部照 openapi §5.15）。

  硬约束落地位置：
  - D47：所有 id 一律 string，本页没有 `Number(id)`、`?? 0` 之类的兜底，
         新建返回的 data 也是 string（见 api/user.ts）。
  - D46：本页**不判断任何业务码**、不拼一句错误文案；409 的 message 由 request.ts 原样弹出，
         典型场景是「不能删除当前登录的账号」「系统至少需要保留一个启用状态的管理员」。
         因此「删除自己」「停用最后一个管理员」这类校验**前端不预判**，交给后端。
  - D50：提交口径是「界面勾了什么就原样提交什么」，前端**不按 permCode 过滤目录节点**。
         目录节点是否保留由后端决定；过滤依据请只用 §5.15 的 perm_type，不要拿 permCode 是否为空猜。
  - §4.1：任何接口返回都不含 password，VO 类型里也没有该字段，表单的密码框永远是空的。
-->
<template>
  <div class="user-page">
    <!-- ============ 页头 ============ -->
    <header class="user-page__head">
      <h1 class="user-page__title">用户管理</h1>
      <p class="user-page__sub">
        系统账号按角色分配权限，停用后不可登录
        <el-button v-if="statsError" link type="primary" class="user-page__retry" @click="loadStats">
          概览加载失败，点击重试
        </el-button>
      </p>
    </header>

    <!-- ============ KPI 概览 4 卡（§5.3）============ -->
    <div class="user-page__kpis">
      <template v-if="statsLoading && !stats">
        <div v-for="n in 4" :key="`kpi-skeleton-${n}`" class="es-card kpi">
          <el-skeleton animated>
            <template #template>
              <el-skeleton-item variant="text" style="width: 45%" />
              <el-skeleton-item variant="h1" style="width: 60%; margin-top: 12px" />
            </template>
          </el-skeleton>
        </div>
      </template>

      <div
        v-for="card in kpiCards"
        :key="card.key"
        class="es-card kpi"
        :class="`kpi--${card.tone}`"
      >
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

    <!-- ============ 两个 Tab ============ -->
    <el-tabs v-model="activeTab" class="user-page__tabs">
      <!-- ---------- Tab 1：用户 ---------- -->
      <el-tab-pane label="用户" name="user">
        <!-- 筛选区（§5.5.5：不显示 label，只用 placeholder） -->
        <section class="es-card user-filter">
          <el-row :gutter="16">
            <el-col :xs="24" :sm="12" :md="8" :lg="6">
              <el-input
                v-model="query.username"
                placeholder="搜索登录账号"
                maxlength="20"
                clearable
                @keyup.enter="search"
              />
            </el-col>
            <el-col :xs="24" :sm="12" :md="8" :lg="6">
              <el-input
                v-model="query.realName"
                placeholder="搜索姓名"
                maxlength="20"
                clearable
                @keyup.enter="search"
              />
            </el-col>
            <el-col :xs="24" :sm="12" :md="8" :lg="6">
              <el-select
                v-model="query.roleId"
                placeholder="全部角色"
                clearable
                :disabled="!roles.length"
              >
                <el-option v-for="r in roles" :key="r.id" :label="r.roleName" :value="r.id" />
              </el-select>
            </el-col>
            <el-col :xs="24" :sm="12" :md="8" :lg="6">
              <el-select v-model="query.status" placeholder="全部状态" clearable>
                <el-option label="启用" value="1" />
                <el-option label="停用" value="0" />
              </el-select>
            </el-col>
          </el-row>
          <div class="user-filter__actions">
            <el-button type="primary" :loading="listLoading" @click="search">搜索</el-button>
            <el-button @click="resetQuery">重置</el-button>
          </div>
        </section>

        <!-- 列表区 -->
        <section class="es-card user-table">
          <div class="user-table__head">
            <h2 class="es-card__title">用户列表</h2>
            <el-button v-if="canEditUser" type="primary" @click="openCreate">＋ 新增用户</el-button>
          </div>

          <!-- 首次进入骨架（§5.4.6） -->
          <el-skeleton v-if="!listLoaded && listLoading && !listError" animated :rows="5" />

          <!-- 加载失败：整块错误 + 重试 -->
          <div v-else-if="listError" class="user-error">
            <el-icon :size="32" class="user-error__icon"><WarningFilled /></el-icon>
            <p class="user-error__text">加载失败，请检查网络后重试</p>
            <el-button @click="loadList">重试</el-button>
          </div>

          <template v-else>
            <el-table v-loading="listLoading" :data="rows" row-key="id">
              <el-table-column prop="username" label="账号" width="140" show-overflow-tooltip />
              <el-table-column prop="realName" label="姓名" width="120" show-overflow-tooltip />

              <el-table-column label="角色" width="140">
                <template #default="{ row }">
                  <span class="role-tag" :class="roleTone(asUser(row))">{{ row.roleName || '未分配' }}</span>
                </template>
              </el-table-column>

              <!-- §7.3 列优先级：P1（<1280px 隐藏） -->
              <el-table-column v-if="showP1" prop="phone" label="手机号" width="140">
                <template #default="{ row }">
                  <span class="user-table__dim es-num">{{ row.phone || '—' }}</span>
                </template>
              </el-table-column>

              <!-- §7.3 列优先级：P2（<1440px 隐藏） -->
              <el-table-column v-if="showP2" prop="email" label="邮箱" min-width="200" show-overflow-tooltip>
                <template #default="{ row }">
                  <span class="user-table__dim">{{ row.email || '—' }}</span>
                </template>
              </el-table-column>

              <el-table-column label="状态" width="100" align="center">
                <template #default="{ row }">
                  <span class="status-tag" :class="row.status === 1 ? 'status-tag--on' : 'status-tag--off'">
                    <span class="status-tag__dot" />
                    {{ row.status === 1 ? '启用' : '停用' }}
                  </span>
                </template>
              </el-table-column>

              <el-table-column v-if="showP2" prop="createTime" label="创建时间" width="180">
                <template #default="{ row }">
                  <span class="user-table__dim user-table__time">{{ row.createTime || '—' }}</span>
                </template>
              </el-table-column>

              <el-table-column v-if="showP1" label="最后登录时间" width="180">
                <template #default="{ row }">
                  <span class="user-table__dim user-table__time">{{ row.lastLoginTime || '从未登录' }}</span>
                </template>
              </el-table-column>

              <el-table-column v-if="canEditUser" label="操作" width="260" fixed="right">
                <template #default="{ row }">
                  <div class="user-table__ops">
                    <el-button link type="primary" @click="openEdit(asUser(row))">编辑</el-button>
                    <span class="user-table__divider" />
                    <el-button link type="primary" @click="openReset(asUser(row))">重置密码</el-button>
                    <span class="user-table__divider" />
                    <el-button link type="primary" @click="askToggle(asUser(row))">
                      {{ row.status === 1 ? '停用' : '启用' }}
                    </el-button>
                    <span class="user-table__divider" />
                    <el-button link type="danger" @click="askDelete(asUser(row))">删除</el-button>
                  </div>
                </template>
              </el-table-column>

              <template #empty>
                <div class="user-table__empty">
                  <p class="user-table__empty-title">还没有用户</p>
                  <p class="user-table__empty-sub">点右上角「＋ 新增用户」录入第一个账号</p>
                </div>
              </template>
            </el-table>

            <div class="user-table__pager">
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
      </el-tab-pane>

      <!-- ---------- Tab 2：角色权限（需要 role:edit；无权限时整块不渲染，§9 硬项 15）---------- -->
      <el-tab-pane v-if="canEditRole" label="角色权限" name="role">
        <el-row :gutter="16">
          <el-col :xs="24" :sm="24" :md="8">
            <section class="es-card role-pane">
              <h2 class="es-card__title">角色</h2>
              <p class="role-pane__sub">选中一个角色后，在右侧勾选它可以访问的菜单与按钮</p>

              <div v-if="roleLoadError" class="role-pane__error">
                <p>角色列表加载失败</p>
                <el-button link type="primary" @click="loadRolesQuiet(true)">重试</el-button>
              </div>

              <el-skeleton v-else-if="!roles.length" animated :rows="3" />

              <ul v-else class="role-list">
                <li
                  v-for="r in roles"
                  :key="r.id"
                  class="role-item"
                  :class="{ 'is-active': r.id === activeRoleId }"
                  role="button"
                  :tabindex="0"
                  @click="selectRole(r.id)"
                  @keyup.enter="selectRole(r.id)"
                >
                  <div class="role-item__top">
                    <span class="role-item__name">{{ r.roleName }}</span>
                    <span class="role-item__code">{{ r.roleCode }}</span>
                  </div>
                  <p class="role-item__desc">{{ r.description || '暂无说明' }}</p>
                </li>
              </ul>
            </section>
          </el-col>

          <el-col :xs="24" :sm="24" :md="16">
            <section class="es-card perm-pane">
              <div class="perm-pane__head">
                <div class="perm-pane__titles">
                  <h2 class="es-card__title">
                    {{ activeRoleName ? `${activeRoleName} · 权限配置` : '权限配置' }}
                  </h2>
                  <p class="perm-pane__sub">
                    保存时用勾选结果<b>全量覆盖</b>该角色的授权；目录节点不可勾选
                  </p>
                </div>
                <div class="perm-pane__ops">
                  <span class="perm-pane__count">
                    已选 <b class="es-num perm-pane__count-num">{{ checkedCount }}</b> 项
                  </span>
                  <el-button :disabled="!activeRoleId || permLoading" @click="toggleAll(true)">全选</el-button>
                  <el-button :disabled="!activeRoleId || permLoading" @click="toggleAll(false)">清空</el-button>
                  <el-button
                    type="primary"
                    :disabled="!activeRoleId || permLoading"
                    :loading="savingPerm"
                    @click="savePermissions"
                  >
                    {{ savingPerm ? '保存中…' : '保存权限' }}
                  </el-button>
                </div>
              </div>

              <div v-if="permError" class="user-error">
                <el-icon :size="32" class="user-error__icon"><WarningFilled /></el-icon>
                <p class="user-error__text">权限数据加载失败，请检查网络后重试</p>
                <el-button @click="selectRole(activeRoleId)">重试</el-button>
              </div>

              <el-skeleton v-else-if="permFirstLoading || (!activeRoleId && !permTree.length)" animated :rows="6" />

              <el-tree
                v-else
                ref="treeRef"
                v-loading="permLoading"
                :data="permTree"
                node-key="id"
                :props="treeProps"
                :default-expanded-keys="expandedKeys"
                show-checkbox
                check-strictly
                class="perm-tree"
                @check="syncChecked"
              >
                <template #default="{ data }">
                  <span class="perm-node">
                    <span class="perm-node__name">{{ data.permName }}</span>
                    <span v-if="permCodeText(data)" class="perm-node__code">
                      {{ permCodeText(data) }}
                    </span>
                  </span>
                </template>
              </el-tree>
            </section>
          </el-col>
        </el-row>
      </el-tab-pane>
    </el-tabs>

    <!-- ============ 新增 / 编辑 / 重置密码 弹窗（§5.6.1：单列表单 520px）============ -->
    <el-dialog
      v-model="formVisible"
      :title="formTitle"
      width="520px"
      align-center
      :close-on-click-modal="false"
      @closed="resetFormState"
    >
      <el-form
        ref="formRef"
        :model="form"
        :rules="formRules"
        label-position="top"
        @submit.prevent
      >
        <el-form-item label="登录账号" prop="username">
          <el-input
            v-model="form.username"
            placeholder="4-20 位字母、数字或下划线"
            maxlength="20"
            :disabled="formMode !== 'create'"
          />
        </el-form-item>

        <el-form-item :label="formMode === 'reset' ? '新登录密码' : '登录密码'" prop="password">
          <el-input
            v-model="form.password"
            type="password"
            show-password
            maxlength="20"
            autocomplete="new-password"
            :placeholder="pwdPlaceholder"
          />
          <p v-if="formMode === 'edit'" class="user-form__hint">留空表示不修改密码</p>
        </el-form-item>

        <template v-if="!pwdOnly">
          <el-form-item label="姓名" prop="realName">
            <el-input v-model="form.realName" placeholder="请输入姓名" maxlength="50" />
          </el-form-item>

          <el-form-item label="手机号" prop="phone">
            <el-input v-model="form.phone" placeholder="选填，11 位手机号" maxlength="20" />
          </el-form-item>

          <el-form-item label="邮箱" prop="email">
            <el-input v-model="form.email" placeholder="选填" maxlength="100" />
          </el-form-item>

          <el-form-item label="角色" prop="roleId">
            <el-select v-model="form.roleId" placeholder="请选择角色" :disabled="!roles.length">
              <el-option v-for="r in roles" :key="r.id" :label="r.roleName" :value="r.id" />
            </el-select>
          </el-form-item>

          <el-form-item label="状态" prop="status">
            <el-radio-group v-model="form.status">
              <el-radio :value="1">启用</el-radio>
              <el-radio :value="0">停用</el-radio>
            </el-radio-group>
          </el-form-item>
        </template>
      </el-form>

      <template #footer>
        <el-button @click="formVisible = false">取消</el-button>
        <el-button type="primary" :loading="submitting" @click="submitForm">
          {{ submitting ? submitText : '保存' }}
        </el-button>
      </template>
    </el-dialog>

    <!-- ============ 确认类弹窗（§5.6.2：操作对象 + 会发生什么 + 是否可撤销）============ -->
    <el-dialog
      v-model="confirmVisible"
      :title="confirm.title"
      width="480px"
      align-center
    >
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
import { computed, nextTick, onBeforeUnmount, onMounted, reactive, ref, watch } from 'vue'
import type { FormInstance, FormRules, TreeInstance } from 'element-plus'
/*
 * 【为什么这里显式 import v-loading】
 *   vite.config.ts 的按需 resolver 只认**组件**（`<el-xxx>`），不覆盖**指令**，
 *   所以 `v-loading` 不会被自动注册（运行时会报 Failed to resolve directive: loading）。
 *   表格/权限树的加载遮罩是 design-spec §5.4.6 的硬要求，因此这里显式引入指令与其 CSS。
 *   script setup 里命名为 `vLoading`，模板里的 `v-loading` 才能解析到。
 */
import { vLoading } from 'element-plus/es/components/loading/index'
import 'element-plus/es/components/loading/style/css'
import { createUser, deleteUser, fetchUserPage, updateUser, updateUserStatus } from '@/api/user'
import {
  fetchPermissionTree,
  fetchRolePermissions,
  fetchRoles,
  updateRolePermissions,
} from '@/api/role'
import type { PermissionTreeVO, RoleVO, UserDTO, UserVO } from '@/api/types'
import { useUserStore } from '@/stores/user'

const userStore = useUserStore()

/** 权限：列表看 user:list（路由守卫已保证），写操作看 user:edit，角色权限看 role:edit */
const canEditUser = computed(() => userStore.hasPerm('user:edit'))
const canEditRole = computed(() => userStore.hasPerm('role:edit'))

/* ------------------------------------------------------------------ */
/* KPI 概览                                                            */
/* ------------------------------------------------------------------ */

interface Stats {
  total: number
  enabled: number
  disabled: number
  /** ADMIN 角色人数。取不到 ADMIN 角色（角色接口失败）时为 null → 整卡不渲染（D45 口径） */
  admin: number | null
}

const stats = ref<Stats | null>(null)
const statsLoading = ref(false)
const statsError = ref(false)

/** KPI 卡的图标只用 icons.ts 白名单里已注册的名字，不新增注册项 */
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
  const list: KpiCard[] = [
    { key: 'total', label: '用户总数', value: String(s.total), hint: '全部角色合计', icon: 'UserFilled', tone: 'blue' },
    { key: 'enabled', label: '已启用', value: String(s.enabled), hint: '可正常登录', icon: 'CircleCheck', tone: 'green' },
    { key: 'disabled', label: '已停用', value: String(s.disabled), hint: '停用后不能登录', icon: 'Lock', tone: 'orange' },
  ]
  // admin 为 null 时不渲染这张卡（不是 0、不是破折号）
  if (s.admin !== null) {
    list.push({
      key: 'admin',
      label: '管理员数',
      value: String(s.admin),
      hint: 'ADMIN 角色人数',
      icon: 'Setting',
      tone: 'purple',
    })
  }
  return list
})

/**
 * KPI 取值口径：没有现成的统计接口（接口数守 69，D44），
 * 因此用 #61 的 `total` 做四次最省流量（pageSize=1）的取数，只认后端 `total`：
 *   ① 不带筛选 → 用户总数  ② status=1 → 已启用  ③ status=0 → 已停用  ④ roleId=ADMIN → 管理员数
 * 前端不做任何补算（enabled + disabled 即使等于 total 也不用来推差），全部以后端返回为准。
 */
async function loadStats(): Promise<void> {
  statsLoading.value = true
  statsError.value = false
  try {
    await ensureRoles()
    const adminRole = roles.value.find((r) => r.roleCode === 'ADMIN')
    const [all, enabled, disabled, admin] = await Promise.all([
      fetchUserPage({ pageNum: 1, pageSize: 1 }),
      fetchUserPage({ pageNum: 1, pageSize: 1, status: '1' }),
      fetchUserPage({ pageNum: 1, pageSize: 1, status: '0' }),
      adminRole ? fetchUserPage({ pageNum: 1, pageSize: 1, roleId: adminRole.id }) : Promise.resolve(null),
    ])
    stats.value = {
      total: all.total,
      enabled: enabled.total,
      disabled: disabled.total,
      admin: admin ? admin.total : null,
    }
  } catch {
    // 401 / 403 / 网络错误的提示由 request.ts 统一弹出（D46）
    statsError.value = true
  } finally {
    statsLoading.value = false
  }
}

/* ------------------------------------------------------------------ */
/* 角色（用户表单下拉 + 角色权限 Tab 共用一份）                            */
/* ------------------------------------------------------------------ */

const roles = ref<RoleVO[]>([])
const rolesLoaded = ref(false)
const roleLoadError = ref(false)

async function ensureRoles(force = false): Promise<void> {
  if (rolesLoaded.value && !force) return
  roles.value = await fetchRoles()
  rolesLoaded.value = true
  roleLoadError.value = false
}

/** 静默版本：角色只是下拉的可选项，加载失败不该把整页拖垮 */
async function loadRolesQuiet(force = false): Promise<void> {
  try {
    await ensureRoles(force)
  } catch {
    roleLoadError.value = true
  }
}

/* ------------------------------------------------------------------ */
/* 用户列表                                                            */
/* ------------------------------------------------------------------ */

const query = reactive({ username: '', realName: '', roleId: '', status: '' })
const page = reactive({ pageNum: 1, pageSize: 20 })
const total = ref(0)
const rows = ref<UserVO[]>([])
const listLoading = ref(false)
const listLoaded = ref(false)
const listError = ref(false)

/**
 * 【为什么需要这个断言】
 * `el-table` 的作用域插槽把 row 静态类型标成 `DefaultRow`（element-plus 的类型就是这么写的），
 * 并不是我们数据源里的 `UserVO`，所以模板里直接把 row 传给业务函数会被 vue-tsc 判成
 * TS2345「DefaultRow 不能赋给 UserVO」。
 *
 * 这里**集中断言一次**，让 5 个业务函数继续只认 `UserVO`，保持内部类型安全；
 * 不在模板里写 `as`（模板表达式不是 TS，`as` 不可用），也不给函数入参放宽成 `any`。
 * 全页只有这一处断言，与 `src/api/request.ts` 的 `settled<T>()` 是同一种收口手法。
 */
function asUser(row: unknown): UserVO {
  return row as UserVO
}

async function loadList(): Promise<void> {
  listLoading.value = true
  listError.value = false
  try {
    const res = await fetchUserPage({
      pageNum: page.pageNum,
      pageSize: page.pageSize,
      username: query.username.trim() || undefined,
      realName: query.realName.trim() || undefined,
      roleId: query.roleId || undefined,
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
  query.username = ''
  query.realName = ''
  query.roleId = ''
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

/* ------------------------------------------------------------------ */
/* 响应式列显示（§7.3：P1 <1280 隐藏，P2 <1440 隐藏）                    */
/* ------------------------------------------------------------------ */

const viewportWidth = ref(window.innerWidth)
const showP1 = computed(() => viewportWidth.value >= 1280)
const showP2 = computed(() => viewportWidth.value >= 1440)

function syncViewport(): void {
  viewportWidth.value = window.innerWidth
}

/* ------------------------------------------------------------------ */
/* 新增 / 编辑 / 重置密码                                               */
/* ------------------------------------------------------------------ */

type FormMode = 'create' | 'edit' | 'reset'

interface UserFormModel {
  username: string
  password: string
  realName: string
  phone: string
  email: string
  roleId: string
  status: 0 | 1
}

const EMPTY_FORM: UserFormModel = {
  username: '',
  password: '',
  realName: '',
  phone: '',
  email: '',
  roleId: '',
  status: 1,
}

const formVisible = ref(false)
const formMode = ref<FormMode>('create')
const submitting = ref(false)
const formRef = ref<FormInstance>()
const editingRow = ref<UserVO | null>(null)
const form = reactive<UserFormModel>({ ...EMPTY_FORM })

const pwdOnly = computed(() => formMode.value === 'reset')

const formTitle = computed(() => {
  if (formMode.value === 'create') return '新增用户'
  if (formMode.value === 'reset') return `重置密码 · ${editingRow.value?.realName ?? ''}`
  return `编辑用户 · ${editingRow.value?.realName ?? ''}`
})

const pwdPlaceholder = computed(() => {
  if (formMode.value === 'create') return '6-20 位'
  if (formMode.value === 'reset') return '请输入新密码，6-20 位'
  return '留空表示不修改密码'
})

const submitText = computed(() => {
  if (formMode.value === 'create') return '创建中…'
  if (formMode.value === 'reset') return '重置中…'
  return '保存中…'
})

/**
 * 校验规则。
 * 密码一条要区分模式：新增 / 重置必填；**编辑时留空 = 不改密码**（契约原文），
 * 因此编辑态用「可选，但填了就必须 6-20 位」的可选 pattern，替代自定义 validator。
 */
const formRules = computed<FormRules>(() => ({
  username: [
    { required: true, message: '请输入登录账号', trigger: 'blur' },
    { min: 4, max: 20, message: '登录账号长度为 4-20 位', trigger: 'blur' },
  ],
  password:
    formMode.value === 'edit'
      ? [{ pattern: /^(.{6,20})?$/, message: '密码长度须为 6-20 位，留空表示不修改', trigger: 'blur' }]
      : [
          { required: true, message: '请设置登录密码', trigger: 'blur' },
          { min: 6, max: 20, message: '密码长度须为 6-20 位', trigger: 'blur' },
        ],
  realName: [{ required: true, message: '请输入姓名', trigger: 'blur' }],
  phone: [{ pattern: /^(1[3-9]\d{9})?$/, message: '手机号应为 11 位手机号，或留空', trigger: 'blur' }],
  email: [{ pattern: /^([^\s@]+@[^\s@]+\.[^\s@]+)?$/, message: '邮箱格式不正确，或留空', trigger: 'blur' }],
  roleId: [{ required: true, message: '请选择角色', trigger: 'change' }],
  status: [{ required: true, message: '请选择状态', trigger: 'change' }],
}))

function openCreate(): void {
  formMode.value = 'create'
  editingRow.value = null
  Object.assign(form, EMPTY_FORM)
  formVisible.value = true
}

function openEdit(row: UserVO): void {
  formMode.value = 'edit'
  editingRow.value = row
  Object.assign(form, {
    username: row.username,
    password: '', // 明文永不返回（§4.1），这里只能留空
    realName: row.realName,
    phone: row.phone ?? '',
    email: row.email ?? '',
    roleId: row.roleId,
    status: row.status,
  })
  formVisible.value = true
}

/**
 * 重置密码：契约里**没有**独立接口（接口数守 69 / D44），复用 #63 实现 ——
 * #63 的语义本来就是「password 传值即改密，传空即不改」，不需要第 70 个接口。
 * 因此这里不写死任何默认密码：由管理员现场输入新密码，后端 BCrypt 落库。
 */
function openReset(row: UserVO): void {
  formMode.value = 'reset'
  editingRow.value = row
  Object.assign(form, {
    username: row.username,
    password: '',
    realName: row.realName,
    phone: row.phone ?? '',
    email: row.email ?? '',
    roleId: row.roleId,
    status: row.status,
  })
  formVisible.value = true
}

function resetFormState(): void {
  Object.assign(form, EMPTY_FORM)
  formMode.value = 'create'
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
    const payload: UserDTO = {
      username: form.username.trim(),
      password: form.password,
      realName: form.realName.trim(),
      phone: form.phone.trim() || null,
      email: form.email.trim() || null,
      roleId: form.roleId,
      status: form.status,
    }

    if (formMode.value === 'create') {
      await createUser(payload)
      ElMessage.success('用户已创建')
    } else {
      const id = editingRow.value?.id
      if (!id) return
      await updateUser(id, payload)
      ElMessage.success(formMode.value === 'reset' ? '密码已重置，请通知该用户尽快修改' : '修改已保存')
    }

    formVisible.value = false
    await Promise.all([loadList(), loadStats()])
  } catch {
    // 409（账号已存在）/ 400 / 403 / 网络错误的文案全部由 request.ts 原样弹出（D46）
  } finally {
    submitting.value = false
  }
}

/* ------------------------------------------------------------------ */
/* 启停 / 删除（确认类弹窗）                                             */
/* ------------------------------------------------------------------ */

interface ConfirmState {
  kind: 'toggle' | 'delete'
  title: string
  text: string
  note: string
  okText: string
  danger: boolean
  row: UserVO | null
}

const confirmVisible = ref(false)
const confirming = ref(false)
const confirm = reactive<ConfirmState>({
  kind: 'toggle',
  title: '',
  text: '',
  note: '',
  okText: '',
  danger: false,
  row: null,
})

/**
 * 【D46】「停用自己」「删除唯一管理员」这类规则**不在这里预判**：
 * 前端不知道当前登录账号是不是目标行，也不该知道库里还剩几个管理员。
 * 后端返回 409 时由 request.ts 原样弹出 message，我们只在成功时刷新。
 */
function askToggle(row: UserVO): void {
  const disabling = row.status === 1
  confirm.kind = 'toggle'
  confirm.row = row
  confirm.danger = false
  confirm.title = `${disabling ? '停用' : '启用'}「${row.realName}」？`
  confirm.text = disabling
    ? `停用后账号 ${row.username} 将无法登录，已产生的单据与库存流水不受影响。`
    : `启用后账号 ${row.username} 可以重新登录系统。`
  confirm.note = disabling ? '停用可随时恢复，不需要重建账号。' : '账号将恢复全部该角色的权限。'
  confirm.okText = disabling ? '确认停用' : '确认启用'
  confirmVisible.value = true
}

function askDelete(row: UserVO): void {
  confirm.kind = 'delete'
  confirm.row = row
  confirm.danger = true
  confirm.title = `删除「${row.realName}」？`
  confirm.text = `删除后账号 ${row.username} 将从用户列表移除、无法登录；其历史单据仍保留在制单人 / 审核人字段里。`
  confirm.note = '删除不可撤销。若只是暂时不用，建议改用「停用」。'
  confirm.okText = '确认删除'
  confirmVisible.value = true
}

async function runConfirm(): Promise<void> {
  const row = confirm.row
  if (!row) return

  confirming.value = true
  try {
    if (confirm.kind === 'toggle') {
      await updateUserStatus(row.id, { status: row.status === 1 ? 0 : 1 })
      ElMessage.success(row.status === 1 ? '已停用' : '已启用')
    } else {
      await deleteUser(row.id)
      ElMessage.success('用户已删除')
    }
    confirmVisible.value = false
    await Promise.all([loadList(), loadStats()])
  } catch {
    // 后端 409 原文由 request.ts 弹出，弹窗保持打开，方便用户看完提示再决定
  } finally {
    confirming.value = false
  }
}

/* ------------------------------------------------------------------ */
/* 角色权限 Tab                                                        */
/* ------------------------------------------------------------------ */

/** 角色标签配色：复用 design-spec §1.2 的 accent 三色对（浅底 + 深色文字，均 ≥4.5:1） */
function roleTone(row: UserVO): string {
  const code = roles.value.find((r) => r.id === row.roleId)?.roleCode
  if (code === 'ADMIN') return 'role-tag--admin'
  if (code === 'WAREHOUSE') return 'role-tag--warehouse'
  if (code === 'SALES') return 'role-tag--sales'
  return 'role-tag--none'
}

const activeTab = ref<'user' | 'role'>('user')
const permTree = ref<PermissionTreeVO[]>([])
const permLoaded = ref(false)
const permFirstLoading = ref(false)
const permLoading = ref(false)
const permError = ref(false)
const activeRoleId = ref('')
const savingPerm = ref(false)
const treeRef = ref<TreeInstance>()
const treeProps = { label: 'permName', children: 'children' }

const activeRoleName = computed(() => roles.value.find((r) => r.id === activeRoleId.value)?.roleName ?? '')

/** 默认展开第一层目录，避免管理员一进来要手动点开十几个模块 */
const expandedKeys = computed(() => permTree.value.map((n) => n.id))

/** 把树拍平成 Map，用于「全选」时取全部节点 id（不做任何可用性判断） */
const nodeMap = computed(() => {
  const map = new Map<string, PermissionTreeVO>()
  const walk = (nodes: PermissionTreeVO[]): void => {
    for (const n of nodes) {
      map.set(n.id, n)
      walk(n.children ?? [])
    }
  }
  walk(permTree.value)
  return map
})

/**
 * 节点右侧的权限码灰字。
 * 【判据】用结构性字段 `permType`，不要用「permCode 是否为空」这种数据形状去猜：
 *   目录（permType === 1）是导航分组、没有可授予的权限码，不显示；
 *   菜单（2）/ 按钮（3）正常显示。
 * 真实后端的目录 permCode 是 `dir:base` 这类非空值，若不按 permType 拦，目录行会多出一个灰字。
 */
function permCodeText(node: unknown): string {
  const n = node as PermissionTreeVO
  return n.permType === 1 ? '' : (n.permCode ?? '')
}

/**
 * 【提交口径】界面勾了什么就原样提交什么，这里只是「全部节点 id」的集合，
 * 供「全选」用，**不再承担过滤职责**。
 *
 * 为什么不按 permCode 过滤：这个判据是拿数据形状去猜语义，而两套数据形状是反的——
 * mock 的目录节点 permCode='' 、真实后端的目录节点 permCode='dir:base'（非空）。
 * 同一份前端在两套数据下行为不一致，注释里写的理由在真实后端上也不成立。
 * 目录节点是否保留由后端裁决，前端只按 body.code 分支（D46），不预判、不静默丢。
 */
const allNodeIds = computed(() => [...nodeMap.value.keys()])

/** 已勾选项数（目录节点也计入，与提交的内容保持同一口径） */
const checkedCount = ref(0)

function syncChecked(): void {
  const keys = treeRef.value?.getCheckedKeys(false) ?? []
  checkedCount.value = keys.length
}

/** 取当前勾选的 id 列表，原样提交（D47：统一转 string 数组） */
function collectCheckedIds(): string[] {
  const keys = treeRef.value?.getCheckedKeys(false) ?? []
  return keys.map((k) => String(k))
}

async function loadTreeIfNeeded(): Promise<void> {
  if (permLoaded.value) {
    await nextTick()
    return
  }
  permFirstLoading.value = true
  permError.value = false
  try {
    permTree.value = await fetchPermissionTree()
    permLoaded.value = true
    // 等树渲染完再回填勾选，否则 treeRef 还是 undefined
    await nextTick()
  } catch (e) {
    permError.value = true
    throw e
  } finally {
    permFirstLoading.value = false
  }
}

async function loadRolePermissions(): Promise<void> {
  const roleId = activeRoleId.value
  if (!roleId) return
  permLoading.value = true
  permError.value = false
  try {
    const res = await fetchRolePermissions(roleId)
    await nextTick()
    // 回显只用 setCheckedKeys 这一条路径（不混用 default-checked-keys），
    // 且 D47 保证 permissionIds 与 node-key 同为 string，不会被 setCheckedKeys 静默忽略。
    treeRef.value?.setCheckedKeys(res.permissionIds, false)
    syncChecked()
  } catch {
    permError.value = true
  } finally {
    permLoading.value = false
  }
}

async function selectRole(roleId: string): Promise<void> {
  if (!roleId) return
  activeRoleId.value = roleId
  try {
    await loadTreeIfNeeded()
    await loadRolePermissions()
  } catch {
    // 权限树/角色权限任一失败，弹窗与列表都已切到错误态，这里不再叠加提示
  }
}

function toggleAll(checked: boolean): void {
  treeRef.value?.setCheckedKeys(checked ? allNodeIds.value : [], false)
  syncChecked()
}

async function savePermissions(): Promise<void> {
  const roleId = activeRoleId.value
  if (!roleId) return
  const permissionIds = collectCheckedIds()

  savingPerm.value = true
  try {
    await updateRolePermissions(roleId, { permissionIds })
    ElMessage.success(`${activeRoleName.value}权限已保存`)
    // 保存后再拉一次服务端结果回填，保证界面与库里一致（#69 是全量覆盖，回读最稳）
    await loadRolePermissions()
  } catch {
    // 409（管理员基础权限被清空）/ 403 由 request.ts 原样提示
  } finally {
    savingPerm.value = false
  }
}

/* ------------------------------------------------------------------ */
/* 生命周期                                                            */
/* ------------------------------------------------------------------ */

watch(activeTab, async (tab) => {
  if (tab !== 'role') return
  await loadRolesQuiet()
  if (!activeRoleId.value && roles.value.length) {
    await selectRole(roles.value[0].id)
  }
})

onMounted(() => {
  window.addEventListener('resize', syncViewport)
  void loadRolesQuiet()
  void loadStats()
  void loadList()
})

onBeforeUnmount(() => {
  window.removeEventListener('resize', syncViewport)
})
</script>

<style scoped>
/* ==========================================================================
 * 样式口径（全部走 design-spec 的 CSS 变量，本文件不出现硬编码色值）
 *   §5.3 KPI 卡：112px 高 / 20px 内距 / 图标块 40×40 圆角 10
 *   §5.4 表格：表头 44px、行内边距 12×16、操作列固定右 260px
 *   §2.2 状态标签：24px 高 / 6px 圆角 / 12px 字 / 左侧 6px 圆点 + 文字
 * ========================================================================== */

.user-page {
  max-width: 1440px;
}

.user-page__head {
  margin-bottom: var(--es-space-4);
}

.user-page__title {
  font-size: 20px;
  line-height: 28px;
  font-weight: 600;
  color: var(--es-gray-700);
}

.user-page__sub {
  margin-top: var(--es-space-1);
  font-size: 13px;
  line-height: 20px;
  color: var(--es-gray-400);
}

.user-page__retry {
  margin-left: var(--es-space-2);
  font-size: 13px;
}

/* ---------------- KPI 概览 ---------------- */
.user-page__kpis {
  display: grid;
  grid-template-columns: repeat(4, minmax(0, 1fr));
  gap: var(--es-space-4);
  margin-bottom: var(--es-space-6);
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
  letter-spacing: -0.4px;
  color: var(--es-gray-900);
  text-align: left;
}

.kpi__hint {
  margin-top: var(--es-space-2);
  font-size: 12px;
  line-height: 18px;
  color: var(--es-gray-400);
}

/* ---------------- Tabs ---------------- */
.user-page__tabs :deep(.el-tabs__header) {
  margin-bottom: var(--es-space-4);
}

.user-page__tabs :deep(.el-tabs__item) {
  font-size: 14px;
  font-weight: 500;
}

/* ---------------- 筛选区（§5.5.5 紧凑排列） ---------------- */
.user-filter {
  padding: var(--es-space-4) var(--es-card-pad) 0;
  margin-bottom: var(--es-space-4);
}

.user-filter :deep(.el-col) {
  margin-bottom: var(--es-space-4);
}

.user-filter :deep(.el-input__wrapper),
.user-filter :deep(.el-select__wrapper) {
  height: 34px;
}

.user-filter__actions {
  display: flex;
  gap: var(--es-space-2);
  padding-bottom: var(--es-space-4);
}

/* ---------------- 表格（§5.4） ---------------- */
.user-table {
  padding: var(--es-space-4);
}

.user-table__head {
  display: flex;
  align-items: center;
  justify-content: space-between;
  margin-bottom: var(--es-space-4);
}

.user-table :deep(.el-table th.el-table__cell) {
  height: 44px;
  padding: 0 var(--es-space-4);
  font-size: 13px;
  font-weight: 500;
  color: var(--es-gray-500);
}

.user-table :deep(.el-table td.el-table__cell) {
  padding: 12px var(--es-space-4);
}

.user-table__dim {
  color: var(--es-gray-400);
}

.user-table__time {
  font-size: 13px;
  font-variant-numeric: tabular-nums;
}

.user-table__ops {
  display: flex;
  align-items: center;
  gap: var(--es-space-1);
}

.user-table__divider {
  width: 1px;
  height: 12px;
  background: var(--es-gray-100);
  margin: 0 var(--es-space-1);
}

.user-table__pager {
  display: flex;
  justify-content: flex-end;
  padding-top: var(--es-space-3);
}

.user-table__empty {
  padding: var(--es-space-10) 0;
  text-align: center;
}

.user-table__empty-title {
  font-size: 14px;
  font-weight: 600;
  color: var(--es-gray-600);
}

.user-table__empty-sub {
  margin-top: var(--es-space-2);
  font-size: 13px;
  color: var(--es-gray-400);
}

/* 状态 / 角色标签样式已统一到 styles/index.scss §8（全局唯一真源），此处不再重复定义 */

/* ---------------- 角色列表 ---------------- */
.role-pane {
  padding: var(--es-space-4);
}

.role-pane__sub,
.perm-pane__sub {
  margin-top: var(--es-space-1);
  font-size: 13px;
  line-height: 20px;
  color: var(--es-gray-400);
}

.role-pane__error {
  display: flex;
  align-items: center;
  gap: var(--es-space-2);
  padding: var(--es-space-6) 0;
  font-size: 13px;
  color: var(--es-gray-400);
}

.role-list {
  display: flex;
  flex-direction: column;
  gap: var(--es-space-2);
  margin-top: var(--es-space-4);
}

.role-item {
  padding: var(--es-space-3);
  border: 1px solid var(--es-border);
  border-radius: var(--es-radius-md);
  cursor: pointer;
  transition: border-color 0.2s, background 0.2s, box-shadow 0.2s;
}

.role-item:hover {
  border-color: var(--es-primary);
  box-shadow: var(--es-shadow-card-hover);
}

.role-item.is-active {
  background: var(--es-primary-bg);
  border-color: var(--es-primary-border);
}

.role-item__top {
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: var(--es-space-2);
}

.role-item__name {
  font-size: 14px;
  font-weight: 600;
  color: var(--es-gray-700);
}

.role-item.is-active .role-item__name {
  color: var(--es-primary-text);
}

.role-item__code {
  font-size: 12px;
  color: var(--es-gray-400);
  font-variant-numeric: tabular-nums;
}

.role-item__desc {
  margin-top: var(--es-space-1);
  font-size: 12px;
  line-height: 18px;
  color: var(--es-gray-400);
}

/* ---------------- 权限树 ---------------- */
.perm-pane {
  padding: var(--es-space-4);
}

.perm-pane__head {
  display: flex;
  align-items: flex-start;
  justify-content: space-between;
  gap: var(--es-space-4);
  flex-wrap: wrap;
  margin-bottom: var(--es-space-4);
}

.perm-pane__ops {
  display: flex;
  align-items: center;
  gap: var(--es-space-2);
}

.perm-pane__count {
  font-size: 13px;
  color: var(--es-gray-400);
}

.perm-pane__count-num {
  display: inline-block;
  margin: 0 2px;
  color: var(--es-primary-text);
  text-align: unset;
}

.perm-node {
  display: inline-flex;
  align-items: center;
  gap: var(--es-space-2);
  min-width: 0;
}

.perm-node__name {
  font-size: 14px;
  color: var(--es-gray-600);
}

.perm-node__code {
  font-size: 12px;
  color: var(--es-gray-300);
  font-variant-numeric: tabular-nums;
}

.perm-tree :deep(.el-tree-node__content) {
  height: 36px;
  border-radius: var(--es-radius-xs);
}

/* ---------------- 表单 / 确认弹窗 ---------------- */
.user-form__hint {
  margin-top: var(--es-space-1);
  font-size: 12px;
  line-height: 18px;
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

/* ---------------- 错误态 ---------------- */
.user-error {
  display: flex;
  flex-direction: column;
  align-items: center;
  gap: var(--es-space-3);
  padding: var(--es-space-10) var(--es-space-6);
  text-align: center;
}

.user-error__icon {
  color: var(--es-warning);
}

.user-error__text {
  color: var(--es-gray-500);
}

/* ---------------- 响应式（§7.2 / §7.4） ---------------- */
@media (max-width: 1279px) {
  .user-page__kpis {
    grid-template-columns: repeat(2, minmax(0, 1fr));
  }
}

@media (max-width: 767px) {
  .user-page__kpis {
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

  .perm-pane__head {
    flex-direction: column;
  }

  .perm-pane__ops {
    width: 100%;
    flex-wrap: wrap;
  }
}

@media (max-width: 479px) {
  .user-page__kpis {
    grid-template-columns: minmax(0, 1fr);
  }
}
</style>
