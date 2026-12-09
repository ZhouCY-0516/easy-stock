<!--
  views/purchase/inbound/index.vue —— P07 采购入库 `/purchase/inbound`
  ---------------------------------------------------------------------------
  结构：页头 → el-tabs（① 开单 默认 / ② 入库记录）。
  P08「入库记录」按 D39 合并进 Tab，不单独成页。

  ① 开单：基本信息（单号只读 / 供应商 / 入库日期 / 制单人）+ 商品明细（行内编辑）
          + 整单备注 + 底部实时汇总 + 保存草稿 / 提交审核 / 取消。
  ② 入库记录：筛选（单号 / 供应商 / 日期区间 / 状态多选）+ 表格 + 详情抽屉 + 审核弹窗。

  接口：#29–#36 八个（契约 §5.9）。#36 冲销为 M5 新增，见下方「M5 冲销」说明。

  硬约束落地位置：
  - 状态文案一律渲染后端下发的 `statusLabel`（D22：0 草稿 / 1 待审核 / 2 **已完成** / 3 已冲销）。
    前端**不写** status → 文案的映射表；只按 `status` 的数值决定按钮显隐与 tag 颜色。
  - 【D46】409 / 403 / 400 的 message 由后端下发、request.ts 原样弹出。本页**不预判**：
    尤其「自己审自己的单」不在点审核前先查一次（那会变成第二套本地策略，并发下也不可靠）。
  - 【D47】所有 id 都是 string；商品下拉与供应商下拉的 value 都是 string，不 Number()。
  - 【D21】数量 > 0、单价 >= 0（0 元赠品合法），提示文案与后端一致。
  - 金额用 `Math.round(q * p * 100) / 100` 逐行取整后再求和，避免 `1800.0000000002`。
  - 「N 种商品」按**去重后的商品 id** 计数，不是明细行数。
    记录表的「商品数」列读后端 `itemCount`，**与底部同一口径**（都去重）：
    同一商品分两行入库时两处都必须显示 1，否则用户会以为其中一边有 bug。
  - 列表接口 `items` 恒为 null，详情必须单独调 #30；本页不写「从列表行读明细」的代码。

  M5 冲销（#36，2024-11 新增）：
  - 记录表「已完成」行多一个「冲销」按钮：`status === 2 && canReverse`（inbound:reverse，
    权限矩阵 §2.2 审核与冲销仅 ADMIN）。`status === 3`（已冲销）行**只剩「查看详情」**。
  - 冲销弹窗：reason 必填、≤255（show-word-limit），正文明示后果——库存回退、
    状态变「已冲销」、不可撤销。成功 toast「冲销成功」后刷新列表。
  - 【D29 / D32】不预判「库存是否够回滚」：账面已被出库吃掉或期间数据被改动时后端 409，
    message 整句原样弹（「冲销将导致库存为负…」「单据数据异常…（差异 X.XXXX）」）。
  - 操作列宽维持 192：已完成行只有「查看详情 | 冲销」（6 字 + 1 分隔线 ≈ 96px），
    仍窄于草稿行「查看详情 | 编辑 | 删除」（164px），列宽合计 1112 不变、不回退。
