<!--
  views/error/403.vue —— 无权限页 `/403`
  ---------------------------------------------------------------------------
  由路由守卫第 4 步跳入（**不是 404**）：已登录、token 有效，
  但 `to.meta.roles` 不含当前角色码时进这里，并 Toast「当前角色无此操作权限，请联系系统管理员」。

  【D44】本页不提供任何「查看操作日志」的入口（操作日志接口与页面本期不存在）。
-->
<template>
  <div class="err">
    <div class="es-card err__card">
      <el-icon :size="48" class="err__icon"><Lock /></el-icon>
      <h1 class="err__code">403</h1>
      <p class="err__title">当前角色无此操作权限，请联系系统管理员</p>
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
  color: var(--es-warning);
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
