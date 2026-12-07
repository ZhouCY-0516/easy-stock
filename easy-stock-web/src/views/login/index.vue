<!--
  演示环境专用，正式部署需移除 ——
       关闭方式：.env.production 设 VITE_DEMO_ACCOUNT_ENABLED=false 后重新构建。
       纯前端能力：只把已知账号密码填进表单，不调用任何后端接口；后端不引入 demo.* 配置（D28）。
-->
<!--
  views/login/index.vue —— P01 登录页 `/login`
  ---------------------------------------------------------------------------
  ① 接口：#1 POST /api/auth/login（响应含 token / userInfo / permissions / menus）。
     刷新后恢复会话走 #2 GET /api/auth/userInfo（在路由守卫第 3 步）。
  ② 交互：
     - 三个演示账号按钮：点击同时填 username + password，焦点落到密码框并 Toast。
     - 【D28】一键填充整块由演示账号开关控制渲染（见下方 `demoEnabled`）：
       关闭后三个按钮在 **DOM 里整体消失**，不是置灰、不是 disabled。
       环境变量是**字符串**，判断必须严格等于字符串真值（写 `!!` 会把 'false' 判成真）。
     - 登录按钮 loading 文案「登录中…」；成功后 `await login()` → 跳 redirect || '/dashboard'。
     - 忘记密码**不提供**（本期无找回流程，避免点了没反应）。
  ③ 校验：账号必填 4–20 位；密码必填 6–20 位；失焦即校验。
  ④ 三态：按钮 loading；失败文案由 request.ts 按 body.code 统一弹出（D46）；
     网络错误提示「加载失败，请检查网络后重试」。
  ⑤ 易错点：
     - 必须先 await 完 store.login（内部已落 menus / permissions）再跳转，否则侧栏空白；
     - token 存 localStorage（8 小时），不用 sessionStorage（答辩频繁切号，session 会被标签页隔离误伤）；
     - 本页 <h1> 必须是「存易通」（content-plan §1.1 三处同名自查点之一）。
-->
<template>
  <div class="login">
    <!-- 左：主视觉（≥992px 显示；窄屏隐藏，把空间全给表单） -->
    <section class="login__hero" aria-hidden="true">
      <div class="login__hero-inner">
        <div class="login__brand">
          <el-icon :size="32"><Box /></el-icon>
          <span class="login__brand-name">存易通</span>
        </div>
        <p class="login__brand-en">EasyStock</p>
        <h2 class="login__slogan">小微企业进销存，<br />一本账管清进货、卖货与库存</h2>
        <ul class="login__points">
          <li><el-icon><CircleCheck /></el-icon>采购入库 / 销售出库全流程单据化</li>
          <li><el-icon><CircleCheck /></el-icon>移动加权平均成本，库存与金额实时一致</li>
          <li><el-icon><CircleCheck /></el-icon>库存预警与盘点，账实差异一眼看穿</li>
        </ul>
      </div>
    </section>

    <!-- 右：登录面板 -->
    <section class="login__panel">
      <div class="login__card">
        <h1 class="login__title">存易通</h1>
        <h3 class="login__subtitle">账号登录</h3>

        <el-form
          ref="formRef"
          :model="form"
          :rules="rules"
          size="large"
          label-position="top"
          @submit.prevent
        >
          <el-form-item label="登录账号" prop="username">
            <el-input
              v-model="form.username"
              placeholder="请输入登录账号"
              autocomplete="username"
              maxlength="20"
              clearable
              @keyup.enter="focusPassword"
            />
          </el-form-item>

          <el-form-item label="登录密码" prop="password">
            <el-input
              ref="passwordRef"
              v-model="form.password"
              type="password"
              placeholder="请输入登录密码"
              autocomplete="current-password"
              maxlength="20"
              show-password
              @keyup.enter="submit"
            />
          </el-form-item>

          <el-button
            type="primary"
            class="login__submit"
            :loading="submitting"
            @click="submit"
          >
            {{ submitting ? '登录中…' : '登录' }}
          </el-button>
        </el-form>

        <!--
          D28：整块控制渲染。prod 下 VITE_DEMO_ACCOUNT_ENABLED='false'，
          这三个按钮在 DOM 里整体消失（不是 disabled）。
        -->
        <div v-if="demoEnabled" class="login__demo">
          <p class="login__demo-tip">演示账号一键填充（口令统一 123456，仅开发环境有效）</p>
          <div class="login__demo-btns">
            <el-button
              v-for="acc in demoAccounts"
              :key="acc.username"
              type="primary"
              link
              @click="fillAccount(acc)"
            >
              {{ acc.label }}
            </el-button>
          </div>
        </div>
      </div>

      <p class="login__footer">成都东软学院 · 软件工程期末作业</p>
    </section>
  </div>
