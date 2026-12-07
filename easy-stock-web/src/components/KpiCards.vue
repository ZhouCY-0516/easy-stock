<!--
  components/KpiCards.vue —— P11 / P12 / P14 共用的 KPI 概览卡片行

  设计规范（design-spec §1.1 / §1.2 / §4）：
  - 白卡 + 1px 描边 + 14px 圆角 + 极浅投影，卡片铺满容器宽度（左右不留大空白）
  - 色彩只出现在「指标图标色块」上：蓝 / 绿 / 橙 / 紫 / 红各自独立，不用素色
  - 数字等宽右对齐（.es-num），单位作为副文而不是塞进数字里
  - 响应式：≥1280 四列；768–1279 两列；<768 两列（手机仍可一屏看到 4 个指标）

  本组件只管展示，数值由页面给；**不从 store 里取数**，也不做格式化以外的计算，
  以便三个页面各自决定 KPI 的来源（后端下发 / 当前页汇总）。
-->
<template>
  <section class="kpi-grid" aria-label="指标概览">
    <article
      v-for="card in cards"
      :key="card.label"
      class="kpi-card"
      :class="`kpi-card--${card.tone}`"
    >
      <span class="kpi-card__icon" aria-hidden="true">
        <el-icon :size="20"><component :is="ICON_MAP[card.icon]" /></el-icon>
      </span>
      <div class="kpi-card__body">
        <p class="kpi-card__label">{{ card.label }}</p>
        <p class="kpi-card__value es-num">{{ card.value }}</p>
        <p v-if="card.sub" class="kpi-card__sub">{{ card.sub }}</p>
      </div>
    </article>
  </section>
</template>

<script setup lang="ts">
import {
  Box,
  WarningFilled,
  Tickets,
  Finished,
  Coin,
  TrendCharts,
  Refresh,
} from '@element-plus/icons-vue'

import type { KpiCard } from './kpi'

defineProps<{ cards: KpiCard[] }>()

const ICON_MAP = {
  box: Box,
  warning: WarningFilled,
  tickets: Tickets,
  finished: Finished,
  coin: Coin,
  trend: TrendCharts,
  refresh: Refresh,
}
</script>

<style scoped>
.kpi-grid {
  display: grid;
  grid-template-columns: repeat(4, minmax(0, 1fr));
  gap: var(--es-space-4);
  margin-bottom: var(--es-space-4);
}

.kpi-card {
  display: flex;
  gap: var(--es-space-3);
  align-items: flex-start;
  min-width: 0;
  padding: var(--es-space-4);
  background: var(--es-card-bg);
  border: 1px solid var(--es-border);
  border-radius: var(--es-radius-card);
  box-shadow: var(--es-shadow-card);
}

.kpi-card__icon {
  display: inline-flex;
  flex: 0 0 40px;
  align-items: center;
  justify-content: center;
  width: 40px;
  height: 40px;
  border-radius: var(--es-radius-md);
}

.kpi-card__body {
  min-width: 0;
}

.kpi-card__label {
  margin: 0;
  font-size: 13px;
  line-height: 20px;
  color: var(--es-gray-400);
}

.kpi-card__value {
  margin: 2px 0 0;
  font-size: 24px;
  line-height: 32px;
  font-weight: 600;
  color: var(--es-gray-900);
  font-variant-numeric: tabular-nums;
  overflow-wrap: anywhere;
}

.kpi-card__sub {
  margin: 2px 0 0;
  font-size: 12px;
  line-height: 18px;
  color: var(--es-gray-400);
}

/* 色块用浅底 + 深色图标，不用白字压亮色（design-spec §1.5 硬规则） */
.kpi-card--blue .kpi-card__icon {
  color: var(--es-info-text);
  background: var(--es-info-bg);
}
.kpi-card--green .kpi-card__icon {
  color: var(--es-success-text);
  background: var(--es-success-bg);
}
.kpi-card--orange .kpi-card__icon {
  color: var(--es-warning-text);
  background: var(--es-warning-bg);
}
.kpi-card--purple .kpi-card__icon {
  color: var(--es-accent-purple-text);
  background: var(--es-accent-purple-bg);
}
/* 青色：P16 毛利率卡（<10% 时页面改用 orange tone） */
.kpi-card--cyan .kpi-card__icon {
  color: var(--es-accent-cyan-text);
  background: var(--es-accent-cyan-bg);
}
.kpi-card--red .kpi-card__icon {
  color: var(--es-danger-text);
  background: var(--es-danger-bg);
}

@media (max-width: 1279px) {
  .kpi-grid {
    grid-template-columns: repeat(2, minmax(0, 1fr));
  }
}

@media (max-width: 480px) {
  .kpi-card {
    gap: var(--es-space-2);
    padding: var(--es-space-3);
  }
  .kpi-card__value {
    font-size: 20px;
    line-height: 28px;
  }
}
</style>