-->
<template>
  <div class="in-page">
    <!-- ============ 页头 ============ -->
    <header class="in-page__head">
      <h1 class="in-page__title">采购入库</h1>
      <p class="in-page__sub">填写入库单，提交审核并由管理员审核通过后，账面库存才会增加</p>
    </header>

    <el-tabs v-model="activeTab" class="in-tabs">
      <!-- ================================================================= -->
      <!-- Tab 1 开单                                                        -->
      <!-- ================================================================= -->
      <el-tab-pane label="开单" name="create">
        <el-form :model="form" label-position="top" @submit.prevent>
          <!-- 基本信息 -->
          <section class="es-card in-block">
            <div class="in-block__head">
              <h2 class="es-card__title">基本信息</h2>
              <span v-if="editingId" class="in-block__hint">正在编辑草稿，单号不可修改</span>
            </div>
            <el-row :gutter="16">
              <el-col :xs="24" :sm="12" :md="6">
                <el-form-item label="入库单号">
                  <el-input :model-value="form.orderNo || '保存后自动生成'" disabled />
                </el-form-item>
              </el-col>
              <el-col :xs="24" :sm="12" :md="6">
                <el-form-item label="供应商" required>
                  <el-select
                    v-model="form.supplierId"
                    filterable
                    placeholder="请选择供应商"
                    :loading="supplierLoading"
                    :disabled="!supplierOptions.length"
                  >
                    <el-option
                      v-for="s in supplierOptions"
                      :key="s.id"
                      :label="s.supplierName"
                      :value="s.id"
                    />
                  </el-select>
                </el-form-item>
              </el-col>
              <el-col :xs="24" :sm="12" :md="6">
                <el-form-item label="入库日期" required>
                  <el-date-picker
                    v-model="form.orderDate"
                    type="date"
                    value-format="YYYY-MM-DD"
                    placeholder="请选择日期"
                    class="in-field__full"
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
          <section class="es-card in-block">
            <div class="in-block__head">
              <h2 class="es-card__title">商品明细</h2>
              <span class="in-block__hint">同一商品可分多行、单价不同，保存时不合并</span>
            </div>

            <el-table v-loading="loadingDraft" :data="lines" row-key="key" class="in-lines">
              <el-table-column label="商品名称" min-width="240">
                <template #default="{ row }">
                  <el-select
                    v-model="asLine(row).productId"
                    filterable
                    placeholder="选择商品"
                    class="in-line__control in-line__control--wide"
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
                    class="in-line__control in-line__control--num"
                  />
                </template>
              </el-table-column>

              <el-table-column label="采购单价" width="150" align="right">
                <template #default="{ row }">
                  <el-input-number
                    v-model="asLine(row).unitPrice"
                    :min="0"
                    :precision="2"
                    :step="1"
                    controls-position="right"
                    class="in-line__control in-line__control--num"
                  />
                </template>
              </el-table-column>

              <el-table-column label="金额" width="140" align="right">
                <template #default="{ row }">
                  <span class="es-num in-line__amount">{{ money(lineAmount(asLine(row))) }}</span>
                </template>
              </el-table-column>

              <el-table-column label="操作" width="90" align="center">
                <template #default="{ $index }">
                  <el-button link type="danger" @click="removeLine($index)">删除</el-button>
                </template>
              </el-table-column>

              <template #empty>
                <div class="in-lines__empty">
                  <p class="in-lines__empty-title">还没有商品明细</p>
                  <p class="in-lines__empty-sub">点下方「＋ 添加商品」录入第一行，至少 1 行才能保存</p>
                </div>
              </template>
            </el-table>

            <div class="in-lines__foot">
              <el-button @click="addLine">＋ 添加商品</el-button>
            </div>
          </section>

          <!-- 备注 + 汇总 + 按钮 -->
          <section class="es-card in-block">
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

            <div class="in-sum">
              <span class="in-sum__item">
                合计 <b class="es-num in-sum__num">{{ kindCount }}</b> 种商品
              </span>
              <span class="in-sum__sep" aria-hidden="true">｜</span>
              <span class="in-sum__item">
                总数量 <b class="es-num in-sum__num">{{ qty(totalQuantity, 3) }}</b>
              </span>
              <span class="in-sum__sep" aria-hidden="true">｜</span>
              <span class="in-sum__item">
                总金额 <b class="es-num in-sum__num">¥{{ money(totalAmount) }}</b>
              </span>
            </div>

            <div class="in-actions">
              <el-button @click="startNewOrder">取消</el-button>
              <el-button v-if="canEdit" :loading="saving" @click="saveDraft">保存草稿</el-button>
              <!-- 提交是独立权限码 inbound:submit（与 inbound:edit 分开授权，对齐 #34 新判据） -->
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
      <!-- Tab 2 入库记录                                                    -->
      <!-- ================================================================= -->
      <el-tab-pane label="入库记录" name="records">
        <!-- 筛选 -->
        <section class="es-card in-filter">
          <el-row :gutter="16">
            <el-col :xs="24" :sm="12" :md="6">
              <el-input
                v-model="query.keyword"
                placeholder="入库单号 / 商品名称"
                maxlength="50"
                clearable
                @keyup.enter="search"
              />
            </el-col>
            <el-col :xs="24" :sm="12" :md="5">
              <el-select
                v-model="query.supplierId"
                filterable
                clearable
                placeholder="全部供应商"
                :loading="supplierLoading"
              >
                <el-option
                  v-for="s in supplierOptions"
                  :key="s.id"
                  :label="s.supplierName"
                  :value="s.id"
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
                class="in-field__full"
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
          <div class="in-filter__actions">
            <el-button type="primary" :loading="listLoading" @click="search">搜索</el-button>
            <el-button @click="resetQuery">重置</el-button>
          </div>
        </section>

        <!-- 表格 -->
        <section class="es-card in-table">
          <div class="in-table__head">
            <h2 class="es-card__title">入库单列表</h2>
            <el-button v-if="canEdit" type="primary" @click="startNewOrder">＋ 新建入库单</el-button>
          </div>

          <el-skeleton v-if="!listLoaded && listLoading && !listError" animated :rows="5" />

          <div v-else-if="listError" class="in-error">
            <el-icon :size="32" class="in-error__icon"><WarningFilled /></el-icon>
            <p class="in-error__text">加载失败，请检查网络后重试</p>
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
                记录表列宽按「实测文本宽 + 单元格左右内距 24」定，全部值来自无头 Chromium 实测，
                合计 1112 ≤ 1440×900 下的真实容器宽（el-scrollbar__wrap ≈ 1118，已扣侧栏 242）。
                供应商是唯一 min-width 列，容器多出来的几 px 全归它，其余列必须能一行放下，不许换行。
              -->
              <el-table-column label="入库单号" width="150" show-overflow-tooltip>
                <template #default="{ row }">
                  <span class="in-table__no">{{ asInbound(row).orderNo }}</span>
                </template>
              </el-table-column>

              <!-- 11 字供应商名实测 154px，178 = 154 + 24（cell 左右内距），刚好整行放下不省略 -->
              <el-table-column label="供应商" min-width="178" show-overflow-tooltip>
                <template #default="{ row }">
                  {{ asInbound(row).supplierName || '—' }}
                </template>
              </el-table-column>

              <el-table-column label="商品数" width="68" align="right">
                <template #default="{ row }">
                  <!-- itemCount 是**去重商品种类数**，与开单页底部「N 种商品」同口径 -->
                  <span class="es-num">{{ asInbound(row).itemCount }}</span>
                </template>
              </el-table-column>

              <el-table-column label="总数量" width="92" align="right">
                <template #default="{ row }">
                  <span class="es-num">{{ qty(asInbound(row).totalQuantity, 3) }}</span>
                </template>
              </el-table-column>

              <el-table-column label="总金额" width="96" align="right">
                <template #default="{ row }">
                  <span class="es-num">{{ money(asInbound(row).totalAmount) }}</span>
                </template>
              </el-table-column>

              <!-- 最长人名「系统管理员」5 字实测 70px，96 = 70 + 24，不换行 -->
              <el-table-column v-if="showP1" label="制单人" width="96">
                <template #default="{ row }">
                  <span class="in-table__dim">{{ asInbound(row).createByName || '—' }}</span>
                </template>
              </el-table-column>

              <!-- `yyyy-MM-dd HH:mm:ss` 19 字符实测 126.8px，156 = 126.8 + 24 + 5 余量；给 150 会差 0.8px 折行 -->
              <el-table-column v-if="showP2" label="入库时间" width="156">
                <template #default="{ row }">
                  <span class="in-table__dim in-table__time">
                    {{ asInbound(row).createTime || '—' }}
                  </span>
                </template>
              </el-table-column>

              <el-table-column label="状态" width="100" align="center">
                <template #default="{ row }">
                  <!-- 文案只认后端 statusLabel（D22），这里只按 status 给颜色 -->
                  <el-tag :type="statusTone(asInbound(row).status)" effect="light" disable-transitions>
                    {{ asInbound(row).statusLabel }}
                  </el-tag>
                </template>
              </el-table-column>

              <!--
                「查看详情｜编辑｜删除」实测 164px（62+1+34+1+34 文字与按钮内距，含分隔线 8px 左右外边距），
                192 = 164 + 24 内距 + 4 余量；fixed="right" 是 sticky，不额外占宽。
              -->
              <el-table-column label="操作" width="192" fixed="right">
                <template #default="{ row }">
                  <div class="in-table__ops">
                    <el-button link type="primary" @click="openDetail(asInbound(row))">
                      查看详情
                    </el-button>
                    <template v-if="asInbound(row).status === 0 && canEdit">
                      <span class="in-table__divider" />
                      <el-button link type="primary" @click="openDraft(asInbound(row).id)">
                        编辑
                      </el-button>
                      <span class="in-table__divider" />
                      <!-- #33 删除：仅草稿。非草稿即使点也是后端 409，这里不预判业务规则 -->
                      <el-button link type="danger" @click="askDelete(asInbound(row))">
                        删除
                      </el-button>
                    </template>
                    <template v-if="asInbound(row).status === 1 && canAudit">
                      <span class="in-table__divider" />
                      <el-button link type="primary" @click="openAudit(asInbound(row))">
                        审核
                      </el-button>
                    </template>
                    <!--
                      M5 冲销（#36）：仅「已完成」且持有 inbound:reverse（ADMIN）。
                      账面够不够扣、期间数据是否对得上，一律交给后端 409 判（D29）；
                      已冲销（status=3）行不进任何分支 → 只剩「查看详情」。
                    -->
                    <template v-if="asInbound(row).status === 2 && canReverse">
                      <span class="in-table__divider" />
                      <el-button link type="danger" @click="openReverse(asInbound(row))">
                        冲销
                      </el-button>
                    </template>
                  </div>
                </template>
              </el-table-column>

              <template #empty>
                <div class="in-table__empty">
                  <p class="in-table__empty-title">还没有入库单</p>
                  <p class="in-table__empty-sub">切到「开单」填一张，保存后会出现在这里</p>
                </div>
              </template>
            </el-table>

            <div class="in-table__pager">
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

    <!-- ============ 详情抽屉（#30，列表行拿不到 items） ============ -->
    <el-drawer v-model="detailVisible" title="入库单详情" :size="isMobile ? '100%' : '680px'">
      <el-skeleton v-if="detailLoading" animated :rows="8" />

      <div v-else-if="detail" class="in-detail es-print-sheet">
        <!-- D63 · Q14 打印抬头：仅 @media print 下可见，屏幕上不占位 -->
        <div class="es-print-only es-print-head">
          <h2>存易通 EasyStock · 采购入库单</h2>
          <p>单据编号：{{ detail.orderNo }} ｜ 打印时间：{{ printTime }}</p>
        </div>

        <dl class="in-detail__grid">
          <div class="in-detail__cell">
            <dt>入库单号</dt>
            <dd class="in-detail__mono">{{ detail.orderNo }}</dd>
          </div>
          <div class="in-detail__cell">
            <dt>状态</dt>
            <dd>
              <el-tag :type="statusTone(detail.status)" effect="light" disable-transitions>
                {{ detail.statusLabel }}
              </el-tag>
            </dd>
          </div>
          <div class="in-detail__cell">
            <dt>供应商</dt>
            <dd>{{ detail.supplierName || '—' }}</dd>
          </div>
          <div class="in-detail__cell">
            <dt>入库日期</dt>
            <dd>{{ detail.orderDate }}</dd>
          </div>
          <div class="in-detail__cell">
            <dt>制单人</dt>
            <dd>{{ detail.createByName || '—' }}</dd>
          </div>
          <div class="in-detail__cell">
            <dt>创建时间</dt>
            <dd>{{ detail.createTime }}</dd>
          </div>
          <div class="in-detail__cell">
            <dt>审核人</dt>
            <dd>{{ detail.auditByName || '—' }}</dd>
          </div>
          <div class="in-detail__cell">
            <dt>审核时间</dt>
            <dd>{{ detail.auditTime || '—' }}</dd>
          </div>
          <div class="in-detail__cell in-detail__cell--wide">
            <dt>备注</dt>
            <dd>{{ detail.remark || '—' }}</dd>
          </div>
        </dl>

        <h3 class="in-detail__title">商品明细</h3>
        <el-table :data="detail.items ?? []" size="small" row-key="id">
          <el-table-column prop="productName" label="商品名称" min-width="160" show-overflow-tooltip />
          <el-table-column label="规格" width="120" show-overflow-tooltip>
            <template #default="{ row }">
              <span class="in-table__dim">{{ asItem(row).spec || '—' }}</span>
            </template>
          </el-table-column>
          <el-table-column label="单位" width="70">
            <template #default="{ row }">
              <span class="in-table__dim">{{ asItem(row).unit || '—' }}</span>
            </template>
          </el-table-column>
          <el-table-column label="数量" width="100" align="right">
            <template #default="{ row }">
              <span class="es-num">{{ qty(asItem(row).quantity, 3) }}</span>
            </template>
          </el-table-column>
          <el-table-column label="单价" width="100" align="right">
            <template #default="{ row }">
              <span class="es-num">{{ money(asItem(row).unitPrice) }}</span>
            </template>
          </el-table-column>
          <el-table-column label="金额" width="110" align="right">
            <template #default="{ row }">
              <span class="es-num">{{ money(asItem(row).amount) }}</span>
            </template>
          </el-table-column>
        </el-table>

        <div class="in-detail__sum">
          <span>合计 <b class="es-num">{{ detailKindCount }}</b> 种商品</span>
          <span class="in-sum__sep" aria-hidden="true">｜</span>
          <span>总数量 <b class="es-num">{{ qty(detail.totalQuantity, 3) }}</b></span>
          <span class="in-sum__sep" aria-hidden="true">｜</span>
          <span>总金额 <b class="es-num">¥{{ money(detail.totalAmount) }}</b></span>
        </div>

        <!-- D63 · Q14 打印入口：仅屏幕可见，打印件里不出现按钮 -->
        <div class="es-no-print es-detail-actions">
          <el-button @click="printDetail">打印单据</el-button>
        </div>
      </div>
    </el-drawer>

    <!-- ============ 删除确认（#33，仅草稿） ============ -->
    <el-dialog
      v-model="deleteVisible"
      title="删除入库单"
      :width="isMobile ? '92%' : '480px'"
      align-center
      :close-on-click-modal="false"
      @closed="deleteRow = null"
    >
      <div class="in-confirm">
        <span class="in-confirm__icon">
          <el-icon :size="20"><WarningFilled /></el-icon>
        </span>
        <div>
          <p class="in-confirm__text">
            确定删除入库单 <b class="in-detail__mono">{{ deleteRow?.orderNo || '—' }}</b> 吗？
          </p>
          <p class="in-confirm__note">
            删除后不可恢复、单号不会复用。只有草稿可以删除，其他状态由后端拦下并给出原因。
          </p>
        </div>
      </div>
      <template #footer>
        <el-button @click="deleteVisible = false">取消</el-button>
        <el-button type="danger" :loading="deleting" @click="doDelete">确认删除</el-button>
      </template>
    </el-dialog>

    <!-- ============ 审核弹窗（#35） ============ -->
    <el-dialog
      v-model="auditVisible"
      title="审核入库单"
      :width="isMobile ? '92%' : '560px'"
      align-center
      :close-on-click-modal="false"
      @closed="resetAuditState"
    >
      <div class="in-audit">
        <p class="in-audit__no">
          单号 <b class="in-detail__mono">{{ auditRow?.orderNo || '—' }}</b>
        </p>
        <el-radio-group v-model="auditPass" class="in-audit__choice">
          <el-radio :value="true">通过</el-radio>
          <el-radio :value="false">驳回</el-radio>
        </el-radio-group>

        <p v-if="auditPass" class="in-audit__tip">
          <el-icon :size="16"><WarningFilled /></el-icon>
          审核通过后账面库存将立即增加，且不可修改
        </p>

        <div v-else class="in-audit__reject">
          <label class="in-audit__label" for="in-audit-remark">驳回原因</label>
          <el-input
            id="in-audit-remark"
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
        <el-button
          :type="auditPass ? 'primary' : 'danger'"
          :loading="auditing"
          @click="doAudit"
        >
          {{ auditPass ? '确认通过' : '确认驳回' }}
        </el-button>
      </template>
    </el-dialog>

    <!-- ============ 冲销弹窗（#36，M5） ============ -->
    <el-dialog
      v-model="reverseVisible"
      title="冲销入库单"
      :width="isMobile ? '92%' : '560px'"
      align-center
      :close-on-click-modal="false"
      @closed="resetReverseState"
    >
      <div class="in-audit">
        <p class="in-audit__no">
          单号 <b class="in-detail__mono">{{ reverseRow?.orderNo || '—' }}</b>
        </p>
        <!-- 后果必须说清：这不是可撤销的操作 -->
        <p class="in-audit__tip">
          <el-icon :size="16"><WarningFilled /></el-icon>
          冲销后账面库存将按本单回退、单据状态变为「已冲销」，此操作不可撤销
        </p>
        <div class="in-audit__reject">
          <label class="in-audit__label" for="in-reverse-reason">冲销原因</label>
          <el-input
            id="in-reverse-reason"
            v-model="reverseReason"
            type="textarea"
            :rows="3"
            maxlength="255"
            show-word-limit
            placeholder="请填写冲销原因，例如：供应商发错货，整单退回"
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
  auditInboundOrder,
  createInboundOrder,
  deleteInboundOrder,
  fetchInboundDetail,
  fetchInboundPage,
  reverseInboundOrder,
  submitInboundOrder,
  updateInboundOrder,
} from '@/api/inbound'
import { fetchSupplierOptions } from '@/api/supplier'
import { fetchProductOptions } from '@/api/product'
import type {
  InboundDTO,
  InboundItemDTO,
  InboundItemVO,
  InboundVO,
  OrderStatus,
  ProductOptionVO,
  SupplierOptionVO,
} from '@/api/types'
import { useUserStore } from '@/stores/user'
import { money, qty } from '@/utils/format'

