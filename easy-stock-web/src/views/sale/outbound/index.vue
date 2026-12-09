<!--
  views/sale/outbound/index.vue —— P09 销售出库 `/sale/outbound`
  ---------------------------------------------------------------------------
  结构：页头 → el-tabs（① 开单 默认 / ② 出库记录）。与 P07 采购入库**完全同构**，
  这里只写差异，共同点不再重复解释（去 P07 看注释）。

  与 P07 的差异（逐条）：
  1. 往来对象：#24 客户下拉（不是 #18 供应商）
  2. 单号前缀 CK（后端生成，前端只显示）
  3. 明细单价来源：商品 `salePrice`，展示 2 位；选中商品时自动带出
  4. 数量下方**只读灰字**「可用 N 箱」：N 来自 #12 商品下拉的 `quantity`
  5. 审核权限 outbound:audit（ADMIN + WAREHOUSE）；制单权限 outbound:edit（ADMIN + SALES）
  6. 成本 / 利润：**仅详情抽屉、仅 ADMIN**（D58-1 / D58-6）
  7. 记录表「总金额」改为「应收金额」（`payableAmount`）

  硬约束落地位置：
  - 【D29 不预判超卖】**全页没有任何库存 if**：保存草稿、提交审核都不校验库存，
    审核按钮不置灰、不弹确认拦截。「可用 N 箱」那行灰字**只渲染、不参与任何判断**，
    连 `v-if` 里都不出现（见 `availText`）。
  - 【D32 409 直出】`request.ts` 收到 code=409/403/400 时已经把后端 message 原样
    `ElMessage.warning` 弹出，因此本页的 catch 里**不写第二遍 toast**、不自己算
    「Y − X 缺口」、不套文案模板。后端给的是整句：
    「商品【A4 复印纸】库存不足，当前可用 15，本次出库 185」。
  - 【D58-3 审核按钮按权限渲染】**不按「是不是自己制单」隐藏**：
    `canAudit` 只看 `outbound:audit` + `status === 1`。
    frontend-design §8.7 ⑥-4 那条「当前登录者===制单人时不渲染」**已作废**。
  - 【D58-5 记录表 9 列】不含成本 / 毛利：再加两列必然溢出 1440 视口下 1118 的真实容器。
  - 【D22】状态文案一律渲染后端 `statusLabel`，前端不写映射表，只按 `status` 数值决定颜色与按钮。
  - 【D47】id 全是 string。
  - 【D21】数量 > 0、单价 >= 0（0 元赠品合法），提示文案写「单价不能为负数」。
  - 金额逐行 `Math.round(q * p * 100) / 100` 再求和；「N 种商品」按去重 productId 计数。
  - 列表 `items` 恒为 null，详情必须单独调 #38。

  M5 冲销（#44，2024-11 新增）：
  - 记录表「已完成」行多一个「冲销」按钮：`status === 2 && canReverse`（outbound:reverse，
    权限矩阵 §2.2 审核与冲销仅 ADMIN）。`status === 3`（已冲销）行**只剩「查看详情」**。
  - 冲销弹窗：reason 必填、≤255（show-word-limit），正文明示后果——库存回退、
    状态变「已冲销」、不可撤销。成功 toast「冲销成功」后刷新列表。
  - 【D29 / D32】不预判「库存是否够回滚」：期间被改动 / 数据对不上时后端 409，
    message 整句原样弹（「冲销将导致库存为负…」「单据数据异常…（差异 X.XXXX）」）。
  - 操作列宽维持 192：已完成行只有「查看详情 | 冲销」（6 字 + 1 分隔线 ≈ 96px），
    仍窄于草稿行「查看详情 | 编辑 | 删除」（164px），列宽合计 1112 不变、不回退。
