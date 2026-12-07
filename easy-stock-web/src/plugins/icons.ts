/**
 * src/plugins/icons.ts
 * ---------------------------------------------------------------------------
 * 【T-C1 · 图标白名单注册】
 *
 * 背景：原先在 main.ts 里 `import * as ElementPlusIconsVue from '@element-plus/icons-vue'`
 * 再 for 循环全量注册 —— 这一行就把 1000+ 个 SVG 组件全部拉进主 chunk（约 600 kB+）。
 * 本文件改成**显式白名单**：只注册真正会用到的那些。
 *
 * 白名单来源（两处取并集，宁可多几个也不要漏）：
 *   ① `src/` 内模板里直接以组件形式书写的：
 *      Box / UserFilled / ArrowDown / Lock / SwitchButton / Expand / Fold / CircleCheck
 *      （`grep -rhoE "<[A-Z][A-Za-z]+ />" src/`）
 *   ② 数据源里下发的 icon 字段值 —— 菜单是**按名动态渲染**的
 *      （`<component :is="item.icon" />`，见 layouts/SidebarMenu.vue 与 BasicLayout.vue），
 *      这些名字只在运行期才以字符串形式出现，静态分析扫不到，**必须手工维护**：
 *      - `mock/db.ts`              : grep -rhoE "icon: '[A-Za-z]+'" mock/db.ts
 *      - `docs/sql/data.sql`       : sys_permission.icon 列
 *      - `src/router/index.ts`     : meta.icon（路由表兜底）
 *      - `BasicLayout.vue` 的兜底值 'Menu'
 *
 * 【硬约束 4】写错的图标名会让**构建直接报错**（named export 不存在），
 * 这正好是保护：漏一个只会白屏，多一个只会多几百字节。
 * 新增菜单项时，若后端下发了新的 icon 名，必须同步加到这里。
 *
 * 另：`ElIcon` 组件本身不必在此注册 —— 它由 unplugin-vue-components 按需自动引入。
 * ---------------------------------------------------------------------------
 */
import type { App } from 'vue'
import {
  ArrowDown,
  Box,
  CircleCheck,
  DataAnalysis,
  Expand,
  Files,
  Finished,
  Fold,
  Goods,
  Grid,
  Histogram,
  Lock,
  Menu,
  Odometer,
  Sell,
  Setting,
  Shop,
  ShoppingCart,
  ShoppingCartFull,
  SoldOut,
  SwitchButton,
  Tickets,
  Tools,
  TrendCharts,
  User,
  UserFilled,
  Van,
  WarningFilled,
} from '@element-plus/icons-vue'

/**
 * 白名单图标表。
 * key 必须是**后端会下发的那个字符串**（即菜单 icon 字段的原值），
 * 否则 `<component :is="item.icon" />` 解析不到组件只会静默空白 —— 不报错但看不见图标。
 */
const ICON_WHITELIST = {
  /* ---- ① src 模板里直接书写的 ---- */
  ArrowDown,
  Box,
  CircleCheck,
  Expand,
  Fold,
  Lock,
  SwitchButton,
  UserFilled,

  /* ---- ② 数据源 / 路由 meta 下发的菜单图标 ---- */
  // 一级目录（data.sql: dir:base / dir:pur / dir:sale / dir:inv / dir:rpt / dir:sys）
  DataAnalysis,
  Files,
  Setting,
  ShoppingCartFull,
  // 叶子菜单
  Finished,
  Goods,
  Grid,
  Histogram,
  Odometer,
  Sell,
  Shop,
  ShoppingCart,
  SoldOut,
  Tickets,
  Tools,
  TrendCharts,
  User,
  Van,
  WarningFilled,
  // BasicLayout 的兜底图标（后端 icon 为空时用），data.sql 商品分类也用它
  Menu,
}

/** 在应用实例上注册白名单图标；main.ts 调用一次即可 */
export function registerIcons(app: App): void {
  for (const [name, component] of Object.entries(ICON_WHITELIST)) {
    app.component(name, component)
  }
}