const userStore = useUserStore()

/* ---------------- 权限 ---------------- */
const canEdit = computed(() => userStore.hasPerm('inbound:edit'))
/**
 * 提交审核：**独立权限码 `inbound:submit`**。
 *
 * 这条原来是挂 `inbound:edit` 上的（M3 时的写法，那会儿后端 #34 判的也是 edit）。
 * be-dev 在 M4 把 `#34` 的判据改成 `inbound:submit` 与出库 `#42` 对齐后，前端判据必须跟进：
 * 否则「有 edit 无 submit」的账号会看到按钮、点下去吃 403。
 * 当前三个角色都同时持有这两个码，所以**可见性今天没有变化**，
 * 改的是判据与 Swagger 描述的一致性（也避免 P09 再照抄错一次）。
 */
const canSubmit = computed(() => userStore.hasPerm('inbound:submit'))
const canAudit = computed(() => userStore.hasPerm('inbound:audit'))
/**
 * 冲销（M5 #36）：仅 ADMIN（inbound:reverse；权限矩阵 §2.2 审核与冲销仅 ADMIN）。
 * 只看权限码；账面够不够扣、期间数据是否被改动，由后端 409 说了算（D29）。
 */
const canReverse = computed(() => userStore.hasPerm('inbound:reverse'))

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

