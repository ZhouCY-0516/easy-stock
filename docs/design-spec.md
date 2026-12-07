# 存易通 EasyStock · 视觉设计规范（design-spec.md）

> 交付对象：前端开发（Vue 3 + TypeScript + Element Plus + ECharts）
> 文档版本：v1.0 ｜ 上游输入：`decisions-g1.md`（G1 拍板）> `site-spec.md`（页面清单）> `content-plan.md`（文案）
> **本文件所有数值都是可直接写进 CSS 的最终值，不存在「适中」「合适」「差不多」。**
> 前端落地方式：把 §1.6 的 CSS 变量整体写进 `src/styles/tokens.css`，在 `main.ts` 里于 `element-plus/dist/index.css` **之后**引入，即可完成对 Element Plus 的全局换肤，不做逐组件 `:deep()` 覆盖。

---

## 0. 设计方向（一句话先定死）

> **「清爽、专业、有数据密度」——参照物：飞书管理后台 + Linear 的界面气质。**

三个形容词的落地含义：

| 形容词 | 在本项目里具体指什么 | 反过来的禁止项 |
|---|---|---|
| **清爽** | 三层底色分离：内容区 `#F5F7FA`、卡片纯白 `#FFFFFF`、卡片内再分层用 `#F9FAFB`；所有卡片 1px 描边 `#E4E7EC` + 极浅投影，不靠重投影做层次 | 禁止大面积渐变、禁止彩色顶栏、禁止卡片用彩色背景 |
| **专业** | 信息优先：颜色只出现在**状态、指标、图表**三类位置；装饰性用色一律不出现；数字全部等宽对齐 | 禁止为了「好看」给卡片加彩色描边、彩色标题 |
| **有数据密度** | 表格行高 48px、页面 H1 只用 20px、KPI 卡与图表撑满容器宽度、左右留白固定 24px | 禁止通栏大 Hero 区、禁止 32px 以上的巨型标题、禁止页面左右各留 80px 空白 |

**配色策略说明（针对用户「色彩要丰富，不要素色设计」的要求）**：
本规范的色彩丰富度**全部投放在三处**——① 单据/库存状态标签（5–6 色语义色）；② 顶部 KPI 卡的图标色块（蓝/绿/橙/紫 4 色各异）；③ ECharts 调色板（8 色，含洋红与青）。**结构性元素（顶栏、侧边栏、卡片、按钮主色）保持单一主色 `#2563EB`**，这样画面既 colorful 又不脏。这是本规范最重要的一条取舍。

---

## 1. 配色系统

### 1.1 主色（Primary）

| 用途 | Token | 色值 | 说明 |
|---|---|---|---|
| 主色 常规 | `--es-primary` | `#2563EB` | 主按钮、选中态、链接、图表第 1 色 |
| 主色 悬停 | `--es-primary-hover` | `#1D4ED8` | 按钮 hover、可点击文字 hover |
| 主色 按下 | `--es-primary-active` | `#1E40AF` | 按钮 active |
| 主色 禁用 | `--es-primary-disabled` | `#A9C6FB` | 底 `#EAF1FF` + 文字 `#FFFFFF` |
| 主色 浅底 | `--es-primary-bg` | `#EAF1FF` | 选中菜单底、状态标签底、信息条底 |
| 主色 浅边框 | `--es-primary-border` | `#A9C6FB` | 标签与信息条描边 |
| 主色 文字态 | `--es-primary-text` | `#175CD3` | 深色文字（对比度 5.93:1 ✅） |

> 主色选 `#2563EB` 而非 Element Plus 默认 `#409EFF` 的理由：`#409EFF` 在白底上对比度仅 2.98:1，作为按钮文字与链接色均不达标；`#2563EB` 为 5.12:1，同时它比 `#1D4ED8` 更「跳」，能满足用户要的丰富感。

### 1.2 辅助色（Accent，仅用于 KPI 卡与图表，不作为交互色）

| 名称 | Token | 色值 | 浅底 | 文字态 |
|---|---|---|---|---|
| 盈利绿 | `--es-accent-green` | `#12B76A` | `#E7F6EF` | `#067647` |
| 提醒橙 | `--es-accent-orange` | `#F79009` | `#FDF3E7` | `#B54708` |
| 待办紫 | `--es-accent-purple` | `#7A5AF8` | `#F4F0FF` | `#5B21B6` |
| 清仓青 | `--es-accent-cyan` | `#06AED4` | `#E5F7FB` | `#0B7285` |
| 洋红（图表第 7 色） | `--es-accent-magenta` | `#EE46BC` | `#FDF0FB` | `#C11574` |

### 1.3 语义色（Semantic：成功 / 警告 / 危险 / 信息）

每个语义色给四值：实心（`solid`，用于图标、色块、图表）、文字态（`text`，用于标签文字与彩色文字，保证 ≥4.5:1）、浅底（`bg`，标签与提示条背景）、描边（`border`）。

| 语义 | solid | text | bg | border | 典型用途 |
|---|---|---|---|---|---|
| 成功 / 已完成 / 盘盈 | `#12B76A` | `#067647` | `#E7F6EF` | `#9AE6B4` | 已完成标签、`+2 箱`、成功 Toast 图标 |
| 警告 / 待审核 / 预警 | `#F79009` | `#B54708` | `#FDF3E7` | `#F9C77D` | 待审核标签、库存预警行、毛利率 <10% |
| 危险 / 已冲销 / 盘亏 | `#F04438` | `#B42318` | `#FEE4E2` | `#FCA5A0` | 已冲销标签、`−3 箱`、删除按钮文字、顶部红色提示条 |
| 信息 / 已审核 / 处理中 | `#2563EB` | `#175CD3` | `#EAF1FF` | `#A9C6FB` | 已审核标签、信息提示条、空态引导 |

> 顶部红色提示条（P12 库存预警页）规格：底 `#FEE4E2`、描边 `#FCA5A0`、文字 `#B42318`、左侧 3px 实心色条、高 44px、圆角 10px、内边距 12px 16px、文字 13px/20。

### 1.4 中性色阶（Gray，与 `#F5F7FA` 内容区底色同源）

| 阶 | Token | 色值 | 用途 |
|---|---|---|---|
| 0 | `--es-gray-0` | `#FFFFFF` | 卡片、弹窗、下拉面板、表格表头底 |
| 25 | `--es-gray-25` | `#F9FAFB` | 卡片内次级区块、表格斑马纹、只读输入框底 |
| 50 | `--es-gray-50` | `#F2F4F7` | 表格行 hover、禁用控件底、草稿标签底 |
| 100 | `--es-gray-100` | `#E4E7EC` | **默认描边色**、分割线 |
| 200 | `--es-gray-200` | `#D0D5DD` | 强描边（输入框 hover）、草稿标签描边 |
| 300 | `--es-gray-300` | `#98A2B3` | 占位符、禁用文字、图标弱化态 |
| 400 | `--es-gray-400` | `#667085` | 副标题、表头辅助文、次要正文 |
| 500 | `--es-gray-500` | `#475467` | 表格次要文字、卡片正文 |
| 600 | `--es-gray-600` | `#344054` | **正文主色**、表头文字 |
| 700 | `--es-gray-700` | `#1D2939` | H1 / H2 标题、金额、强调文字 |
| 900 | `--es-gray-900` | `#101828` | 仅用于 KPI 大数字与登录页主标题 |

### 1.5 对比度验收表（前端改色必须用这张表复核）

计算方式：WCAG 2.1 相对亮度公式，与白色/页面底色对比。

| 前景 | 背景 | 对比度 | 判定 |
|---|---|---|---|
| 正文 `#344054` | 卡片 `#FFFFFF` | **10.45:1** | ✅ AAA |
| 正文 `#344054` | 页面 `#F5F7FA` | **9.73:1** | ✅ AAA |
| 标题 `#1D2939` | `#FFFFFF` | **14.28:1** | ✅ AAA |
| 辅助文 `#667085` | `#FFFFFF` | **4.92:1** | ✅ AA |
| 辅助文 `#667085` | 页面 `#F5F7FA` | **4.59:1** | ✅ AA（临界，禁止再调浅） |
| 主色文字 `#175CD3` | `#FFFFFF` | **5.93:1** | ✅ AA |
| 主色文字 `#175CD3` | 浅底 `#EAF1FF` | **5.23:1** | ✅ AA |
| 成功文字 `#067647` | 浅底 `#E7F6EF` | **5.13:1** | ✅ AA |
| 警告文字 `#B54708` | 浅底 `#FDF3E7` | **4.95:1** | ✅ AA |
| 危险文字 `#B42318` | 浅底 `#FEE4E2` | **5.45:1** | ✅ AA |
| 主按钮文字 `#FFFFFF` | 主色 `#2563EB` | **5.12:1** | ✅ AA |
| 占位符 `#98A2B3` | `#FFFFFF` | 2.55:1 | ⚠️ 仅允许作 placeholder，**label 必须常显** |
| 白色文字 | 橙 `#F79009` | 2.62:1 | ❌ **禁止**白字压橙底，橙底必须配 `#B54708` 文字 |
| 白色文字 | 绿 `#12B76A` | 2.62:1 | ❌ **禁止**白字压绿底，绿底必须配 `#067647` 文字 |

> **两条硬规则（前端请直接背下来）**：
> 1. 实心色（solid）只用于**图标、色块、图表填充、按钮底色**；凡是**要读的字**，一律用对应的 `text` 深色值。
> 2. 绿色/橙色/黄色永远不做「白字压满色底」的按钮。要用绿色按钮，就做成 `#E7F6EF` 底 + `#067647` 文字 + `#9AE6B4` 描边。

### 1.6 CSS 变量清单（tokens.css 全文，直接复制）

```css
/* ============ 存易通 EasyStock · Design Tokens ============ */
:root {
  /* ---- 主色 ---- */
  --es-primary: #2563EB;
  --es-primary-hover: #1D4ED8;
  --es-primary-active: #1E40AF;
  --es-primary-disabled: #A9C6FB;
  --es-primary-bg: #EAF1FF;
  --es-primary-border: #A9C6FB;
  --es-primary-text: #175CD3;

  /* ---- 辅助色 ---- */
  --es-accent-green: #12B76A;
  --es-accent-green-bg: #E7F6EF;
  --es-accent-green-text: #067647;
  --es-accent-orange: #F79009;
  --es-accent-orange-bg: #FDF3E7;
  --es-accent-orange-text: #B54708;
  --es-accent-purple: #7A5AF8;
  --es-accent-purple-bg: #F4F0FF;
  --es-accent-purple-text: #5B21B6;
  --es-accent-cyan: #06AED4;
  --es-accent-cyan-bg: #E5F7FB;
  --es-accent-cyan-text: #0B7285;
  --es-accent-magenta: #EE46BC;
  --es-accent-magenta-bg: #FDF0FB;
  --es-accent-magenta-text: #C11574;

  /* ---- 语义色 ---- */
  --es-success: #12B76A;  --es-success-text: #067647;  --es-success-bg: #E7F6EF;  --es-success-border: #9AE6B4;
  --es-warning: #F79009;  --es-warning-text: #B54708;  --es-warning-bg: #FDF3E7;  --es-warning-border: #F9C77D;
  --es-danger:  #F04438;  --es-danger-text:  #B42318;  --es-danger-bg:  #FEE4E2;  --es-danger-border:  #FCA5A0;
  --es-info:    #2563EB;  --es-info-text:    #175CD3;  --es-info-bg:    #EAF1FF;  --es-info-border:    #A9C6FB;

  /* ---- 中性色阶 ---- */
  --es-gray-0:   #FFFFFF;
  --es-gray-25:  #F9FAFB;
  --es-gray-50:  #F2F4F7;
  --es-gray-100: #E4E7EC;
  --es-gray-200: #D0D5DD;
  --es-gray-300: #98A2B3;
  --es-gray-400: #667085;
  --es-gray-500: #475467;
  --es-gray-600: #344054;
  --es-gray-700: #1D2939;
  --es-gray-900: #101828;

  /* ---- 功能色 ---- */
  --es-page-bg: #F5F7FA;
  --es-card-bg: #FFFFFF;
  --es-border: #E4E7EC;
  --es-border-strong: #D0D5DD;
  --es-mask: rgba(16, 24, 40, 0.45);

  /* ---- 圆角 ---- */
  --es-radius-card: 14px;
  --es-radius-md: 10px;
  --es-radius-sm: 8px;
  --es-radius-xs: 6px;
  --es-radius-pill: 999px;

  /* ---- 阴影 ---- */
  --es-shadow-card: 0 1px 2px rgba(16, 24, 40, 0.05);
  --es-shadow-card-hover: 0 4px 12px rgba(16, 24, 40, 0.10);
  --es-shadow-pop: 0 8px 24px rgba(16, 24, 40, 0.12);
  --es-shadow-modal: 0 20px 48px rgba(16, 24, 40, 0.18);

  /* ---- 间距 ---- */
  --es-space-1: 4px;  --es-space-2: 8px;  --es-space-3: 12px;
  --es-space-4: 16px; --es-space-5: 20px; --es-space-6: 24px;
  --es-space-8: 32px; --es-space-10: 40px;

  /* ---- 布局尺寸 ---- */
  --es-topbar-h: 56px;
  --es-sidebar-w: 240px;
  --es-sidebar-w-collapse: 64px;
  --es-content-pad-x: 24px;
  --es-card-pad: 16px;

  /* ---- 字体 ---- */
  --es-font-sans: "PingFang SC", "HarmonyOS Sans SC", "Microsoft YaHei", "Source Han Sans SC", -apple-system, BlinkMacSystemFont, "Segoe UI", sans-serif;
  --es-font-num: "Inter", "SF Pro Text", "Segoe UI", "Helvetica Neue", Arial, sans-serif;
}
```

