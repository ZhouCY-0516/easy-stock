<!--
  views/error/404.vue —— 未找到页 `/404`
  ---------------------------------------------------------------------------
  两种进法：
    1. 路由守卫第 5 步：未匹配到任何路由记录；
    2. catch-all `/:pathMatch(.*)*` 兜底。
-->
<template>
  <div class="err">
    <div class="es-card err__card">
      <el-icon :size="48" class="err__icon"><WarningFilled /></el-icon>
      <h1 class="err__code">404</h1>
      <p class="err__title">页面不存在，请确认地址是否正确</p>
      <div class="err__actions">
        <el-button type="primary" @click="router.replace('/dashboard')">回到工作台</el-button>
        <el-button @click="router.back()">返回上一页</el-button>
      </div>
    </div>
  </div>
</template>

<script setup lang="ts">
import { useRouter } from 'vue-router'

const router = useRouter()
</script>

<style scoped>
.err {
  display: flex;
  align-items: center;
  justify-content: center;
  min-height: 100vh;
  padding: var(--es-space-6);
}

.err__card {
  width: 100%;
  max-width: 480px;
  display: flex;
  flex-direction: column;
  align-items: center;
  gap: var(--es-space-3);
  padding: var(--es-space-10) var(--es-space-6);
  text-align: center;
}

.err__icon {
  color: var(--es-gray-300);
}

.err__code {
  font-size: 40px;
  line-height: 48px;
  font-weight: 700;
  color: var(--es-gray-900);
  font-variant-numeric: tabular-nums;
}

.err__title {
  font-size: 14px;
  color: var(--es-gray-500);
}

.err__actions {
  display: flex;
  gap: var(--es-space-3);
  margin-top: var(--es-space-2);
}
</style>