-->
<template>
  <div class="out-page">
    <!-- ============ 页头 ============ -->
    <header class="out-page__head">
      <h1 class="out-page__title">销售出库</h1>
      <p class="out-page__sub">
        填写出库单，提交审核并由仓管或管理员审核通过后，账面库存才会减少
      </p>
    </header>

    <el-tabs v-model="activeTab" class="out-tabs">
      <!-- ================================================================= -->
      <!-- Tab 1 开单                                                        -->
      <!-- ================================================================= -->
      <el-tab-pane label="开单" name="create">
        <el-form :model="form" label-position="top" @submit.prevent>
          <!-- 基本信息 -->
          <section class="es-card out-block">
            <div class="out-block__head">
              <h2 class="es-card__title">基本信息</h2>
              <span v-if="editingId" class="out-block__hint">正在编辑草稿，单号不可修改</span>
            </div>
            <el-row :gutter="16">
              <el-col :xs="24" :sm="12" :md="6">
                <el-form-item label="出库单号">
                  <el-input :model-value="form.orderNo || '保存后自动生成'" disabled />
                </el-form-item>
              </el-col>
              <el-col :xs="24" :sm="12" :md="6">
                <el-form-item label="客户" required>
                  <el-select
                    v-model="form.customerId"
                    filterable
                    placeholder="请选择客户"
                    :loading="customerLoading"
                    :disabled="!customerOptions.length"
                  >
                    <el-option
                      v-for="c in customerOptions"
                      :key="c.id"
                      :label="c.customerName"
                      :value="c.id"
                    />
                  </el-select>
                </el-form-item>
              </el-col>
              <el-col :xs="24" :sm="12" :md="6">
                <el-form-item label="出库日期" required>
                  <el-date-picker
                    v-model="form.orderDate"
                    type="date"
                    value-format="YYYY-MM-DD"
                    placeholder="请选择日期"
                    class="out-field__full"
                  />
                </el-form-item>
              </el-col>
              <el-col :xs="24" :sm="12" :md="6">
                <el-form-item label="制单人">
                  <el-input :model-value="userStore.realName || '—'" disabled />
                </el-form-item>
              </el-col>
            </el-row>
          </section>

          <!-- 商品明细 -->
          <section class="es-card out-block">
            <div class="out-block__head">
              <h2 class="es-card__title">商品明细</h2>
              <span class="out-block__hint">同一商品可分多行、单价不同，保存时不合并</span>
            </div>

            <el-table v-loading="loadingDraft" :data="lines" row-key="key" class="out-lines">
              <el-table-column label="商品名称" min-width="240">
                <template #default="{ row }">
                  <el-select
                    v-model="asLine(row).productId"
                    filterable
                    placeholder="选择商品"
                    class="out-line__control out-line__control--wide"
                    @change="onProductChange(asLine(row))"
                  >
                    <el-option
                      v-for="p in productOptions"
                      :key="p.id"
                      :label="productLabel(p)"
                      :value="p.id"
                    />
                  </el-select>
                </template>
              </el-table-column>

              <el-table-column label="数量" width="150" align="right">
                <template #default="{ row }">
                  <el-input-number
                    v-model="asLine(row).quantity"
                    :min="0.001"
                    :precision="3"
                    :step="1"
                    controls-position="right"
                    class="out-line__control out-line__control--num"
                  />
                  <!--
                    【D29】这行灰字**只显示**：不参与校验、不置灰按钮、不影响保存/提交/审核。
                    它唯一的用途是让销售员开单时心里有数；够不够由后端在 #43 用 409 判定。
                  -->
                  <div v-if="availText(asLine(row))" class="out-line__avail">
                    {{ availText(asLine(row)) }}
                  </div>
                </template>
              </el-table-column>

              <el-table-column label="销售单价" width="150" align="right">
                <template #default="{ row }">
                  <el-input-number
                    v-model="asLine(row).unitPrice"
                    :min="0"
                    :precision="2"
                    :step="1"
                    controls-position="right"
                    class="out-line__control out-line__control--num"
                  />
                </template>
              </el-table-column>

              <el-table-column label="金额" width="140" align="right">
                <template #default="{ row }">
                  <span class="es-num out-line__amount">{{ money(lineAmount(asLine(row))) }}</span>
                </template>
              </el-table-column>

              <el-table-column label="操作" width="90" align="center">
                <template #default="{ $index }">
                  <el-button link type="danger" @click="removeLine($index)">删除</el-button>
                </template>
              </el-table-column>

              <template #empty>
                <div class="out-lines__empty">
                  <p class="out-lines__empty-title">还没有商品明细</p>
                  <p class="out-lines__empty-sub">点下方「＋ 添加商品」录入第一行，至少 1 行才能保存</p>
                </div>
              </template>
            </el-table>

            <div class="out-lines__foot">
              <el-button @click="addLine">＋ 添加商品</el-button>
            </div>
          </section>

          <!-- 备注 + 汇总 + 按钮 -->
          <section class="es-card out-block">
            <el-form-item label="备注">
              <el-input
                v-model="form.remark"
                type="textarea"
                :rows="3"
                maxlength="255"
                show-word-limit
                placeholder="选填，整单备注"
              />
            </el-form-item>

            <div class="out-sum">
              <span class="out-sum__item">
                合计 <b class="es-num out-sum__num">{{ kindCount }}</b> 种商品
              </span>
              <span class="out-sum__sep" aria-hidden="true">｜</span>
              <span class="out-sum__item">
                总数量 <b class="es-num out-sum__num">{{ qty(totalQuantity, 3) }}</b>
              </span>
              <span class="out-sum__sep" aria-hidden="true">｜</span>
              <span class="out-sum__item">
                应收金额 <b class="es-num out-sum__num">¥{{ money(payableAmount) }}</b>
              </span>
            </div>

            <div class="out-actions">
              <el-button @click="startNewOrder">取消</el-button>
              <el-button v-if="canEdit" :loading="saving" @click="saveDraft">保存草稿</el-button>
              <!-- 提交是独立权限码 outbound:submit（与 outbound:edit 分开授权） -->
              <el-button
                v-if="canSubmit"
                type="primary"
                :loading="submitting"
                @click="submitDraft"
              >
                提交审核
              </el-button>
            </div>
          </section>
        </el-form>
      </el-tab-pane>

      <!-- ================================================================= -->
      <!-- Tab 2 出库记录                                                    -->
      <!-- ================================================================= -->
      <el-tab-pane label="出库记录" name="records">
        <!-- 筛选 -->
        <section class="es-card out-filter">
          <el-row :gutter="16">
            <el-col :xs="24" :sm="12" :md="6">
              <el-input
                v-model="query.keyword"
                placeholder="出库单号 / 商品名称"
                maxlength="50"
                clearable
                @keyup.enter="search"
              />
            </el-col>
            <el-col :xs="24" :sm="12" :md="5">
              <el-select
                v-model="query.customerId"
                filterable
                clearable
                placeholder="全部客户"
                :loading="customerLoading"
              >
                <el-option
                  v-for="c in customerOptions"
                  :key="c.id"
                  :label="c.customerName"
                  :value="c.id"
                />
              </el-select>
            </el-col>
            <el-col :xs="24" :sm="12" :md="6">
              <el-date-picker
                v-model="query.dateRange"
                type="daterange"
                value-format="YYYY-MM-DD"
                start-placeholder="开始日期"
                end-placeholder="结束日期"
                unlink-panels
                class="out-field__full"
              />
            </el-col>
            <el-col :xs="24" :sm="12" :md="4">
              <el-select
                v-model="query.status"
                multiple
                collapse-tags
                collapse-tags-tooltip
                placeholder="全部状态"
              >
                <el-option
                  v-for="opt in STATUS_FILTER_OPTIONS"
                  :key="opt.value"
                  :label="opt.label"
                  :value="opt.value"
                />
              </el-select>
            </el-col>
          </el-row>
          <div class="out-filter__actions">
            <el-button type="primary" :loading="listLoading" @click="search">搜索</el-button>
            <el-button @click="resetQuery">重置</el-button>
          </div>
        </section>

        <!-- 表格 -->
        <section class="es-card out-table">
          <div class="out-table__head">
            <h2 class="es-card__title">出库单列表</h2>
            <el-button v-if="canEdit" type="primary" @click="startNewOrder">＋ 新建出库单</el-button>
          </div>

          <el-skeleton v-if="!listLoaded && listLoading && !listError" animated :rows="5" />

          <div v-else-if="listError" class="out-error">
            <el-icon :size="32" class="out-error__icon"><WarningFilled /></el-icon>
            <p class="out-error__text">加载失败，请检查网络后重试</p>
            <el-button @click="loadRecords">重试</el-button>
          </div>

          <template v-else>
            <el-table
              v-loading="listLoading"
              :data="rows"
              row-key="id"
              :row-class-name="rowClassName"
            >
              <!--
                列宽与 P07 同一套实测值（无头 Chromium 在 1440×900 真实容器里量出来的），
                合计 1112 ≤ 容器 1118。客户是唯一 min-width 列，容器多出的几 px 全归它。
                『总金额』换成『应收金额』后宽度不变：两者最宽值都是 6 位整数 + 2 位小数。
              -->
              <el-table-column label="出库单号" width="150" show-overflow-tooltip>
                <template #default="{ row }">
                  <span class="out-table__no">{{ asOutbound(row).orderNo }}</span>
                </template>
              </el-table-column>

              <!-- 10 字客户名实测 140px，178 = 154 + 24（cell 左右内距）留余量，11 字也不省略 -->
              <el-table-column label="客户" min-width="178" show-overflow-tooltip>
                <template #default="{ row }">
                  {{ asOutbound(row).customerName || '—' }}
                </template>
              </el-table-column>

              <el-table-column label="商品数" width="68" align="right">
                <template #default="{ row }">
                  <!-- itemCount 是**去重商品种类数**，与开单页底部「N 种商品」同口径 -->
                  <span class="es-num">{{ asOutbound(row).itemCount }}</span>
                </template>
              </el-table-column>

              <el-table-column label="总数量" width="92" align="right">
                <template #default="{ row }">
                  <span class="es-num">{{ qty(asOutbound(row).totalQuantity, 3) }}</span>
                </template>
              </el-table-column>

              <el-table-column label="应收金额" width="96" align="right">
                <template #default="{ row }">
                  <span class="es-num">{{ money(asOutbound(row).payableAmount) }}</span>
                </template>
              </el-table-column>

              <!-- 最长人名「系统管理员」5 字实测 70px，96 = 70 + 24，不换行 -->
              <el-table-column v-if="showP1" label="制单人" width="96">
                <template #default="{ row }">
                  <span class="out-table__dim">{{ asOutbound(row).createByName || '—' }}</span>
                </template>
              </el-table-column>

              <!-- `yyyy-MM-dd HH:mm:ss` 19 字符实测 126.8px，156 = 126.8 + 24 + 5 余量 -->
              <el-table-column v-if="showP2" label="出库时间" width="156">
                <template #default="{ row }">
                  <span class="out-table__dim out-table__time">
                    {{ asOutbound(row).createTime || '—' }}
                  </span>
                </template>
              </el-table-column>

              <el-table-column label="状态" width="100" align="center">
                <template #default="{ row }">
                  <!-- 文案只认后端 statusLabel（D22），这里只按 status 给颜色 -->
                  <el-tag
                    :type="statusTone(asOutbound(row).status)"
                    effect="light"
                    disable-transitions
                  >
                    {{ asOutbound(row).statusLabel }}
                  </el-tag>
                </template>
              </el-table-column>

              <!--
                草稿「查看详情｜编辑｜删除」实测 164px + 内距 24 = 188，192 留 4 余量；
                待审核是「查看详情｜审核」更短。fixed="right" 是 sticky，不额外占宽。
              -->
              <el-table-column label="操作" width="192" fixed="right">
                <template #default="{ row }">
                  <div class="out-table__ops">
                    <el-button link type="primary" @click="openDetail(asOutbound(row))">
                      查看详情
                    </el-button>
                    <template v-if="asOutbound(row).status === 0 && canEdit">
                      <span class="out-table__divider" />
                      <el-button link type="primary" @click="openDraft(asOutbound(row).id)">
                        编辑
                      </el-button>
                      <span class="out-table__divider" />
                      <!-- #41 删除：仅草稿。非草稿即使点也是后端 409，这里不预判业务规则 -->
                      <el-button link type="danger" @click="askDelete(asOutbound(row))">
                        删除
                      </el-button>
                    </template>
                    <!--
                      【D58-3】只看权限 + 状态，**不看**「是不是自己制单」。
                      库存够不够也一律交给后端（#43 超卖返回 409，message 原样弹出）。
                    -->
                    <template v-if="asOutbound(row).status === 1 && canAudit">
                      <span class="out-table__divider" />
                      <el-button link type="primary" @click="openAudit(asOutbound(row))">
                        审核
                      </el-button>
                    </template>
                    <!--
                      M5 冲销（#44）：仅「已完成」且持有 outbound:reverse（ADMIN）。
                      够不够回滚、期间数据是否对得上，一律交给后端 409 判（D29）；
                      已冲销（status=3）行不进任何分支 → 只剩「查看详情」。
                    -->
                    <template v-if="asOutbound(row).status === 2 && canReverse">
                      <span class="out-table__divider" />
                      <el-button link type="danger" @click="openReverse(asOutbound(row))">
                        冲销
                      </el-button>
                    </template>
                  </div>
                </template>
              </el-table-column>

              <template #empty>
                <div class="out-table__empty">
                  <p class="out-table__empty-title">还没有出库单</p>
                  <p class="out-table__empty-sub">第一张出库单由销售员在「销售出库」开</p>
                  <el-button v-if="canEdit" type="primary" @click="startNewOrder">
                    新建出库单
                  </el-button>
                </div>
              </template>
            </el-table>

            <div class="out-table__pager">
              <el-pagination
                v-model:current-page="page.pageNum"
                v-model:page-size="page.pageSize"
                :total="total"
                :page-sizes="[10, 20, 50, 100]"
                background
                small
                layout="total, sizes, prev, pager, next, jumper"
                @size-change="onSizeChange"
                @current-change="onPageChange"
              />
            </div>
          </template>
        </section>
      </el-tab-pane>
    </el-tabs>

    <!-- ============ 详情抽屉（#38，列表行拿不到 items） ============ -->
    <el-drawer
      v-model="detailVisible"
      title="出库单详情"
      :size="isMobile ? '100%' : showCost ? '860px' : '680px'"
    >
      <el-skeleton v-if="detailLoading" animated :rows="8" />

      <div v-else-if="detail" class="out-detail es-print-sheet">
        <!-- D63 · Q14 打印抬头：仅 @media print 下可见，屏幕上不占位 -->
        <div class="es-print-only es-print-head">
          <h2>存易通 EasyStock · 销售出库单</h2>
          <p>单据编号：{{ detail.orderNo }} ｜ 打印时间：{{ printTime }}</p>
        </div>

        <dl class="out-detail__grid">
          <div class="out-detail__cell">
            <dt>出库单号</dt>
            <dd class="out-detail__mono">{{ detail.orderNo }}</dd>
          </div>
          <div class="out-detail__cell">
            <dt>状态</dt>
            <dd>
              <el-tag :type="statusTone(detail.status)" effect="light" disable-transitions>
                {{ detail.statusLabel }}
              </el-tag>
            </dd>
          </div>
          <div class="out-detail__cell">
            <dt>客户</dt>
            <dd>{{ detail.customerName || '—' }}</dd>
          </div>
          <div class="out-detail__cell">
            <dt>出库日期</dt>
            <dd>{{ detail.orderDate }}</dd>
          </div>
          <div class="out-detail__cell">
            <dt>制单人</dt>
            <dd>{{ detail.createByName || '—' }}</dd>
          </div>
          <div class="out-detail__cell">
            <dt>创建时间</dt>
            <dd>{{ detail.createTime }}</dd>
          </div>
          <div class="out-detail__cell">
            <dt>审核人</dt>
            <dd>{{ detail.auditByName || '—' }}</dd>
          </div>
          <div class="out-detail__cell">
            <dt>审核时间</dt>
            <dd>{{ detail.auditTime || '—' }}</dd>
          </div>

          <!--
            【D58-6】成本 / 利润**仅 ADMIN 整块渲染**（`showCost` 看角色，不看值真假：
            非 ADMIN 是 null，ADMIN 也可能因为未审核而拿到 null，两种 null 含义不同）。
            ADMIN 下真遇到 null 渲染 —（money(null) 本身就是 '—'，不会出 ¥NaN）。

            【M5 冲销 · 展示层隐藏】已冲销（status = 3）的单，后端**照旧下发**
            costAmount / grossProfit（那是「审核那一刻的既成事实」，后端裁定保留不清），
            但给一张作废单摆毛利数字会误导，故三块统一渲染「—」并给出 tooltip。
            ⚠ 与 D58-4 的 `costVisible` 权限开关**不是一回事**：
              那边是「你没权限看」→ 整块不渲染；这边是「这单已作废」→ 渲染但不出数。
              混用会让后来人分不清「看不见」是权限问题还是单据状态问题。
          -->
          <template v-if="showCost">
            <template v-for="cell in costCells" :key="cell.label">
              <div class="out-detail__cell">
                <dt>{{ cell.label }}</dt>
                <dd class="es-num" :class="{ 'out-detail__profit': cell.profit }">
                  <el-tooltip v-if="detailVoided" content="已冲销，成本已回滚" placement="top">
                    <span class="out-detail__void">{{ cell.text }}</span>
                  </el-tooltip>
                  <span v-else>{{ cell.text }}</span>
                </dd>
              </div>
            </template>
          </template>

          <div class="out-detail__cell out-detail__cell--wide">
            <dt>备注</dt>
            <dd>{{ detail.remark || '—' }}</dd>
          </div>
        </dl>

        <h3 class="out-detail__title">商品明细</h3>
        <el-table :data="detail.items ?? []" size="small" row-key="id">
          <el-table-column
            prop="productName"
            label="商品名称"
            min-width="150"
            show-overflow-tooltip
          />
          <el-table-column label="规格" width="110" show-overflow-tooltip>
            <template #default="{ row }">
              <span class="out-table__dim">{{ asItem(row).spec || '—' }}</span>
            </template>
          </el-table-column>
          <el-table-column label="单位" width="64">
            <template #default="{ row }">
              <span class="out-table__dim">{{ asItem(row).unit || '—' }}</span>
            </template>
          </el-table-column>
          <el-table-column label="数量" width="92" align="right">
            <template #default="{ row }">
              <span class="es-num">{{ qty(asItem(row).quantity, 3) }}</span>
            </template>
          </el-table-column>
          <!-- 销售单价仍 2 位；下面「结转成本」才是 4 位，两者不要串台 -->
          <el-table-column label="销售单价" width="92" align="right">
            <template #default="{ row }">
              <span class="es-num">{{ money(asItem(row).unitPrice) }}</span>
            </template>
          </el-table-column>
          <el-table-column label="金额" width="104" align="right">
            <template #default="{ row }">
              <span class="es-num">{{ money(asItem(row).amount) }}</span>
            </template>
          </el-table-column>
          <!--
            BR-STK-03：因子（unitCost）与乘积（costAmount）同屏时，因子必须 4 位小数，
            否则用户没法用眼睛验算 185 × 19.0000 = 3,515.00。仅 ADMIN 渲染。
          -->
          <el-table-column v-if="showCost" label="结转成本" width="104" align="right">
            <template #default="{ row }">
              <span class="es-num">{{ qty(asItem(row).unitCost, 4) }}</span>
            </template>
          </el-table-column>
        </el-table>

        <div class="out-detail__sum">
          <span>合计 <b class="es-num">{{ detailKindCount }}</b> 种商品</span>
          <span class="out-sum__sep" aria-hidden="true">｜</span>
          <span>总数量 <b class="es-num">{{ qty(detail.totalQuantity, 3) }}</b></span>
          <span class="out-sum__sep" aria-hidden="true">｜</span>
          <span>应收金额 <b class="es-num">¥{{ money(detail.payableAmount) }}</b></span>
        </div>

        <!-- D63 · Q14 打印入口：仅屏幕可见，打印件里不出现按钮 -->
        <div class="es-no-print es-detail-actions">
          <el-button @click="printDetail">打印单据</el-button>
        </div>
      </div>
    </el-drawer>

    <!-- ============ 删除确认（#41，仅草稿） ============ -->
    <el-dialog
      v-model="deleteVisible"
      title="删除出库单"
      :width="isMobile ? '92%' : '480px'"
      align-center
      :close-on-click-modal="false"
      @closed="deleteRow = null"
    >
      <div class="out-confirm">
        <span class="out-confirm__icon">
          <el-icon :size="20"><WarningFilled /></el-icon>
        </span>
        <div>
          <p class="out-confirm__text">
            确定删除出库单 <b class="out-detail__mono">{{ deleteRow?.orderNo || '—' }}</b> 吗？
          </p>
          <p class="out-confirm__note">
            删除后不可恢复、单号不会复用。只有草稿可以删除，其他状态由后端拦下并给出原因。
          </p>
        </div>
      </div>
      <template #footer>
        <el-button @click="deleteVisible = false">取消</el-button>
        <el-button type="danger" :loading="deleting" @click="doDelete">确认删除</el-button>
      </template>
    </el-dialog>

    <!-- ============ 审核弹窗（#43） ============ -->
    <el-dialog
      v-model="auditVisible"
      title="审核出库单"
      :width="isMobile ? '92%' : '560px'"
      align-center
      :close-on-click-modal="false"
      @closed="resetAuditState"
    >
      <div class="out-audit">
        <p class="out-audit__no">
          单号 <b class="out-detail__mono">{{ auditRow?.orderNo || '—' }}</b>
        </p>
        <el-radio-group v-model="auditPass" class="out-audit__choice">
          <el-radio :value="true">通过</el-radio>
          <el-radio :value="false">驳回</el-radio>
        </el-radio-group>

        <!--
          注意这里**没有**「库存够不够」的本地判断：够不够由后端 #43 用 CAS 判定，
          不足时返回 409 并给出点名到商品的整句缺口，本页原样展示（D29 / D32）。
        -->
        <p v-if="auditPass" class="out-audit__tip">
          <el-icon :size="16"><WarningFilled /></el-icon>
          审核通过后账面库存将立即减少，且不可修改；库存不足时由后端拦下并给出具体缺口
        </p>

        <div v-else class="out-audit__reject">
          <label class="out-audit__label" for="out-audit-remark">驳回原因</label>
          <el-input
            id="out-audit-remark"
            v-model="auditRemark"
            type="textarea"
            :rows="3"
            maxlength="255"
            show-word-limit
            placeholder="请写明驳回原因，制单人修改后可重新提交"
          />
        </div>
      </div>
      <template #footer>
        <el-button @click="auditVisible = false">取消</el-button>
        <el-button :type="auditPass ? 'primary' : 'danger'" :loading="auditing" @click="doAudit">
          {{ auditPass ? '确认通过' : '确认驳回' }}
        </el-button>
      </template>
    </el-dialog>

    <!-- ============ 冲销弹窗（#44，M5） ============ -->
    <el-dialog
      v-model="reverseVisible"
      title="冲销出库单"
      :width="isMobile ? '92%' : '560px'"
      align-center
      :close-on-click-modal="false"
      @closed="resetReverseState"
    >
      <div class="out-audit">
        <p class="out-audit__no">
          单号 <b class="out-detail__mono">{{ reverseRow?.orderNo || '—' }}</b>
        </p>
        <!-- 后果必须说清：这不是可撤销的操作 -->
        <p class="out-audit__tip">
          <el-icon :size="16"><WarningFilled /></el-icon>
          冲销后账面库存将按本单回退、单据状态变为「已冲销」，此操作不可撤销
        </p>
        <div class="out-audit__reject">
          <label class="out-audit__label" for="out-reverse-reason">冲销原因</label>
          <el-input
            id="out-reverse-reason"
            v-model="reverseReason"
            type="textarea"
            :rows="3"
            maxlength="255"
            show-word-limit
            placeholder="请填写冲销原因，例如：客户退货，整单作废"
          />
        </div>
      </div>
      <template #footer>
        <el-button @click="reverseVisible = false">取消</el-button>
        <el-button type="danger" :loading="reversing" @click="doReverse">确认冲销</el-button>
      </template>
    </el-dialog>
  </div>
