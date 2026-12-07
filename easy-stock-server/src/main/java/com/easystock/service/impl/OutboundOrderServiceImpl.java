package com.easystock.service.impl;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.core.metadata.IPage;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.easystock.aspect.Log;
import com.easystock.common.BizException;
import com.easystock.common.ErrorCode;
import com.easystock.common.PageQuery;
import com.easystock.common.PageResult;
import com.easystock.common.ParamUtil;
import com.easystock.domain.dto.AuditDTO;
import com.easystock.domain.dto.OutboundDTO;
import com.easystock.domain.dto.OutboundItemDTO;
import com.easystock.domain.dto.ReverseDTO;
import com.easystock.domain.entity.BaseCustomer;
import com.easystock.domain.entity.BaseProduct;
import com.easystock.domain.entity.BizOrder;
import com.easystock.domain.entity.BizOrderItem;
import com.easystock.domain.entity.InvStock;
import com.easystock.domain.entity.InvTransaction;
import com.easystock.domain.enums.BizTypeEnum;
import com.easystock.domain.enums.OrderStatusEnum;
import com.easystock.domain.enums.OrderTypeEnum;
import com.easystock.domain.vo.OutboundItemVO;
import com.easystock.domain.vo.OutboundVO;
import com.easystock.mapper.BaseCustomerMapper;
import com.easystock.mapper.BaseProductMapper;
import com.easystock.mapper.BizOrderItemMapper;
import com.easystock.mapper.BizOrderMapper;
import com.easystock.mapper.InvStockMapper;
import com.easystock.mapper.InvTransactionMapper;
import com.easystock.security.RequirePermission;
import com.easystock.security.UserContext;
import com.easystock.service.OutboundOrderService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.StringUtils;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.time.format.DateTimeParseException;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.LinkedList;
import java.util.List;
import java.util.Map;
import java.util.Objects;