</template>

<script setup lang="ts">
import { reactive, ref } from 'vue'
import { useRoute, useRouter } from 'vue-router'
// ElMessage 由 unplugin-auto-import + ElementPlusResolver 按需引入（含 message 样式）；
// 这里只留**纯类型**导入，类型不进运行时产物。
import type { FormInstance, FormRules, InputInstance } from 'element-plus'
import { useUserStore } from '@/stores/user'

/**
 * 【D28 + D9】这三个账号是**页面上由管理员录入的演示账号**，
 * 后端不提供、也没有任何 `demo.*` 配置；本文件只做「把已知账号密码填进表单」，
 * **不调用任何后端接口**。口令 123456 与 mock 的三个演示账号一致（docs/api/mock-guide.md §二）。
 */
const demoAccounts = [
  { username: 'admin', password: '123456', label: '系统管理员（admin）', name: '系统管理员' },
  { username: 'store', password: '123456', label: '仓管员（store）', name: '陈仓管' },
  { username: 'sale', password: '123456', label: '销售员（sale）', name: '刘销售' },
]

const route = useRoute()
const router = useRouter()
const userStore = useUserStore()

/**
 * 【D28】演示账号一键填充开关。
 * 环境变量是**字符串**，必须写 `=== 'true'` —— 写 `!!` 会把 'false' 判成真。
 * 关掉后整块 DOM 消失，不是置灰、不是 disabled。
 */
const demoEnabled = import.meta.env.VITE_DEMO_ACCOUNT_ENABLED === 'true'

const formRef = ref<FormInstance>()
const passwordRef = ref<InputInstance>()
const submitting = ref(false)

const form = reactive({ username: '', password: '' })

const rules: FormRules = {
  username: [
    { required: true, message: '请输入登录账号', trigger: 'blur' },
    { min: 4, max: 20, message: '登录账号长度为 4-20 位', trigger: 'blur' },
  ],
  password: [
    { required: true, message: '请输入登录密码', trigger: 'blur' },
    { min: 6, max: 20, message: '登录密码长度为 6-20 位', trigger: 'blur' },
  ],
}

/** 一键填充：同时填账号与密码，焦点落到密码框并 Toast（frontend-design §8.1 ③） */
function fillAccount(acc: { username: string; password: string; name: string }): void {
  form.username = acc.username
  form.password = acc.password
  ElMessage.success(`已填入「${acc.name}」的账号，请输入密码登录`)
  // 等下一次渲染再取焦点，避免被 el-input 内部状态覆盖
  requestAnimationFrame(() => passwordRef.value?.focus())
}

function focusPassword(): void {
  passwordRef.value?.focus()
}

async function submit(): Promise<void> {
  const formEl = formRef.value
  if (!formEl) return
  try {
    await formEl.validate()
  } catch {
    return
  }

  submitting.value = true
  try {
    // ★ 必须 await 完：store.login 内部已把 permissions / menus 落好，
    //   提前跳转会渲染出空侧栏（§8.1 ⑥-1）
    await userStore.login({ username: form.username, password: form.password })
    const redirect = decodeURIComponent((route.query.redirect as string) || '')
    await router.replace(redirect || '/dashboard')
  } catch {
    // 失败文案（401 账号或密码不正确 / 409 账号已停用）由 request.ts 统一弹出（D46）
  } finally {
    submitting.value = false
  }
}
</script>