</template>

<script setup lang="ts">
import { computed, onBeforeUnmount, onMounted, reactive, ref, watch } from 'vue'
import { vLoading } from 'element-plus/es/components/loading/index'
import 'element-plus/es/components/loading/style/css'
import {
  auditOutboundOrder,
  createOutboundOrder,
  deleteOutboundOrder,
  fetchOutboundDetail,
  fetchOutboundPage,
  reverseOutboundOrder,
  submitOutboundOrder,
  updateOutboundOrder,
} from '@/api/outbound'
import { fetchCustomerOptions } from '@/api/customer'
import { fetchProductOptions } from '@/api/product'
import type {
  CustomerOptionVO,
  OrderStatus,
  OutboundDTO,
  OutboundItemDTO,
  OutboundItemVO,
  OutboundVO,
  ProductOptionVO,
} from '@/api/types'
import { useUserStore } from '@/stores/user'
import { hasValue, money, percent, qty } from '@/utils/format'

const userStore = useUserStore()

/* ---------------- 权限 ---------------- */
/** 制单：ADMIN + SALES（outbound:edit） */
const canEdit = computed(() => userStore.hasPerm('outbound:edit'))
/**
 * 提交审核：**独立权限码 `outbound:submit`**（be-dev M4 口径，不是复用 edit）。
 * 单独判一次是为了「能建单」与「能提交」能分开授权，别把它并进 canEdit。
 */