/**
 * 销售出库单服务实现 —— {@code #37}–{@code #44}（{@code #44 冲销}在 M5 补齐）。
 *
 * <p><b>本类最值钱的东西是 {@link #postItem} 的过账算法与 {@link #reverseItem} 的冲销算法</b>，
 * 前者是入库 {@code postItem} 的镜像，但有三处方向性差异，抄错任何一处都会静默算错账：
 * <ol>
 *   <li><b>不动 {@code avg_cost}</b>。出库只是把货拿走，不改变加权平均单价；
 *       改了它，{@code quantity × avg_cost == total_amount} 立刻破；</li>
 *   <li><b>扣减走条件 UPDATE</b>（{@code quantity >= q}），影响行数 0 就是超卖 → 409。
 *       入库是「加法」，永远不会失败，所以入库不需要这个判据 ——
 *       这是两个模块最本质的区别，也是 BR-OUT-03 防超卖的全部实现；</li>
 *   <li><b>{@code total_amount} 仍然「重算式」</b>（D58-1）：
 *       {@code (quantity − q) × avg_cost}，<b>不是</b> {@code total_amount − q × avg_cost}。</li>
 * </ol>
 *
 * <p><b>三条不许破的纪律</b>（与入库同）：
 * <ol>
 *   <li>全程 {@code BigDecimal}，禁止 {@code double} / {@code float}；</li>
 *   <li>过账前 {@code SELECT ... FOR UPDATE} 锁住 {@code inv_stock} 行；</li>
 *   <li>状态流转用带状态条件的 UPDATE（命中 0 行 → 409），不"先查再改"。</li>
 * </ol>
 *
 * <p><b>整单原子性</b>：{@code #43} 全流程在一个事务里。任一行库存不足 → 抛 409 →
 * 状态回退（抢到的 {@code status=2} 一起回滚）、已扣的库存一起回滚，
 * <b>不存在「扣了一半」的单据</b>。这一点靠实测断言 6 兜底（失败后库存必须原封不动）。
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class OutboundOrderServiceImpl implements OutboundOrderService {

    /** 出库单类型（{@code biz_order.order_type}）。 */
    private static final String ORDER_TYPE = OrderTypeEnum.OUTBOUND.getCode();

    /** 出库单的往来对象固定是客户。 */
    private static final String PARTNER_TYPE = "CUSTOMER";

    /** 单号前缀 CK。 */
    private static final String NO_PREFIX = OrderTypeEnum.OUTBOUND.getNoPrefix();

    /** 角色码：只有管理员能看成本与毛利（D10 / D58-4）。 */
    private static final String ROLE_CODE_ADMIN = "ADMIN";

    /** 数量 / 金额 / 成本的库内精度。 */
    private static final int QTY_SCALE = 3;

    private static final int PRICE_SCALE = 2;

    private static final int COST_SCALE = 4;

    /**
     * BR-RV-07 一致性阈值系数：{@code TOL = 0.0001 × 回退数量 + 0.01}（架构 §6.4.3）。
     * 与入库冲销同一口径 —— 出库冲销的数量是加回，但<b>比对逻辑完全一样</b>
     * （{@code Q_A} 是出库前库存、{@code Q_B} 是当前库存加回后的值），所以阈值也照用。
     * <b>阈值内必须放行</b>：那是精度现象，不是数据异常。
     */
    private static final BigDecimal TOL_FACTOR = new BigDecimal("0.0001");

    private static final BigDecimal TOL_BASE = new BigDecimal("0.01");

    /** 单号冲突重试次数（{@code uk_order_no} 兜底）。 */
    private static final int NO_RETRY = 3;

    private static final DateTimeFormatter DAY = DateTimeFormatter.ofPattern("yyyy-MM-dd");

    private static final DateTimeFormatter NO_DAY = DateTimeFormatter.ofPattern("yyyyMMdd");

    private final BizOrderMapper bizOrderMapper;

    private final BizOrderItemMapper bizOrderItemMapper;

    private final InvStockMapper invStockMapper;

    private final InvTransactionMapper invTransactionMapper;

    private final BaseCustomerMapper baseCustomerMapper;

    private final BaseProductMapper baseProductMapper;

    // ==================== #37 分页列表 ====================

    @Override
    @RequirePermission("outbound:list")
    public PageResult<OutboundVO> listOutboundOrders(PageQuery pageQuery,
                                                     String statusCsv,
                                                     String customerId,
                                                     String keyword,
                                                     String startDate,
                                                     String endDate) {
        List<Integer> statuses = ParamUtil.parseCsvInts(statusCsv, "单据状态", 0, 3);
        Long customerIdValue = StringUtils.hasText(customerId)
                ? ParamUtil.parseId(customerId, "客户 id")
                : null;
        LocalDate start = parseOptionalDay(startDate, "开始日期");
        LocalDate end = parseOptionalDay(endDate, "结束日期");
        if (start != null && end != null && start.isAfter(end)) {
            throw BizException.badRequest("开始日期不能晚于结束日期");
        }

        Page<OutboundVO> page = pageQuery.toPage();
        IPage<OutboundVO> paged = bizOrderMapper.selectOutboundPage(
                page,
                statuses,
                customerIdValue,
                StringUtils.hasText(keyword) ? keyword.trim() : null,
                start,
                end);

        // items 恒 null（契约：列表为减体积不含明细）；statusLabel 后端下发（D22）；
        // 成本/毛利对非 ADMIN 置 null（D58-4）
        paged.getRecords().forEach(vo -> {
            fillStatusLabel(vo);
            maskCost(vo);
            fillGrossProfitRate(vo);
        });

        PageResult<OutboundVO> result = new PageResult<>();
        result.setRecords(paged.getRecords());
        result.setTotal((int) paged.getTotal());
        result.setPageNum((int) paged.getCurrent());
        result.setPageSize((int) paged.getSize());
        result.setPages((int) paged.getPages());
        return result;
    }

    // ==================== #38 详情 ====================

    @Override
    @RequirePermission("outbound:list")
    public OutboundVO getOutboundOrder(Long id) {
        OutboundVO vo = bizOrderMapper.selectOutboundVOById(id);
        if (vo == null) {
            throw BizException.notFound("出库单不存在或已被删除");
        }
        fillStatusLabel(vo);
        List<OutboundItemVO> items = bizOrderItemMapper.selectOutboundItemVOsByOrderId(id);
        vo.setItems(items == null ? Collections.emptyList() : items);
        // 与列表同口径：COUNT(DISTINCT product_id)。
        // 不能写 items.size() —— 同一商品分两行不同单价出库时 size()=2 而种类数是 1，
        // 会造成「详情说 2 种、列表说 1 种」的自相矛盾（D58-2 / D57-4）。
        vo.setItemCount((int) vo.getItems().stream()
                .map(OutboundItemVO::getProductId)
                .filter(Objects::nonNull)
                .distinct()
                .count());
        maskCost(vo);
        fillGrossProfitRate(vo);
        return vo;
    }

    // ==================== #39 新建 ====================

    @Override
    @Log(module = "销售出库", operation = "新建出库单")
    @RequirePermission("outbound:edit")
    @Transactional(rollbackFor = Exception.class)
    public Long createOutboundOrder(OutboundDTO dto) {
        BizOrder order = new BizOrder();
        order.setOrderType(ORDER_TYPE);
        order.setPartnerType(PARTNER_TYPE);
        order.setStatus(OrderStatusEnum.DRAFT.getCode());
        order.setCreateBy(UserContext.getUserId());
        fillOrderHead(order, dto);

        List<BizOrderItem> items = buildItems(dto);
        order.setTotalQuantity(sumQuantity(items));
        order.setTotalAmount(sumAmount(items));
        BigDecimal discount = normalizeDiscount(dto.getDiscountAmount());
        assertDiscountNotExceed(discount, order.getTotalAmount());
        order.setDiscountAmount(discount);
        order.setPayableAmount(order.getTotalAmount().subtract(discount));

        insertWithOrderNo(order);
        insertItems(order.getId(), items);
        return order.getId();
    }

    // ==================== #40 修改（仅草稿） ====================

    @Override
    @Log(module = "销售出库", operation = "修改出库单")
    @RequirePermission("outbound:edit")
    @Transactional(rollbackFor = Exception.class)
    public void updateOutboundOrder(Long id, OutboundDTO dto) {
        BizOrder order = requireOrder(id);
        assertDraft(order, "修改");

        fillOrderHead(order, dto);
        List<BizOrderItem> items = buildItems(dto);
        order.setTotalQuantity(sumQuantity(items));
        order.setTotalAmount(sumAmount(items));
        BigDecimal discount = normalizeDiscount(dto.getDiscountAmount());
        assertDiscountNotExceed(discount, order.getTotalAmount());
        order.setDiscountAmount(discount);
        order.setPayableAmount(order.getTotalAmount().subtract(discount));

        // 单号、类型、状态、制单人、成本/毛利一律不动：
        // cost_amount / gross_profit 只在过账时写，草稿单本来必为 null，
        // 这里 updateById 传 null 会被 MP 的 NOT_NULL 策略忽略掉，不会把已写入的成本抹掉。
        bizOrderMapper.updateById(order);

        // 明细整体替换（草稿态明细无外部引用，替换比逐行 diff 简单可靠；副作用是明细 id 会变）
        bizOrderItemMapper.deleteByOrderId(id);
        insertItems(id, items);
    }

    // ==================== #41 删除（仅草稿） ====================

    @Override
    @Log(module = "销售出库", operation = "删除出库单")
    @RequirePermission("outbound:edit")
    @Transactional(rollbackFor = Exception.class)
    public void deleteOutboundOrder(Long id) {
        BizOrder order = requireOrder(id);
        assertDraft(order, "删除");
        if (bizOrderMapper.deleteDraft(id) == 0) {
            // 读到草稿与执行删除之间被别人提交了 —— 条件更新兜住这个窗口
            throw BizException.conflict("单据状态已变更，只有草稿可以删除，请刷新后重试");
        }
    }

    // ==================== #42 提交（草稿 → 待审核） ====================

    @Override
    @Log(module = "销售出库", operation = "提交出库单")
    @RequirePermission("outbound:submit")
    @Transactional(rollbackFor = Exception.class)
    public void submitOutboundOrder(Long id) {
        BizOrder order = requireOrder(id);
        assertDraft(order, "提交");
        // 提交不校验库存（D29）：此时看到的库存是缓存值，并发下必然误判。
        // 超卖只在 #43 审核过账那一步、由 enforce 的条件 UPDATE 判定。
        if (bizOrderMapper.submit(id) == 0) {
            throw BizException.conflict("单据状态已变更，只有草稿可以提交，请刷新后重试");
        }
    }

    // ==================== #43 审核 / 驳回 ====================

    @Override
    @Log(module = "销售出库", operation = "审核出库单")
    @RequirePermission("outbound:audit")
    @Transactional(rollbackFor = Exception.class)
    public void auditOutboundOrder(Long id, AuditDTO dto) {
        BizOrder order = requireOrder(id);
        if (!Integer.valueOf(OrderStatusEnum.PENDING.getCode()).equals(order.getStatus())) {
            throw BizException.conflict("单据当前状态为「" + labelOf(order.getStatus())
                    + "」，只有待审核的单据可以审核");
        }

        // D16 内控分离：制单人不得审核自己的单
        Long currentUserId = UserContext.getUserId();
        if (order.getCreateBy() != null && order.getCreateBy().equals(currentUserId)) {
            throw BizException.conflict("不能审核自己制单的单据，请由其他管理员审核");
        }

        boolean pass = Boolean.TRUE.equals(dto.getPass());
        if (!pass) {
            String reason = dto.getRemark();
            if (!StringUtils.hasText(reason)) {
                throw BizException.badRequest("驳回时必须填写驳回意见");
            }
            if (bizOrderMapper.reject(id, reason.trim()) == 0) {
                throw BizException.conflict("单据状态已变更，只有待审核的单据可以驳回，请刷新后重试");
            }
            return;
        }

        // 先把状态从 1 抢到 2：命中 0 行说明别人已经审过了，绝不能继续过账。
        // 注意这一步「先于」扣库存 —— 若扣库存失败，整单回滚，状态会退回 1（断言 6 验的就是它）。
        if (bizOrderMapper.approve(id, currentUserId, dto.getRemark()) == 0) {
            throw BizException.conflict("单据状态已变更，只有待审核的单据可以审核，请刷新后重试");
        }

        List<BizOrderItem> items = bizOrderItemMapper.selectList(
                new LambdaQueryWrapper<BizOrderItem>()
                        .eq(BizOrderItem::getOrderId, id)
                        .orderByAsc(BizOrderItem::getSort)
                        .orderByAsc(BizOrderItem::getId));
        if (items == null || items.isEmpty()) {
            // 正常不可能发生（#39 要求至少 1 条明细），发生即为数据异常
            throw BizException.conflict("单据没有明细，无法过账，请联系管理员");
        }

        // Σ(q × unitCost)：逐行累加，最后一次性 setScale(2)
        // 逐行 setScale(2) 再累加会在多行时引入额外舍入偏差（如 3 行各 0.005）
        BigDecimal costAmount = BigDecimal.ZERO;
        for (BizOrderItem item : items) {
            costAmount = costAmount.add(postItem(order, item));
        }
        costAmount = costAmount.setScale(PRICE_SCALE, RoundingMode.HALF_UP);
        BigDecimal payable = nvl(order.getPayableAmount()).setScale(PRICE_SCALE, RoundingMode.HALF_UP);
        BigDecimal grossProfit = payable.subtract(costAmount).setScale(PRICE_SCALE, RoundingMode.HALF_UP);

        if (bizOrderMapper.updateCostSummary(id, costAmount, grossProfit) == 0) {
            throw BizException.conflict("单据状态已变更，成本回写失败，请刷新后重试");
        }
        log.info("[出库过账] 单号 {} 成本 {} 毛利 {}", order.getOrderNo(), costAmount, grossProfit);
    }

    // ==================== #44 冲销（M5） ====================

    /**
     * 冲销出库单 —— 与入库冲销同一套四步（架构 §6.4.3），但<b>两处必须不一样</b>：
     * <pre>
     *   ① Q_B = 当前 quantity + q        ← 加回（入库冲销是减）
     *   ② （无 BR-RV-03 负库存闸门）      ← 加库存不可能加出负数，那条闸门只对入库冲销有意义
     *   ③ BR-RV-07 一致性：|Q_A − Q_B| &gt; 0.0001×q + 0.01 → 409「单据数据异常…」
     *   ④ 赋值：quantity = Q_B；<b>avg_cost 不动</b>（BR-RV-02）；total_amount = quantity × avg_cost
     * </pre>
     *
     * <p><b>为什么出库冲销不重算 {@code avg_cost}</b>：出库本身就没改过均价（加权平均只在入库时变），
     * 把它加回来自然也不该改。若照抄入库那条逆运算公式（用出库单价去反推），
     * 会把「按售价卖出的金额」当成成本从库存总值里摘出去，均价当场算歪 —— 这是照抄最容易犯的错。
     *
     * <p><b>演示数值</b>（验算 ⑤）：库存 {@code 13 / 19.0000 / 247.0000}，冲销 {@code 185} 箱 →
     * {@code Q_B = 198}、均价仍 {@code 19.0000}、{@code total_amount = 3762.0000}，
     * 流水 {@code quantity = +185}、{@code amount = +3515.0000} —— 逐位回到盘点后的状态。
     *
     * <p>事务与幂等口径同 {@code #36}：先抢 {@code status 2 → 3}，命中 0 行即 409；
     * 后续任一步失败整单回滚，单据退回「已完成」。
     */
    @Override
    @Log(module = "销售出库", operation = "冲销出库单")
    @RequirePermission("outbound:reverse")
    @Transactional(rollbackFor = Exception.class)
    public void reverseOutboundOrder(Long id, ReverseDTO dto) {
        BizOrder order = requireOrder(id);
        if (!Integer.valueOf(OrderStatusEnum.AUDITED.getCode()).equals(order.getStatus())) {
            throw BizException.conflict("单据当前状态为「" + labelOf(order.getStatus())
                    + "」，只有已完成的单据可以冲销");
        }

        String reason = dto == null ? null : dto.getReason();
        if (!StringUtils.hasText(reason)) {
            throw BizException.badRequest("请填写冲销原因");
        }
        reason = reason.trim();

        if (bizOrderMapper.reverse(id, reason) == 0) {
            throw BizException.conflict("单据状态已变更，只有已完成的单据可以冲销，请刷新后重试");
        }

        List<BizOrderItem> items = bizOrderItemMapper.selectList(
                new LambdaQueryWrapper<BizOrderItem>()
                        .eq(BizOrderItem::getOrderId, id)
                        .orderByAsc(BizOrderItem::getSort)
                        .orderByAsc(BizOrderItem::getId));
        if (items == null || items.isEmpty()) {
            throw BizException.conflict("单据没有明细，无法冲销，请联系管理员");
        }

        // ③ 的快照基准（按商品分组、按流水 id 升序排队，理由见入库侧同名方法）
        Map<Long, LinkedList<BigDecimal>> snapshots = loadBeforeQuantitySnapshots(id);

        for (BizOrderItem item : items) {
            reverseItem(order, item, snapshots);
        }
        log.info("[出库冲销] 单号 {} 已冲销，原因：{}", order.getOrderNo(), reason);
    }

    /** 单条明细的库存加回（四步中的 ①③④；出库冲销没有 ②）。 */
    private void reverseItem(BizOrder order, BizOrderItem item,
                             Map<Long, LinkedList<BigDecimal>> snapshots) {
        InvStock stock = invStockMapper.selectForUpdate(item.getProductId());
        if (stock == null) {
            throw BizException.conflict("商品库存记录缺失，请联系管理员");
        }

        BigDecimal curQty = nvl(stock.getQuantity());
        BigDecimal curCost = nvl(stock.getAvgCost());
        BigDecimal curTotal = nvl(stock.getTotalAmount());
        BigDecimal q = nvl(item.getQuantity());
        int version = stock.getVersion() == null ? 0 : stock.getVersion();

        // ① Q_B = 当前 + q
        BigDecimal qb = curQty.add(q);

        // 本方法唯一的容差来源：0.0001 × q + 0.01（与入库冲销、与 BR-RV-07 同一公式）
        BigDecimal tol = q.multiply(TOL_FACTOR).add(TOL_BASE);

        // ② 出库冲销没有负库存闸门：加法不可能得到负数。
        //    刻意留这个空行注释，防止后来者「对齐两边」时把入库那条闸门抄过来 ——
        //    抄过来虽不会误拦，但会让读代码的人以为出库冲销也有负库存风险。

        // ③ BR-RV-07 一致性（D14）：Q_A 是「出库前库存」，Q_B 是「当前 + 出库量」
        BigDecimal qa = pollSnapshot(snapshots, item.getProductId());
        if (qa != null) {
            BigDecimal diff = qa.subtract(qb).abs();
            if (diff.compareTo(tol) > 0) {
                throw BizException.conflict("单据数据异常，冲销已终止，请联系管理员核查（差异 "
                        + diff.setScale(COST_SCALE, RoundingMode.HALF_UP).toPlainString() + "）");
            }
        }

        // ④ 赋值：均价原样保留（BR-RV-02），total_amount 派生
        BigDecimal newCost = curCost.setScale(COST_SCALE, RoundingMode.HALF_UP);
        BigDecimal newTotal = qb.multiply(newCost).setScale(COST_SCALE, RoundingMode.HALF_UP);

        if (invStockMapper.reverseStockOutbound(item.getProductId(), qb, newCost, newTotal, version) == 0) {
            throw BizException.conflict("库存更新失败，请刷新后重试");
        }

        InvTransaction tx = new InvTransaction();
        tx.setProductId(item.getProductId());
        tx.setBizType(BizTypeEnum.REVERSE.getCode());
        tx.setBizOrderId(order.getId());
        tx.setBizOrderNo(order.getOrderNo());
        // 有符号：出库冲销为正（与原 OUTBOUND 的负数相反，D37）
        tx.setQuantity(q);
        tx.setBeforeQuantity(curQty);
        tx.setAfterQuantity(qb);
        tx.setUnitCost(newCost);
        // D57：amount 取写库前后 total_amount 的差值，禁止裁到 2 位
        tx.setAmount(newTotal.subtract(curTotal));
        tx.setCreateBy(UserContext.getUserId());
        invTransactionMapper.insert(tx);

        // 不更新 biz_order_item.unit_cost：冲销不碰明细快照
    }

    /**
     * 取<b>本单据</b>的原流水 {@code before_quantity}，按商品分组、按流水 id 升序入队。
     *
     * <p>两个限定条件缺一不可：{@code biz_order_id = 本单 id}（否则基准串到别的单上）、
     * {@code biz_type = OUTBOUND}（<b>白名单</b>写法；若本单已被冲销过，库里那条 REVERSE 流水的
     * {@code before_quantity} 是「冲销前库存」，拿它当基准会得到错误的「一致」结论）。
     *
     * <p><b>配对前提</b>：第 i 条明细行 ↔ 该商品第 i 条流水（按 id 升序），
     * 依据是 {@code auditOutboundOrder} 按明细 sort、id 顺序逐行过账。
     * 若审核改成乱序过账，这里会静默错配 —— 症状是 BR-RV-07 随机误报，而不是崩溃。
     */
    private Map<Long, LinkedList<BigDecimal>> loadBeforeQuantitySnapshots(Long orderId) {
        List<InvTransaction> txs = invTransactionMapper.selectList(
                new LambdaQueryWrapper<InvTransaction>()
                        .eq(InvTransaction::getBizOrderId, orderId)
                        .eq(InvTransaction::getBizType, BizTypeEnum.OUTBOUND.getCode())
                        .orderByAsc(InvTransaction::getId));
        Map<Long, LinkedList<BigDecimal>> map = new HashMap<>();
        for (InvTransaction tx : txs) {
            map.computeIfAbsent(tx.getProductId(), k -> new LinkedList<>())
                    .addLast(tx.getBeforeQuantity());
        }
        return map;
    }

    private BigDecimal pollSnapshot(Map<Long, LinkedList<BigDecimal>> snapshots, Long productId) {
        LinkedList<BigDecimal> queue = snapshots.get(productId);
        if (queue == null || queue.isEmpty()) {
            return null;
        }
        return queue.pollFirst();
    }

    // ==================== 过账（M4 的核心） ====================

    /**
     * 单条明细出库过账：条件扣库存 → 抄均价快照 → 写负向流水。
     *
     * <p><b>公式</b>（D58-1，与入库镜像）：
     * <pre>
     *   newQty   = oldQty − q                       // 由 SQL 的 quantity = quantity - q 完成
     *   newTotal = ROUND((oldQty − q) × avgCost, 4) // 由 SQL 重算，出库不改 avgCost
     *   amount   = newTotal − oldTotal              // 负数
     * </pre>
     * 演示主链路：库存 {@code 200 / 19.0000 / 3800.0000}，出库 {@code 185 @26.00} →
     * 库存 {@code 15 / 19.0000 / 285.0000}，流水 {@code quantity=-185}、{@code amount=-3515.0000}，
     * 单据 {@code costAmount=3515.00}、{@code grossProfit=1295.00}。
     *
     * @param order 已抢到 {@code status=2} 的单据（提供 id / 单号）
     * @param item  明细（提供商品、数量、单位快照）
     * @return 本行的成本贡献 {@code q × unitCost}（未 setScale，由调用方汇总后再裁 2 位）
     */
    private BigDecimal postItem(BizOrder order, BizOrderItem item) {
        InvStock stock = invStockMapper.selectForUpdate(item.getProductId());
        if (stock == null) {
            // M2 建档必建库存行，缺失即数据异常 —— 明确报出来，不静默补建
            throw BizException.conflict("商品库存记录缺失，请联系管理员");
        }

        BigDecimal oldQty = nvl(stock.getQuantity());
        BigDecimal avgCost = nvl(stock.getAvgCost());
        BigDecimal oldTotal = nvl(stock.getTotalAmount());
        BigDecimal q = nvl(item.getQuantity());
        int version = stock.getVersion() == null ? 0 : stock.getVersion();

        // 原子条件扣减：库存不够就一行不动。这是全系统唯一的超卖闸门。
        if (invStockMapper.deductStock(item.getProductId(), q, version) == 0) {
            // 行锁在本事务手上，oldQty 就是当前值（锁内无人能改），直接拿来拼文案，
            // 不再多查一次 —— 多查反而可能读到与锁不一致的快照。
            throw BizException.conflict(shortageMessage(item, q, oldQty));
        }

        // 回读权威结果：流水金额从「库里真实的 total_amount 变化」推出，
        // 而不是在 Java 里再算一遍 —— 这样 SUM(amount) == total_amount 是构造性成立，
        // 不依赖「Java 与 SQL 两处公式恰好一致」。
        InvStock after = invStockMapper.selectForUpdate(item.getProductId());
        if (after == null) {
            throw BizException.conflict("库存更新失败，请刷新后重试");
        }
        BigDecimal newQty = nvl(after.getQuantity());
        BigDecimal newTotal = nvl(after.getTotalAmount());

        InvTransaction tx = new InvTransaction();
        tx.setProductId(item.getProductId());
        tx.setBizType(BizTypeEnum.OUTBOUND.getCode());
        tx.setBizOrderId(order.getId());
        tx.setBizOrderNo(order.getOrderNo());
        // 有符号：出库为负（BizTypeEnum.OUTBOUND.quantitySign = -1）
        tx.setQuantity(q.negate());
        tx.setBeforeQuantity(oldQty);
        tx.setAfterQuantity(newQty);
        // 结存单价照抄当前均价：出库不改变加权平均，变动前后的均价是同一个数
        tx.setUnitCost(avgCost);
        // D57：amount 列是 DECIMAL(14,4) 与 total_amount 同精度，这里【不做 setScale(2)】，
        // 一做就会切掉第 3、4 位，"SUM(amount) 恒等于库存总值"当场破功
        tx.setAmount(newTotal.subtract(oldTotal));
        // 操作人 = 审核人（BR-51-6 / D35），不是制单人
        tx.setCreateBy(UserContext.getUserId());
        invTransactionMapper.insert(tx);

        // 成本快照：此后任何路径都不得再改（修改只允许草稿，冲销不碰明细）
        bizOrderItemMapper.updateUnitCost(item.getId(), avgCost);

        return q.multiply(avgCost);
    }

    /**
     * 库存不足的 409 文案 —— <b>前端正片直接展示，不改写、不包装</b>（BR-49-3 / D29）。
     *
     * <p>格式：{@code 商品【A4 复印纸】当前账面库存 15 箱，本次出库 50 箱，缺口 35 箱}。
     * <ul>
     *   <li><b>为什么带商品名</b>：一张单可能有多行，第 3 行才不足时必须让用户知道是哪一行
     *       （openapi {@code #43} 明写「message 必须点名具体商品」）；</li>
     *   <li><b>为什么数字全来自实测值</b>：{@code 当前账面库存} 取锁内读到的 {@code quantity}，
     *       {@code 缺口} = 本次 − 账面，绝不用单据上的数量顶替 —— 用户看到的一定是「此刻」的账；</li>
     *   <li><b>单位取明细行的快照</b>（D57）：商品后来改了单位，历史单据仍按当时的单位说话。</li>
     * </ul>
     * 库存够却更新失败（理论上锁内不可能，见 {@code deductStock} 注释）说明是并发版本冲突，
     * 换一句明确的提示 —— 错误码仍是 409（BR-49-3：库存类冲突只有一种码，文案可以更准）。
     */
    private String shortageMessage(BizOrderItem item, BigDecimal q, BigDecimal currentQty) {
        BigDecimal gap = q.subtract(currentQty);
        if (gap.compareTo(BigDecimal.ZERO) <= 0) {
            return "库存已被其他单据变更，请刷新后重试";
        }
        String unit = StringUtils.hasText(item.getUnit()) ? item.getUnit() : "";
        String name = StringUtils.hasText(item.getProductName()) ? item.getProductName() : "该商品";
        return "商品【" + name + "】当前账面库存 " + amountText(currentQty, unit)
                + "，本次出库 " + amountText(q, unit)
                + "，缺口 " + amountText(gap, unit);
    }

    /** {@code 15.000 + 箱} → {@code 15 箱}；单位为空时不留多余空格。 */
    private String amountText(BigDecimal value, String unit) {
        String number = value.stripTrailingZeros().toPlainString();
        return unit.isEmpty() ? number : number + " " + unit;
    }

    // ==================== 组装 / 校验 ====================

    /** 单据头字段（单号 / 类型 / 状态 / 制单人不在此设置）。 */
    private void fillOrderHead(BizOrder order, OutboundDTO dto) {
        order.setOrderDate(parseDay(dto.getOrderDate(), "单据日期"));

        Long customerId = ParamUtil.parseId(dto.getCustomerId(), "客户");
        BaseCustomer customer = baseCustomerMapper.selectById(customerId);
        if (customer == null) {
            throw BizException.badRequest("所选客户不存在或已被删除");
        }
        order.setPartnerId(customerId);
        order.setRemark(StringUtils.hasText(dto.getRemark()) ? dto.getRemark().trim() : null);
    }

    /** 明细 DTO → 实体：先校验商品存在与精度，再算行金额。 */
    private List<BizOrderItem> buildItems(OutboundDTO dto) {
        List<OutboundItemDTO> rows = dto.getItems();
        if (rows == null || rows.isEmpty()) {
            // @NotEmpty 已在 DTO 拦一次，这里是服务层兜底（Service 可能被别的入口调用）
            throw BizException.badRequest("请至少添加一条明细");
        }
        List<BizOrderItem> items = new ArrayList<>(rows.size());
        int sort = 0;
        for (OutboundItemDTO row : rows) {
            Long productId = ParamUtil.parseId(row.getProductId(), "商品");
            BaseProduct product = baseProductMapper.selectById(productId);
            if (product == null) {
                throw BizException.badRequest("所选商品不存在或已被删除");
            }

            BigDecimal quantity = normalizeQuantity(row.getQuantity());
            BigDecimal unitPrice = normalizePrice(row.getUnitPrice(), "销售单价");

            BizOrderItem item = new BizOrderItem();
            item.setProductId(productId);
            // 名称 / 规格 / 单位三件套一起做快照（D57）：
            // 只快照名称、规格取当前值，历史单据会出现"名字是旧的、规格是新的"的自相矛盾组合
            item.setProductName(product.getProductName());
            item.setSpec(product.getSpec());
            item.setUnit(product.getUnit());
            item.setUnitPrice(unitPrice);
            item.setQuantity(quantity);
            item.setAmount(unitPrice.multiply(quantity).setScale(PRICE_SCALE, RoundingMode.HALF_UP));
            item.setBookQuantity(BigDecimal.ZERO);
            item.setDiffQuantity(BigDecimal.ZERO);
            item.setRemark(StringUtils.hasText(row.getRemark()) ? row.getRemark().trim() : null);
            item.setSort(sort++);
            items.add(item);
        }
        return items;
    }

    private void insertItems(Long orderId, List<BizOrderItem> items) {
        for (BizOrderItem item : items) {
            item.setOrderId(orderId);
            item.setId(null);
            bizOrderItemMapper.insert(item);
        }
    }

    /**
     * 单号生成 + 唯一索引兜底重试。
     *
     * <p>格式 {@code CK + yyyyMMdd + 6 位流水}。前缀不同，与入库单（{@code RK}）的序列
     * <b>互不干扰</b> —— 单号取的是 {@code LIKE 'CK20250615%'} 的最大值，永远不会读到 RK 开头的行。
     *
     * <p>并发下仍可能两个请求取到同一个号，靠 {@code uk_order_no} 抛
     * {@link DuplicateKeyException} 重取重试（最多 3 次）。MySQL 的唯一键冲突是<b>语句级</b>错误，
     * 不会让整个事务失效，因此可以直接在同一事务里重试，不需要 REQUIRES_NEW。
     */
    private void insertWithOrderNo(BizOrder order) {
        for (int attempt = 1; attempt <= NO_RETRY; attempt++) {
            order.setOrderNo(nextOrderNo());
            try {
                bizOrderMapper.insert(order);
                return;
            } catch (DuplicateKeyException e) {
                log.warn("[出库单] 单号冲突，第 {} 次重试：{}", attempt, order.getOrderNo());
            }
        }
        throw BizException.conflict("单据编号生成冲突，请重试");
    }

    private String nextOrderNo() {
        String prefix = NO_PREFIX + LocalDate.now().format(NO_DAY);
        String max = bizOrderMapper.selectMaxOrderNo(prefix);
        int seq = 1;
        if (StringUtils.hasText(max) && max.length() > prefix.length()) {
            String tail = max.substring(prefix.length());
            if (!tail.matches("\\d{1,6}")) {
                throw new BizException(ErrorCode.INTERNAL_ERROR, "单据编号序列异常，请联系管理员");
            }
            seq = Integer.parseInt(tail) + 1;
        }
        if (seq > 999_999) {
            throw BizException.conflict("当日单据数量已达上限（999999），请联系管理员");
        }
        return prefix + String.format("%06d", seq);
    }

    /** 草稿态闸门；非草稿一律 409（语义冲突，不是权限缺失）。 */
    private void assertDraft(BizOrder order, String action) {
        if (!Integer.valueOf(OrderStatusEnum.DRAFT.getCode()).equals(order.getStatus())) {
            throw BizException.conflict("单据当前状态为「" + labelOf(order.getStatus())
                    + "」，只有草稿可以" + action);
        }
    }

    private BizOrder requireOrder(Long id) {
        BizOrder order = bizOrderMapper.selectById(id);
        // 用订单类型兜一道：拿入库单 id 去调出库接口必须是 404，
        // 否则会出现「入库单被当成出库单提交/审核」这种跨类型误操作
        if (order == null || !ORDER_TYPE.equals(order.getOrderType())) {
            throw BizException.notFound("出库单不存在或已被删除");
        }
        return order;
    }

    // ==================== 工具 ====================

    private void fillStatusLabel(OutboundVO vo) {
        vo.setStatusLabel(labelOf(vo.getStatus()));
    }

    /**
     * D58-4：非 ADMIN 看不到成本口径 —— {@code costAmount} / {@code grossProfit} /
     * 明细 {@code unitCost} 全部置 {@code null}（<b>不是 0</b>）。
     *
     * <p>为什么是 null：0 会被渲染成「成本 0 元、毛利 100%」，比看不到更糟；
     * 前端拿到 null 就不渲染该列 / 该单元格，拿到 0 会当真。
     *
     * <p>为什么角色从 {@link UserContext} 取：请求参数可以伪造，
     * 把「谁能看毛利」交到客户端手里等于没做权限（同 D54）。
     *
     * <p>注意这里裁的是 <b>WAREHOUSE 也裁</b>（出库的审核人是仓管，他能审单但不该看毛利）。
     */
    private void maskCost(OutboundVO vo) {
        if (vo == null || isAdmin()) {
            return;
        }
        vo.setCostAmount(null);
        vo.setGrossProfit(null);
        if (vo.getItems() != null) {
            vo.getItems().forEach(item -> item.setUnitCost(null));
        }
    }

    /**
     * 毛利率由后端算好下发（开发约定第 7 条），与利润报表同一口径：
     * {@code grossProfit / payableAmount}，4 位 HALF_UP，取值 0–1。
     *
     * <p>必须在 {@link #maskCost} 之后调用：非 ADMIN 的 grossProfit 已被置 null，
     * 这里自然不下发毛利率（BR-70-4 禁止用 0 代替 null）。
     * 分母 ≤ 0 时按 openapi:2228「除零返回 0」下发 0.0000；
     * 未过账（grossProfit 为 null）仍然是 null，不受除零口径影响。
     */
    private void fillGrossProfitRate(OutboundVO vo) {
        if (vo == null || !isAdmin() || vo.getGrossProfit() == null) {
            return;
        }
        BigDecimal payable = vo.getPayableAmount();
        if (payable == null || payable.compareTo(BigDecimal.ZERO) <= 0) {
            vo.setGrossProfitRate(BigDecimal.ZERO.setScale(4, RoundingMode.UNNECESSARY));
            return;
        }
        vo.setGrossProfitRate(vo.getGrossProfit().divide(payable, 4, RoundingMode.HALF_UP));
    }

    private boolean isAdmin() {
        return ROLE_CODE_ADMIN.equals(UserContext.getRoleCode());
    }

    /** D22：{@code 2} 显示「已完成」而不是「已审核」。 */
    private String labelOf(Integer status) {
        OrderStatusEnum e = OrderStatusEnum.of(status);
        return e == null ? null : e.getUiLabel();
    }

    private BigDecimal sumQuantity(List<BizOrderItem> items) {
        BigDecimal sum = BigDecimal.ZERO;
        for (BizOrderItem item : items) {
            sum = sum.add(nvl(item.getQuantity()));
        }
        return sum.setScale(QTY_SCALE, RoundingMode.HALF_UP);
    }

    private BigDecimal sumAmount(List<BizOrderItem> items) {
        BigDecimal sum = BigDecimal.ZERO;
        for (BizOrderItem item : items) {
            sum = sum.add(nvl(item.getAmount()));
        }
        return sum.setScale(PRICE_SCALE, RoundingMode.HALF_UP);
    }

    /** 数量：> 0，最多 3 位小数（超精度明确 400，不静默四舍五入）。 */
    private BigDecimal normalizeQuantity(BigDecimal quantity) {
        if (quantity == null) {
            throw BizException.badRequest("请填写出库数量");
        }
        if (quantity.compareTo(BigDecimal.ZERO) <= 0) {
            throw BizException.badRequest("出库数量必须大于 0");
        }
        if (quantity.stripTrailingZeros().scale() > QTY_SCALE) {
            throw BizException.badRequest("出库数量最多支持 3 位小数");
        }
        return quantity.setScale(QTY_SCALE, RoundingMode.UNNECESSARY);
    }

    /** 单价：>= 0（D21 允许 0 元赠品），最多 2 位小数。 */
    private BigDecimal normalizePrice(BigDecimal price, String fieldName) {
        if (price == null) {
            throw BizException.badRequest("请填写" + fieldName);
        }
        if (price.compareTo(BigDecimal.ZERO) < 0) {
            throw BizException.badRequest(fieldName + "不能为负数");
        }
        if (price.stripTrailingZeros().scale() > PRICE_SCALE) {
            throw BizException.badRequest(fieldName + "最多支持 2 位小数");
        }
        return price.setScale(PRICE_SCALE, RoundingMode.UNNECESSARY);
    }

    /**
     * 优惠金额：{@code >= 0}、最多 2 位小数。
     *
     * <p><b>D61 后这个 null 分支在 HTTP 入口已不可达</b>（{@code DTO} 上有 {@code @NotNull}，
     * 校验在 Controller 层就拦成 400）。保留兜底只是为了本方法被内部调用时不炸，
     * <b>不要</b>因为它还在就以为「省略字段等于 0」——那是 D61 明确禁掉的旧行为。
     */
    private BigDecimal normalizeDiscount(BigDecimal discount) {
        if (discount == null) {
            return BigDecimal.ZERO.setScale(PRICE_SCALE, RoundingMode.UNNECESSARY);
        }
        return normalizePrice(discount, "优惠金额");
    }

    private void assertDiscountNotExceed(BigDecimal discount, BigDecimal totalAmount) {
        if (discount.compareTo(totalAmount) > 0) {
            throw BizException.badRequest("优惠金额不能大于明细合计 " + totalAmount.toPlainString());
        }
    }

    private LocalDate parseDay(String value, String fieldName) {
        if (!StringUtils.hasText(value)) {
            throw BizException.badRequest("请选择" + fieldName);
        }
        try {
            return LocalDate.parse(value.trim(), DAY);
        } catch (DateTimeParseException e) {
            throw BizException.badRequest(fieldName + "格式应为 yyyy-MM-dd");
        }
    }

    private LocalDate parseOptionalDay(String value, String fieldName) {
        if (!StringUtils.hasText(value)) {
            return null;
        }
        return parseDay(value, fieldName);
    }

    private BigDecimal nvl(BigDecimal value) {
        return value == null ? BigDecimal.ZERO : value;
    }
}