### 1.7 Element Plus 变量覆盖清单（写在 tokens.css 同一文件，`:root` 内）

```css
:root {
  /* 主色族：EP 的 light-3/5/7/8/9 与 dark-2 必须全给，否则 hover/active/禁用态会漏色 */
  --el-color-primary: #2563EB;
  --el-color-primary-light-3: #6E9BF7;
  --el-color-primary-light-5: #A9C6FB;
  --el-color-primary-light-7: #CBDDFD;
  --el-color-primary-light-8: #DCE8FE;
  --el-color-primary-light-9: #EAF1FF;
  --el-color-primary-dark-2: #1D4ED8;

  /* 语义色族 */
  --el-color-success: #12B76A;
  --el-color-success-light-3: #5CD39D;
  --el-color-success-light-5: #9AE6B4;
  --el-color-success-light-8: #D8F5E6;
  --el-color-success-light-9: #E7F6EF;
  --el-color-success-dark-2: #0E9658;

  --el-color-warning: #F79009;
  --el-color-warning-light-3: #FAB257;
  --el-color-warning-light-5: #F9C77D;
  --el-color-warning-light-8: #FDE7CB;
  --el-color-warning-light-9: #FDF3E7;
  --el-color-warning-dark-2: #C87307;

  --el-color-danger: #F04438;
  --el-color-danger-light-3: #F78078;
  --el-color-danger-light-5: #FCA5A0;
  --el-color-danger-light-8: #FDD9D6;
  --el-color-danger-light-9: #FEE4E2;
  --el-color-danger-dark-2: #C0362D;

  --el-color-error: #F04438;
  --el-color-error-light-3: #F78078;
  --el-color-error-light-5: #FCA5A0;
  --el-color-error-light-8: #FDD9D6;
  --el-color-error-light-9: #FEE4E2;
  --el-color-error-dark-2: #C0362D;

  --el-color-info: #2563EB;
  --el-color-info-light-3: #6E9BF7;
  --el-color-info-light-5: #A9C6FB;
  --el-color-info-light-8: #DCE8FE;
  --el-color-info-light-9: #EAF1FF;
  --el-color-info-dark-2: #1D4ED8;

  /* 文字 */
  --el-text-color-primary: #344054;
  --el-text-color-regular: #344054;
  --el-text-color-secondary: #667085;
  --el-text-color-placeholder: #98A2B3;
  --el-text-color-disabled: #98A2B3;

  /* 描边 */
  --el-border-color: #E4E7EC;
  --el-border-color-light: #E4E7EC;
  --el-border-color-lighter: #E4E7EC;
  --el-border-color-extra-light: #F2F4F7;
  --el-border-color-dark: #D0D5DD;
  --el-border-color-darker: #98A2B3;

  /* 填充与背景 */
  --el-fill-color: #F2F4F7;
  --el-fill-color-light: #F2F4F7;
  --el-fill-color-lighter: #F9FAFB;
  --el-fill-color-blank: #FFFFFF;
  --el-fill-color-dark: #E4E7EC;
  --el-bg-color: #FFFFFF;
  --el-bg-color-page: #F5F7FA;
  --el-bg-color-overlay: #FFFFFF;

  /* 圆角（EP 的 base 影响按钮/输入框/卡片选择器，必须改） */
  --el-border-radius-base: 8px;
  --el-border-radius-small: 6px;
  --el-border-radius-round: 999px;

  /* 字体与字号 */
  --el-font-family: "PingFang SC", "HarmonyOS Sans SC", "Microsoft YaHei", -apple-system, BlinkMacSystemFont, "Segoe UI", sans-serif;
  --el-font-size-base: 14px;
  --el-font-size-small: 13px;
  --el-font-size-extra-small: 12px;
  --el-font-size-medium: 16px;

  /* 阴影 */
  --el-box-shadow: 0 1px 2px rgba(16, 24, 40, 0.05);
  --el-box-shadow-light: 0 4px 12px rgba(16, 24, 40, 0.10);
  --el-box-shadow-lighter: 0 8px 24px rgba(16, 24, 40, 0.12);
  --el-box-shadow-dark: 0 20px 48px rgba(16, 24, 40, 0.18);

  /* 表格（EP 2.x 支持，覆盖后全局表格统一） */
  --el-table-border-color: #E4E7EC;
  --el-table-header-bg-color: #FFFFFF;
  --el-table-header-text-color: #475467;
  --el-table-text-color: #344054;
  --el-table-row-hover-bg-color: #F9FAFB;
  --el-table-current-row-bg-color: #EAF1FF;

  /* 遮罩 */
  --el-mask-color: rgba(16, 24, 40, 0.45);
  --el-overlay-color-lighter: rgba(16, 24, 40, 0.45);
}
```

> **必须保留的 EP 默认**：不要再改 `--el-component-size`（用 `size="default"` 全局配置即可），不要改 EP 的 `el-menu` 变量（侧边栏样式在 §5.7 用独立 class 写，不依赖 EP menu 换肤）。

---

## 2. 单据状态色（按 decisions-g1.md D7 定稿：后端四态）

### 2.1 状态色值表（采购单 / 销售单 / 盘点单共用 `biz_order.status`）

| 后端 status | UI 标签文案 | 文字色 | 背景色 | 描边色 | 圆点色 | Element Plus 写法 |
|:--:|---|---|---|---|---|---|
| 0 | 草稿 | `#475467` | `#F2F4F7` | `#D0D5DD` | `#98A2B3` | `type="info"` + class `es-tag--draft` |
| 1 | 待审核 | `#B54708` | `#FDF3E7` | `#F9C77D` | `#F79009` | `type="warning"` |
| 2 | **已完成**（后端枚举名「已审核」） | `#067647` | `#E7F6EF` | `#9AE6B4` | `#12B76A` | `type="success"` |
| 3 | 已冲销 | `#B42318` | `#FEE4E2` | `#FCA5A0` | `#F04438` | `type="danger"` |
| 4 | 已作废（仅后端枚举存在） | — | — | — | — | **不渲染**，列表与筛选下拉均不出现 |

> **主理人已回写确认（覆盖本节原五态表述）**：`site-spec.md` 权威版的 `OrderStatusEnum` 为 `0 草稿 / 1 待审核 / 2 已审核 / 3 已冲销` 四态，没有独立的「已完成(3)」与「已冲销(5)」。因此：
> 1. status=2 在后端叫「已审核」，但审核通过即库存变动生效、业务已闭环，**界面统一显示「已完成」并用绿色**；
> 2. 蓝色 `#2563EB` **不再作为单据状态色**（原「已审核=蓝」作废），仅作主色与信息提示条专用色；
> 3. 「已作废」保留后端枚举以备扩展，UI 完全不暴露——列表不渲染、筛选下拉不给该选项；
> 4. 本节原表与本表冲突处，一律以本表为准。

### 2.2 标签组件统一规格

所有状态标签（单据状态 / 库存状态 / 商品状态 / 盘点状态 / 用户状态）共用一套几何与排版：

| 项 | 值 |
|---|---|
| 高度 | 24px（`el-tag` 尺寸 `small`） |
| 内边距 | `0 8px` |
| 圆角 | 6px |
| 字号 / 行高 | 12px / 18px |
| 字重 | 500 |
| 形态 | **fill：浅底 + 1px 描边 + 深色文字 + 左侧 6px 圆点**（不用 plain、不用 dark） |
| 圆点 | `6×6px`，圆角 3px，与文字间距 6px，色值取上表「圆点色」 |
| 文字 | 必须带文字，**禁止只用一个圆点或只有颜色表达状态**（无障碍硬项，见 §9） |

```css
/* 状态标签通用样式 —— 前端封装成 <EsStatusTag :status="…" /> */
.es-tag {
  height: 24px; padding: 0 8px; border-radius: 6px;
  font-size: 12px; line-height: 18px; font-weight: 500;
  display: inline-flex; align-items: center; gap: 6px;
}
.es-tag__dot { width: 6px; height: 6px; border-radius: 3px; flex: none; }

.es-tag--draft  { --el-tag-bg-color: #F2F4F7; --el-tag-border-color: #D0D5DD; --el-tag-text-color: #475467; }
.es-tag--void   { --el-tag-bg-color: #F2F4F7; --el-tag-border-color: #D0D5DD; --el-tag-text-color: #344054; text-decoration: line-through; }
.es-tag--pending{ --el-tag-bg-color: #FDF3E7; --el-tag-border-color: #F9C77D; --el-tag-text-color: #B54708; }
.es-tag--audit  { --el-tag-bg-color: #EAF1FF; --el-tag-border-color: #A9C6FB; --el-tag-text-color: #175CD3; }
.es-tag--done   { --el-tag-bg-color: #E7F6EF; --el-tag-border-color: #9AE6B4; --el-tag-text-color: #067647; }
.es-tag--revoked{ --el-tag-bg-color: #FEE4E2; --el-tag-border-color: #FCA5A0; --el-tag-text-color: #B42318; }
```

### 2.3 其他业务状态到颜色的映射（同色复用，不新增颜色）

| 页面 | 状态文案 | 复用色 | 标签 class |
|---|---|---|---|
| 实时库存 / 库存预警 | 正常 | 绿 | `es-tag--done`（文字改「正常」） |
| 实时库存 / 库存预警 | 预警 | 橙 | `es-tag--pending`（文字改「预警」） |
| 实时库存 / 库存预警 | 库存不足 | 红 | `es-tag--revoked`（文字改「库存不足」） |
| 商品档案 / 供应商 / 客户 / 用户 | 启用 | 绿 | `es-tag--done` |
| 同上 | 禁用 / 停用 | 灰 | `es-tag--draft`（文字改「禁用」/「停用」） |
| 库存盘点 | 草稿 / 待审核 / 已完成 / 已作废 | 灰 / 橙 / 绿 / 灰+删除线 | 同 2.1 |
| 库存流水 变动类型 | 采购入库 / 销售出库 / 盘点调整 / 单据冲销 | 绿 / 蓝 / 紫 / 红 | 见 §5.5.4 |
| 数量增减 | `+100 箱` / `−3 箱` | 绿 `#067647` / 红 `#B42318` | 非标签，直接彩色文字 600 字重 |

> **唯一例外**：流水类型标签用「紫」是允许的，因为紫色在本规范里已被定义为「待办/调整类」语义，不引入新颜色。

---

## 3. 字体阶梯

### 3.1 字号 / 行高 / 字重 / 字距

| 层级 | Token | 字号 | 行高 | 字重 | 字距 | 颜色 | 使用场景 |
|---|---|---:|---:|---:|---:|---|---|
| 页面主标题 H1 | `--es-t-h1` | 20px | 28px | 600 | 0 | `#1D2939` | 每页左上角标题（与菜单名一致） |
| 页面副标题 Sub | `--es-t-sub` | 13px | 20px | 400 | 0 | `#667085` | H1 下方一行口径/说明 |
| 卡片标题 H2 | `--es-t-h2` | 16px | 24px | 600 | 0 | `#1D2939` | 卡片与图表区块标题 |
| 区块小标题 H3 | `--es-t-h3` | 14px | 22px | 600 | 0 | `#344054` | 卡内分组、弹窗分区、步骤条标题 |
| 强调文字 H4 | `--es-t-h4` | 14px | 22px | 500 | 0 | `#344054` | 表格中的主字段列（商品名、单号） |
| 正文 Body | `--es-t-body` | 14px | 22px | 400 | 0 | `#344054` | 表格单元格、表单值、弹窗正文 |
| 次要文字 Body-sm | `--es-t-body-sm` | 13px | 20px | 400 | 0 | `#667085` | 表头、辅助说明、筛选标签 |
| 辅助文字 Caption | `--es-t-caption` | 12px | 18px | 400 | 0 | `#98A2B3` | 时间戳、分页信息、图表副文 |
| KPI 大数字 | `--es-t-kpi` | 28px | 36px | 600 | −0.4px | 按卡语义（`§5.8`） | 顶部指标卡数字 |
| 表格数字 / 金额 | `--es-t-num` | 14px | 22px | 600 | 0 | `#1D2939` | 表格内金额、数量、毛利率 |
| 按钮 / 输入 | `--es-t-ctrl` | 14px | 22px | 500 | 0 | 按按钮类型 | 按钮、输入框、下拉 |

> **字重只用 400 / 500 / 600 三档。** 禁止 700：中文 700 在 14px 下会糊成一团，且 `#1D2939` 的 600 已经有足够强调。

### 3.2 字体族

```css
/* 全局 */
--es-font-sans: "PingFang SC", "HarmonyOS Sans SC", "Microsoft YaHei",
                "Source Han Sans SC", -apple-system, BlinkMacSystemFont, "Segoe UI", sans-serif;
/* 数字与金额专用（等宽） */
--es-font-num:  "Inter", "SF Pro Text", "Segoe UI", "Helvetica Neue", Arial, sans-serif;
```

### 3.3 等宽数字（tabular-nums）—— 必做项

**所有展示数字、金额、数量、单号、SKU 编码的元素，必须加 `.es-num` 类**：

```css
.es-num {
  font-family: var(--es-font-num);
  font-variant-numeric: tabular-nums;
  font-feature-settings: "tnum" 1, "lnum" 1;
}
```

| 必须加 `.es-num` 的位置 | 理由 |
|---|---|
| KPI 卡数字、表格金额/数量/毛利率列 | 数字跳变时列宽不抖 |
| 单号 `RK20250618001`、`SKU0001`、`PD20250618001` | 等宽后纵向扫读能对齐 |
| 库存流水的 `+100 箱` / `−85 箱` | 正负号与数字对齐 |
| 图表 tooltip 与坐标轴标签 | ECharts 也要设（见 §6.5） |