const canSubmit = computed(() => userStore.hasPerm('outbound:submit'))
/**
 * 审核：ADMIN + WAREHOUSE（outbound:audit）。
 * 【D58-3】这里**只看权限**，不加「当前登录者===制单人」的条件——那条已作废。
 */
const canAudit = computed(() => userStore.hasPerm('outbound:audit'))
/**
 * 冲销（M5 #44）：仅 ADMIN（outbound:reverse；权限矩阵 §2.2 审核与冲销仅 ADMIN）。
 * 与 canAudit 一样只看权限码；能不能真冲成（库存 / 期间一致性）由后端 409 说了算（D29）。
 */
const canReverse = computed(() => userStore.hasPerm('outbound:reverse'))
/**
 * 成本 / 利润整块是否渲染：只看角色是不是 ADMIN（D58-6）。
 * 不看字段真假——非 ADMIN 是 null，ADMIN 未审核时也可能是 null，两者含义完全不同。
 */
const showCost = computed(() => userStore.roleCode === 'ADMIN')

/* ---------------- Tab ---------------- */
const activeTab = ref<'create' | 'records'>('create')

/* ---------------- 响应式列 ---------------- */
const viewportWidth = ref(window.innerWidth)
const showP1 = computed(() => viewportWidth.value >= 1280)
const showP2 = computed(() => viewportWidth.value >= 1440)
/** 窄屏时抽屉/弹窗不能写死 px 宽度，否则手机上会横向溢出 */
const isMobile = computed(() => viewportWidth.value < 768)
function syncViewport(): void {
  viewportWidth.value = window.innerWidth
}

