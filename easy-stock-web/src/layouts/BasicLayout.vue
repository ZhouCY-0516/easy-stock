<!--
  layouts/BasicLayout.vue
  ---------------------------------------------------------------------------
  登录后主框架：白色顶栏（56px，**全宽**）+ 左侧导航（240px / 折叠 64px）+ 浅灰蓝内容区。
  尺寸与配色全部取自 design-spec §4.1 / §5.7.1，色值一律 var(--es-*)。

  【顶栏位置的口径】§4.1 的 ASCII 骨架图与表格数值互斥，主理人裁定**以表格数值为准**：
    顶栏 full-width fixed（top/left/right:0）→ 内容区必须 padding-top:56px 避让它，
    若顶栏在侧栏右侧就不需要这个 padding-top，故判定 ASCII 图为示意、画错了。
    定位规则集中在 styles/index.scss 的 `.es-topbar / .es-sidebar / .es-content`，
    本组件只做「折叠态 class」的切换，不再重复声明定位。

  【§3.4 菜单来源】
    侧边导航**由后端返回的 menus 渲染**（MenuTreeVO），前端**不硬编码菜单**。
    menu.path 在静态路由表里找不到时**跳过该项**并 console.warn，
    避免一条脏数据导致整条菜单空白。
    ⛔【D44】后端不下发操作日志的权限码，本文件也不补「操作日志」菜单项 ——
      全站导航与顶栏下拉都不应出现「操作日志」。

  【响应式】三档都要有可用形态：
    - ≥1280px：侧栏展开 240px
    - 768–1279px：侧栏可手动折叠，内容区左右内边距 16px
    - <768px：侧栏改抽屉（el-drawer），顶栏汉堡按钮唤出，遮罩点击关闭
-->
<template>
  <div class="es-basic">
    <!-- ============ 顶栏：56px，白底 + 底部 1px 描边，fixed ============ -->
    <header class="es-topbar es-basic__topbar">
      <div class="es-basic__topbar-left">
        <button
          type="button"
          class="es-icon-btn"
          :aria-label="collapsed ? '展开侧边导航' : '收起侧边导航'"
          :title="collapsed ? '展开侧边导航' : '收起侧边导航'"
          @click="toggleSidebar"
        >
          <el-icon><Expand v-if="collapsed" /><Fold v-else /></el-icon>
        </button>
        <span class="es-basic__crumb">{{ currentTitle }}</span>
      </div>

      <div class="es-basic__topbar-right">
        <el-dropdown trigger="click" @command="onCommand">
          <button type="button" class="es-basic__user">
            <el-icon><UserFilled /></el-icon>
            <span class="es-basic__user-name">{{ displayName }}</span>
            <span class="es-basic__user-role">{{ userStore.userInfo?.roleName ?? '' }}</span>
            <el-icon><ArrowDown /></el-icon>
          </button>
          <template #dropdown>
            <el-dropdown-menu>
              <!-- ⛔ D44：这里没有「操作日志」入口，也不应有 -->
              <el-dropdown-item command="password">
                <el-icon><Lock /></el-icon>修改密码
              </el-dropdown-item>
              <el-dropdown-item command="logout" divided>
                <el-icon><SwitchButton /></el-icon>退出登录
              </el-dropdown-item>
            </el-dropdown-menu>
          </template>
        </el-dropdown>
      </div>
    </header>

    <!-- ============ 侧边导航：桌面固定，手机改抽屉 ============ -->
    <aside v-if="!isMobile" class="es-sidebar es-basic__sidebar" :class="{ 'is-collapse': collapsed }">
      <SidebarMenu :menus="menuItems" :collapsed="collapsed" />
    </aside>

    <el-drawer
      v-else
      v-model="drawerVisible"
      direction="ltr"
      size="240px"
      :with-header="false"
      class="es-basic__drawer"
    >
      <SidebarMenu :menus="menuItems" :collapsed="false" @navigate="drawerVisible = false" />
    </el-drawer>

    <!-- ============ 内容区：只有这里滚动 ============ -->
    <main class="es-content es-basic__content" :class="{ 'is-collapse': collapsed && !isMobile }">
      <div class="es-content__inner es-scroll es-basic__inner">
        <router-view v-slot="{ Component, route }">
          <!-- §3.5：meta.keepAlive 为 true 的页才缓存（分类 / 盘点 / 报表不缓存） -->
          <keep-alive v-if="route.meta.keepAlive">
            <component :is="Component" />
          </keep-alive>
          <component v-else :is="Component" />
        </router-view>
      </div>
    </main>

    <!-- ============ 修改密码（#4 PUT /api/auth/password，520px） ============ -->
    <el-dialog v-model="pwdVisible" title="修改密码" width="520px" :close-on-click-modal="false">
      <el-form
        ref="pwdFormRef"
        :model="pwdForm"
        :rules="pwdRules"
        label-width="88px"
        @submit.prevent
      >
        <el-form-item label="原密码" prop="oldPassword">
          <el-input
            v-model="pwdForm.oldPassword"
            type="password"
            show-password
            autocomplete="current-password"
            placeholder="请输入原密码"
          />
        </el-form-item>
        <el-form-item label="新密码" prop="newPassword">
          <el-input
            v-model="pwdForm.newPassword"
            type="password"
            show-password
            autocomplete="new-password"
            placeholder="6-20 位"
          />
        </el-form-item>
        <el-form-item label="确认新密码" prop="confirmPassword">
          <el-input
            v-model="pwdForm.confirmPassword"
            type="password"
            show-password
            autocomplete="new-password"
            placeholder="请再次输入新密码"
          />
        </el-form-item>
      </el-form>
      <template #footer>
        <el-button @click="pwdVisible = false">取消</el-button>
        <el-button type="primary" :loading="pwdSubmitting" @click="submitPassword">确定</el-button>
      </template>
    </el-dialog>
  </div>
