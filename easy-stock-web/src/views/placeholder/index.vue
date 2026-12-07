<!--
  views/placeholder/index.vue
  ---------------------------------------------------------------------------
  **骨架阶段的路由占位视图**，不是任何一个业务页面。

  为什么需要它：15 条路由在 router/index.ts 里**静态注册**（§3.4 不做 addRoute 动态注入），
  组件路径必须在编译期可解析。本次交付只实现 P01 登录 + P02 工作台骨架，
  其余 13 个业务页（P03–P17）若指向不存在的 .vue 文件，`vite build` 会直接失败。
  因此统一指向本占位页：路径可解析、构建能过、点击后明确告知「本页尚未实现」。

  业务页实现时只需把 router/index.ts 里对应的 `component: placeholder`
  换成 `() => import('@/views/xxx/index.vue')`，本文件即可删除。

  ⛔【D44】占位页里不列操作日志：本期没有操作日志页面，它也不是一条路由。
-->
<template>
  <div class="placeholder">
    <div class="es-card placeholder__card">
      <el-icon :size="40" class="placeholder__icon"><Tools /></el-icon>
      <h1 class="placeholder__title">{{ title }}</h1>
      <p class="placeholder__desc">
        本页属于业务实现范围，本次交付只搭工程骨架，尚未实现。
      </p>
      <dl class="placeholder__meta">
        <div>
          <dt>路由</dt>
          <dd>{{ path }}</dd>
        </div>
        <div>
          <dt>权限码</dt>
          <dd>{{ perm || '—' }}</dd>
        </div>
      </dl>
      <el-button type="primary" plain @click="router.push('/dashboard')">返回工作台</el-button>
    </div>
  </div>
</template>

<script setup lang="ts">
import { computed } from 'vue'
import { useRoute, useRouter } from 'vue-router'

const route = useRoute()
const router = useRouter()

const title = computed(() => (route.meta.title as string) || '页面')
const path = computed(() => route.path)
const perm = computed(() => (route.meta.perm as string) || '')
</script>

<style scoped>
.placeholder {
  display: flex;
  justify-content: center;
  padding-top: var(--es-space-10);
}

.placeholder__card {
  width: 100%;
  max-width: 560px;
  display: flex;
  flex-direction: column;
  align-items: center;
  gap: var(--es-space-3);
  padding: var(--es-space-10) var(--es-space-6);
  text-align: center;
}

.placeholder__icon {
  color: var(--es-gray-300);
}

.placeholder__title {
  font-size: 20px;
  font-weight: 600;
  color: var(--es-gray-700);
}

.placeholder__desc {
  font-size: 14px;
  color: var(--es-gray-400);
}

.placeholder__meta {
  display: flex;
  gap: var(--es-space-8);
  margin: var(--es-space-2) 0;
  font-size: 13px;
  color: var(--es-gray-400);
}

.placeholder__meta dt {
  font-weight: 500;
}

.placeholder__meta dd {
  margin: var(--es-space-1) 0 0;
  color: var(--es-gray-600);
  font-variant-numeric: tabular-nums;
}
</style>