/* ---------------- 格式化小工具 ---------------- */
/** 今天，yyyy-MM-dd（不用 toISOString：那是 UTC，东八区会差一天） */
function todayStr(): string {
  const d = new Date()
  const p = (n: number) => String(n).padStart(2, '0')
  return `${d.getFullYear()}-${p(d.getMonth() + 1)}-${p(d.getDate())}`
}

/** 数量文案：整数就显示整数，带小数才补到 3 位（toast 里用，避免「185.000 箱」） */
function qtyText(v: number | null | undefined): string {
  if (v === null || v === undefined) return '—'
  return Number.isInteger(v) ? qty(v, 0) : qty(v, 3)
}

/**
 * 成本 / 毛利文案：null → `—`。
 * money(null) 已经返回 '—'，绝不用 `null.toFixed()`（那会渲染出 ¥NaN）。
 */
function costText(v: number | null): string {
  return money(v)
}

/* ---------------- 下拉数据源（#24 / #12） ---------------- */
const customerOptions = ref<CustomerOptionVO[]>([])
const customerLoading = ref(false)
const productOptions = ref<ProductOptionVO[]>([])

async function loadCustomerOptions(): Promise<void> {
  customerLoading.value = true
  try {
    customerOptions.value = await fetchCustomerOptions()
  } catch {
    // 下拉失败不阻塞页面（提示已由 request.ts 弹出），空态下筛选项仍可用
    customerOptions.value = []
  } finally {
    customerLoading.value = false
  }
}

async function loadProductOptions(): Promise<void> {
  try {
    productOptions.value = await fetchProductOptions()
  } catch {
    productOptions.value = []
  }
}

/** 下拉显示名：名称 + 规格，避免同名不同规格选错 */
function productLabel(p: ProductOptionVO): string {
  return p.spec ? `${p.productName} · ${p.spec}` : p.productName
}

function optionOf(productId: string): ProductOptionVO | undefined {
  return productOptions.value.find((p) => p.id === productId)
}

/**
 * 数量下方的只读灰字「可用 N 箱」。
 *
 * 【D29】**纯展示**：函数只返回字符串，不参与任何 if、不决定按钮 disabled、
 * 不参与保存 / 提交 / 审核的任何分支。前端不做「本地算库存够不够」这件事。
 */
function availText(line: LineRow): string {
  if (!line.productId) return ''
  const p = optionOf(line.productId)
  if (!p || p.quantity === null || p.quantity === undefined) return ''
  return `可用 ${qtyText(p.quantity)} ${p.unit ?? ''}`.trim()
}

/** 选中商品时带出销售单价（契约：单价默认取商品 salePrice） */
function onProductChange(line: LineRow): void {
  const p = optionOf(line.productId)
  if (p) line.unitPrice = p.salePrice
}

/* ---------------- 开单：表单模型 ---------------- */
interface LineRow {
  /** 仅前端用的行标识：不能用数组下标当 key，删中间行会串数据 */
  key: number
  productId: string
  quantity: number
  unitPrice: number
}

let lineSeq = 0
function createLine(): LineRow {
  lineSeq += 1
  return { key: lineSeq, productId: '', quantity: 1, unitPrice: 0 }
}

const form = reactive({
  orderNo: '',
  customerId: '',
  orderDate: todayStr(),
  remark: '',
})

const lines = ref<LineRow[]>([])
/** 正在编辑的草稿 id；空串 = 新建 */
const editingId = ref('')
/**
 * 整单优惠金额：本页 UI 不提供输入，但它是 #40 整份覆盖 DTO 的字段。
 * 编辑草稿时把原值记下来原样回传，避免「保存一次把优惠洗成 0」。
 */
const editingDiscount = ref(0)

const saving = ref(false)
const submitting = ref(false)
const loadingDraft = ref(false)

function startNewOrder(): void {
  editingId.value = ''
  editingDiscount.value = 0
  form.orderNo = ''
  form.customerId = ''
  form.orderDate = todayStr()
  form.remark = ''
  lines.value = [createLine()]
  activeTab.value = 'create'
}

function addLine(): void {
  lines.value.push(createLine())
}

function removeLine(index: number): void {
  lines.value.splice(index, 1)
}

/** 行金额：逐行先取整到 2 位，避免 185 × 26.000001 这类浮点尾巴 */
function lineAmount(line: LineRow): number {
  const q = Number.isFinite(line.quantity) ? line.quantity : 0
  const p = Number.isFinite(line.unitPrice) ? line.unitPrice : 0
  return Math.round(q * p * 100) / 100
}

const totalAmount = computed(() =>
  Math.round(lines.value.reduce((sum, l) => sum + lineAmount(l), 0) * 100) / 100,
)

const totalQuantity = computed(() => {
  const sum = lines.value.reduce(
    (s, l) => s + (Number.isFinite(l.quantity) ? l.quantity : 0),
    0,
  )
  return Math.round(sum * 1000) / 1000
})

/** 应收 = 总金额 − 整单优惠（优惠不在 UI 上，编辑草稿时按原值带入） */
const payableAmount = computed(
  () => Math.round((totalAmount.value - editingDiscount.value) * 100) / 100,
)

/**
 * 「N 种商品」= **去重后的商品种类数**，不是明细行数。
 * 两行同商品算 1 种（真实业务里同商品可分批不同价出库）。
 */
const kindCount = computed(() => {
  const set = new Set<string>()
  for (const l of lines.value) {
    if (l.productId) set.add(l.productId)
  }
  return set.size
})

/** 组 DTO；校验不过返回 null。文案与后端保持一致（D21：单价不能为负数） */
function buildDTO(): OutboundDTO | null {
  if (!form.customerId) {
    ElMessage.warning('请选择客户')
    return null
  }
  if (!form.orderDate) {
    ElMessage.warning('请选择出库日期')
    return null
  }
  if (!lines.value.length) {
    ElMessage.warning('请至少添加一条商品明细')
    return null
  }
  const items: OutboundItemDTO[] = []
  for (let i = 0; i < lines.value.length; i += 1) {
    const l = lines.value[i]
    const rowNo = i + 1
    if (!l.productId) {
      ElMessage.warning(`第 ${rowNo} 行：请选择商品`)
      return null
    }
    if (!Number.isFinite(l.quantity) || l.quantity <= 0) {
      ElMessage.warning(`第 ${rowNo} 行：数量必须大于 0`)
      return null
    }
    if (!Number.isFinite(l.unitPrice) || l.unitPrice < 0) {
      ElMessage.warning(`第 ${rowNo} 行：单价不能为负数`)
      return null
    }
    items.push({ productId: l.productId, quantity: l.quantity, unitPrice: l.unitPrice })
  }
  return {
    orderDate: form.orderDate,
    customerId: form.customerId,
    remark: form.remark.trim() || null,
    discountAmount: editingDiscount.value,
    items,
  }
}

