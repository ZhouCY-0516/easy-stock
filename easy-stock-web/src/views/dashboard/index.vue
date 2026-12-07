<!--
  views/dashboard/index.vue —— P02 工作台 `/dashboard`
  ---------------------------------------------------------------------------
  本次交付范围：**KPI 概览卡骨架**。图表（近 7 日趋势折线 / 热销 TOP 横向柱）
  属于 components/charts/* 的活，骨架阶段先用等宽数字列表占位，等图表组件落地再替换。

  ① 接口：#5 GET /api/dashboard/summary（权限 dashboard:view），一次性拿全 KPI / 趋势 / 热销 / 待办。
  ② 【BR-70-1】summary 严禁前端计算，本页只渲染后端聚合结果。

  ③ 【D45 · 无权限字段是 null 不是 0】
     - `monthProfit` 非 ADMIN 为 null → **整张卡不渲染**（不是 ¥0.00、不是破折号、不留空白格）
     - `stockTotalAmount` 仅 SALES 为 null → 同上
     判空一律写 `!== null`，禁止用空值合并或短路把 null 兜成数字 0。

  ④ 【§13.3 自检 #14】页面里**不按角色码硬判**（不出现把角色码与管理员常量直接比较的写法）：
     卡片的显隐由「字段是否为 null」+「权限码」两件事决定，角色调整时后端改口径即可，前端零改动。

  ⑤ 三态：首次加载骨架；#5 失败时整页错误块 + 「重试」（重发同一请求）。
-->
<template>
  <div class="dashboard">
    <h1 class="dashboard__title">工作台</h1>

    <!-- ============ 加载中 ============ -->
    <div v-if="loading" class="dashboard__grid">
      <div v-for="n in 4" :key="n" class="es-card">
        <el-skeleton animated>
          <template #template>
            <el-skeleton-item variant="text" style="width: 40%" />
            <el-skeleton-item variant="h1" style="width: 60%; margin-top: 12px" />
          </template>
        </el-skeleton>
      </div>
    </div>

    <!-- ============ 加载失败：整页错误块 + 重试 ============ -->
    <div v-else-if="error" class="es-card dashboard__error">
      <el-icon :size="32" class="dashboard__error-icon"><WarningFilled /></el-icon>
      <p class="dashboard__error-text">加载失败，请检查网络后重试</p>
      <el-button @click="load">重试</el-button>
    </div>

    <!-- ============ 正常 ============ -->
    <template v-else>
      <!-- 欢迎条（§8.2 ① WelcomeBar） -->
      <div class="es-card dashboard__welcome">
        <div>
          <p class="dashboard__hello">{{ greeting }}，{{ userStore.realName || '同学' }}</p>
          <p class="dashboard__hello-sub">
            今日已有 {{ qty(summary?.todayOrderCount ?? null) }} 张出库单完成审核
          </p>
        </div>
        <el-tag type="info" effect="plain" size="small">
          {{ userStore.userInfo?.roleName || '未登录' }}
        </el-tag>
      </div>

      <!-- KPI 卡：字段为 null 的整张不渲染（D45） -->
      <div class="dashboard__grid">
        <div
          v-for="card in cards"
          :key="card.key"
          class="es-card dashboard__kpi"
          :class="`dashboard__kpi--${card.tone}`"
          :role="card.to ? 'button' : undefined"
          :tabindex="card.to ? 0 : undefined"
          @click="card.to && go(card.to)"
          @keyup.enter="card.to && go(card.to)"
        >
          <p class="dashboard__kpi-label">{{ card.label }}</p>
          <p class="es-num dashboard__kpi-value">{{ card.value }}</p>
          <p v-if="card.hint" class="dashboard__kpi-hint">{{ card.hint }}</p>
        </div>
      </div>

      <!-- 近 7 日趋势（图表待 components/charts 落地，先用等宽数字列表占位） -->
      <div class="es-card dashboard__block">
        <div class="dashboard__block-head">
          <h2 class="es-card__title">近 7 日销售趋势</h2>
          <span class="dashboard__block-note">图表组件接入后替换为折线图</span>
        </div>
        <ul v-if="summary?.trend?.length" class="dashboard__trend">
          <li v-for="t in summary.trend" :key="t.date">
            <span class="dashboard__trend-date">{{ t.date }}</span>
            <span class="es-num dashboard__trend-amount">{{ moneyCn(t.amount) }}</span>
          </li>
        </ul>
        <p v-else class="dashboard__empty">暂无趋势数据</p>
      </div>

      <!-- 待办 -->
      <div class="es-card dashboard__block">
        <div class="dashboard__block-head">
          <h2 class="es-card__title">待办</h2>
        </div>
        <ul v-if="summary?.todoList?.length" class="dashboard__todo">
          <li v-for="todo in summary.todoList" :key="todo.type">
            <span class="dashboard__todo-title">{{ todo.title }}</span>
            <span class="es-num dashboard__todo-count">{{ qty(todo.count) }}</span>
            <el-button link type="primary" @click="go(todo.url)">去处理</el-button>
          </li>
        </ul>
        <p v-else class="dashboard__empty">当前没有待办事项</p>
      </div>
    </template>
  </div>
</template>

<script setup lang="ts">
import { computed, onMounted, ref } from 'vue'
import { useRouter } from 'vue-router'
import { fetchDashboardSummary } from '@/api/dashboard'
import type { DashboardSummaryVO } from '@/api/types'
import { useUserStore } from '@/stores/user'
import { moneyCn, qty } from '@/utils/format'

/** 一张 KPI 卡的渲染模型 */
interface KpiCard {
  key: string
  label: string
  value: string
  hint?: string
  /** blue / green / orange / purple / cyan，对应 design-spec §1.3 辅助色 */
  tone: 'blue' | 'green' | 'orange' | 'purple' | 'cyan'
  /** 点击跳转的前端路由 */
  to?: string
}

