/**
 * mock/alert.mock.ts
 * ---------------------------------------------------------------------------
 * 对应契约：docs/site-spec.md §5.13「库存预警 /api/alerts」、§6.4 预警定时任务
 * 覆盖接口编号：
 *   #54 GET  /api/alerts              分页（status / alertType / keyword）  alert:view
 *   #55 POST /api/alerts/{id}/handle  处理预警 0 → 1；重复处理 → 409        alert:handle
 *   #56 POST /api/alerts/scan         手动触发一次 §6.4 扫描（**答辩现场用它立刻造出预警**） alert:scan
 *
 * 预置数据（D25 演示链路）：
 *   6001 LOW  —— A4复印纸 70g，账面 13 / 下限 20 / **缺口 7**（出库 185 之后扫出来的）
 *   6002 HIGH —— 人体工学办公椅，账面 205 / 上限 200 / 超出 5（冲销回滚后涨上来的）
 *   6003 LOW  —— 已处理的历史预警（status=1），用于「已处理」Tab 有数据可看
 *
 * ⚠ 概念澄清：预警是**扫描那一刻的快照**，不是实时库存的镜像。
 *   因此 6003 的 currentQuantity 与「实时库存」页当前值不一致是**正常的**，
 *   前端不要拿预警表的数量和库存表做一致性校验。
 * ---------------------------------------------------------------------------
 */

import type { MockMethod } from 'vite-plugin-mock'
import { ok, bizFail, toPage, readPage, csvNumbers, csvStrings, likeKeyword, tailId, now } from './types'
import { currentUser } from './auth.mock'
import { alerts, stocks, syncProductStock, nextId } from './db'

const alertMock: MockMethod[] = [
  /* #54 预警分页 */
  {
    url: '/api/alerts',
    method: 'get',
    response: ({ query, headers }: { query: Record<string, unknown>; headers: Record<string, unknown> }) => {
      const user = currentUser(headers)
      if (!user) return bizFail.unauthorized()
      if (!user.permissions.includes('alert:view')) return bizFail.forbidden()

      const statuses = csvNumbers(query?.status)
      const types = csvStrings(query?.alertType)
      const keyword = query?.keyword ?? ''

      const list = alerts
        .filter((a) => {
          if (statuses && !statuses.includes(a.status)) return false
          if (types && !types.includes(a.alertType)) return false
          if (!likeKeyword(keyword, a.productName)) return false
          return true
        })
        .sort((a, b) => {
          if (a.status !== b.status) return a.status - b.status // 未处理在前
          return a.createTime < b.createTime ? 1 : -1
        })
      return toPage(list, readPage(query))
    },
  },

  /* #55 处理预警（重复处理 → 409） */
  {
    url: '/api/alerts/:id/handle',
    method: 'post',
    response: ({ url, body, headers }: { url: Record<string, any>; body: { handleRemark?: string }; headers: Record<string, unknown> }) => {
      const user = currentUser(headers)
      if (!user) return bizFail.unauthorized()
      if (!user.permissions.includes('alert:handle')) return bizFail.forbidden()

      const id = tailId(url)
      const row = alerts.find((a) => a.id === id)
      if (!row) return bizFail.notFound('预警记录不存在')
      if (row.status === 1) {
        return bizFail.conflict(`该预警已于 ${row.handleTime} 被 ${row.handleByName} 处理，不能重复处理`)
      }
      const remark = String(body?.handleRemark ?? '').trim()
      if (!remark) return bizFail.badRequest('请填写处理说明')

      row.status = 1
      row.handleRemark = remark
      row.handleByName = user.realName
      row.handleTime = now()
      return ok(null)
    },
  },

  /* #56 手动扫描：按实时库存重算，新增尚未有未处理预警的商品 */
  {
    url: '/api/alerts/scan',
    method: 'post',
    response: ({ headers }: { headers: Record<string, unknown> }) => {
      const user = currentUser(headers)
      if (!user) return bizFail.unauthorized()
      if (!user.permissions.includes('alert:scan')) return bizFail.forbidden()

      syncProductStock()
      let added = 0
      stocks.forEach((s) => {
        const flag =
          s.quantity < s.minStock ? 'LOW' : s.maxStock > 0 && s.quantity > s.maxStock ? 'HIGH' : 'NORMAL'
        if (flag === 'NORMAL') return
        // 同一商品同一类型已有一条未处理预警时不重复造
        const existed = alerts.some(
          (a) => a.productId === s.productId && a.alertType === flag && a.status === 0,
        )
        if (existed) return
        alerts.unshift({
          id: nextId.alert(),
          productId: s.productId,
          productName: s.productName,
          alertType: flag,
          currentQuantity: s.quantity,
          minStock: s.minStock,
          maxStock: s.maxStock,
          diffQuantity:
            flag === 'LOW'
              ? Math.round((s.minStock - s.quantity) * 1000) / 1000
              : Math.round((s.quantity - s.maxStock) * 1000) / 1000,
          status: 0,
          createTime: now(),
          handleRemark: null,
          handleByName: null,
          handleTime: null,
        })
        added += 1
      })
      return ok({ scanned: stocks.length, added })
    },
  },
]

export default alertMock