/** 用服务端详情回填表单（新建成功后也走这里，好拿到真实单号） */
async function fillFromDetail(id: string): Promise<void> {
  const vo = await fetchOutboundDetail(id)
  editingId.value = vo.id
  editingDiscount.value = vo.discountAmount ?? 0
  form.orderNo = vo.orderNo
  form.customerId = vo.customerId
  form.orderDate = vo.orderDate
  form.remark = vo.remark ?? ''
  lines.value = (vo.items ?? []).map((it) => {
    lineSeq += 1
    return {
      key: lineSeq,
      productId: it.productId,
      quantity: it.quantity,
      unitPrice: it.unitPrice,
    }
  })
}

/** 保存草稿（#39 新建 / #40 修改） */
async function saveDraft(): Promise<void> {
  const dto = buildDTO()
  if (!dto) return
  saving.value = true
  try {
    if (editingId.value) {
      await updateOutboundOrder(editingId.value, dto)
    } else {
      const id = await createOutboundOrder(dto)
      await fillFromDetail(id)
    }
    ElMessage.success('草稿已保存')
    await loadRecords()
  } catch {
    // 409（非草稿）/ 400（校验）由 request.ts 原样弹出，本页不拼文案、不弹第二遍
  } finally {
    saving.value = false
  }
}

/** 提交审核（保存 + #42）。文案要求：`出库单 CK... 已提交审核，当前状态：待审核` */
async function submitDraft(): Promise<void> {
  const dto = buildDTO()
  if (!dto) return
  submitting.value = true
  try {
    let id = editingId.value
    if (id) {
      await updateOutboundOrder(id, dto)
    } else {
      id = await createOutboundOrder(dto)
    }
    await submitOutboundOrder(id)
    // 单号只有保存后才生成，toast 要带真实单号 → 回读一次详情（顺带拿到 v-if 要用的状态）
    let orderNo = form.orderNo
    try {
      orderNo = (await fetchOutboundDetail(id)).orderNo
    } catch {
      // 拿不到单号不阻塞主流程：toast 退化成不带单号的版本
    }
    ElMessage.success(
      orderNo ? `出库单 ${orderNo} 已提交审核，当前状态：待审核` : '已提交审核，当前状态：待审核',
    )
    startNewOrder()
    // 切到记录 Tab，watch 里会拉一次最新列表（不在这里重复调一次）
    activeTab.value = 'records'
  } catch {
    // 409（重复提交 / 非草稿）由 request.ts 原样弹出
  } finally {
    submitting.value = false
  }
}

/** 从记录 Tab 进开单页编辑草稿 */
async function openDraft(id: string): Promise<void> {
  loadingDraft.value = true
  activeTab.value = 'create'
  try {
    await fillFromDetail(id)
  } catch {
    // 404 / 403 由 request.ts 提示
  } finally {
    loadingDraft.value = false
  }
}

/* ---------------- 记录 Tab ---------------- */
/** el-table 的 row 是 DefaultRow，统一在这里收口成 OutboundVO（模板里不写 as） */
function asOutbound(row: unknown): OutboundVO {
  return row as OutboundVO
}
function asLine(row: unknown): LineRow {
  return row as LineRow
}
function asItem(row: unknown): OutboundItemVO {
  return row as OutboundItemVO
}

/**
 * 状态 → el-tag 的**颜色**（不是文案）。
 * 文案一律用后端 `statusLabel`（D22）；这里只决定画成什么颜色，所以按数值 switch 是安全的。
 */
function statusTone(s: OrderStatus): 'info' | 'warning' | 'success' | 'danger' {
  if (s === 0) return 'info'
  if (s === 1) return 'warning'
  if (s === 2) return 'success'
  return 'danger'
}

/** 已冲销整行置灰（仅视觉降级，不影响可点击的「查看详情」） */
function rowClassName({ row }: { row: unknown }): string {
  return asOutbound(row).status === 3 ? 'out-table__row--void' : ''
}

/** 筛选下拉的选项文案。没有「状态枚举」接口，只能前端写；**与行内 statusLabel 无关** */
const STATUS_FILTER_OPTIONS = [
  { label: '草稿', value: '0' },
  { label: '待审核', value: '1' },
  { label: '已完成', value: '2' },
  { label: '已冲销', value: '3' },
]

const query = reactive({
  keyword: '',
  customerId: '',
  status: [] as string[],
  dateRange: [] as string[],
})

const page = reactive({ pageNum: 1, pageSize: 10 })
const rows = ref<OutboundVO[]>([])
const total = ref(0)
const listLoading = ref(false)
const listError = ref(false)
const listLoaded = ref(false)

async function loadRecords(): Promise<void> {
  listLoading.value = true
  listError.value = false
  try {
    const res = await fetchOutboundPage({
      pageNum: page.pageNum,
      pageSize: page.pageSize,
      keyword: query.keyword.trim() || undefined,
      customerId: query.customerId || undefined,
      // 契约支持逗号分隔多值（§5.1），后端生成 IN 占位符
      status: query.status.length ? query.status.join(',') : undefined,
      startDate: query.dateRange[0] || undefined,
      endDate: query.dateRange[1] || undefined,
    })
    rows.value = res.records
    total.value = res.total
    listLoaded.value = true
  } catch {
    listError.value = true
  } finally {
    listLoading.value = false
  }
}

function search(): void {
  page.pageNum = 1
  void loadRecords()
}

function resetQuery(): void {
  query.keyword = ''
  query.customerId = ''
  query.status = []
  query.dateRange = []
  page.pageNum = 1
  void loadRecords()
}

function onSizeChange(size: number): void {
  page.pageSize = size
  page.pageNum = 1
  void loadRecords()
}

function onPageChange(num: number): void {
  page.pageNum = num
  void loadRecords()
}

/* ---------------- 详情抽屉（#38） ---------------- */
const detailVisible = ref(false)
const detailLoading = ref(false)
const detail = ref<OutboundVO | null>(null)

const detailKindCount = computed(() => {
  const items = detail.value?.items ?? []
  return new Set(items.map((i) => i.productId)).size
})

/* ---------- 详情抽屉「成本三块」的展示层口径（M5） ---------- */
/**
 * 当前详情是不是「已冲销」单。
 *
 * 只用于**展示层隐藏**，与权限无关（权限走 `showCost`）。
 * 后端对已冲销单**照旧下发** costAmount / grossProfit —— 后端裁定「保留不清」，
 * 因为那是审核那一刻的既成事实；但界面上给作废单显示毛利会误导财务判断。
 */
const detailVoided = computed(() => detail.value?.status === 3)

/**
 * 毛利率：**直接读后端下发的 `OutboundVO.grossProfitRate`**（0–1 小数，如 0.2692）。
 *
 * 这里原来用 `grossProfit ÷ payableAmount` 前端自算，违反开发约定第 7 条；
 * 按用户裁定方案 1，后端在 #38 补下发该字段，前端只做 percent() 格式化，不再有任何除法。
 * 非 ADMIN / 已冲销单后端可能下发 null → 返回 null，由 percent() 渲染「—」，不出 NaN / undefined。
 */
function grossRateOf(vo: OutboundVO): number | null {
  const rate = vo.grossProfitRate
  return typeof rate === 'number' && Number.isFinite(rate) ? rate : null
}