const router = useRouter()
const userStore = useUserStore()

const loading = ref(false)
const error = ref(false)
const summary = ref<DashboardSummaryVO | null>(null)

/** 按当前时间给问候语（§8.2 ①「下午好，王刚」） */
const greeting = computed(() => {
  const h = new Date().getHours()
  if (h < 6) return '凌晨好'
  if (h < 12) return '上午好'
  if (h < 18) return '下午好'
  return '晚上好'
})

/** 审核权：不按角色码硬判，按权限码（§13.3 自检 #14） */
const canAudit = computed(() =>
  ['inbound:audit', 'outbound:audit', 'stocktake:audit'].some((p) => userStore.hasPerm(p)),
)

/**
 * KPI 卡列表。
 * 【D45】monthProfit / stockTotalAmount 为 null 时**整张卡不进列表**，
 * 因此不会出现在 DOM 里 —— 不是置 0、不是破折号、不留空白格。
 */
const cards = computed<KpiCard[]>(() => {
  const s = summary.value
  if (!s) return []

  const list: KpiCard[] = [
    {
      key: 'monthSales',
      label: '本月销售金额',
      value: moneyCn(s.monthSalesAmount),
      tone: 'blue',
      to: '/report/sales',
    },
  ]

  // 仅 ADMIN 有值（非 ADMIN 为 null → 整卡消失）
  if (s.monthProfit !== null) {
    list.push({
      key: 'monthProfit',
      label: '本月毛利',
      value: moneyCn(s.monthProfit),
      tone: 'green',
      hint: '利润数据仅管理员可见',
    })
  }

  // D45：仅 SALES 为 null → 整卡消失（ADMIN / WAREHOUSE 正常显示）
  if (s.stockTotalAmount !== null) {
    list.push({
      key: 'stockTotal',
      label: '当前库存总值',
      value: moneyCn(s.stockTotalAmount),
      tone: 'cyan',
      to: '/inventory/stock',
    })
  }

  list.push({
    key: 'todaySales',
    label: '今日销售额',
    value: moneyCn(s.todaySalesAmount),
    tone: 'cyan',
  })

  list.push({
    key: 'alert',
    label: '库存预警',
    value: qty(s.alertPendingCount),
    tone: 'orange',
    hint: '待处理的预警条数',
    to: '/inventory/alert',
  })

  // 无审核权的角色（SALES）看不到这张卡
  if (canAudit.value) {
    list.push({
      key: 'pending',
      label: '待审核单据',
      value: qty(s.pendingAuditCount),
      tone: 'purple',
      to: '/purchase/inbound',
    })
  }

  return list
})

async function load(): Promise<void> {
  loading.value = true
  error.value = false
  try {
    summary.value = await fetchDashboardSummary()
  } catch {
    // 403 / 401 / 网络错误的提示都由 request.ts 统一弹出（D46），这里只切到错误态
    error.value = true
  } finally {
    loading.value = false
  }
}