<style scoped>
.login {
  display: flex;
  min-height: 100vh;
  background: var(--es-page-bg);
}

/* ---------------- 左：主视觉 ---------------- */
.login__hero {
  flex: 1 1 480px;
  display: flex;
  align-items: center;
  justify-content: center;
  padding: var(--es-space-10);
  background: var(--es-primary-bg);
  border-right: 1px solid var(--es-border);
}

.login__hero-inner {
  max-width: 420px;
}

.login__brand {
  display: flex;
  align-items: center;
  gap: var(--es-space-2);
  color: var(--es-primary);
}

.login__brand-name {
  font-size: 28px;
  font-weight: 700;
  color: var(--es-gray-900);
  letter-spacing: 1px;
}

.login__brand-en {
  margin-top: var(--es-space-1);
  font-size: 14px;
  font-weight: 500;
  letter-spacing: 3px;
  color: var(--es-primary-text);
}

.login__slogan {
  margin-top: var(--es-space-6);
  font-size: 24px;
  line-height: 36px;
  font-weight: 600;
  color: var(--es-gray-700);
}

.login__points {
  margin-top: var(--es-space-6);
  display: flex;
  flex-direction: column;
  gap: var(--es-space-3);
  color: var(--es-gray-500);
}

.login__points li {
  display: flex;
  align-items: center;
  gap: var(--es-space-2);
  font-size: 14px;
}

.login__points .el-icon {
  color: var(--es-success);
  font-size: 18px;
}

/* ---------------- 右：登录面板 ---------------- */
.login__panel {
  flex: 0 0 480px;
  display: flex;
  flex-direction: column;
  align-items: center;
  justify-content: center;
  padding: var(--es-space-8) var(--es-space-6);
}

.login__card {
  width: 100%;
  max-width: 400px;
  background: var(--es-card-bg);
  border: 1px solid var(--es-border);
  border-radius: var(--es-radius-card);
  box-shadow: var(--es-shadow-card);
  padding: var(--es-space-8);
}

/* content-plan §1.1：本页 <h1> 必须是「存易通」 */
.login__title {
  font-size: 28px;
  line-height: 36px;
  font-weight: 700;
  color: var(--es-gray-900);
}

.login__subtitle {
  margin-top: var(--es-space-2);
  margin-bottom: var(--es-space-6);
  font-size: 16px;
  font-weight: 500;
  color: var(--es-gray-500);
}

.login__submit {
  width: 100%;
  height: 40px;
  margin-top: var(--es-space-2);
}

.login__demo {
  margin-top: var(--es-space-6);
  padding-top: var(--es-space-4);
  border-top: 1px dashed var(--es-border);
}

.login__demo-tip {
  font-size: 12px;
  color: var(--es-gray-400);
}

.login__demo-btns {
  display: flex;
  flex-wrap: wrap;
  gap: var(--es-space-4);
  margin-top: var(--es-space-2);
}

.login__footer {
  margin-top: var(--es-space-8);
  font-size: 12px;
  color: var(--es-gray-300);
}

/* ---------------- 响应式：平板 + 手机 ---------------- */
@media (max-width: 1279px) {
  .login__panel {
    flex-basis: 420px;
  }

  .login__hero {
    padding: var(--es-space-8);
  }
}

@media (max-width: 991px) {
  /* 窄屏收掉主视觉，把空间全给表单 */
  .login__hero {
    display: none;
  }

  .login__panel {
    flex: 1 1 auto;
  }
}

@media (max-width: 767px) {
  .login {
    align-items: flex-start;
  }

  .login__panel {
    padding: var(--es-space-8) var(--es-space-4);
  }

  .login__card {
    padding: var(--es-space-6);
    box-shadow: none;
  }

  .login__title {
    font-size: 24px;
  }
}
</style>