/* ---------------- 下拉数据源（#18 / #12） ---------------- */
const supplierOptions = ref<SupplierOptionVO[]>([])
const supplierLoading = ref(false)
const productOptions = ref<ProductOptionVO[]>([])

async function loadSupplierOptions(): Promise<void> {
  supplierLoading.value = true
  try {
    supplierOptions.value = await fetchSupplierOptions()
  } catch {
    // 下拉失败不阻塞页面（提示已由 request.ts 弹出），空态下筛选项仍可用
    supplierOptions.value = []
  } finally {
    supplierLoading.value = false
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
  supplierId: '',
  orderDate: todayStr(),
  remark: '',
})

const lines = ref<LineRow[]>([])
/** 正在编辑的草稿 id；空串 = 新建 */
const editingId = ref('')
/**
 * 整单优惠金额：本页 UI 不提供输入，但它是 #32 整份覆盖 DTO 的字段。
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
  form.supplierId = ''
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

/** 行金额：逐行先取整到 2 位，避免 100 × 18.000001 这类浮点尾巴 */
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

/**
 * 「N 种商品」= **去重后的商品种类数**，不是明细行数。
 * 两行同商品算 1 种（真实业务里同商品可分批不同单价入库）。
 */
const kindCount = computed(() => {
  const set = new Set<string>()
  for (const l of lines.value) {
    if (l.productId) set.add(l.productId)
  }
  return set.size
})