> 答辩演示时库存从 100 跳到 13，若不开 `tabular-nums`，列会左右抖 2–3px，是**最容易被老师一眼看出不专业**的细节。这条是硬项。

### 3.4 数字排版细节

- 金额格式：`¥` + 千分位 + 2 位小数，`¥` 与数字之间 **不留空格**（`¥1,280.00`）；`¥` 用 12px、数字 14px，视觉上更整齐。
- 数量格式：数字 + 空格 + 单位（`100 箱`），单位用 12px `#667085`。
- 负数用 **U+2212 减号 `−`**（不是连字符 `-`），形如 `−3 箱`、`−7 箱`。
- 百分比：`30.83%`，`%` 前不留空格。

---

## 4. 间距与栅格

### 4.1 间距标度（4px 基数）

| Token | 值 | 主要用途 |
|---|---:|---|
| `--es-space-1` | 4px | 图标与文字间距、标签内圆点与文字间距 |
| `--es-space-2` | 8px | 按钮间间距、表单项与错误提示间距 |
| `--es-space-3` | 12px | 紧凑卡片内边距、标签行间距 |
| `--es-space-4` | **16px** | **默认卡片内边距、卡片间距、表单项间距** |
| `--es-space-5` | 20px | KPI 卡内边距 |
| `--es-space-6` | **24px** | **页面左右内边距、区块之间间距** |
| `--es-space-8` | 32px | 页面上下内边距（首屏顶部） |
| `--es-space-10` | 40px | 空状态与内容区的上下留白 |

> 禁止出现 5/10/15/18/22/30 这类非标度值。需要更精细时用 4 的倍数。

### 4.2 页面与卡片间距（三档固定值）

| 位置 | 值 |
|---|---|
| 内容区左右内边距 | **24px**（用户要求「内容填满宽度」，不用 32/40） |
| 内容区顶部内边距 | 16px（首屏含 KPI 卡时）／24px（无 KPI 卡时） |
| 内容区底部内边距 | 24px |
| 卡片与卡片间距 | **16px** |
| 大区块之间（如 KPI 区 → 图表区） | **24px** |
| 卡片内边距（默认） | **16px** |
| KPI 卡内边距 | 20px |
| 弹窗 / 抽屉内边距 | 24px（顶部标题区 20px 24px，底部按钮区 16px 24px） |
| 卡片头部与内容之间 | 16px，中间夹 1px `#E4E7EC` 分割线 |

### 4.3 栅格

| 项 | 值 |
|---|---|
| 列数 | **12 列**（Element Plus `el-row` / `el-col`） |
| Gutter | **16px** |
| 卡片内容最大宽度 | **不限宽**（用户要求填满），但**表单弹窗**内最长输入框限 `width: 100%` 由栅格控制 |
| 表格最小宽度 | 内容区宽度自适应，列多时按 §7.3 优先级隐藏 |
| 长文本容器（如报表页说明） | `max-width: 960px` 仅用于纯文字段落 |

**常用栅格组合（直接抄）**

| 场景 | 写法 |
|---|---|
| 顶部 KPI 4 卡 | `el-row :gutter="16"` + 4 × `el-col :span="6"` |
| 图表「左 2 右 1」（趋势 + 排行） | `el-col :span="16"` + `el-col :span="8"` |
| 图表「左右各半」 | `el-col :span="12"` × 2 |
| 工作台「图 + 清单」 | `el-col :span="14"` + `el-col :span="10"` |
| 弹窗内表单两列 | 弹窗 `width: 720px` + `el-row :gutter="16"` + `el-col :span="12"` |
| 弹窗内表单单列 | 弹窗 `width: 520px` + `el-col :span="24"` |
| 工作台三区块（清单/操作/快捷） | `el-col :span="8"` × 3 |

### 4.4 圆角与描边规则

| 元素 | 圆角 | 描边 |
|---|---|---|
| 卡片 / 弹窗 / 抽屉 | **14px** | 1px `#E4E7EC` |
| 按钮 | 8px | 主按钮无描边；次按钮 1px `#D0D5DD` |
| 输入框 / 下拉 / 日期选择器 | 8px | 1px `#D0D5DD`（hover 时 `#2563EB`） |
| 状态标签 / 小标签 | 6px | 1px 语义色 border |
| KPI 图标色块 | 10px | 无 |
| 顶部提示条 / 信息条 | 10px | 1px 语义色 border |
| 表格 | 0（放在 14px 圆角卡片内，卡片 `overflow: hidden`） | 行间 1px `#E4E7EC`，**无竖线** |
| 头像 / 图标按钮 | 999px / 8px | — |

> 卡片一律 `overflow: hidden`，保证表格最后一行与卡片圆角吻合。

### 4.5 阴影规则

| 元素 | 阴影 |
|---|---|
| 卡片 默认 | `0 1px 2px rgba(16,24,40,.05)` |
| 卡片 可点击 hover | `0 4px 12px rgba(16,24,40,.10)` + `translateY(-1px)` |
| 下拉 / Popover / Tooltip | `0 8px 24px rgba(16,24,40,.12)` |
| 弹窗 / 抽屉 | `0 20px 48px rgba(16,24,40,.18)` |

> **禁止给表格行、筛选区、页面分区块单独加阴影。** 阴影只给「浮起来的东西」（卡片、弹层、可点击卡片）。

---

## 5. 组件样式

> 通用约定：**所有组件的默认尺寸用 Element Plus 的 `size="default"`，并在 `app.provide()` / `ElConfigProvider :size="'default'"` 全局注入**，不在每个组件上写 size。
> 全局高度统一：**按钮 34px / 输入框 34px / 下拉 34px / 日期选择器 34px**（EP 默认 32px，需覆盖，见下方 CSS）。

```css
/* 全局控件高度对齐（写在 tokens.css 末尾） */
.el-button { height: 34px; padding: 0 16px; font-size: 14px; font-weight: 500; border-radius: 8px; }
.el-button--large { height: 40px; padding: 0 20px; font-size: 15px; }
.el-button--small { height: 28px; padding: 0 12px; font-size: 13px; }
.el-input__wrapper,
.el-select__wrapper,
.el-date-editor.el-input__wrapper { height: 34px; border-radius: 8px; }
.el-input__inner { height: 32px; line-height: 32px; }
```

### 5.1 按钮

#### 5.1.1 四种类型 × 四态

| 类型 | 默认 | 悬停 Hover | 按下 Active | 禁用 Disabled |
|---|---|---|---|---|
| **主按钮**<br>`type="primary"` | 底 `#2563EB`<br>文字 `#FFFFFF` 14px/500<br>无描边 | 底 `#1D4ED8` | 底 `#1E40AF` | 底 `#A9C6FB`<br>文字 `#FFFFFF`<br>不显示 pointer |
| **次按钮**<br>`type="default"` | 底 `#FFFFFF`<br>描边 1px `#D0D5DD`<br>文字 `#344054` | 描边 `#2563EB`<br>文字 `#175CD3` | 底 `#F2F4F7` | 底 `#F9FAFB`<br>描边 `#E4E7EC`<br>文字 `#98A2B3` |
| **危险按钮**<br>`type="danger"` | 底 `#D92D20`<br>文字 `#FFFFFF` | 底 `#B42318` | 底 `#912018` | 底 `#FCA5A0`<br>文字 `#FFFFFF` |
| **文字按钮**<br>`type="primary" link` | 文字 `#175CD3`<br>无底无边框 | 底 `#EAF1FF`<br>圆角 6px（内边距 0 8px） | 底 `#DCE8FE` | 文字 `#98A2B3` |
| **危险文字按钮**<br>`type="danger" link` | 文字 `#B42318` | 底 `#FEE4E2` | 底 `#FDD9D6` | 文字 `#98A2B3` |

> ⚠️ **危险按钮底色用 `#D92D20` 而不是标签用的 `#F04438`**：白字压 `#F04438` 只有 3.73:1，不达标；`#D92D20` 为 4.83:1 ✅。红色只在「实心按钮」这个场景改用深色，标签、描边、文字仍用 `#F04438` / `#B42318`。
> **同理**：若出现绿色/橙色实心按钮，底色分别用 `#067647` / `#B54708`（≥4.8:1），**绝不用** `#12B76A` / `#F79009` 压白字。
> 必需的 CSS 覆盖：
> ```css
> .el-button--danger { --el-button-bg-color:#D92D20; --el-button-border-color:#D92D20;
>   --el-button-hover-bg-color:#B42318; --el-button-hover-border-color:#B42318;
>   --el-button-active-bg-color:#912018; --el-button-active-border-color:#912018;
>   --el-button-disabled-bg-color:#FCA5A0; --el-button-disabled-border-color:#FCA5A0; }
> ```

#### 5.1.2 尺寸与间距

| 尺寸 | 高度 | 左右内边距 | 字号 | 使用场景 |
|---|---:|---:|---:|---|
| large | 40px | 20px | 15px | 登录按钮、空状态引导按钮 |
| **default** | **34px** | **16px** | **14px** | **全站默认：工具栏、弹窗底部、卡片右上角** |
| small | 28px | 12px | 13px | 表格行内操作、筛选区次要按钮 |
| 图标按钮 | 34×34 | — | — | 顶栏折叠/刷新/通知，圆角 8px，图标 18×18 |

| 项 | 值 |
|---|---|
| 按钮之间间距 | 8px |
| 按钮组内间距（文字按钮组） | 4px，中间用 1px `#E4E7EC` 竖线分隔，竖线高 12px |
| 加载态 | 文案换为进行时态（`保存中…` / `确认出库…` / `正在生成报表…`）+ EP `loading`，**按钮宽度锁定为加载前宽度**（`min-width` 由内容撑开后固定，避免文字变化导致抖动） |
| 禁用态 | 必须写 `title`（如「请先选择客户后再出库」），不只置灰 |

#### 5.1.3 图标 + 文字组合

按钮内图标一律 **16×16**，与文字间距 **6px**，图标用 EP Icons 的线性图标，`stroke-width` 保持 1.5。
主操作按钮右侧放图标（如「导出 Excel ↓」「打印单据 🖨」）；左侧图标只用于「新增 +」。

#### 5.1.4 焦点态（无障碍硬项）

```css
.el-button:focus-visible {
  outline: none;
  box-shadow: 0 0 0 3px rgba(37, 99, 235, 0.24);
}
```

### 5.2 数据卡片（通用容器卡）

所有页面内容都装在卡片里，卡片是唯一的内容容器。

| 项 | 值 |
|---|---|
| 背景 | `#FFFFFF` |
| 圆角 | **14px** |
| 描边 | 1px `#E4E7EC` |
| 阴影 | `0 1px 2px rgba(16,24,40,.05)` |
| 内边距 | 16px（默认） |
| 卡片间距 | 16px（`el-row` gutter 16） |

**卡片头部（Card Header）**

```
┌────────────────────────────────────────────────────────┐
│ 标题 H2 16px/600 #1D2939                 [右上角操作]  │  ← padding 16px 16px
│ 副文 13px/20 #667085                                    │  ← 与主标题间距 4px
├────────────────────────────────────────────────────────┤  ← 1px #E4E7EC（可选）
│ 内容区                                                  │
└────────────────────────────────────────────────────────┘
```

- 头部高度：有副文时 72px，无副文时 56px。
- 头部内边距：`16px 16px`；有副文时 `14px 16px`。
- 右上角操作区：文字按钮 / 图标按钮 / segmented 控件，与标题顶部对齐。
- 分割线：仅当内容区是表格或图表时画 1px 线；纯文字卡不画。

**卡片变体**

| 变体 | 规格 | 用途 |
|---|---|---|
| 默认卡 | 上述 | 表格卡、图表卡、清单卡 |
| 紧凑卡 | 内边距 12px，头部 48px | 侧栏小卡、KPI 之外的指标条 |
| 可点击卡 | hover 时 `box-shadow: 0 4px 12px rgba(16,24,40,.10)` + `translateY(-1px)` + `transition .2s` | 工作台快捷入口卡 |
| 空态卡 | 内容区 min-height 240px，居中 | 无数据时的表格卡 |

### 5.3 顶部 KPI 指标卡

**规格**

| 项 | 值 |
|---|---|
| 高度 | **112px**（min-height，内容不足时保持） |
| 内边距 | **20px** |
| 圆角 | 14px / 白底 / 1px `#E4E7EC` / `shadow-card` |
| 栅格 | `el-row :gutter="16"` + 4 × `el-col :span="6"` |

**内部结构（三行）**

```
┌─────────────────────────────────────────┐
│ 本月销售金额                    [▣]     │  行1：标题 13px/20 #667085（左）
│                                          │        图标块 40×40 圆角10（右）
│ ¥48,260.00                               │  行2：数值 28px/36/600 tabular-nums
│                                          │
│ ↑ 12.4%  较上月                          │  行3：副文 12px/18
└─────────────────────────────────────────┘
     行1→行2 间距 12px   行2→行3 间距 8px
```

**四张卡的配色（用户「色彩丰富」要求的落点之一）**

| # | 卡片 | 主色 | 图标块底色 | 图标色 | 数值颜色 | 图标（EP Icons） |
|:--:|---|---|---|---|---|---|
| 1 | 本月销售金额 | `#2563EB` | `#EAF1FF` | `#2563EB` | `#1D2939` | Money / Wallet |
| 2 | 本月毛利 | `#12B76A` | `#E7F6EF` | `#12B76A` | `#067647` | TrendCharts |
| 3 | 库存预警 | `#F79009` | `#FDF3E7` | `#F79009` | `#B54708` | WarningFilled |
| 4 | 待审核单据 | `#7A5AF8` | `#F4F0FF` | `#7A5AF8` | `#5B21B6` | Tickets |