/** 成本三块的渲染数据：已冲销时三块统一「—」（tooltip 由模板给） */
const costCells = computed(() => {
  const d = detail.value
  if (!d) return []
  const voided = detailVoided.value
  return [
    { label: '成本金额', text: voided ? '—' : costText(d.costAmount), profit: false },
    {
      label: '毛利',
      text: voided ? '—' : costText(d.grossProfit),
      // 正向毛利才上色；已冲销不出数，自然也不上色
      profit: !voided && hasValue(d.grossProfit),
    },
    { label: '毛利率', text: voided ? '—' : percent(grossRateOf(d), 2), profit: false },
  ]
})

async function openDetail(row: OutboundVO): Promise<void> {
  detailVisible.value = true
  detailLoading.value = true
  detail.value = null
  try {
    // 列表行的 items 恒为 null，详情必须单独调 #38
    detail.value = await fetchOutboundDetail(row.id)
  } catch {
    detailVisible.value = false
  } finally {
    detailLoading.value = false
  }
}

/* ---------------- D63 · Q14 单据打印 ----------------
   与采购入库页同型：body 临时 class + 全局 `@media print` 白名单隔离。
   已冲销单的成本三块在页面上是「—」，打印件沿用同一份 detail 渲染结果，
   不另做角色裁剪（打印是本地行为，看到什么就打什么）。 */
const printTime = ref('')

function printDetail(): void {
  if (!detail.value) return
  printTime.value = new Date().toLocaleString('zh-CN', { hour12: false })
  document.body.classList.add('es-printing')
  const restore = (): void => {
    document.body.classList.remove('es-printing')
    window.removeEventListener('afterprint', restore)
  }
  window.addEventListener('afterprint', restore)
  window.print()
}

/* ---------------- 删除（#41，仅草稿） ---------------- */
const deleteVisible = ref(false)
const deleteRow = ref<OutboundVO | null>(null)
const deleting = ref(false)

function askDelete(row: OutboundVO): void {
  deleteRow.value = row
  deleteVisible.value = true
}

async function doDelete(): Promise<void> {
  const row = deleteRow.value
  if (!row) return
  deleting.value = true
  try {
    await deleteOutboundOrder(row.id)
    ElMessage.success('出库单已删除')
    deleteVisible.value = false
    // 删掉的正是当前在编的草稿 → 表单必须退回新建态，
    // 否则后续「保存/提交」会对着一个已不存在的 id 发 #40/#42，只能拿到 404
    if (editingId.value === row.id) startNewOrder()
    await loadRecords()
  } catch {
    // 409（非草稿）由 request.ts 原样弹出
  } finally {
    deleting.value = false
  }
}

/* ---------------- 审核弹窗（#43） ---------------- */
const auditVisible = ref(false)
const auditRow = ref<OutboundVO | null>(null)
const auditPass = ref(true)
const auditRemark = ref('')
const auditing = ref(false)

function openAudit(row: OutboundVO): void {
  auditRow.value = row
  auditPass.value = true
  auditRemark.value = ''
  auditVisible.value = true
}

function resetAuditState(): void {
  auditRow.value = null
  auditPass.value = true
  auditRemark.value = ''
}

/**
 * 审核通过的 toast：`出库单 CK... 已出库，库存减少 185 箱`
 * 数量与单位按实际：回读 #38 拿明细的 unit（列表行没有 unit 字段）；
 * 多行且单位不一致时只报数量不报单位，避免「185 箱」这种错误合并。
 */
async function auditPassText(row: OutboundVO): Promise<string> {
  const head = `出库单 ${row.orderNo} 已出库`
  try {
    const vo = await fetchOutboundDetail(row.id)
    const items = vo.items ?? []
    const units = new Set(items.map((i) => i.unit).filter((u): u is string => !!u))
    const unitPart = units.size === 1 ? ` ${[...units][0]}` : ''
    return `${head}，库存减少 ${qtyText(vo.totalQuantity ?? row.totalQuantity)}${unitPart}`
  } catch {
    // 详情回读失败不影响「审核已成功」这个事实，toast 退化成不带数量
    return head
  }
}

async function doAudit(): Promise<void> {
  const row = auditRow.value
  if (!row) return
  if (!auditPass.value && !auditRemark.value.trim()) {
    ElMessage.warning('驳回时必须填写驳回原因')
    return
  }
  auditing.value = true
  try {
    await auditOutboundOrder(row.id, {
      pass: auditPass.value,
      remark: auditPass.value ? null : auditRemark.value.trim(),
    })
    if (auditPass.value) {
      ElMessage.success(await auditPassText(row))
    } else {
      ElMessage.success('已驳回，单据回到草稿状态')
    }
    auditVisible.value = false
    await loadRecords()
  } catch {
    // 超卖 409（「商品【A4 复印纸】库存不足，当前可用 15，本次出库 185」）等
    // 由 request.ts 原样弹出，这里不重算缺口、不拼第二套文案（D32）
  } finally {
    auditing.value = false
  }
}

/* ---------------- 冲销弹窗（#44，M5） ---------------- */
const reverseVisible = ref(false)
const reverseRow = ref<OutboundVO | null>(null)
const reverseReason = ref('')
const reversing = ref(false)

function openReverse(row: OutboundVO): void {
  reverseRow.value = row
  reverseReason.value = ''
  reverseVisible.value = true
}

function resetReverseState(): void {
  reverseRow.value = null
  reverseReason.value = ''
}

async function doReverse(): Promise<void> {
  const row = reverseRow.value
  if (!row) return
  const reason = reverseReason.value.trim()
  // 必填校验在本地拦（契约 reason 必填）；「库存够不够回滚」不在本地拦（D29，后端 409 说了算）
  if (!reason) {
    ElMessage.warning('请填写冲销原因')
    return
  }
  reversing.value = true
  try {
    await reverseOutboundOrder(row.id, { reason })
    ElMessage.success('冲销成功')
    reverseVisible.value = false
    await loadRecords()
  } catch {
    // 409（库存为负 / 单据数据异常（差异 X.XXXX）/ 非已完成）的整句 message
    // 由 request.ts 原样 ElMessage 弹出，这里不重写、不截断、不换通用文案（D32）
  } finally {
    reversing.value = false
  }
}

/* ---------------- 生命周期 ---------------- */
watch(activeTab, (tab) => {
  // 切到记录 Tab 时拉一次最新列表（开单页可能刚保存过）
  if (tab === 'records') void loadRecords()
})

onMounted(() => {
  window.addEventListener('resize', syncViewport)
  startNewOrder()
  void loadCustomerOptions()
  void loadProductOptions()
  void loadRecords()
})

onBeforeUnmount(() => {
  window.removeEventListener('resize', syncViewport)
  // D63：路由离开时若打印 class 还在（极端情况 afterprint 未触发），强制还原
  document.body.classList.remove('es-printing')
})
</script>

<style scoped>
.out-page {
  max-width: 1440px;
}

/* ---------------- 页头 ---------------- */
.out-page__head {
  margin-bottom: var(--es-space-4);
}

.out-page__title {
  margin: 0;
  font-size: 22px;
  line-height: 30px;
  font-weight: 600;
  color: var(--es-gray-900);
}

.out-page__sub {
  margin: var(--es-space-1) 0 0;
  font-size: 13px;
  line-height: 20px;
  color: var(--es-gray-400);
}

/* ---------------- 区块 ---------------- */
.out-block {
  margin-bottom: var(--es-space-4);
}

.out-block__head {
  display: flex;
  flex-wrap: wrap;
  gap: var(--es-space-2);
  align-items: baseline;
  justify-content: space-between;
  margin-bottom: var(--es-space-3);
}

.out-block__hint {
  font-size: 12px;
  line-height: 18px;
  color: var(--es-gray-400);
}

.out-field__full {
  width: 100%;
}

/* ---------------- 明细行 ---------------- */
.out-lines {
  width: 100%;
}