</template>

<script setup lang="ts">
import { computed, onBeforeUnmount, onMounted, reactive, ref } from 'vue'
import { useRoute, useRouter } from 'vue-router'
// ElMessage 由 unplugin-auto-import + ElementPlusResolver 按需引入（含 message 样式）；
// 这里只留**纯类型**导入，类型不进运行时产物。
import type { FormInstance, FormRules } from 'element-plus'
import SidebarMenu from './SidebarMenu.vue'
import { useUserStore } from '@/stores/user'
import { changePassword } from '@/api/auth'

/** 菜单项经规范化后的形状：path 一定有值（无 path 的脏数据在 computed 里被跳过） */
interface MenuItem {
  id: string
  title: string
  path: string
  icon: string
  children: MenuItem[]
}

const route = useRoute()
const router = useRouter()
const userStore = useUserStore()

/* ------------------------------ 布局状态 ------------------------------ */

const collapsed = ref(false)
const drawerVisible = ref(false)
const isMobile = ref(false)

/** 断点：<768px 视为手机，侧栏改抽屉 */
const MOBILE_QUERY = '(max-width: 767px)'
let media: MediaQueryList | null = null

function syncViewport(): void {
  isMobile.value = window.matchMedia(MOBILE_QUERY).matches
}

function onMediaChange(e: MediaQueryListEvent): void {
  isMobile.value = e.matches
  if (!isMobile.value) drawerVisible.value = false
}

function toggleSidebar(): void {
  if (isMobile.value) drawerVisible.value = true
  else collapsed.value = !collapsed.value
}

onMounted(() => {
  media = window.matchMedia(MOBILE_QUERY)
  syncViewport()
  media.addEventListener('change', onMediaChange)
})

onBeforeUnmount(() => {
  media?.removeEventListener('change', onMediaChange)
})

/* ------------------------------ 菜单数据 ------------------------------ */