- 图标块：**40×40，圆角 10px，色块无描边**；内部图标 20×20，`stroke-width` 1.5。
- 数值：28px/36，`font-weight 600`，`letter-spacing -0.4px`，**必须加 `.es-num`（tabular-nums）**。
- 副文「环比」：上升 `↑ 12.4%` 用 `#067647`；下降 `↓ 8.2%` 用 `#B42318`；箭头与文字间距 4px，箭头 12px。后面接灰色说明 `较上月`，颜色 `#98A2B3`。
- 第 3 张（库存预警）整卡可点击，hover 时抬升，点击跳 `/inventory/alert`。
- 第 4 张（待审核）数值 >0 时可点击，跳 `/purchase/order?tab=todo`。

**角色裁剪（按 site-spec §2.2 P02）**

| 角色 | 4 张卡内容 |
|---|---|
| ADMIN | 本月销售金额 / 本月毛利 / 库存预警 / 待审核单据 |
| WAREHOUSE | 本月销售数量 / 库存预警 / 待入库采购单 / 待出库销售单（**隐藏毛利金额**，卡 2 换成数量口径） |
| SALES | 本月我的销售额 / 我的销售单 / 可卖库存商品 / 库存预警（**隐藏采购与毛利**） |

> 卡 2 在 WAREHOUSE 视角下：图标块改青色 `#06AED4`/`#E5F7FB`，因为该角色不该看到「绿=钱」的心理暗示。

### 5.4 表格

#### 5.4.1 基础规格

| 项 | 值 |
|---|---|
| 表头高度 | 44px |
| 表头背景 | `#FFFFFF` |
| 表头文字 | 13px / 20px / 500 / `#475467` |
| 表头下边线 | 1px `#E4E7EC` |
| 数据行高 | **48px**（紧凑模式 40px，仅主子表明细用） |
| 单元格内边距 | `12px 16px`（首末列同为 16px） |
| 行间线 | 1px `#E4E7EC`，**竖线全关**（`border` 关、`stripe` 见下） |
| 单元格文字 | 14px / 22px / 400 / `#344054` |
| 斑马纹 | **列表页关闭**（靠 hover 区分）；**主子表明细表开启**，斑马色 `#F9FAFB` |
| 行悬停 | 背景 `#F9FAFB`，`transition: background .15s` |
| 选中行 | 背景 `#EAF1FF` |
| 表格外框 | 无（放在 14px 圆角卡片内，卡片 `overflow: hidden`） |

#### 5.4.2 列对齐规则（全站统一，不许各页自定）

| 列类型 | 对齐 | 附加样式 |
|---|---|---|
| 单号 / 商品编码 / 名称 / 供应商 / 客户 / 操作人 | 左 | 单号与 SKU 加 `.es-num` |
| 数量 / 金额 / 单价 / 毛利率 / 占比 | **右** | `.es-num` + 字重 600 |
| 状态 / 类型 | 居中 | 标签组件 |
| 时间 | 左 | `.es-num`，13px `#667085` |
| 操作 | 左 | 文字按钮组 |

#### 5.4.3 行的特殊状态

| 状态 | 表现 |
|---|---|
| **低于预警阈值** | 「账面库存」列文字 `#B54708` + 字重 600；整行左侧 3px 竖条 `#F79009` |
| **库存不足** | 「账面库存」列文字 `#B42318` + 字重 600；整行左侧 3px 竖条 `#F04438` |
| **已冲销单据** | 整行文字 `#98A2B3`，背景 `#F9FAFB`，操作列只剩「查看详情」 |
| **已作废单据** | 整行文字 `#98A2B3`，单号加删除线 |

> 左侧竖条用 `.el-table__row.es-row--warn td:first-child::before` 伪元素实现（宽 3px，高 100%，绝对定位在单元格最左）。

#### 5.4.4 固定列

| 场景 | 配置 |
|---|---|
| 操作列 | **永远固定右侧** `fixed="right"` |
| 操作列宽度 | 2 个操作 = 140px；3 个 = 200px；4 个 = 260px |
| 首列（商品名 / 单号） | 仅当总列数 ≥ 9 且在 ≤1280 屏时才 `fixed="left"` |
| 固定列阴影 | EP 默认的滚动阴影改为 `inset` 形式：左侧 `inset 6px 0 6px -6px rgba(16,24,40,.12)` |

#### 5.4.5 空状态

```text
        [ 插画 120×96 ]           ← 通用空箱插画；库存预警页用 160×128 绿色对勾插画
                                   （与插画间距 16px）
      还没有商品档案               ← 14px/22 #344054 600
                                   （间距 8px）
  先录入第一个商品，之后才能开入库单和销售出库单   ← 13px/20 #667085
                                   （间距 16px）
        [ 新增商品 ]               ← 主按钮 34px
```

- 卡片内空态区 **min-height 240px**，垂直水平居中。
- 表格内空态：**保留表头**，空态区 min-height 200px。
- 文案严格取 `content-plan.md` §2.4，前端不许自造。

#### 5.4.6 加载骨架

| 场景 | 方案 |
|---|---|
| 页面首次进入（表格 + 筛选区） | `el-skeleton`：`animated`，`rows="5"`，每块高 32px，块间距 12px；筛选区用 4 个 160×34 的圆角矩形 |
| 切换分页 / 搜索 | 表格区 `v-loading`，遮罩 `rgba(255,255,255,.65)`，spinner 主色 `#2563EB`，**骨架与 loading 不叠加** |
| 图表首次进入 | `el-skeleton` 矩形，高度 = 该图表实际高度（280px） |
| 骨架出现时长 | 少于 300ms 的请求**不显示**骨架（防闪），用 `setTimeout 300` 再置 `loading=true` |

#### 5.4.7 分页

| 项 | 值 |
|---|---|
| 位置 | 卡片内、表格下方，`border-top: 1px #E4E7EC` |
| 内边距 | `12px 16px` |
| 对齐 | 右对齐 |
| 组件 | `<el-pagination background small layout="total, sizes, prev, pager, next, jumper">` |
| 每页条数 | 默认 **20**，可选 `[10, 20, 50, 100]` |
| 当前页 | 底 `#2563EB` 文字 `#FFFFFF` 圆角 6px |
| 悬停 | 文字 `#175CD3`，无底色 |
| 总数文案 | `共 128 条` 13px `#667085` |

### 5.5 表单

#### 5.5.1 布局与标签

| 区域 | 标签位置 | 说明 |
|---|---|---|
| **弹窗 / 抽屉内的表单** | `label-position="top"`（标签在输入框**上方**） | 避免中文标签长度不齐导致的输入框左边缘错位 |
| **页面顶部筛选区** | **不显示 label**，只用 placeholder | 筛选区单行紧凑排列 |
| 明细表内嵌输入 | 无 label，靠表头 | |

| 项 | 值 |
|---|---|
| 标签文字 | 13px / 20px / 500 / `#344054` |
| 标签与输入框间距 | **4px** |
| 必填标记 | label 左侧红色 `*`，色 `#F04438`，与文字间距 2px（EP 默认行为，保留） |
| 表单项之间间距 | **20px**（`el-form-item` margin-bottom 20px，其中 4px 留给错误提示位） |
| 两列布局行间距 | 同为 20px |

#### 5.5.2 输入控件

| 状态 | 边框 | 阴影 | 文字 |
|---|---|---|---|
| 默认 | 1px `#D0D5DD` | 无 | `#344054` |
| 悬停 | 1px `#98A2B3` | 无 | — |
| **聚焦** | 1px `#2563EB` | `0 0 0 3px rgba(37,99,235,.12)` | — |
| **错误** | 1px `#F04438` | `0 0 0 3px rgba(240,68,56,.12)` | — |
| 只读 / 禁用 | 1px `#E4E7EC`，底 `#F9FAFB` | 无 | `#475467`（只读）`#98A2B3`（禁用） |

- 高度 34px，圆角 8px，字号 14px，内边距 `0 12px`。
- 金额输入：前缀 `¥`（12px `#667085`，与数字间距 4px），**右对齐 + tabular-nums**（内容右对齐，placeholder 左对齐）。
- 数量输入：后缀单位（如「箱」12px `#667085`），右对齐 + tabular-nums。
- 下拉 / 日期：高度 34px，圆角 8px，箭头图标 16px `#98A2B3`。

#### 5.5.3 校验提示

```css
/* EP 默认 error 是 absolute，会压住下一行；改为占位流式 */
.el-form-item__error {
  position: static;
  padding-top: 4px;
  font-size: 12px;
  line-height: 18px;
  color: #B42318;
}
.el-form-item { margin-bottom: 20px; }
```

- 触发时机：**失焦即校验**（`validate-trigger: 'blur'`），提交时再全量校验。
- 提示文案句式：「哪里错了 + 怎么改」（如 `数量必须为大于 0 的整数`），文案取自 `content-plan.md` §2.3。
- 错误提示前带 12×12 感叹号图标（色 `#F04438`），与文字间距 4px。
- **错误出现时表单不得跳动**：错误提示占用 22px 固定位置（`static` + `padding-top 4px`），与 20px margin 配合。

#### 5.5.4 主子表 · 明细行（采购单 / 销售单 / 盘点单共用）

```
┌ 卡片头 ────────────────────────────────────────────────────────┐
│ 商品明细                                        [＋ 添加商品]  │
├────────────────────────────────────────────────────────────────┤
│ 商品名称      │可用库存│ 数量 │采购单价│   金额   │ 操作 │
│ [选择商品  ▾] │  87 箱 │[ 50 ]│[18.00]│¥900.00 │ 删除 │  ← 行高 56px
│ [选择商品  ▾] │  12 箱 │[  0 ]│[     ]│¥0.00   │ 删除 │     斑马纹 #F9FAFB
├────────────────────────────────────────────────────────────────┤
│ 合计 3 种商品 · 总数量 128 · 总金额 ¥2,304.00  （右对齐，56px 高）│
└────────────────────────────────────────────────────────────────┘
```

| 项 | 值 |
|---|---|
| 明细区放在 | 独立卡片内（不与「基本信息」同卡），卡片间距 16px |
| 明细表头 | 高度 40px（比列表表格矮 4px，与主表区分） |
| 明细行高 | **56px**（内嵌 32px 高的输入框，圆角 6px） |
| 斑马纹 | **开启**，`#F9FAFB` |
| 列宽 | 商品名称自适应（min 240px）；可用库存 100px 只读；数量 120px；单价 140px；金额 140px 只读；操作 80px |
| 「可用库存」列 | 只读文字 13px，正常 `#667085`；低于阈值时 `可用 87`（橙 `#B54708`）；不足时（红 `#B42318`） |
| 数量/单价输入框 | 右对齐 + tabular-nums + 字重 600 |
| 金额列 | 只读，底 `#F9FAFB`，文字 14px/600 `#1D2939` + `.es-num` |
| 超卖即时提示 | 数量超过可用库存时：输入框变错误态 + 下方 12px 红字 `可用库存仅 87 箱`（与表单错误同规格） |
| 「添加商品」按钮 | **全宽虚线按钮**：高 40px，`border: 1px dashed #A9C6FB`，圆角 8px，文字 14px `#175CD3`，hover 底 `#EAF1FF`；放在明细表最后一行下方 |
| 删除行 | 行内文字按钮（`type="danger" link`，13px），禁用当只剩 1 行 |
| 底部汇总条 | 卡片最底部，高 **56px**，底 `#F9FAFB`，`border-top 1px #E4E7EC`，内边距 `0 16px`，右对齐；格式 `合计 3 种商品 · 总数量 128 · 总金额 ¥2,304.00`；总金额 20px/600 `#1D2939` |
| 选商品交互 | `GoodsSelectDialog`：搜索框支持编码/名称模糊；回车选中当前行商品并**自动跳到下一行数量列**；弹窗宽 720px，内嵌 5 行表格 |

#### 5.5.5 筛选区（列表页顶部）

| 项 | 值 |
|---|---|
| 容器 | 白卡，padding `16px 16px 0`（底部由按钮行撑开） |
| 排布 | `el-row :gutter="16"` + `el-col :span="6"`（4 项/行）；日期范围占 `span="8"` |
| 控件高度 | 34px |
| 底部按钮行 | `padding: 0 16px 16px`，右对齐或紧跟最后一项右侧；按钮间 8px |
| 按钮 | 搜索（主）｜ 重置（次）；导出 Excel 放右侧边距 24px 处或卡片右上角 |
| 标签 | 不显示 label，全部用 placeholder（如 `搜索商品名称/商品编码`） |

### 5.6 弹窗与抽屉

#### 5.6.1 弹窗（Dialog）

| 宽度档 | 值 | 用途 |
|---|---|---|
| 小 | **480px** | 确认类（删除/冲销/确认调整/重置密码） |
| 中 | **520px** | 单列表单（分类、供应商、客户、用户、修改密码） |
| 大 | **720px** | 两列表单（商品档案） |
| 特大 | **880px** | 主子表（采购单、销售单、盘点单） |

| 结构 | 规格 |
|---|---|
| 遮罩 | `rgba(16,24,40,.45)`，点击遮罩**不关闭**（表单类防误关），确认类可关 |
| 圆角 | 14px，`overflow: hidden` |
| 阴影 | `0 20px 48px rgba(16,24,40,.18)` |
| 位置 | `align-center`（垂直居中） |
| Header | padding `20px 24px`；标题 16px/24/600 `#1D2939`；关闭按钮 32×32 圆角 8px 图标 18px `#98A2B3`，hover 底 `#F2F4F7` |
| Body | padding `0 24px 24px`；`max-height: calc(100vh - 280px)`，超出滚动；滚动条细样式（4px，`#E4E7EC`） |
| Footer | padding `16px 24px`；`border-top: 1px #E4E7EC`；**右对齐**；按钮间距 8px |