.out-line__control {
  width: 100%;
}

.out-line__control--num {
  width: 120px;
}

.out-line__amount {
  color: var(--es-gray-700);
}

/* 「可用 N 箱」：只读灰字，不能看起来像按钮或输入项 */
.out-line__avail {
  margin-top: 2px;
  font-size: 12px;
  line-height: 16px;
  color: var(--es-gray-400);
  text-align: right;
  white-space: nowrap;
}

.out-lines__empty {
  padding: var(--es-space-6) 0;
  text-align: center;
}

.out-lines__empty-title {
  margin: 0;
  font-size: 14px;
  line-height: 22px;
  font-weight: 600;
  color: var(--es-gray-600);
}

.out-lines__empty-sub {
  margin: var(--es-space-1) 0 0;
  font-size: 12px;
  line-height: 18px;
  color: var(--es-gray-400);
}

.out-lines__foot {
  margin-top: var(--es-space-3);
}

/* ---------------- 汇总 ---------------- */
.out-sum {
  display: flex;
  flex-wrap: wrap;
  gap: var(--es-space-2);
  align-items: center;
  padding: var(--es-space-3) var(--es-space-4);
  margin-top: var(--es-space-3);
  font-size: 13px;
  color: var(--es-gray-500);
  background: var(--es-gray-25);
  border: 1px solid var(--es-border);
  border-radius: var(--es-radius-md);
}

.out-sum__item {
  display: inline-flex;
  gap: var(--es-space-1);
  align-items: baseline;
}

.out-sum__num {
  font-size: 15px;
  color: var(--es-gray-900);
}

.out-sum__sep {
  color: var(--es-gray-200);
}

/* ---------------- 按钮区 ---------------- */
.out-actions {
  display: flex;
  flex-wrap: wrap;
  gap: var(--es-space-2);
  justify-content: flex-end;
  margin-top: var(--es-space-4);
}

/* ---------------- 筛选 ---------------- */
.out-filter {
  margin-bottom: var(--es-space-4);
}

.out-filter__actions {
  display: flex;
  gap: var(--es-space-2);
  justify-content: flex-end;
  margin-top: var(--es-space-3);
}

/* ---------------- 表格 ---------------- */
.out-table__head {
  display: flex;
  flex-wrap: wrap;
  gap: var(--es-space-2);
  align-items: center;
  justify-content: space-between;
  margin-bottom: var(--es-space-3);
}

.out-table__no {
  font-family: var(--es-font-num);
  font-variant-numeric: tabular-nums;
  color: var(--es-gray-700);
}

.out-table__dim {
  color: var(--es-gray-400);
}

.out-table__time {
  font-family: var(--es-font-num);
}

.out-table__ops {
  display: flex;
  align-items: center;
}

.out-table__divider {
  width: 1px;
  height: 12px;
  margin: 0 var(--es-space-2);
  background: var(--es-gray-200);
}

.out-table__pager {
  display: flex;
  justify-content: flex-end;
  margin-top: var(--es-space-3);
}

.out-table__empty {
  padding: var(--es-space-6) 0;
  text-align: center;
}

.out-table__empty-title {
  margin: 0;
  font-size: 14px;
  line-height: 22px;
  font-weight: 600;
  color: var(--es-gray-600);
}

.out-table__empty-sub {
  margin: var(--es-space-1) 0 var(--es-space-3);
  font-size: 12px;
  line-height: 18px;
  color: var(--es-gray-400);
}

/* 已冲销整行置灰（可读性仍要满足对比度，故用 gray-500 不用更浅的灰） */
:deep(.out-table__row--void) {
  color: var(--es-gray-500);
}

:deep(.out-table__row--void td) {
  background: var(--es-gray-25);
}

/* ---------------- 错误态 ---------------- */
.out-error {
  padding: var(--es-space-8) 0;
  text-align: center;
}

.out-error__icon {
  color: var(--es-warning);
}

.out-error__text {
  margin: var(--es-space-2) 0 var(--es-space-3);
  font-size: 13px;
  color: var(--es-gray-500);
}

/* ---------------- 详情抽屉 ---------------- */
.out-detail__grid {
  display: grid;
  grid-template-columns: repeat(2, minmax(0, 1fr));
  gap: var(--es-space-3);
  margin: 0 0 var(--es-space-4);
}

.out-detail__cell {
  margin: 0;
}

.out-detail__cell--wide {
  grid-column: 1 / -1;
}

.out-detail__cell dt {
  margin-bottom: 2px;
  font-size: 12px;
  line-height: 18px;
  color: var(--es-gray-400);
}

.out-detail__cell dd {
  margin: 0;
  font-size: 13px;
  line-height: 20px;
  color: var(--es-gray-700);
  word-break: break-all;
}

.out-detail__mono {
  font-family: var(--es-font-num);
  font-variant-numeric: tabular-nums;
}

/* 毛利为正才上色，负毛利/0 保持中性灰，避免用颜色下结论 */
.out-detail__profit {
  color: var(--es-success-text);
  font-weight: 600;
}

/* 已冲销单的成本三块：只出「—」，悬停看 tooltip 原因，故给一个 help 光标 */
.out-detail__void {
  color: var(--es-gray-400);
  cursor: help;
}

.out-detail__title {
  margin: 0 0 var(--es-space-2);
  font-size: 14px;
  line-height: 22px;
  font-weight: 600;
  color: var(--es-gray-700);
}

.out-detail__sum {
  display: flex;
  flex-wrap: wrap;
  gap: var(--es-space-2);
  align-items: center;
  padding: var(--es-space-2) var(--es-space-3);
  margin-top: var(--es-space-3);
  font-size: 13px;
  color: var(--es-gray-500);
  background: var(--es-gray-25);
  border-radius: var(--es-radius-sm);
}

/* ---------------- 删除确认 ---------------- */
.out-confirm {
  display: flex;
  gap: var(--es-space-3);
  align-items: flex-start;
}

.out-confirm__icon {
  display: inline-flex;
  flex: none;
  align-items: center;
  justify-content: center;
  width: 36px;
  height: 36px;
  color: var(--es-danger);
  background: var(--es-danger-bg);
  border-radius: var(--es-radius-pill);
}

.out-confirm__text {
  margin: 0;
  font-size: 14px;
  line-height: 22px;
  color: var(--es-gray-700);
}

.out-confirm__note {
  margin: var(--es-space-1) 0 0;
  font-size: 12px;
  line-height: 18px;
  color: var(--es-gray-400);
}

/* ---------------- 审核弹窗 ---------------- */
.out-audit__no {
  margin: 0 0 var(--es-space-3);
  font-size: 13px;
  color: var(--es-gray-500);
}

.out-audit__choice {
  margin-bottom: var(--es-space-3);
}

.out-audit__tip {
  display: flex;
  gap: var(--es-space-2);
  align-items: flex-start;
  padding: var(--es-space-3);
  margin: 0;
  font-size: 13px;
  line-height: 20px;
  color: var(--es-warning-text);
  background: var(--es-warning-bg);
  border: 1px solid var(--es-warning-border);
  border-radius: var(--es-radius-sm);
}

.out-audit__label {
  display: block;
  margin-bottom: var(--es-space-1);
  font-size: 13px;
  font-weight: 600;
  color: var(--es-gray-600);
}

/* ---------------- 响应式 ---------------- */
@media (max-width: 767px) {
  .out-sum,
  .out-detail__sum {
    font-size: 12px;
  }

  .out-actions {
    justify-content: stretch;
  }

  .out-actions :deep(.el-button) {
    flex: 1;
  }

  .out-detail__grid {
    grid-template-columns: minmax(0, 1fr);
  }
}
</style>