/**
 * 后端 menus → 本地菜单项。
 * 【§3.4 容错】path 为空 / 在静态路由表里查不到 → 跳过并 console.warn，不影响其它项。
 * 【D44】这里不做任何「补一个操作日志」的兜底：后端不下发就是不显示。
 *
 * 【⚠ 顺序不能反：先递归 children，再判断 path】
 *   目录节点（permType=1，permCode `dir:xxx`）**后端不下发 path**，`path` 是 `null`。
 *   如果先写 `if (!path) return []`，每个目录都会连同它整棵子树被丢掉——
 *   真后端下侧栏只剩「工作台」一项（`/dashboard` 是唯一自带 path 的顶级节点）。
 *   mock 的目录恰好带了 path（`/base` 之类），所以本地开发时看不出这个 bug，
 *   这也是一路截图验收没暴露它的原因。
 *
 *   因此：**目录节点不参与路由表检查**（`/base` 是合成路径，一查必被丢），
 *   它的 `el-sub-menu` index 用**第一个子项的 path**（唯一、非空、不参与跳转）。
 */
const menuItems = computed<MenuItem[]>(() => {
  const normalize = (nodes: unknown[]): MenuItem[] =>
    (nodes ?? []).flatMap((raw) => {
      const node = raw as {
        id?: string
        permName?: string
        path?: string | null
        icon?: string | null
        children?: unknown[]
      }

      // ① 先把子级递归出来（顺序是这条修复的核心）
      const children = normalize(node.children ?? [])
      const path = node.path ?? ''

      // ② 目录：有可见子级就渲染成 el-sub-menu，path 借用第一个子项
      if (children.length) {
        return [
          {
            id: node.id ?? children[0].path,
            title: node.permName ?? children[0].title,
            path: children[0].path,
            icon: node.icon || 'Menu',
            children,
          },
        ]
      }

      // ③ 叶子：必须有 path，且必须在静态路由表里注册过（避免点了跳 404）
      //    note: router.resolve 才是按 path 查；hasRoute 查的是 name，不要混用
      if (!path) {
        // 走到这里说明它本来是个目录、但子项全被裁掉了（如 SALES 的「采购管理」）：
        // 没有可见子项的目录不渲染，这是期望行为，只留一行 warn 便于排查。
        console.warn('[BasicLayout] 菜单项缺少 path 且没有可见子项，已跳过：', node.permName)
        return []
      }
      if (!router.resolve(path).matched.length) {
        console.warn('[BasicLayout] 菜单路径未在路由表中注册，已跳过：', path)
        return []
      }
      return [
        {
          id: node.id ?? path,
          title: node.permName ?? path,
          path,
          icon: node.icon || 'Menu',
          children: [],
        },
      ]
    })

  return normalize(userStore.menus)
})

const currentTitle = computed(() => (route.meta.title as string) || '存易通')
const displayName = computed(
  () => userStore.userInfo?.realName || userStore.userInfo?.username || '未登录',
)

/* ------------------------------ 顶栏下拉 ------------------------------ */

const pwdVisible = ref(false)
const pwdSubmitting = ref(false)
const pwdFormRef = ref<FormInstance>()
const pwdForm = reactive({ oldPassword: '', newPassword: '', confirmPassword: '' })

const pwdRules: FormRules = {
  oldPassword: [{ required: true, message: '请输入原密码', trigger: 'blur' }],
  newPassword: [
    { required: true, message: '请输入新密码', trigger: 'blur' },
    { min: 6, max: 20, message: '新密码长度须为 6-20 位', trigger: 'blur' },
  ],
  confirmPassword: [
    { required: true, message: '请再次输入新密码', trigger: 'blur' },
    {
      validator: (_rule, value, callback) => {
        if (value !== pwdForm.newPassword) callback(new Error('两次输入的新密码不一致'))
        else callback()
      },
      trigger: 'blur',
    },
  ],
}

function onCommand(command: string): void {
  if (command === 'password') openPassword()
  if (command === 'logout') doLogout()
}