**按钮顺序（从右到左）**：`主操作 → 次操作/取消`。
主操作在最右侧，取消在其左侧。弹窗内「关闭」文案一律用「取消」（content-plan §2.2）。

#### 5.6.2 确认类弹窗（必须用 `el-dialog` 封装，不用 `ElMessageBox`）

理由：`ElMessageBox` 里塞 HTML 样式控制弱，而确认类弹窗必须显示「后果说明」，是答辩演示的关键画面。
封装组件 `<EsConfirmDialog>`，四种预设：

| 类型 | 标题 16px/600 | 正文 14px/22 `#344054` | 主按钮 |
|---|---|---|---|
| 删除 | `删除「A4复印纸 70g」？` | 后果说明（取 content-plan §2.4/P2 文案） | `确认删除` 危险实心 |
| 冲销 | `冲销入库单 RK20250618001？` | 后果说明 | `确认冲销` 危险实心 |
| 执行 | `确认入库？` | 摘要（供应商/商品数/数量/金额 + 结果说明） | `确认入库` 主按钮 |
| 纠正 | `完成盘点并调整账面库存？` | 后果说明 | `确认调整` 危险实心 |

- 确认类弹窗**必须**包含三要素：① 操作对象名；② 会发生什么；③ 是否可撤销。这是 content-plan §2.5 的硬要求，也是答辩加分点。
- 正文前可加一行 40×40 圆形警示图标块：删除/冲销用 `#FEE4E2` 底 + `#F04438` 感叹号；执行类用 `#EAF1FF` 底 + `#2563EB` 对勾。
- 次按钮文案按 content-plan：删除/冲销 → `取消`；入库/出库 → `返回修改`；盘点 → `再核对一下`。

#### 5.6.3 抽屉（Drawer）

| 项 | 值 |
|---|---|
| 宽度 | 详情类 **720px**；流水类 **720px**；筛选类 480px |
| 方向 | 从右向左（`direction="rtl"`） |
| 圆角 | 左侧两角 14px（右侧贴边 0） |
| Header | padding `20px 24px`，`border-bottom: 1px #E4E7EC`，标题 16px/600，右侧关闭按钮 32×32 |
| Body | padding `24px`，可滚动 |
| Footer | padding `16px 24px`，`border-top: 1px #E4E7EC`，右对齐 |
| 遮罩 | 同弹窗 |

**典型用法（按 site-spec 组件清单）**

| 抽屉 | 内容 |
|---|---|
| `TransactionDrawer`（实时库存页） | 顶部：商品名 + SKU + 当前账面库存（大字 20px）；中部：`bizType` 筛选 segmented；下部：库存流水表格（8 列，行高 48px） |
| `InboundDetailDrawer` / `OutboundDetailDrawer` | 顶部：单号 + 状态标签 + 供应商/客户；中部：明细表（只读）；底部：制单人/审核人/时间 |
| `CheckDetailDrawer` | 主子表，实盘数输入直接可编辑 |

### 5.7 导航

#### 5.7.1 全局布局骨架

```
┌──────────┬──────────────────────────────────────────────────────┐
│          │ 顶栏 56px  [☰] 工作台 / 采购订单        [切换][🔔][王] │  白底 #FFFFFF
│ 侧边栏   ├──────────────────────────────────────────────────────┤
│ 240px    │                                                       │
│ (折叠64) │  内容区  #F5F7FA   padding 16/24px                    │
│ 白底     │  ┌─────────────────────────────────────────────────┐  │
│          │  │ 卡片卡片卡片…                                    │  │
│ ▣ 存易通  │  └─────────────────────────────────────────────────┘  │
│ ○ 工作台  │                                                       │
│ ▸ 基础档案│  （内容区独立滚动，顶栏与侧边栏固定不滚）              │
│ ▸ 采购管理│                                                       │
│ ▸ 销售管理│                                                       │
│ ▸ 库存管理│                                                       │
│ ▸ 盘点管理│                                                       │
│ ▸ 报表中心│                                                       │
│ ▸ 系统管理│                                                       │
└──────────┴──────────────────────────────────────────────────────┘
```

| 区域 | 规格 |
|---|---|
| 顶栏 | 高 **56px**，底 `#FFFFFF`，底部 1px `#E4E7EC`，`position: fixed`，z-index 1000 |
| 侧边栏 | 宽 **240px**（折叠 64px），底 `#FFFFFF`，右侧 1px `#E4E7EC`，`position: fixed`，z-index 1001 |
| 内容区 | `margin-left: 240px`（折叠时 64px），`padding-top: 56px`，底 `#F5F7FA`，`min-height: 100vh`，**独立滚动容器** |
| 过渡 | 侧边栏宽度 `transition: width .22s cubic-bezier(.4,0,.2,1)` |

#### 5.7.2 侧边栏菜单

| 项 | 值 |
|---|---|
| Logo 区 | 高 56px，padding-left 20px；24×24 图标 + 「存易通」16px/600 `#1D2939`，间距 8px；与顶栏同高形成 T 字骨架 |
| 菜单项高度 | **40px** |
| 菜单项外边距 | `4px 12px`（左右各 12px） |
| 菜单项内边距 | `0 12px` |
| 圆角 | 8px |
| 图标 | 18×18，`stroke-width` 1.5，与文字间距 8px |
| 一级菜单文字 | 14px / 22px / **500** |
| 二级菜单文字 | 14px / 22px / 400，左侧额外缩进 20px |
| 分组箭头 | 16×16，`#98A2B3`，展开旋转 180°，`transition .2s` |

| 状态 | 背景 | 文字 | 图标 |
|---|---|---|---|
| 默认 | 透明 | `#475467` | `#667085` |
| 悬停 | `#F2F4F7` | `#1D2939` | `#475467` |
| **选中（当前路由）** | **`#EAF1FF`** | **`#175CD3` 500** | **`#2563EB`** |
| 选中且展开的父级 | 透明 | `#175CD3` | `#2563EB` |
| 角色无权限 | 不渲染（菜单项整体 `v-if`，不做置灰） |

- 侧边栏底部可放折叠按钮（高度 40px，与菜单同宽，图标 18px 旋转 180°）。
- **折叠态（64px）**：
  - Logo 区只显示 24×24 图标，居中。
  - 一级菜单显示 18×18 图标，居中在 40×40 圆角 8px 容器里。
  - hover 时右侧弹出 Tooltip：底 `#1D2939`，文字 12px `#FFFFFF`，圆角 6px，padding `6px 10px`，placement `right`，偏移量 8px。
  - 折叠态下 hover 二级菜单会浮出子菜单面板（EP 默认 popper），面板圆角 10px，`shadow-pop`，宽 180px。

#### 5.7.3 顶栏

```
[☰ 折叠]   面包屑：基础档案 / 商品管理                 [身份切换▾] [🔔] [ 王刚 ▾ ]
 20px                                                              24px 8px 24px
```

| 元素 | 规格 |
|---|---|
| 折叠按钮 | 32×32 图标按钮，圆角 8px，图标 18px `#475467`，hover 底 `#F2F4F7`；距左边 20px |
| 面包屑 | 父级 13px `#667085`，分隔符 `/` 13px `#98A2B3`，当前页 14px/500 `#344054`；各部分间距 8px |
| 身份切换（P1，仅 ADMIN） | 次按钮 34px，文案「视角：系统管理员 ▾」，下拉三选项；切换后顶栏该按钮文字同步变化，并在右上角常驻一条 12px 提示条 `当前以仓管员视角查看` |
| 通知铃铛 | 32×32 图标按钮；有未读时右上角 8×8 红点 `#F04438`，配 1px 白描边 |
| 用户下拉 | 头像 **32×32 圆形**（无照片时用姓名首字 + 色块，色块底 `#EAF1FF` 文字 `#175CD3`，或按姓名 hash 取 §1.2 四辅助色之一）；姓名 14px `#344054`；右侧箭头 16px；点击弹出下拉，宽 200px，`shadow-pop`，圆角 10px，padding 8px |
| 用户下拉菜单项 | 「修改密码」「退出登录」，每项 36px 高，圆角 8px，padding `0 12px`，图标 16px，hover 底 `#F2F4F7`；中间 1px `#E4E7EC` 分割线，上下 margin 4px |
| 元素间距 | 右侧三个元素之间 8px，最右侧元素距右边缘 24px |

> D5 决策：**个人中心不设独立路由**，「修改密码」在用户下拉里以 520px 弹窗承载。

### 5.8 标签、提示与反馈

#### 5.8.1 状态标签

见 **§2.2**，全站统一封装 `<EsStatusTag>`，禁止各页手写 `el-tag` 带 `color` 属性。

#### 5.8.2 流水类型标签（库存流水页 / 抽屉内）

| 类型 | 文字色 | 底色 | 描边 | 圆点 |
|---|---|---|---|---|
| 采购入库 | `#067647` | `#E7F6EF` | `#9AE6B4` | `#12B76A` |
| 销售出库 | `#175CD3` | `#EAF1FF` | `#A9C6FB` | `#2563EB` |
| 盘点调整 | `#5B21B6` | `#F4F0FF` | `#D6C8FE` | `#7A5AF8` |
| 单据冲销 | `#B42318` | `#FEE4E2` | `#FCA5A0` | `#F04438` |

#### 5.8.3 顶部提示条（Alert）

| 类型 | 底色 | 描边 | 文字 | 左侧色条 |
|---|---|---|---|---|
| 危险（预警页顶部） | `#FEE4E2` | `#FCA5A0` | `#B42318` | 3px `#F04438` |
| 警告 | `#FDF3E7` | `#F9C77D` | `#B54708` | 3px `#F79009` |
| 信息 | `#EAF1FF` | `#A9C6FB` | `#175CD3` | 3px `#2563EB` |

规格：高 **44px**（可换行时 min-height 44px），圆角 10px，内边距 `12px 16px`，文字 13px/20 500；左侧色条用 `border-left: 3px solid`；右侧可放文字按钮（如「查看全部」）。位置：卡片上方，与下方卡片间距 16px。

#### 5.8.4 Message（Toast）

| 项 | 值 |
|---|---|
| 位置 | 右上，距顶 68px（避开 56px 顶栏 + 12px），距右 24px |
| 容器 | 白底 `#FFFFFF`，1px `#E4E7EC`，圆角 10px，`shadow-pop`，padding `12px 16px` |
| 尺寸 | `min-width: 320px`，`max-width: 480px` |
| 文字 | 14px / 22px / `#344054` |
| 图标 | 16×16，与文字间距 8px：成功 `#12B76A` 对勾 / 错误 `#F04438` 叉圆 / 警告 `#F79009` 三角 / 信息 `#2563EB` 信息 |
| 成功 | 3s 自动消失 |
| 错误 | **4.5s 且可手动关闭**（EP 需自定义 duration 与 `showClose: true`） |
| 堆叠 | 同时最多 3 条 → `grouping: true` |
| 危险操作结果 | **不用 Toast，用 Modal**（content-plan §2.5） |

```css
.el-message {
  background: #FFFFFF; border: 1px solid #E4E7EC; border-radius: 10px;
  box-shadow: 0 8px 24px rgba(16,24,40,.12); padding: 12px 16px;
  min-width: 320px; max-width: 480px;
}
.el-message__content { font-size: 14px; line-height: 22px; color: #344054; }
```

#### 5.8.5 空状态

规格见 **§5.4.5**（表格内）与 **§5.2**（卡片内）。
库存预警页空态（**演示第 7 步与第 10 步的关键对比画面，必须重点做**）：

```
              ╭─────────────╮
              │   ✓  96×96  │  圆形色块，底 #E7F6EF，内嵌 48×48 对勾 #12B76A
              ╰─────────────╯
                                 （间距 16px）
                  暂无预警商品          14px/22 600 #067647
                                 （间距 8px）
            所有商品的库存都在预警阈值以上   13px/20 #667085
                                 （间距 16px）
       预警在每次入库、出库、盘点后自动重算，无需手动刷新   12px/18 #98A2B3
```

#### 5.8.6 分段控件（列表 Tab / 报表日期范围 / 预警筛选）

用 `el-radio-group` 实现 segmented：

| 项 | 值 |
|---|---|
| 容器 | 底 `#F2F4F7`，圆角 8px，padding 2px，内嵌 1px |
| 单项 | 高 28px，圆角 6px，padding `0 12px`，文字 13px/500 |
| 未选中 | 文字 `#475467`，透明底 |
| **选中** | 底 `#FFFFFF`，文字 `#175CD3`，`shadow-card` |
| 数量角标 | 选中项文字右侧 12px/18 的小标签，底 `#EAF1FF` 文字 `#175CD3`，圆角 4px，padding `0 4px`，与文字间距 4px |

> 用在：采购/销售订单页「我创建的 12 / 待我审核 3 / 全部 128」；报表页「近 7 天 / 近 30 天 / 本月 / 自定义」；预警页「全部 / 低于下限 / 高于上限」。

#### 5.8.7 步骤条（盘点四步）

| 项 | 值 |
|---|---|
| 容器 | 白卡，padding 24px，margin-bottom 16px |
| 组件 | `<el-steps :active="n" align-center finish-status="success">` |
| 圆点 | 28×28，字号 13px/500 |
| 未完成 | 底 `#F2F4F7`，描边 1px `#D0D5DD`，文字 `#667085` |
| 进行中 | 底 `#2563EB`，文字 `#FFFFFF` |
| 已完成 | 底 `#EAF1FF`，文字 `#175CD3`，内容为 14×14 对勾 |
| 连接线 | 2px，已完成 `#2563EB`，未完成 `#E4E7EC` |
| 标题 | 14px/22：当前步 `#175CD3` 600，已过 `#344054` 500，未到 `#98A2B3` 400 |
| 描述 | 12px/18 `#98A2B3` |