function go(path: string): void {
  if (!path) return
  void router.push(path)
}

onMounted(load)
</script>

<style scoped>
.dashboard {
  max-width: 1440px;
}

.dashboard__title {
  font-size: 20px;
  line-height: 28px;
  font-weight: 600;
  color: var(--es-gray-700);
  margin-bottom: var(--es-space-4);
}

.dashboard__grid {
  display: grid;
  grid-template-columns: repeat(auto-fill, minmax(240px, 1fr));
  gap: var(--es-space-4);
}

/* ---------- 欢迎条 ---------- */
.dashboard__welcome {
  display: flex;
  align-items: center;
  justify-content: space-between;
  margin-bottom: var(--es-space-4);
}

.dashboard__hello {
  font-size: 16px;
  font-weight: 600;
  color: var(--es-gray-700);
}

.dashboard__hello-sub {
  margin-top: var(--es-space-1);
  font-size: 13px;
  color: var(--es-gray-400);
}

/* ---------- KPI 卡：112px 指标卡（design-spec §5.3） ---------- */
.dashboard__kpi {
  min-height: 112px;
  display: flex;
  flex-direction: column;
  justify-content: center;
  gap: var(--es-space-1);
  border-left: 3px solid var(--es-primary);
  transition: box-shadow 0.2s;
}

.dashboard__kpi[role='button'] {
  cursor: pointer;
}

.dashboard__kpi[role='button']:hover {
  box-shadow: var(--es-shadow-card-hover);
}

.dashboard__kpi--blue {
  border-left-color: var(--es-primary);
}

.dashboard__kpi--green {
  border-left-color: var(--es-accent-green);
}

.dashboard__kpi--orange {
  border-left-color: var(--es-accent-orange);
}

.dashboard__kpi--purple {
  border-left-color: var(--es-accent-purple);
}

.dashboard__kpi--cyan {
  border-left-color: var(--es-accent-cyan);
}

.dashboard__kpi-label {
  font-size: 13px;
  color: var(--es-gray-400);
}

.dashboard__kpi-value {
  font-size: 26px;
  line-height: 34px;
  color: var(--es-gray-900);
  text-align: left;
}

.dashboard__kpi-hint {
  font-size: 12px;
  color: var(--es-gray-300);
}

/* ---------- 区块 ---------- */
.dashboard__block {
  margin-top: var(--es-space-4);
}

.dashboard__block-head {
  display: flex;
  align-items: baseline;
  justify-content: space-between;
  margin-bottom: var(--es-space-3);
}

.dashboard__block-note {
  font-size: 12px;
  color: var(--es-gray-300);
}

.dashboard__trend,
.dashboard__todo {
  display: flex;
  flex-direction: column;
}

.dashboard__trend li,
.dashboard__todo li {
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: var(--es-space-4);
  padding: var(--es-space-2) 0;
  border-bottom: 1px solid var(--es-border);
  font-size: 14px;
}

.dashboard__trend li:last-child,
.dashboard__todo li:last-child {
  border-bottom: none;
}

.dashboard__trend-date {
  color: var(--es-gray-500);
  font-variant-numeric: tabular-nums;
}

.dashboard__todo-title {
  flex: 1;
  color: var(--es-gray-600);
}

.dashboard__todo-count {
  min-width: 48px;
  color: var(--es-gray-700);
}

/* ---------- 错误 / 空 ---------- */
.dashboard__error {
  display: flex;
  flex-direction: column;
  align-items: center;
  gap: var(--es-space-3);
  padding: var(--es-space-10) var(--es-space-6);
  text-align: center;
}

.dashboard__error-icon {
  color: var(--es-warning);
}

.dashboard__error-text {
  color: var(--es-gray-500);
}

.dashboard__empty {
  padding: var(--es-space-4) 0;
  font-size: 13px;
  color: var(--es-gray-300);
}

/* ---------- 响应式 ---------- */
@media (max-width: 1279px) {
  .dashboard__grid {
    grid-template-columns: repeat(auto-fill, minmax(200px, 1fr));
  }
}

@media (max-width: 767px) {
  .dashboard__grid {
    grid-template-columns: 1fr 1fr;
  }

  .dashboard__kpi-value {
    font-size: 22px;
  }
}

@media (max-width: 479px) {
  .dashboard__grid {
    grid-template-columns: 1fr;
  }
}
</style>
