<!--
  layouts/SidebarMenu.vue
  ---------------------------------------------------------------------------
  侧边导航菜单（BasicLayout 的子组件，移动端抽屉也复用它）。

  规格（design-spec §4.2）：
    - Logo 区 56px 高（侧栏从**全宽顶栏的下沿**起，故 Logo 区是侧栏的第一行，
      不再与顶栏拼 T 字），padding-left 20px，24×24 图标 + 「存易通」16px/600，间距 8px
    - 菜单项高 40px，外边距 4px 12px，内边距 0 12px，圆角 8px，图标 18×18 与文字间距 8px
    - 一级文字 14px/22px/500，二级 14px/22px/400 并额外缩进 20px
    - 三档状态（底 / 文字 / 图标，色值见 tokens.css）：
      默认 透明 / gray-500 / gray-400；悬停 gray-50 / gray-700 / gray-500；
      选中 primary-bg / primary-text / primary
    - 无权限的项**不渲染**（v-if，不做置灰 —— design-spec §9-15）

  【D44】本组件只渲染传入的 menus；后端不下发操作日志相关菜单，就不会出现该项。
  【无障碍】el-menu 自带 role=menubar；折叠态的一级项靠 el-menu 的 Tooltip 出文字。
-->
<template>
  <div class="es-menu">
    <!-- Logo 区：与顶栏同高，构成 T 字骨架 -->
    <div class="es-menu__logo">
      <el-icon :size="24" class="es-menu__logo-icon"><Box /></el-icon>
      <span v-if="!collapsed" class="es-menu__logo-text">存易通</span>
    </div>

    <el-menu
      class="es-menu__el"
      :default-active="activePath"
      :collapse="collapsed"
      :collapse-transition="false"
      router
      unique-opened
    >
      <template v-for="item in menus" :key="item.id">
        <!-- 有子级：目录 -->
        <el-sub-menu v-if="item.children.length" :index="item.path">
          <template #title>
            <el-icon><component :is="item.icon" /></el-icon>
            <span>{{ item.title }}</span>
          </template>
          <el-menu-item
            v-for="child in item.children"
            :key="child.id"
            :index="child.path"
            @click="emit('navigate')"
          >
            {{ child.title }}
          </el-menu-item>
        </el-sub-menu>

        <!-- 无子级：叶子菜单（如「工作台」） -->
        <el-menu-item v-else :index="item.path" @click="emit('navigate')">
          <el-icon><component :is="item.icon" /></el-icon>
          <template #title>{{ item.title }}</template>
        </el-menu-item>
      </template>
    </el-menu>
  </div>
</template>

<script setup lang="ts">
import { computed } from 'vue'
import { useRoute } from 'vue-router'

interface MenuItem {
  id: string
  title: string
  path: string
  icon: string
  children: MenuItem[]
}

const props = withDefaults(
  defineProps<{
    menus: MenuItem[]
    /** 折叠态：只留 24×24 图标，hover 弹 Tooltip（el-menu 自带） */
    collapsed?: boolean
  }>(),
  { collapsed: false },
)

const emit = defineEmits<{ navigate: [] }>()

const route = useRoute()

/** 当前高亮：优先完整路径，其次按一级分组高亮（如 /base/product 高亮「基础档案」） */
const activePath = computed(() => {
  const full = route.path
  const hit = props.menus.some((m) => m.path === full)
  if (hit) return full
  const parent = props.menus.find(
    (m) => full.startsWith(`${m.path}/`) || m.children.some((c) => c.path === full),
  )
  return parent?.path ?? full
})
</script>

<style scoped>
.es-menu {
  display: flex;
  flex-direction: column;
  height: 100%;
  background: var(--es-gray-0);
}

.es-menu__logo {
  display: flex;
  align-items: center;
  gap: var(--es-space-2);
  height: var(--es-topbar-h);
  min-height: var(--es-topbar-h);
  padding-left: var(--es-space-5);
  color: var(--es-gray-700);
}

.es-menu__logo-icon {
  color: var(--es-primary);
}

.es-menu__logo-text {
  font-size: 16px;
  font-weight: 600;
  letter-spacing: 0.5px;
}

.es-menu__el {
  flex: 1;
  border-right: none;
  padding: var(--es-space-2) 0;
  overflow-x: hidden;
}

/* 菜单项：高 40px、外边距 4px 12px、圆角 8px */
.es-menu__el :deep(.el-menu-item),
.es-menu__el :deep(.el-sub-menu__title) {
  height: 40px;
  line-height: 40px;
  margin: var(--es-space-1) var(--es-space-3);
  padding: 0 var(--es-space-3);
  border-radius: var(--es-radius-sm);
  font-size: 14px;
  font-weight: 500;
  color: var(--es-gray-500);
}

.es-menu__el :deep(.el-menu-item .el-icon),
.es-menu__el :deep(.el-sub-menu__title .el-icon) {
  font-size: 18px;
  margin-right: var(--es-space-2);
  color: var(--es-gray-400);
}

/* 悬停 */
.es-menu__el :deep(.el-menu-item:hover),
.es-menu__el :deep(.el-sub-menu__title:hover) {
  background: var(--es-gray-50);
  color: var(--es-gray-700);
}

.es-menu__el :deep(.el-menu-item:hover .el-icon),
.es-menu__el :deep(.el-sub-menu__title:hover .el-icon) {
  color: var(--es-gray-500);
}

/* 选中态：浅蓝底 + 主色深色文字 */
.es-menu__el :deep(.el-menu-item.is-active) {
  background: var(--es-primary-bg);
  color: var(--es-primary-text);
  font-weight: 500;
}

.es-menu__el :deep(.el-menu-item.is-active .el-icon) {
  color: var(--es-primary);
}

/* 二级：额外缩进 20px、字重回到 400 */
.es-menu__el :deep(.el-menu--inline .el-menu-item) {
  padding-left: 32px;
  font-weight: 400;
}
</style>