四个步骤文案（content-plan P13）：`选择盘点范围 → 录入实盘数 → 确认差异 → 完成调整`。

---

## 6. 图表规范（ECharts 5）

> 落地方式：`src/plugins/echarts.ts` 里导出 `registerTheme()` 并注册主题 `es`，所有图表 `echarts.init(el, 'es')`，**禁止在每个图表 option 里重复写颜色**。
> 统一封装 `<EsChart :option="…" height="280" />`，内部处理 init / resize（ResizeObserver）/ dispose。

### 6.1 统一调色板（8 色，顺序固定）

```js
export const ES_PALETTE = [
  '#2563EB', // 1 蓝  —— 主色，永远代表「金额 / 销售」这条主线
  '#12B76A', // 2 绿  —— 毛利 / 已完成 / 盘盈
  '#F79009', // 3 橙  —— 成本 / 预警 / 毛利率
  '#7A5AF8', // 4 紫  —— 库存 / 调整
  '#06AED4', // 5 青  —— 数量 / 客单价
  '#F04438', // 6 红  —— 亏损 / 冲销
  '#EE46BC', // 7 洋红 —— 备用第 7 分类
  '#B54708', // 8 赭棕 —— 备用第 8 分类
];
```

| 图表类型 | 用色规则 |
|---|---|
| 单系列折线 / 柱状 | 固定用 **#1 蓝 `#2563EB`** |
| 多系列（2–3 条） | 按序取 #1 蓝 / #2 绿 / #3 橙 |
| 饼图 / 环形图（分类占比） | 按序取全部 8 色，**分类数 > 8 时第 9 起循环并降低 20% 饱和度** |
| 排行横向柱状（Top 10） | 单色 `#2563EB`，**不逐条变色**（逐条变色会削弱排序信息） |
| 利润组合图 | 柱 = 毛利 `#2563EB`，线 = 毛利率 `#F79009` |
| 负向数值（毛利为负） | 强制 `#F04438`，由 `itemStyle.color` 回调处理 |

### 6.2 折线图

| 项 | 值 |
|---|---|
| 线宽 | 2px |
| 平滑 | **`smooth: false`**（趋势线不拉圆滑，避免答辩时被说「数据做了美化」） |
| 拐点 | `symbol: 'circle'`，`symbolSize: 6`，`showSymbol: false`（hover 才显示） |
| 面积渐变 | 单系列时开启：`rgba(37,99,235,.16)` → `rgba(37,99,235,0)`，纵向渐变 |
| 空值 | `connectNulls: false`，断点留空 |
| hover 高亮 | `emphasis.focus: 'series'`，非 hover 系列降到 `opacity .25` |
| 高度 | 280px |

### 6.3 柱状图

| 项 | 值 |
|---|---|
| 柱宽 | 固定 **16px**（`barWidth: 16`），保证 30 天数据不挤、7 天数据不空 |
| 柱间距 | `barCategoryGap: '40%'` |
| 圆角 | `[4, 4, 0, 0]`（仅上方两角） |
| 背景柱 | 关闭（不用 `showBackground`，页面底已是浅灰） |
| 横向排行 | `barWidth: 16`，圆角 `[0, 4, 4, 0]`，`label` 显示在柱右侧（`position: 'right'`），12px `#475467` |
| 高度 | 280px |

### 6.4 饼图 / 环形图

| 项 | 值 |
|---|---|
| 类型 | **环形**（`radius: ['52%', '76%']`），不用实心饼、不用玫瑰图 |
| 扇区间隔 | `itemStyle: { borderColor: '#FFFFFF', borderWidth: 2 }` |
| 圆角 | 0（环形图扇区圆角会显脏） |
| 中心文字 | 用 `title` 居中：主值 24px/600 `#1D2939`，副文 12px `#667085`，间距 4px |
| 外部标签 | `label: { formatter: '{b} {d}%', fontSize: 12, color: '#475467' }` |
| 引导线 | `labelLine: { length: 12, length2: 12, lineStyle: { color: '#D0D5DD' } }` |
| 图例 | 底部居中，`icon: 'circle'` 8px，文字 12px `#475467`，`itemGap: 16`，`itemWidth: 8` |
| 高度 | 280px |

### 6.5 网格与坐标轴

```js
grid: { left: 8, right: 8, top: 32, bottom: 8, containLabel: true }
```

| 轴 | 项 | 值 |
|---|---|---|
| X 轴 | 轴线 | `axisLine: { lineStyle: { color: '#E4E7EC' } }` |
| X 轴 | 刻度线 | `axisTick: { show: false }` |
| X 轴 | 标签 | 12px `#667085`，`margin: 12`；`interval: 0`，超过 15 个标签时 `rotate: 0` + `hideOverlap: true` |
| Y 轴 | 轴线 | `show: false` |
| Y 轴 | 分割线 | `splitLine: { lineStyle: { color: '#E4E7EC', type: 'dashed' } }` |
| Y 轴 | 标签 | 12px `#98A2B3`；金额轴加 `formatter: v => '¥' + v.toLocaleString('zh-CN')`；百分比轴 `formatter: '{value}%'` |
| 双轴（利润） | 左轴金额 `#98A2B3`，右轴百分比 `#98A2B3`，右轴 `splitLine: { show: false }` | |

> **全局字体**：`textStyle: { fontFamily: 'Inter, "PingFang SC", "Microsoft YaHei", sans-serif' }`，数字处加 `fontFeatureSettings: '"tnum" 1'`。

### 6.6 Tooltip（统一配置，白底不用黑底）

```js
tooltip: {
  trigger: 'axis',                 // 饼图用 'item'
  backgroundColor: '#FFFFFF',
  borderColor: '#E4E7EC',
  borderWidth: 1,
  padding: 12,
  textStyle: { color: '#344054', fontSize: 13, lineHeight: 20 },
  extraCssText: 'box-shadow: 0 8px 24px rgba(16,24,40,.12); border-radius: 10px;',
  axisPointer: {
    type: 'line',
    lineStyle: { color: '#D0D5DD', type: 'dashed', width: 1 },
    // 柱状图改用 'shadow'：shadowStyle: { color: 'rgba(37,99,235,.06)' }
  },
  // formatter：标题行 12px #667085；每行 "● 名称    值"，值 600 字重 + tabular-nums
}
```

### 6.7 容器高度与动画

| 图表 | 高度 |
|---|---|
| 近 7 天销售趋势（折线） | 280px |
| 销量 Top 5 / Top 10（横向柱） | 280px |
| 分类销量占比（环形） | 280px |
| **毛利趋势（柱 + 线组合）** | **320px** |
| 卡片内图表左右内边距 | 16px |

```js
animation: true,
animationDuration: 600,
animationDurationUpdate: 300,
animationEasing: 'cubicOut',
```

### 6.8 三个必须遵守的约定

1. **空数据不渲染图表**：`v-if="data.length"`，否则渲染空卡片。空时显示引导卡（主文案 14px + 副文案 13px + 「去开第一张销售单」按钮），按 site-spec §2.4 摩擦点清单 P1 项。
2. **Resize 必须处理**：容器用 `ResizeObserver` 监听，`chart.resize()` 防抖 120ms；侧边栏折叠时也要触发（宽度变化 240→64）。
3. **组件销毁必须 dispose**：`onBeforeUnmount(() => chart?.dispose())`，否则路由切换会内存泄漏，答辩时切几次页面就卡。

### 6.9 各页图表清单（与 site-spec 组件清单对齐）

| 页 | 图表 | 类型 | 高度 | 配色 |
|---|---|---|---|---|
| P02 工作台 | 近 7 天销售趋势 | 折线 + 面积渐变 | 280 | #1 蓝 |
| P02 工作台 | 销量 Top 5 商品 | 横向柱 | 280 | #1 蓝（单色） |
| P15 销量报表 | 销量趋势 | 折线 | 280 | #1 蓝 |
| P15 销量报表 | 商品销量排行 Top 10 | 横向柱 | 280 | #1 蓝 |
| P15 销量报表 | 分类销量占比 | 环形 | 280 | 8 色轮换 |
| P16 利润报表 | **毛利趋势** | **柱（毛利）+ 线（毛利率）双轴** | 320 | 柱 #1 蓝 / 线 #3 橙 |
| P16 利润报表 | 毛利率低于 0 的柱 | 单柱变红 `#F04438` | — | 回调覆盖 |

> 利润报表是 D3「移动加权平均成本」决策的视觉落点：柱=毛利额、线=毛利率，两条曲线必须能同时看出「量」与「率」，这是答辩第 13 步的核心画面。

---

## 7. 响应式断点

> **定位：这是一套 PC 优先的 B 端后台规范，不是移动优先。** 手机端只做到「能看能查」，不做开单操作。
> **最重要的断点不是 1920，而是 1152（1440 屏、侧栏展开、扣掉左右 24px 内边距后的可用宽度）**——答辩演示清单要求「浏览器全屏 + 页面缩放 125%」，125% 缩放下的 1920 屏等效为 1536，1440 屏等效为 1152。**所有线框与栅格必须先在 1152 下验证通过。**

### 7.1 断点定义

| 断点 | 视口宽 | 场景 |
|---|---|---|
| `xs` | < 1024px | 手机 / 平板竖屏（只做查看，不保证开单体验） |
| `sm` | 1024 – 1279px | 平板横屏 / 小尺寸笔记本 |
| `md` | 1280 – 1439px | **1366 笔记本（答辩常见机型）** |
| `lg` | 1440 – 1919px | **1440 笔记本（答辩推荐机型）** |
| `xl` | ≥ 1920px | 外接显示器 / 投影 |

### 7.2 布局规则（按断点）

| 项 | xs <1024 | sm 1024–1279 | md 1280–1439 | lg 1440–1919 | xl ≥1920 |
|---|---|---|---|---|---|
| 侧边栏形态 | **抽屉（overlay）**，默认收起 | **默认折叠 64px** | 展开 240px | 展开 240px | 展开 240px |
| 侧边栏宽 | 240px（浮层） | 64px（可手动展开，展开时浮层盖住内容） | 240px | 240px | 240px |
| 内容区可用宽 | 视口 − 32px | **912px** | **1078px** | **1152px** | **1632px** |
| 内容左右内边距 | 16px | 16px | 24px | 24px | 24px |
| KPI 卡 | 1 列（span 24） | 2 列（span 12），2×2 | 4 列（span 6） | 4 列（span 6） | 4 列（span 6） |
| 筛选区每行项数 | 1 | 2 | 3 | **4** | 4 |
| 图表主区 | span 24 | span 24 | span 16 | span 16 | span 16 |
| 图表副区 | span 24 | span 24 | span 8 | span 8 | span 8 |
| 弹窗宽度 | `min(96vw, 480px)` | `min(90vw, 720px)` | 720 / 880px | 720 / 880px | 720 / 880px |
| 表格横向滚动 | 允许 | 尽量避免（先隐藏列） | 禁止（隐藏列） | 禁止 | 禁止 |

**侧边栏折叠规则（三条）**

1. **≥1280px 默认展开；1024–1279px 默认折叠，且记住用户手动选择**（存 `localStorage`）。
2. **<1024px 改为抽屉**：顶栏 ☰ 点击后从左侧滑出 240px 遮罩层，点击遮罩或选择菜单项后自动收起。
3. 侧边栏宽度变化时，图表容器必须 `resize()`（见 §6.8），否则折叠后图表右侧留白 176px——这是最容易被老师看到的破图。

### 7.3 表格列优先级（窄屏按序隐藏次要列）

**优先级定义**：`P0` = 任何屏都显示（且可固定）；`P1` = <1280px 隐藏；`P2` = <1440px 隐藏。

| 页面 | P0（永不隐藏） | P1（<1280 隐藏） | P2（<1440 隐藏） |
|---|---|---|---|
| **P03 商品管理** | 商品编码、商品名称、账面库存、状态、操作(固定右) | 分类、销售单价、预警阈值 | 单位、采购单价 |
| **P07 采购入库** | 采购单号、供应商、总金额、状态、操作 | 总数量、制单人、提交时间 | 商品数 |
| **P09 销售出库** | 销售单号、客户、总金额、状态、操作 | 总数量、制单人、提交时间 | 商品数 |
| **P11 实时库存** | 商品编码、商品名称、账面库存、状态、操作 | 分类、预警阈值、更新时间 | 单位、库存金额 |
| **P12 库存预警** | 商品编码、商品名称、账面库存、缺口、状态、操作 | 分类、预警阈值 | 最近入库时间 |
| **P13 库存盘点** | 盘点单号、盘点范围、商品数、状态、操作 | 创建人、创建时间 | 差异项数 |
| **P16 利润报表** | 商品、销售数量、销售金额、毛利、毛利率 | 分类、销售成本 | — |
| **P17 用户管理** | 账号、姓名、角色、状态、操作 | 手机号、最后登录时间 | — |
| **流水抽屉** | 时间、商品、变动类型、变动数量、操作人 | 变动前库存、变动后库存 | 关联单号 |

> 实现方式：`<el-table-column v-if="visibleCols.includes('category')">`，`visibleCols` 由 `useBreakpoint()` 计算，不要靠 CSS `display:none`（EP 表格固定列的宽度计算会错乱）。

### 7.4 缩放兼容（答辩专用）

| 项 | 要求 |
|---|---|
| 浏览器 125% 缩放 | 布局不得出现横向滚动条；表格不出现横向滚动 |
| 浏览器 150% 缩放 | 允许出现纵向滚动，但 KPI 卡不换行错位 |
| 最小可正常使用的视口 | **1024 × 768** |
| 演示推荐 | 1440 × 900 全屏 + 125% 缩放（等效 1152 逻辑宽度，与 lg 断点线框一致） |

---

## 8. 关键页面线框

