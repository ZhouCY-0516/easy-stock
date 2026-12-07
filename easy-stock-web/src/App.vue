<!--
  App.vue
  ---------------------------------------------------------------------------
  应用根组件：只挂一个 <router-view>，全局配置放在 ElConfigProvider。

  - `ElConfigProvider`：统一控件尺寸 default（design-spec：控件高 34px 由
    styles/tokens.css 与 element-override 落地，这里只管 size 与空态文案）；
    `button: { autoInsertSpace: false }` 关掉 EP 在两个中文之间自动插空格，
    否则「登 录」这类按钮会多出半角空格，与设计稿不一致。
  - 不在本文件里写任何业务：布局由 layouts/* 决定，页面由 views/* 决定。

  【T-C1 硬约束 1 · 中文语言包】
    切 Element Plus 按需引入后不再有 `app.use(ElementPlus, { locale: zhCn })`，
    中文文案改由这里的 `:locale="zhCn"` 下发（ElConfigProvider 通过 provide 注入，
    对所有后代组件生效，包括日期选择器 / 分页 / 表单校验提示）。
    zhCn 只从 `element-plus/es/locale/lang/zh-cn` 单独引入，不含任何组件代码，
    因此不会把整包拖回产物。
-->
<template>
  <el-config-provider :locale="zhCn" :size="'default'" :button="{ autoInsertSpace: false }">
    <router-view />
  </el-config-provider>
</template>

<script setup lang="ts">
// Element Plus 简体中文语言包（按需引入：只引这一个语言文件，不走 element-plus 整包）
import zhCn from 'element-plus/es/locale/lang/zh-cn'
</script>