function openPassword(): void {
  pwdForm.oldPassword = ''
  pwdForm.newPassword = ''
  pwdForm.confirmPassword = ''
  pwdVisible.value = true
}

async function submitPassword(): Promise<void> {
  const form = pwdFormRef.value
  if (!form) return
  try {
    await form.validate()
  } catch {
    return
  }
  pwdSubmitting.value = true
  try {
    // 旧密码错误 / 新旧相同都由后端返回 409，拦截器原样弹提示（D46）
    await changePassword({
      oldPassword: pwdForm.oldPassword,
      newPassword: pwdForm.newPassword,
    })
    ElMessage.success('密码修改成功，请牢记新密码')
    pwdVisible.value = false
  } catch {
    // 失败文案已由 request.ts 统一弹出，这里不重复提示
  } finally {
    pwdSubmitting.value = false
  }
}

async function doLogout(): Promise<void> {
  await userStore.logout()
  router.replace({ path: '/login' })
}
</script>

<style scoped>
/*
 * design-spec §4.1（主理人裁定：以表格数值为准，ASCII 骨架图为示意、画错了）：
 *   顶栏**全宽** fixed 压在顶部（top/left/right:0、高 56px、z-index 1000），
 *   侧栏从顶栏下沿起，内容区 padding-top:56px 避让顶栏、margin-left 让位侧栏。
 * 因此这里不再给顶栏设 left 偏移，三档宽度下顶栏都是全宽。
 */
.es-basic__topbar {
  display: flex;
  align-items: center;
  justify-content: space-between;
  padding: 0 var(--es-space-4);
}

.es-basic__topbar-left {
  display: flex;
  align-items: center;
  gap: var(--es-space-3);
  min-width: 0;
}

.es-basic__crumb {
  font-size: 14px;
  font-weight: 500;
  color: var(--es-gray-700);
  white-space: nowrap;
  overflow: hidden;
  text-overflow: ellipsis;
}

.es-icon-btn {
  display: inline-flex;
  align-items: center;
  justify-content: center;
  width: 32px;
  height: 32px;
  border: none;
  border-radius: var(--es-radius-sm);
  background: transparent;
  color: var(--es-gray-500);
  cursor: pointer;
  transition: background 0.2s, color 0.2s;
}

.es-icon-btn:hover {
  background: var(--es-gray-50);
  color: var(--es-gray-700);
}

.es-basic__topbar-right {
  display: flex;
  align-items: center;
  gap: var(--es-space-2);
}

.es-basic__user {
  display: inline-flex;
  align-items: center;
  gap: var(--es-space-2);
  height: 36px;
  padding: 0 var(--es-space-3);
  border: 1px solid var(--es-border);
  border-radius: var(--es-radius-pill);
  background: var(--es-gray-0);
  color: var(--es-gray-600);
  font-size: 14px;
  cursor: pointer;
}

.es-basic__user:hover {
  border-color: var(--es-border-strong);
  background: var(--es-gray-25);
}

.es-basic__user-name {
  font-weight: 500;
  color: var(--es-gray-700);
}

.es-basic__user-role {
  font-size: 12px;
  color: var(--es-gray-400);
}

/*
 * 侧边栏从顶栏下沿（56px）起，由 styles/index.scss 的 `.es-sidebar` 统一定义，
 * 本组件不再覆盖它的定位，避免两处口径打架。
 */
.es-basic__inner {
  /* design-spec §4.1：只有内容区滚动，顶栏与侧边栏永不滚动 */
  height: calc(100vh - var(--es-topbar-h));
}

/* 手机档：抽屉里的菜单铺满 */
.es-basic__drawer :deep(.el-drawer__body) {
  padding: 0;
}

@media (max-width: 767px) {
  /* 手机档：侧栏改抽屉（顶栏仍全宽），内容区不再为侧栏让位 */
  .es-basic__content,
  .es-basic__content.is-collapse {
    margin-left: 0;
  }

  .es-basic__user-role {
    display: none;
  }
}
</style>