> 全部线框按 **1440 × 900 视口、侧边栏展开 240px、内容可用宽 1152px** 绘制。
> 全局布局骨架见 **§5.7.1**。每页线框下方标注「阅读顺序」与「视觉重心」。

### 8.1 P02 工作台仪表盘 `/dashboard`

```
┌────────┬──────────────────────────────────────────────────────────────────────────────┐
│ 顶栏56 │ ☰  首页 / 工作台                          [视角:系统管理员▾] [🔔] [ 王刚 ▾ ] │
├────────┼──────────────────────────────────────────────────────────────────────────────┤
│ 侧边栏 │  H1 工作台  20px/600 #1D2939                                                 │
│ 240px  │  ┌──────────┐ ┌──────────┐ ┌──────────┐ ┌──────────┐                        │
│        │  │下午好，王刚  ← 上方独立欢迎条，高 64px，白卡，padding 0 20px              │
│ ▣存易通 │  └──────────┘                                                                │
│ ○工作台 │                                                                              │
│ ▸基础档案│  ╔════════╗ ╔════════╗ ╔════════╗ ╔════════╗   ← 4 卡，各 276×112，gap 16  │
│ ▸采购管理│  ║本月销售  ║ ║本月毛利  ║ ║库存预警  ║ ║待审核   ║                          │
│ ▸销售管理│  ║金额   [▣]║ ║     [▣]║ ║  3   [!]║ ║单据  [▣]║   卡1蓝 卡2绿 卡3橙 卡4紫  │
│ ▸库存管理│  ║¥48,260 ║ ║¥14,880 ║ ║    橙字 ║ ║  2     ║                              │
│ ▸盘点管理│  ║↑12.4%  ║ ║毛利率   ║ ║个商品低于║ ║张单据等待║   数值 28px tabular-nums  │
│ ▸报表中心│  ╚════════╝ ╚════════╝ ╚════════╝ ╚════════╝                              │
│ ▸系统管理│                                                                              │
│        │  ┌─────────────────────────────────┐ ┌───────────────────┐                   │
│        │  │ 近 7 天销售趋势                  │ │ 销量 Top 5 商品    │  757 / 379      │
│        │  │ 按出库单金额统计                 │ │ 本月出库数量排名   │  卡片高 384     │
│        │  │ ┌─────────────────────────────┐ │ │ ┌───────────────┐ │                   │
│        │  │ │      ╱╲    ╱╲                │ │ │ ██████████ A4  │ │                   │
│        │  │ │   ╱╲╱  ╲╱╱  ╲╱╲   折线+渐变  │ │ │ ███████ 中性笔 │ │  横向单色柱       │
│        │  │ │ ╱                ╲           │ │ │ █████ 订书机   │ │  高 280          │
│        │  │ └─────────────────────────────┘ │ │ └───────────────┘ │                   │
│        │  └─────────────────────────────────┘ └───────────────────┘                   │
│        │  ┌───────────────────────────────────────┐ ┌────────────────────────────┐    │
│        │  │ 库存预警清单            [查看全部]      │ │ 最新操作                    │    │
│        │  │ 账面库存 ≤ 预警阈值的商品               │ │ 最近 10 条单据操作           │    │
│        │  │ ─────────────────────────────────── │ │ ────────────────────────── │    │
│        │  │ SKU0001 A4复印纸 70g  13箱 缺口−7 红 │ │ 14:32 王刚 入库 RK…001     │    │
│        │  │ SKU0005 饮用水…        8箱 缺口−2 橙 │ │ 14:10 李小雅 出库 CK…007   │    │
│        │  │ …（5 行，行高 48）                    │ │ …（10 行，行高 40，紧凑）   │    │
│        │  └───────────────────────────────────────┘ └────────────────────────────┘    │
└────────┴──────────────────────────────────────────────────────────────────────────────┘
```

| 区块 | 尺寸（宽 × 高） | 组件 |
|---|---|---|
| 欢迎条 | 1152 × 64 | 白卡，`padding: 0 20px`，文字 16px/600 `#1D2939` + 当日提示 13px `#667085`，右侧可放日期 |
| KPI 卡 ×4 | 276 × 112（gap 16） | `StatCard`，见 §5.3 |
| 趋势图卡 | 757 × 384（内 280 图高） | `SalesTrendChart`（ECharts 折线） |
| Top5 卡 | 379 × 384 | `TopProductChart`（横向柱） |
| 预警清单卡 | 661 × 344 | `AlertListCard` + `el-table` 5 行 + 右上角文字按钮 |
| 最新操作卡 | 475 × 344 | `TodoTaskCard` + `el-table` 10 行（紧凑 40px） |

**阅读顺序**：欢迎条 → KPI 四卡（左→右）→ 趋势图 → Top5 → 预警清单 → 最新操作。
**视觉重心**：**左上角的 KPI 四卡区**（第一眼落点）。第二重心是趋势图（画面最大的单块）。
**角色裁剪**：ADMIN 全量；WAREHOUSE 卡 1/2 换成「本月销售数量（青）」「待入库采购单」；SALES 卡 1/2 换成「本月我的销售额」「我的销售单」，并隐藏 Top5 卡改为 span 24 的预警清单。

### 8.2 P07 采购入库 `/purchase/inbound`（列表页 + 主子表开单弹窗）

```
┌────────┬──────────────────────────────────────────────────────────────────────────────┐
│ 顶栏56 │ ☰  采购管理 / 采购订单                                        [ 王刚 ▾ ]     │
├────────┼──────────────────────────────────────────────────────────────────────────────┤
│        │ H1 采购订单                                                                    │
│        │ 共 128 张采购单，其中 3 张待我审核                                             │
│        │ ┌────────────────────────────────────────────────────────────────────────┐   │
│        │ │ [我创建的 12][待我审核 3][全部 128]        [＋ 新建采购单]  [导出 Excel]│   │
│        │ │ ────────────────────────────────────────────────────────────────────   │   │
│        │ │ 单号 ▾ │ 供应商 ▾ │ 日期范围 │ 状态 ▾   [搜索] [重置]                │   │
│        │ └────────────────────────────────────────────────────────────────────────┘   │
│        │ ┌────────────────────────────────────────────────────────────────────────┐   │
│        │ │ 采购单号      供应商        商品数 总数量 总金额    制单人 时间   状态 操作│   │
│        │ │ ─────────────────────────────────────────────────────────────────────  │   │
│        │ │ CG20250618001 成都蜀兴纸业   3    128   ¥2,304.00 王刚  …   ●已完成 … │   │
│        │ │ CG20250617003 成都锦江办公   2     60   ¥1,140.00 王刚  …   ●已审核 … │   │
│        │ │ CG20250616007 蓉城耗材配送   5    210   ¥3,860.00 王刚  …   ●待审核 … │   │
│        │ │ CG20250615002 四川优泉饮品   1     50   ¥1,400.00 王刚  …   ●草稿   … │   │
│        │ │ CG20250614009 成都华信数码   4     96   ¥2,880.00 王刚  …   ●已冲销 … │ ← 整行灰 │
│        │ │ ─────────────────────────────────────────────────────────────────────  │   │
│        │ │                                    共 128 条  ‹ 1 2 3 … 7 ›  20条/页   │   │
│        │ └────────────────────────────────────────────────────────────────────────┘   │
└────────┴──────────────────────────────────────────────────────────────────────────────┘
             点击行「查看详情」→ 右侧抽屉 720px；点击「提交审核」→ 确认弹窗
```

| 区块 | 尺寸 | 组件 |
|---|---|---|
| 页头 | 1152 × 56（H1 28 + 副文 20 + 间距 8） | H1 20px + 副标题 13px |
| 工具栏卡 | 1152 × 104 | 上半 segmented + 右上角主按钮/次按钮（40px 高区），下半筛选行（34px 高区） |
| 表格卡 | 1152 × 自适应（表头 44 + 20 行 × 48 + 分页 52） | `el-table` + `fixed="right"` 操作列 200px |
| 操作列按钮 | 按状态动态渲染：草稿→「编辑/提交审核/删除」；待审核→「审核通过/驳回/冲销」（ADMIN）；已审核→「查看/冲销」；已完成→「查看/冲销」；已冲销→「查看详情」 |

**开单弹窗（880 × 640，主子表）**

```
╔══════════════════════════════════════════════════════════════════════════╗
║ 新建采购单                                                          [×]  ║ 56px
╠══════════════════════════════════════════════════════════════════════════╣
║  ┌── 基本信息 ─────────────────────────────────────────────────────────┐  ║
║  │ 采购单号(置灰只读)   │ 供应商*            │ 采购日期*  │ 制单人(只读)│  ║
║  │ CG20250618001       │ [成都蜀兴纸业  ▾]  │ [2025-06-18]│ 王刚       │  ║
║  └────────────────────────────────────────────────────────────────────┘  ║
║  ┌── 商品明细 ──────────────────── [＋ 添加商品] ─────────────────────┐  ║
║  │ 商品名称            │数量  │采购单价   │   金额    │ 操作        │  ║
║  │ [A4复印纸 70g    ▾] │[100 ]│[ 18.00  ] │ ¥1,800.00│ 删除        │  ║
║  │ [中性笔 0.5mm 黑 ▾] │[ 20 ]│[ 12.00  ] │ ¥240.00  │ 删除        │  ║
║  │ [订书机 12号     ▾] │[  8 ]│[ 15.50  ] │ ¥124.00  │ 删除        │  ║
║  │ ┈┈┈┈┈┈┈┈┈┈┈┈┈┈┈┈┈┈┈┈┈┈┈┈┈┈┈┈┈┈┈┈┈┈┈┈┈┈┈┈┈┈┈┈┈┈┈┈┈┈┈┈┈┈┈┈┈┈┈┈┈│  ║
║  │ ＋ 添加商品（全宽虚线按钮，高 40）                                  │  ║
║  ├────────────────────────────────────────────────────────────────────┤  ║
║  │        合计 3 种商品 · 总数量 128 · 总金额 ¥2,164.00   ← 汇总条 56  │  ║
║  └────────────────────────────────────────────────────────────────────┘  ║
║  备注                                                                      ║
║  [请输入备注，如：客户要求 6 月 20 日前送达                          ]    ║
╠══════════════════════════════════════════════════════════════════════════╣
║                          [保存草稿]  [提交审核]  [取消]      ← 右对齐 64px║
╚══════════════════════════════════════════════════════════════════════════╝
```

| 区块 | 尺寸 | 说明 |
|---|---|---|
| 基本信息卡 | 832 × 176 | 4 列 `el-col span=6`，弹窗内 `el-row gutter=16`；单号与制单人只读（底 `#F9FAFB`） |
| 明细卡 | 832 × 自适应 | 表头 40 + 3 行 × 56 + 虚线按钮 40 + 汇总条 56 = 396 |
| 备注 | 832 × 76 | `label-position="top"`，textarea 高 80px |
| 底部 | 832 × 64 | 按钮 34px，间距 8px，从右到左：提交审核（主）→ 保存草稿（次）→ 取消（次） |

**阅读顺序**：单号 → 供应商 → 日期 → 明细表（从上往下逐行）→ 汇总条 → 备注 → 底部按钮。
**视觉重心**：**明细表**（占弹窗 60% 高度）。右上角「＋ 添加商品」是唯一的强引导。
**状态条**：列表页的行状态用 §2.1 标签；详情抽屉内在单号右侧并列展示 `el-steps`（草稿 → 待审核 → 已审核 → 已完成，4 节点，规格见 §5.8.7），当前节点高亮，已冲销时第 5 个节点替换为红色「已冲销」并终止。

### 8.3 P12 库存预警 `/inventory/alert`

```
┌────────┬──────────────────────────────────────────────────────────────────────────────┐
│ 顶栏56 │ ☰  库存管理 / 库存预警                                        [ 王刚 ▾ ]     │
├────────┼──────────────────────────────────────────────────────────────────────────────┤
│        │ H1 库存预警                                                                    │
│        │ 共 3 个商品低于预警阈值，建议尽快安排采购                                      │
│        │ ╔════════════════════════════════════════════════════════════════════════╗   │
│        │ ║ ⚠ 有 3 个商品库存不足，继续缺货将影响销售出库        [查看全部]        ║   │
│        │ ╚════════════════════════════════════════════════════════════════════════╝   │
│        │   红底提示条 44px：#FEE4E2 / #FCA5A0 / #B54708→#B42318，左侧 3px #F04438      │
│        │ ┌────────────────────────────────────────────────────────────────────────┐   │
│        │ │ [全部 3][低于下限 1][高于上限 2]                        [🔄 手动扫描]  │   │
│        │ │ 商品 ▾ │ 分类 ▾   [搜索] [重置]                                        │   │
│        │ └────────────────────────────────────────────────────────────────────────┘   │
│        │ ┌────────────────────────────────────────────────────────────────────────┐   │
│        │ │编码    商品名称        分类     账面库存 预警阈值 缺口    状态   最近入库 操作│
│        │ │──────────────────────────────────────────────────────────────────────  │   │
│        │ │SKU0001 A4复印纸 70g   办公耗材  13 箱   20 箱   −7 箱 ○库存不足 06-18 …│   │
│        │ │SKU0005 饮用水 550ml×24 饮品     8 箱    10 箱   −2 箱 ○预警     06-15 …│   │
│        │ │SKU0007 原装硒鼓 CF400A 打印耗材 2 支    3 支    −1 支 ○库存不足 06-12 …│   │
│        │ │──────────────────────────────────────────────────────────────────────  │   │
│        │ │                          共 3 条   ‹ 1 ›   20条/页                      │   │
│        │ └────────────────────────────────────────────────────────────────────────┘   │
└────────┴──────────────────────────────────────────────────────────────────────────────┘
```

