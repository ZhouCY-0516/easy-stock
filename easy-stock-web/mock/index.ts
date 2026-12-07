/**
 * mock/index.ts
 * ---------------------------------------------------------------------------
 * 汇总导出，供 `vite.config.ts` 里 `viteMockServe({ mockPath: 'mock' })` 扫描加载
 * （也可以显式 import 本文件传给 `mockPath`，见 docs/api/mock-guide.md）。
 *
 * 接口覆盖：**契约表 69 个接口全覆盖**（#1–#69）。
 * ⛔ D44：操作日志接口已删除，**本目录不提供它的 mock**，权限码清单也不含对应权限码。
 *
 * 【D43 红线】
 *   1. mock 只服务前端独立开发期，**仅 dev 生效**，生产构建不进产物；
 *   2. **绝不入库**，只在 Node 进程内存里返回；
 *   3. **禁止出现在答辩演示与任何截图里** —— 演示数据一律由页面 CRUD 录入（D9）。
 *
 * 【路由注册顺序】同一资源下，`/select`、`/tree`、`/summary`、`/trend` 等静态路径
 * 必须排在 `/:id` 之前，否则会被 path-to-regexp 的 `:id` 吃掉。各文件内部已按此排列。
 * ---------------------------------------------------------------------------
 */

import type { MockMethod } from 'vite-plugin-mock'

import authMock from './auth.mock' // #1–#4   认证
import dashboardMock from './dashboard.mock' // #5      工作台
import baseMock from './base.mock' // #6–#28  分类 / 商品 / 供应商 / 客户
import orderMock from './order.mock' // #29–#44 采购入库 / 销售出库
import stocktakeMock from './stocktake.mock' // #45–#51 盘点
import inventoryMock from './inventory.mock' // #52–#53 实时库存 / 库存流水
import alertMock from './alert.mock' // #54–#56 库存预警
import reportMock from './report.mock' // #57–#60 销量 / 利润报表
import userMock from './user.mock' // #61–#69 用户 / 角色 / 权限

const mockList: MockMethod[] = [
  ...authMock, //  4 个
  ...dashboardMock, //  1 个
  ...baseMock, // 23 个（分类 5 + 商品 6 + 供应商 6 + 客户 6）
  ...orderMock, // 16 个（入库 8 + 出库 8）
  ...stocktakeMock, //  7 个
  ...inventoryMock, //  2 个
  ...alertMock, //  3 个
  ...reportMock, //  4 个
  ...userMock, //  9 个
] // 合计 69 个，与 site-spec.md §5 冻结的接口总数一致

export default mockList

/** 便于控制台自检：dev 启动时打印一次覆盖的接口数量 */
export const MOCK_COUNT = mockList.length