/** 组 DTO；校验不过返回 null。文案与后端保持一致（D21：单价不能为负数） */
function buildDTO(): InboundDTO | null {
  if (!form.supplierId) {
    ElMessage.warning('请选择供应商')
    return null
  }
  if (!form.orderDate) {
    ElMessage.warning('请选择入库日期')
    return null
  }
  if (!lines.value.length) {
    ElMessage.warning('请至少添加一条商品明细')
    return null
  }
  const items: InboundItemDTO[] = []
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
    supplierId: form.supplierId,
    remark: form.remark.trim() || null,
    discountAmount: editingDiscount.value,
    items,
  }
}

/** 用服务端详情回填表单（新建成功后也走这里，好拿到真实单号） */
async function fillFromDetail(id: string): Promise<void> {
  const vo = await fetchInboundDetail(id)
  editingId.value = vo.id
  editingDiscount.value = vo.discountAmount ?? 0
  form.orderNo = vo.orderNo
  form.supplierId = vo.supplierId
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

/** 保存草稿（#31 新建 / #32 修改） */
async function saveDraft(): Promise<void> {
  const dto = buildDTO()
  if (!dto) return
  saving.value = true
  try {
    if (editingId.value) {
      await updateInboundOrder(editingId.value, dto)
    } else {
      const id = await createInboundOrder(dto)
      await fillFromDetail(id)
    }
    ElMessage.success('草稿已保存')
    await loadRecords()
  } catch {
    // 409（非草稿）/ 400（校验）由 request.ts 原样弹出，本页不拼文案
  } finally {
    saving.value = false
  }
}

/** 提交审核（保存 + #34） */
async function submitDraft(): Promise<void> {
  const dto = buildDTO()
  if (!dto) return
  submitting.value = true
  try {
    let id = editingId.value
    if (id) {
      await updateInboundOrder(id, dto)
    } else {
      id = await createInboundOrder(dto)
    }
    await submitInboundOrder(id)
    ElMessage.success('已提交审核，等待管理员审核通过后库存才会增加')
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
/** el-table 的 row 是 DefaultRow，统一在这里收口成 InboundVO（模板里不写 as） */
function asInbound(row: unknown): InboundVO {
  return row as InboundVO
}
function asLine(row: unknown): LineRow {
  return row as LineRow
}
function asItem(row: unknown): InboundItemVO {
  return row as InboundItemVO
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
  return asInbound(row).status === 3 ? 'in-table__row--void' : ''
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
  supplierId: '',
  status: [] as string[],
  dateRange: [] as string[],
})

const page = reactive({ pageNum: 1, pageSize: 10 })
const rows = ref<InboundVO[]>([])
const total = ref(0)
const listLoading = ref(false)
const listError = ref(false)
const listLoaded = ref(false)

async function loadRecords(): Promise<void> {
  listLoading.value = true
  listError.value = false
  try {
    const res = await fetchInboundPage({
      pageNum: page.pageNum,
      pageSize: page.pageSize,
      keyword: query.keyword.trim() || undefined,
      supplierId: query.supplierId || undefined,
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
  query.supplierId = ''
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

/* ---------------- 详情抽屉（#30） ---------------- */
const detailVisible = ref(false)
const detailLoading = ref(false)
const detail = ref<InboundVO | null>(null)

const detailKindCount = computed(() => {
  const items = detail.value?.items ?? []
  return new Set(items.map((i) => i.productId)).size
})

async function openDetail(row: InboundVO): Promise<void> {
  detailVisible.value = true
  detailLoading.value = true
  detail.value = null
  try {
    // 列表行的 items 恒为 null，详情必须单独调 #30
    detail.value = await fetchInboundDetail(row.id)
  } catch {
    detailVisible.value = false
  } finally {
    detailLoading.value = false
  }
}

/* ---------------- D63 · Q14 单据打印 ----------------
   浏览器打印本身是整页行为，靠全局 `@media print` + body 临时 class 做隔离：
   打印期间只保留 `.es-print-sheet`（本抽屉的详情内容），顶栏 / 菜单 / 遮罩 /
   操作按钮全部隐藏；afterprint 触发后移除 class，避免残留状态影响页面。
   ⚠ 不用 Element Plus 抽屉的内部 class 做选择器——它 teleport 到 body，
     内部层级随组件库版本变动，靠自定义 class 才稳。 */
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

/* ---------------- 删除（#33，仅草稿） ---------------- */
const deleteVisible = ref(false)
const deleteRow = ref<InboundVO | null>(null)
const deleting = ref(false)

function askDelete(row: InboundVO): void {
  deleteRow.value = row
  deleteVisible.value = true
}

async function doDelete(): Promise<void> {
  const row = deleteRow.value
  if (!row) return
  deleting.value = true
  try {
    await deleteInboundOrder(row.id)
    ElMessage.success('入库单已删除')
    deleteVisible.value = false
    // 删掉的正是当前在编的草稿 → 表单必须退回新建态，
    // 否则后续「保存/提交」会对着一个已不存在的 id 发 #32/#34，只能拿到 404
    if (editingId.value === row.id) startNewOrder()
    await loadRecords()
  } catch {
    // 409（非草稿）由 request.ts 原样弹出
  } finally {
    deleting.value = false
  }
}

/* ---------------- 审核弹窗（#35） ---------------- */
const auditVisible = ref(false)
const auditRow = ref<InboundVO | null>(null)
const auditPass = ref(true)
const auditRemark = ref('')
const auditing = ref(false)

function openAudit(row: InboundVO): void {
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

async function doAudit(): Promise<void> {
  const row = auditRow.value
  if (!row) return
  if (!auditPass.value && !auditRemark.value.trim()) {
    ElMessage.warning('驳回时必须填写驳回原因')
    return
  }
  auditing.value = true
  try {
    await auditInboundOrder(row.id, {
      pass: auditPass.value,
      remark: auditPass.value ? null : auditRemark.value.trim(),
    })
    ElMessage.success(auditPass.value ? '审核通过，库存已增加' : '已驳回，单据回到草稿状态')
    auditVisible.value = false
    await loadRecords()
  } catch {
    // 409「不能审核自己制单的单据，请由其他管理员审核」等由 request.ts 原样弹出
  } finally {
    auditing.value = false
  }
}

/* ---------------- 冲销弹窗（#36，M5） ---------------- */
const reverseVisible = ref(false)
const reverseRow = ref<InboundVO | null>(null)
const reverseReason = ref('')
const reversing = ref(false)

function openReverse(row: InboundVO): void {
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
  // 必填校验在本地拦（契约 reason 必填）；「账面库存够不够扣」不在本地拦（D29，后端 409 说了算）
  if (!reason) {
    ElMessage.warning('请填写冲销原因')
    return
  }
  reversing.value = true
  try {
    await reverseInboundOrder(row.id, { reason })
    ElMessage.success('冲销成功')
    reverseVisible.value = false
    await loadRecords()
  } catch {
    // 409（冲销将导致库存为负 / 单据数据异常（差异 X.XXXX）/ 非已完成）的整句 message
    // 由 request.ts 原样 ElMessage 弹出，这里不重写、不截断、不换通用文案（D32）
  } finally {
    reversing.value = false
  }
}

/* ---------------- 生命周期 ---------------- */
watch(
  activeTab,
  (tab) => {
    // 切到记录 Tab 时拉一次最新列表（开单页可能刚保存过）
    if (tab === 'records') void loadRecords()
  },
)

onMounted(() => {
  window.addEventListener('resize', syncViewport)
  startNewOrder()
  void loadSupplierOptions()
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
.in-page {
  max-width: 1440px;
}

/* ---------------- 页头 ---------------- */
.in-page__head {
  margin-bottom: var(--es-space-4);
}

.in-page__title {
  margin: 0;
  font-size: 22px;
  line-height: 30px;
  font-weight: 600;
  color: var(--es-gray-900);
}

.in-page__sub {
  margin: var(--es-space-1) 0 0;
  font-size: 13px;
  line-height: 20px;
  color: var(--es-gray-400);
}

/* ---------------- 区块 ---------------- */
.in-block {
  margin-bottom: var(--es-space-4);
}

.in-block__head {
  display: flex;
  flex-wrap: wrap;
  gap: var(--es-space-2);
  align-items: baseline;
  justify-content: space-between;
  margin-bottom: var(--es-space-3);
}

.in-block__hint {
  font-size: 12px;
  line-height: 18px;
  color: var(--es-gray-400);
}

.in-field__full {
  width: 100%;
}

/* ---------------- 明细行 ---------------- */
.in-lines {
  width: 100%;
}

.in-line__control {
  width: 100%;
}

.in-line__control--num {
  width: 120px;
}

.in-line__amount {
  color: var(--es-gray-700);
}

.in-lines__empty {
  padding: var(--es-space-6) 0;
  text-align: center;
}

.in-lines__empty-title {
  margin: 0;
  font-size: 14px;
  line-height: 22px;
  font-weight: 600;
  color: var(--es-gray-600);
}

.in-lines__empty-sub {
  margin: var(--es-space-1) 0 0;
  font-size: 12px;
  line-height: 18px;
  color: var(--es-gray-400);
}

.in-lines__foot {
  margin-top: var(--es-space-3);
}

/* ---------------- 汇总 ---------------- */
.in-sum {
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

.in-sum__item {
  display: inline-flex;
  gap: var(--es-space-1);
  align-items: baseline;
}

.in-sum__num {
  font-size: 15px;
  color: var(--es-gray-900);
}

.in-sum__sep {
  color: var(--es-gray-200);
}

/* ---------------- 按钮区 ---------------- */
.in-actions {
  display: flex;
  flex-wrap: wrap;
  gap: var(--es-space-2);
  justify-content: flex-end;
  margin-top: var(--es-space-4);
}

/* ---------------- 筛选 ---------------- */
.in-filter {
  margin-bottom: var(--es-space-4);
}

.in-filter__actions {
  display: flex;
  gap: var(--es-space-2);
  justify-content: flex-end;
  margin-top: var(--es-space-3);
}

/* ---------------- 表格 ---------------- */
.in-table__head {
  display: flex;
  flex-wrap: wrap;
  gap: var(--es-space-2);
  align-items: center;
  justify-content: space-between;
  margin-bottom: var(--es-space-3);
}

.in-table__no {
  font-family: var(--es-font-num);
  font-variant-numeric: tabular-nums;
  color: var(--es-gray-700);
}

.in-table__dim {
  color: var(--es-gray-400);
}

.in-table__time {
  font-family: var(--es-font-num);
}

.in-table__ops {
  display: flex;
  align-items: center;
}

.in-table__divider {
  width: 1px;
  height: 12px;
  margin: 0 var(--es-space-2);
  background: var(--es-gray-200);
}

.in-table__pager {
  display: flex;
  justify-content: flex-end;
  margin-top: var(--es-space-3);
}

.in-table__empty {
  padding: var(--es-space-6) 0;
  text-align: center;
}

.in-table__empty-title {
  margin: 0;
  font-size: 14px;
  line-height: 22px;
  font-weight: 600;
  color: var(--es-gray-600);
}

.in-table__empty-sub {
  margin: var(--es-space-1) 0 0;
  font-size: 12px;
  line-height: 18px;
  color: var(--es-gray-400);
}

/* 已冲销整行置灰（可读性仍要满足对比度，故用 gray-500 不用更浅的灰） */
:deep(.in-table__row--void) {
  color: var(--es-gray-500);
}

:deep(.in-table__row--void td) {
  background: var(--es-gray-25);
}

/* ---------------- 错误态 ---------------- */
.in-error {
  padding: var(--es-space-8) 0;
  text-align: center;
}

.in-error__icon {
  color: var(--es-warning);
}

.in-error__text {
  margin: var(--es-space-2) 0 var(--es-space-3);
  font-size: 13px;
  color: var(--es-gray-500);
}

/* ---------------- 详情抽屉 ---------------- */
.in-detail__grid {
  display: grid;
  grid-template-columns: repeat(2, minmax(0, 1fr));
  gap: var(--es-space-3);
  margin: 0 0 var(--es-space-4);
}

.in-detail__cell {
  margin: 0;
}

.in-detail__cell--wide {
  grid-column: 1 / -1;
}

.in-detail__cell dt {
  margin-bottom: 2px;
  font-size: 12px;
  line-height: 18px;
  color: var(--es-gray-400);
}

.in-detail__cell dd {
  margin: 0;
  font-size: 13px;
  line-height: 20px;
  color: var(--es-gray-700);
  word-break: break-all;
}

.in-detail__mono {
  font-family: var(--es-font-num);
  font-variant-numeric: tabular-nums;
}

.in-detail__title {
  margin: 0 0 var(--es-space-2);
  font-size: 14px;
  line-height: 22px;
  font-weight: 600;
  color: var(--es-gray-700);
}

.in-detail__sum {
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
.in-confirm {
  display: flex;
  gap: var(--es-space-3);
  align-items: flex-start;
}

.in-confirm__icon {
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

.in-confirm__text {
  margin: 0;
  font-size: 14px;
  line-height: 22px;
  color: var(--es-gray-700);
}

.in-confirm__note {
  margin: var(--es-space-1) 0 0;
  font-size: 12px;
  line-height: 18px;
  color: var(--es-gray-400);
}

/* ---------------- 审核弹窗 ---------------- */
.in-audit__no {
  margin: 0 0 var(--es-space-3);
  font-size: 13px;
  color: var(--es-gray-500);
}

.in-audit__choice {
  margin-bottom: var(--es-space-3);
}

.in-audit__tip {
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

.in-audit__label {
  display: block;
  margin-bottom: var(--es-space-1);
  font-size: 13px;
  font-weight: 600;
  color: var(--es-gray-600);
}

/* ---------------- 响应式 ---------------- */
@media (max-width: 767px) {
  .in-sum,
  .in-detail__sum {
    font-size: 12px;
  }

  .in-actions {
    justify-content: stretch;
  }

  .in-actions :deep(.el-button) {
    flex: 1;
  }

  .in-detail__grid {
    grid-template-columns: minmax(0, 1fr);
  }
}
</style>