| 区块 | 尺寸 | 组件 |
|---|---|---|
| 页头 | 1152 × 56 | H1 + 副标题 |
| 顶部提示条 | 1152 × 44 | 危险型 Alert（§5.8.3） |
| 工具栏卡 | 1152 × 104 | segmented（全部/低于下限/高于上限）+ 右上「手动扫描」次按钮 + 筛选行 |
| 表格卡 | 1152 × 自适应 | `el-table`，库存不足行左侧 3px 红条、预警行 3px 橙条 |
| 缺口列 | 右对齐，`.es-num`，`−7 箱` 红 `#B42318` 字重 600 | 缺口的负号用 U+2212 |
| 行操作 | 「去采购入库」（主文字按钮，跳 `/purchase/order?action=new`）｜「调整阈值」（文字按钮，开 480px 弹窗） | 操作列 200px 固定右 |

**空状态（演示第 7 步与第 10 步的关键对比画面——必须重点做）**

表格区替换为：

```
                        ╭─────────────╮
                        │             │
                        │   ✓  48×48  │   ← 96×96 圆形，底 #E7F6EF，对勾 #12B76A
                        │             │
                        ╰─────────────╯
                    暂无预警商品                       14px/22 600 #067647
           所有商品的库存都在预警阈值以上              13px/20 #667085
     预警在每次入库、出库、盘点后自动重算，无需手动刷新   12px/18 #98A2B3
```

（同时顶部红色提示条消失，H1 副标题改为「当前没有商品低于预警阈值」，工具栏保持可用。）

**阅读顺序**：H1 → 红色提示条 → 筛选 → 表格（视线沿「账面库存 → 缺口 → 状态」三列横向扫）。
**视觉重心**：**顶部红色提示条** + 表格中的「缺口」红字列。整页的色彩重心集中在右侧三列。

### 8.4 P16 利润报表 `/report/profit`

```
┌────────┬──────────────────────────────────────────────────────────────────────────────┐
│ 顶栏56 │ ☰  报表中心 / 利润报表                                        [ 王刚 ▾ ]     │
├────────┼──────────────────────────────────────────────────────────────────────────────┤
│        │ H1 利润报表                                                                    │
│        │ 毛利 = 销售金额 − 销售成本；销售成本按移动加权平均成本计算  (?)               │
│        │ ┌────────────────────────────────────────────────────────────────────────┐   │
│        │ │[近7天][近30天][本月][自定义]  商品分类▾ 商品▾  [搜索][重置]  [导出Excel]│   │
│        │ └────────────────────────────────────────────────────────────────────────┘   │
│        │ ╔══════════╗╔══════════╗╔══════════╗╔══════════╗   4 卡，各 276×112        │
│        │ ║ 销售金额 ║║ 销售成本 ║║   毛利   ║║  毛利率  ║                           │
│        │ ║¥48,260.00║║¥33,380.00║║¥14,880.00║║ 30.83%  ║   卡4 数值绿色 #067647    │
│        │ ║  [▣蓝]  ║║  [▣橙]  ║║  [▣绿]  ║║  [▣青]  ║   （<10% 时改橙 #B54708）   │
│        │ ╚══════════╝╚══════════╝╚══════════╝╚══════════╝                           │
│        │ ┌────────────────────────────────────────────────────────────────────────┐   │
│        │ │ 毛利趋势                                          按天统计毛利         │   │
│        │ │ ┌──────────────────────────────────────────────────────────────────┐  │   │
│        │ │ │ ▁▃▅█▇▅▃▅▇█▆▄▂▄▆█▇▅▃  柱=毛利(#2563EB)  线=毛利率(#F79009，右轴)  │  │   │
│        │ │ │  ╲╱╲╱  ╲╱╲╱  ╲╱╲╱╲╱   ← 双轴组合图，卡高 432（图高 320）          │  │   │
│        │ │ └──────────────────────────────────────────────────────────────────┘  │   │
│        │ └────────────────────────────────────────────────────────────────────────┘   │
│        │ ┌────────────────────────────────────────────────────────────────────────┐   │
│        │ │ 毛利明细                                                                │   │
│        │ │─────────────────────────────────────────────────────────────────────   │   │
│        │ │ 商品           分类     销售数量 销售金额  销售成本   毛利    毛利率    │   │
│        │ │ A4复印纸 70g   办公耗材  85 箱  ¥2,210.00 ¥1,530.00 ¥680.00  30.77%  │   │
│        │ │ 原装硒鼓 CF400A 打印耗材 6 支   ¥2,154.00 ¥1,560.00 ¥594.00  27.58%  │   │
│        │ │ 速溶咖啡 200g   饮品     30 罐  ¥1,350.00 ¥960.00  ¥390.00   28.89%  │   │
│        │ │ 抽纸 3层 130抽  日用耗材 60 提  ¥1,014.00 ¥570.00  ¥444.00   43.79%  │   │
│        │ │ 中性笔 0.5mm   办公耗材  40 盒  ¥796.00   ¥480.00  ¥316.00   39.70%  │   │
│        │ │─────────────────────────────────────────────────────────────────────   │   │
│        │ │                共 5 条                                                  │   │
│        │ └────────────────────────────────────────────────────────────────────────┘   │
└────────┴──────────────────────────────────────────────────────────────────────────────┘
```

| 区块 | 尺寸 | 组件 |
|---|---|---|
| 页头 | 1152 × 56 | H1 + 副标题 + 右侧 `?` 图标（Tooltip 显示口径说明，文案见 content-plan P15） |
| 筛选卡 | 1152 × 72 | segmented + 2 个下拉 + 按钮 + 右上「导出 Excel」 |
| KPI 四卡 | 276 × 112 | 卡 1 蓝 / 卡 2 橙 / **卡 3 绿** / 卡 4 青；数值颜色：卡 3 `#067647`、卡 4 `#0B7285`（毛利率 <10% 时整卡数值改 `#B54708` 橙） |
| 趋势卡 | 1152 × 432 | `ProfitTrendChart`（柱线双轴，图高 320） |
| 明细卡 | 1152 × 自适应 | 表头 44 + 5 行 × 48 + 分页 52；毛利率列 <0 时文字 `#B42318` 字重 600 |
| 数字列 | 销售数量右对齐；金额 4 列全部**右对齐 + tabular-nums + 600 字重** | |

**阅读顺序**：H1 + 口径 → 筛选 → KPI 四卡 → 趋势图（先看柱的量，再看线的率）→ 明细表。
**视觉重心**：**趋势图的双轴组合图**（全页最大单块，且是答辩第 13 步的讲解落点）。次要重心是 KPI 第三张绿色毛利卡。
**权限**：SALES 与 WAREHOUSE 不可见本页（菜单不渲染 + 后端鉴权，见 site-spec §3.2）。

---

## 9. 无障碍要点（前端必须满足的 13 条硬项）

| # | 项 | 具体要求 | 验收方式 |
|:--:|---|---|---|
| 1 | **焦点可见** | 所有可交互元素必须有 `:focus-visible` 焦点环：`box-shadow: 0 0 0 3px rgba(37,99,235,.24)`。**禁止裸写 `outline: none`** | Tab 键走查一遍每页 |
| 2 | **颜色不单独承载语义** | ① 状态标签必须「色 + 文字」，**禁止只用一个圆点或只有颜色**；② 金额涨跌除颜色外必须有 `↑ / ↓` 箭头；③ 数量增减必须带 `+ / −` 号；④ 图表除颜色外必须有图例文字 | 灰度截图检查：把所有颜色转灰后，信息是否还读得出来 |
| 3 | **表单错误关联** | 输入框加 `aria-invalid="true"` + `aria-describedby="err-{field}"`；错误提示元素加 `id="err-{field}"` 与 `role="alert"`；label 用 `for` 绑定 | 用 NVDA/VoiceOver 聚焦输入框，应读出错误原因 |
| 4 | **必填标记可读** | 必填除红色 `*` 外，`<input>` 上必须加 `required` / `aria-required="true"` | 读屏应播报「必填」 |
| 5 | **图表替代文本** | 每个图表容器加 `role="img"` + `aria-label`（内容自动生成，如「近 7 天销售趋势，最高 ¥8,600.00（6 月 18 日），最低 ¥2,100.00（6 月 12 日）」） | 读屏能读出图表摘要 |
| 6 | **图片替代文本** | 所有 `<img>` 必须有 `alt`；装饰性插画（空状态）用 `alt=""` + `aria-hidden="true"`，**空状态文字必须在 DOM 里可读** | 关闭图片后空状态仍有文字 |
| 7 | **标题层级语义** | 每页**有且仅有一个 `<h1>`**（页面标题）；卡片标题用 `<h2>`；弹窗与抽屉标题用 `<h3>`；不跳级 | 用浏览器无障碍树检查 |
| 8 | **对比度达标** | 正文 ≥ **4.5:1**（全部取值见 §1.5 表）；≥24px 或 ≥19px 粗体的大字 ≥ **3:1**；输入框边框、图标、图表色块等非文本元素 ≥ **3:1** | 用 axe DevTools 扫一遍 |
| 9 | **可点击区域尺寸** | 图标按钮 ≥ **32×32**（本规范统一 34×34）；表格行内文字按钮高度 ≥ 24px 且水平内边距 ≥ 6px；复选框/单选框点击区 ≥ 24×24（EP 默认 16px，需扩大点击热区） | 量一下行内操作按钮的实际可点区域 |
| 10 | **弹窗焦点管理** | 弹窗打开焦点移入首个可交互元素；`Esc` 可关闭；`Tab` 焦点锁在弹窗内（EP 的 `trap-focus` 默认开启，不要关掉）；关闭后焦点回到触发元素 | 手动走查删除弹窗 |
| 11 | **表格语义** | 用 `<el-table>`（EP 已输出 `<table>/<th scope="col">`）；筛选区不用表格布局 | 检查 DOM |
| 12 | **动效可关闭** | 全局加 `@media (prefers-reduced-motion: reduce) { *, *::before, *::after { transition-duration: .01ms !important; animation-duration: .01ms !important; } }`；ECharts 同步 `animation: false` | 系统开启「减少动态效果」后复查 |
| 13 | **页面基础信息** | `<html lang="zh-CN">`；`<title>` 格式统一为 `{页面名} · 存易通 · 小微企业进销存管理系统`；加载区域加 `aria-busy="true"` | 切页时检查标签页标题 |

**额外三条（本项目特有，答辩可讲）**

| # | 项 | 要求 |
|:--:|---|---|
| 14 | 缩放可用 | 浏览器 125% 缩放下布局不破（见 §7.4），答辩现场必用 |
| 15 | 权限隐藏而非置灰 | 无权限的按钮与菜单**不渲染**，不做「置灰可点但不给点」（避免用户点到才知道没权限，且读屏会读到不可用项） |
| 16 | 表格行状态可辨 | 预警/不足/冲销三种行状态，除颜色外必须有：左侧 3px 竖条 + 状态列文字 + 首列文字加粗（三者至少有二） |

---

## 10. 收尾

### 这套规范的关键取舍

**把所有色彩预算押在三处——状态标签（5 色）、KPI 图标块（蓝绿橙紫）、ECharts 调色板（8 色），结构性元素一律保持单主色。**
理由：用户要「色彩丰富，不要素色」，但 B 端进销存一屏有 200+ 个数字，如果卡片、标题、按钮也跟着上色，画面会在三秒内变脏，老师的第一反应是「做得像玩具」。把颜色收敛到「有语义的地方」（状态、指标、数据），既能满足丰富感，又让每个颜色都承担信息——**颜色在本系统里永远是数据，不是装饰**。
配套的第二个取舍：**列表页表格不用斑马纹，只用 hover 高亮；只有主子表明细表才开斑马纹。** 因为明细表行数少且需要行间区分，而列表页 20 行的斑马纹会和卡片白底打架，反而不如 hover 干净。

### 前端最容易做走样的 2 个点

1. **卡片 14px 圆角没配 `overflow: hidden`，卡片内表格又自己加圆角/描边，结果出现「圆角里套直角 + 双描边」**。正确做法：卡片 `border-radius: 14px; overflow: hidden`，内部表格**不加任何圆角与外框**，只保留行间 1px `#E4E7EC` 横线。同时卡片间距必须是 16px，不能沿用 Element Plus 默认的 20px 空隙感——差这 4px，整页的「卡片感」就散了。
2. **数字没开 `tabular-nums`、金额列没右对齐**。演示时库存从 100 跳到 13（100→13 少了两个字符），不开等宽数字整列会横向抖 2–3px；金额列左对齐则小数点七零八落。这两个加起来是「一眼看上去不专业」的最大来源，且只需加一个 `.es-num` 类和 `align="right"` 就能避免，性价比最高。

### 需要用户拍板的 2 个决策

**决策一：附加第 6 态「已作废」是否保留？**
G1 决策卡 D2 定为五态（草稿/待审核/已审核/已完成/已冲销），但 `site-spec.md` §3.4 的 `OrderStatusEnum` 里还有 `4 已作废`。本规范已按「第 6 态 = 灰底 + 删除线」给出样式。
- **建议：保留枚举、不在 UI 暴露。** 演示脚本不产生作废态，列表筛选下拉里不出现「已作废」选项，避免答辩时被追问「作废和冲销有什么区别」——这两个词在小微企业场景里确实容易混淆，不如只留「冲销」把语义讲透。

**决策二：1024–1279px 时侧边栏默认折叠还是展开？**
- 折叠：可用宽度 912px，KPI 变 2×2，表格按 §7.3 隐藏 P1 列，画面更宽松。
- 展开：可用宽度 784px，表格要藏到 P2 列，信息损失大。
- **建议：默认折叠。** 答辩机大概率是 1366 或 1440（走 md/lg 断点，侧栏展开不受影响），这条规则只影响小屏笔记本与平板，代价为零、收益明确。
