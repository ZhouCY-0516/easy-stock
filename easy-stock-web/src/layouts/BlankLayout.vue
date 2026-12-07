<!--
  layouts/BlankLayout.vue
  ---------------------------------------------------------------------------
  空白布局：只提供一个干净的路由出口，不渲染顶栏 / 侧边栏。
  用于 P01 登录页与 403 / 404 这类「不该出现系统导航」的页面。

  与 BasicLayout 的分工：
    - BlankLayout：匿名页、错误页（页面自带全屏排版）
    - BasicLayout：登录后全部业务页（白顶栏 + 左侧导航 + 灰蓝内容区）
-->
<template>
  <div class="es-blank">
    <router-view />
  </div>
</template>

<script setup lang="ts">
// 无需脚本逻辑：本组件只做布局壳
</script>

<style scoped>
.es-blank {
  min-height: 100vh;
  background: var(--es-page-bg);
}
</style>
