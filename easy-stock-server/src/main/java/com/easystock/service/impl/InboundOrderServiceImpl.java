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
import com.easystock.domain.dto.InboundDTO;
import com.easystock.domain.dto.InboundItemDTO;
import com.easystock.domain.dto.ReverseDTO;
import com.easystock.domain.entity.BaseProduct;
import com.easystock.domain.entity.BaseSupplier;
import com.easystock.domain.entity.BizOrder;
import com.easystock.domain.entity.BizOrderItem;
import com.easystock.domain.entity.InvStock;
import com.easystock.domain.entity.InvTransaction;
import com.easystock.domain.enums.BizTypeEnum;
import com.easystock.domain.enums.OrderStatusEnum;
import com.easystock.domain.enums.OrderTypeEnum;
import com.easystock.domain.vo.InboundItemVO;
import com.easystock.domain.vo.InboundVO;
import com.easystock.mapper.BaseProductMapper;
import com.easystock.mapper.BaseSupplierMapper;
import com.easystock.mapper.BizOrderItemMapper;
import com.easystock.mapper.BizOrderMapper;
import com.easystock.mapper.InvStockMapper;
import com.easystock.mapper.InvTransactionMapper;
import com.easystock.security.RequirePermission;
import com.easystock.security.UserContext;
import com.easystock.service.InboundOrderService;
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
 * 采购入库单服务实现 —— {@code #29}–{@code #36}（{@code #36 冲销}在 M5 补齐）。
 *
 * <p><b>本类最值钱的东西是 {@link #postItem} 的过账算法与 {@link #reverseItem} 的冲销算法</b>，
 * 其余都是状态机闸门。加权平均写错，整个项目的报表、利润、库存全错，而且错得静默；
 * 冲销写错更狠 —— 它会在「接口返回成功」的前提下抹掉别人的出库影响。
 *
 * <p><b>三条不许破的纪律</b>：
 * <ol>
 *   <li>全程 {@code BigDecimal}，除法必须 {@code setScale(4, HALF_UP)}；
 *       禁止 {@code double} / {@code float} / {@code new BigDecimal(double)}；</li>
 *   <li>{@code inv_stock.total_amount} <b>每次用 {@code newQty × newCost} 重算</b>，不做增量加减；</li>
 *   <li>状态流转用<b>带状态条件的 UPDATE</b>（命中 0 行 → 409），不"先查再改"。</li>
 * </ol>
 *
 * <p><b>并发</b>：过账前 {@code SELECT ... FOR UPDATE} 锁住 {@code inv_stock} 行。
 * 没有这把锁，两张入库单同时审核时会各自读到同一个旧 {@code avg_cost}，
 * 后写的覆盖先写的 —— 数量可能还是对的，均价却错了。
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class InboundOrderServiceImpl implements InboundOrderService {

    /** 入库单类型（{@code biz_order.order_type}）。 */
    private static final String ORDER_TYPE = OrderTypeEnum.INBOUND.getCode();

    /** 入库单的往来对象固定是供应商。 */
    private static final String PARTNER_TYPE = "SUPPLIER";

    /** 单号前缀 RK。 */
    private static final String NO_PREFIX = OrderTypeEnum.INBOUND.getNoPrefix();

    /** 数量 / 金额 / 成本的库内精度。 */
    private static final int QTY_SCALE = 3;

    private static final int PRICE_SCALE = 2;

    private static final int COST_SCALE = 4;

    /**
     * BR-RV-07 一致性阈值系数：{@code TOL = 0.0001 × 回退数量 + 0.01}（架构 §6.4.3）。
     *
     * <p>前者吸收「小数单位（kg / L）下 3 位数量 × 4 位均价」的舍入级联，
     * 后者是固定下限，防止「冲销 0.001 个」时阈值小到 0.0000001、把纯精度现象判成数据异常。
     * <b>阈值内必须放行</b> —— 若也拦，冲销永远执行不了。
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

    private final BaseSupplierMapper baseSupplierMapper;

    private final BaseProductMapper baseProductMapper;

    // ==================== #29 分页列表 ====================

    @Override
    @RequirePermission("inbound:list")
    public PageResult<InboundVO> listInboundOrders(PageQuery pageQuery,
                                                   String statusCsv,
                                                   String supplierId,
                                                   String keyword,
                                                   String startDate,
                                                   String endDate) {
        List<Integer> statuses = ParamUtil.parseCsvInts(statusCsv, "单据状态", 0, 3);
        Long supplierIdValue = StringUtils.hasText(supplierId)
                ? ParamUtil.parseId(supplierId, "供应商 id")
                : null;
        LocalDate start = parseOptionalDay(startDate, "开始日期");
        LocalDate end = parseOptionalDay(endDate, "结束日期");
        if (start != null && end != null && start.isAfter(end)) {
            throw BizException.badRequest("开始日期不能晚于结束日期");
        }

        Page<InboundVO> page = pageQuery.toPage();
        IPage<InboundVO> paged = bizOrderMapper.selectInboundPage(
                page,
                statuses,
                supplierIdValue,
                StringUtils.hasText(keyword) ? keyword.trim() : null,
                start,
                end);

        // items 恒 null（契约：列表为减体积不含明细），statusLabel 由后端下发（D22）
        paged.getRecords().forEach(this::fillStatusLabel);

        PageResult<InboundVO> result = new PageResult<>();
        result.setRecords(paged.getRecords());
        result.setTotal((int) paged.getTotal());
        result.setPageNum((int) paged.getCurrent());
        result.setPageSize((int) paged.getSize());
        result.setPages((int) paged.getPages());
        return result;
    }

    // ==================== #30 详情 ====================

    @Override
    @RequirePermission("inbound:list")
    public InboundVO getInboundOrder(Long id) {
        InboundVO vo = bizOrderMapper.selectInboundVOById(id);
        if (vo == null) {
            throw BizException.notFound("入库单不存在或已被删除");
        }
        fillStatusLabel(vo);
        List<InboundItemVO> items = bizOrderItemMapper.selectItemVOsByOrderId(id);
        vo.setItems(items == null ? Collections.emptyList() : items);
        // 详情不再查一次库，直接用已查出来的明细算 —— 但口径必须与列表一致：
        // 列表是 COUNT(DISTINCT product_id)，所以这里也按 productId 去重，
        // 不能写成 items.size()：同一商品分两行不同单价入库时，size()=2 而种类数是 1，
        // 会正好踩中「详情说 2 种、列表说 1 种」的矛盾。
        vo.setItemCount((int) vo.getItems().stream()
                .map(InboundItemVO::getProductId)
                .filter(Objects::nonNull)
                .distinct()
                .count());
        return vo;
    }

    // ==================== #31 新建 ====================

    @Override
    @Log(module = "采购入库", operation = "新建入库单")
    @RequirePermission("inbound:edit")
    @Transactional(rollbackFor = Exception.class)
    public Long createInboundOrder(InboundDTO dto) {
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

    // ==================== #32 修改（仅草稿） ====================

    @Override
    @Log(module = "采购入库", operation = "修改入库单")
    @RequirePermission("inbound:edit")
    @Transactional(rollbackFor = Exception.class)
    public void updateInboundOrder(Long id, InboundDTO dto) {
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

        // 单号、类型、状态、制单人一律不动：单号是唯一凭证，状态只能走 submit/audit
        bizOrderMapper.updateById(order);

        // 明细整体替换：草稿态明细无外部引用，替换比逐行 diff 简单可靠（副作用是明细 id 会变）
        bizOrderItemMapper.deleteByOrderId(id);
        insertItems(id, items);
    }

    // ==================== #33 删除（仅草稿） ====================

    @Override
    @Log(module = "采购入库", operation = "删除入库单")
    @RequirePermission("inbound:edit")
    @Transactional(rollbackFor = Exception.class)
    public void deleteInboundOrder(Long id) {
        BizOrder order = requireOrder(id);
        assertDraft(order, "删除");
        if (bizOrderMapper.deleteDraft(id) == 0) {
            // 读到草稿与执行删除之间被别人提交了 —— 条件更新兜住这个窗口
            throw BizException.conflict("单据状态已变更，只有草稿可以删除，请刷新后重试");
        }
    }

    // ==================== #34 提交 ====================

    @Override
    @Log(module = "采购入库", operation = "提交入库单")
    @RequirePermission("inbound:submit")
    @Transactional(rollbackFor = Exception.class)
    public void submitInboundOrder(Long id) {
        BizOrder order = requireOrder(id);
        assertDraft(order, "提交");
        if (bizOrderMapper.submit(id) == 0) {
            throw BizException.conflict("单据状态已变更，只有草稿可以提交，请刷新后重试");
        }
    }

    // ==================== #35 审核 / 驳回 ====================

    @Override
    @Log(module = "采购入库", operation = "审核入库单")
    @RequirePermission("inbound:audit")
    @Transactional(rollbackFor = Exception.class)
    public void auditInboundOrder(Long id, AuditDTO dto) {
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

        // 先把状态从 1 抢到 2：命中 0 行说明别人已经审过了，绝不能继续过账
        if (bizOrderMapper.approve(id, currentUserId, dto.getRemark()) == 0) {
            throw BizException.conflict("单据状态已变更，只有待审核的单据可以审核，请刷新后重试");
        }

        List<BizOrderItem> items = bizOrderItemMapper.selectList(
                new LambdaQueryWrapper<BizOrderItem>()
                        .eq(BizOrderItem::getOrderId, id)
                        .orderByAsc(BizOrderItem::getSort)
                        .orderByAsc(BizOrderItem::getId));
        if (items == null || items.isEmpty()) {
            // 正常不可能发生（#31 要求至少 1 条明细），发生即为数据异常
            throw BizException.conflict("单据没有明细，无法过账，请联系管理员");
        }
        for (BizOrderItem item : items) {
            postItem(order, item);
        }
    }

    // ==================== #36 冲销（M5） ====================

    /**
     * 冲销入库单 —— <b>四步顺序固定不可变</b>（架构 §6.4.3 / D30）：
     * <pre>
     *   ① Q_B = 当前 quantity − q
     *   ② BR-RV-03 负库存闸门：Q_B &lt; 0 → 409「冲销将导致库存为负，请先处理相关出库单据」
     *   ③ BR-RV-07 一致性：|Q_A − Q_B| &gt; 0.0001×q + 0.01 → 409「单据数据异常…」
     *   ④ 赋值：quantity = Q_B；avg_cost 逆运算；total_amount = quantity × avg_cost（派生）
     * </pre>
     *
     * <p><b>为什么 ② 必须在 ③ 之前</b>（D30）：两者在「期间有净出库」时<b>同时命中</b>
     * （演示 ⑤′ 就落在这个重叠区）。② 的文案告诉用户「去处理出库单」，③ 的文案说「数据异常，请联系管理员」——
     * 后者会把<b>正常的业务冲突</b>上报成<b>系统故障</b>，处置路径整条是错的。
     * 顺带还有个安全性理由：`Q_B &lt; 0` 时根本走不到 ③ 之后的除法，彻底杜绝负分母。
     *
     * <p><b>为什么取「逆运算还原值」而不是「流水快照值」</b>（D17，数据损坏级）：
     * 演示场景 `入库 100 → 出库 30 → 冲销那张入库单`，按快照赋值会得到库存 0，
     * <b>把出库 30 的影响一并抹掉</b>，而且不报错、看起来是成功的。逆运算路径则得到 −30 → 被 ② 拦下。
     * 因此：快照只用于 ③ 的<b>比对</b>，写入永远用逆运算值。
     *
     * <p><b>事务与幂等</b>：状态 {@code 2 → 3} 的 UPDATE 放在最前面抢，命中 0 行即 409，
     * 所以连点两次冲销不会把库存冲两遍；后续任一步抛异常 → 整单回滚 → 状态自动退回 2、
     * 库存与流水都不留痕（⑤′ 断言「库存仍 13、无 REVERSE 流水、原单仍 status=2」就是靠这个）。
     */
    @Override
    @Log(module = "采购入库", operation = "冲销入库单")
    @RequirePermission("inbound:reverse")
    @Transactional(rollbackFor = Exception.class)
    public void reverseInboundOrder(Long id, ReverseDTO dto) {
        BizOrder order = requireOrder(id);
        if (!Integer.valueOf(OrderStatusEnum.AUDITED.getCode()).equals(order.getStatus())) {
            throw BizException.conflict("单据当前状态为「" + labelOf(order.getStatus())
                    + "」，只有已完成的单据可以冲销");
        }

        // @NotBlank 已在 DTO 拦一次；Service 再兜一道（内部调用不经过 Controller 校验）
        String reason = dto == null ? null : dto.getReason();
        if (!StringUtils.hasText(reason)) {
            throw BizException.badRequest("请填写冲销原因");
        }
        reason = reason.trim();

        // 抢状态 2 → 3。命中 0 行说明别人已经先冲销了（或单据被删），不能继续动库存
        if (bizOrderMapper.reverse(id, reason) == 0) {
            throw BizException.conflict("单据状态已变更，只有已完成的单据可以冲销，请刷新后重试");
        }

        List<BizOrderItem> items = bizOrderItemMapper.selectList(
                new LambdaQueryWrapper<BizOrderItem>()
                        .eq(BizOrderItem::getOrderId, id)
                        .orderByAsc(BizOrderItem::getSort)
                        .orderByAsc(BizOrderItem::getId));
        if (items == null || items.isEmpty()) {
            // 正常不可能发生（#31 要求至少 1 条明细），发生即为数据异常
            throw BizException.conflict("单据没有明细，无法冲销，请联系管理员");
        }

        // ③ 的快照基准：按「商品 → 该单该商品的若干条原流水的 before_quantity（按流水 id 升序）」分组。
        // 用队列逐行取用而不是「按商品查一条」，是为了正确支持「一张单里同一商品出现两行」
        // 这种合法输入 —— 那种单审核时写了两条流水、两个 before_quantity 各不相同，
        // 冲销必须按同样的顺序一一配对，否则 ③ 会拿错基准误报「数据异常」。
        Map<Long, LinkedList<BigDecimal>> snapshots = loadBeforeQuantitySnapshots(id);

        for (BizOrderItem item : items) {
            reverseItem(order, item, snapshots);
        }
        log.info("[入库冲销] 单号 {} 已冲销，原因：{}", order.getOrderNo(), reason);
    }

    /**
     * 单条明细的库存回滚（四步中的 ①②③④）。
     *
     * @param snapshots 商品 → 该单原流水 {@code before_quantity} 队列（元素可能为 {@code null}，
     *                  表示历史数据缺快照 —— 此时跳过 ③，直接走逆运算）
     */
    private void reverseItem(BizOrder order, BizOrderItem item,
                             Map<Long, LinkedList<BigDecimal>> snapshots) {
        InvStock stock = invStockMapper.selectForUpdate(item.getProductId());
        if (stock == null) {
            // M2 建档必建库存行，缺失即数据异常 —— 明确报出来，不静默补建
            throw BizException.conflict("商品库存记录缺失，请联系管理员");
        }

        BigDecimal curQty = nvl(stock.getQuantity());
        BigDecimal curTotal = nvl(stock.getTotalAmount());
        BigDecimal q = nvl(item.getQuantity());
        int version = stock.getVersion() == null ? 0 : stock.getVersion();

        // ① Q_B = 当前 − q（入库冲销是往回退，所以是减）
        BigDecimal qb = curQty.subtract(q);

        // 本方法唯一的容差来源：0.0001 × q + 0.01。
        // ③ 的数量比对和 ④ 的金额差额比对【共用这一个值】——
        // 项目里容差只能有一个出处（architecture-design 曾因「两套阈值」返工过一次）。
        BigDecimal tol = q.multiply(TOL_FACTOR).add(TOL_BASE);

        // ② BR-RV-03 负库存闸门：先于 ③ 判，理由见方法注释（D30）
        if (qb.compareTo(BigDecimal.ZERO) < 0) {
            throw BizException.conflict("冲销将导致库存为负，请先处理相关出库单据");
        }

        // ③ BR-RV-07 一致性（D14）：只比对，不赋值
        BigDecimal qa = pollSnapshot(snapshots, item.getProductId());
        if (qa != null) {
            BigDecimal diff = qa.subtract(qb).abs();
            if (diff.compareTo(tol) > 0) {
                // 差异固定 4 位下发，避免出现「差异 50」与「差异 50.0000」两种形态
                throw BizException.conflict("单据数据异常，冲销已终止，请联系管理员核查（差异 "
                        + diff.setScale(COST_SCALE, RoundingMode.HALF_UP).toPlainString() + "）");
            }
        }

        // ④ 赋值：avg_cost 按逆运算反推，分母是 Q_B（不取 before_quantity 快照，BR-RV-08）
        BigDecimal newCost;
        if (qb.compareTo(BigDecimal.ZERO) > 0) {
            // remainder 理论上 = 「剩余库存 × 剩余均价」≥ 0，为负只有两种可能：
            //   · 4 位截断的产物（-0.0000x）→ 落在舍入界内，夹 0；
            //   · 实质数据不一致 → 超出舍入界，必须按 D14 终止。
            // 「理论上 ≥ 0」只是推理，不能当成免检证书 —— 下面这个比较就是在检查它。
            BigDecimal remainder = curTotal.subtract(q.multiply(nvl(item.getUnitPrice())));

            // 余值为负且超出舍入界 → 实质数据异常，禁止静默夹 0（D14 原文）。
            // tol 复用 ③ 算好的那一个，不引入第二套容差。
            if (remainder.compareTo(tol.negate()) < 0) {
                throw BizException.conflict("单据数据异常，冲销已终止，请联系管理员核查（差异 "
                        + remainder.abs().setScale(COST_SCALE, RoundingMode.HALF_UP).toPlainString() + "）");
            }
            // max(ZERO) 放在除法之前：避免先除出一个无意义的负数中间值再夹。
            // 与「先除后夹」数值等价，但读代码的人不会以为负数是被允许的中间态。
            newCost = remainder.max(BigDecimal.ZERO).divide(qb, COST_SCALE, RoundingMode.HALF_UP);
        } else {
            // 分母 ≤ 0 → 置 0：冲销「首笔入库」必走这里（库存回到空）
            newCost = BigDecimal.ZERO.setScale(COST_SCALE, RoundingMode.UNNECESSARY);
        }
        // total_amount 是派生值而非金额快照，让 quantity × avg_cost == total_amount 严格成立
        BigDecimal newTotal = qb.multiply(newCost).setScale(COST_SCALE, RoundingMode.HALF_UP);

        if (invStockMapper.reverseStockInbound(item.getProductId(), qb, newCost, newTotal, version, q) == 0) {
            // 锁内理论上必能更新（Q_B ≥ 0 已判过）；0 行说明版本被别的线程动过，别静默过
            throw BizException.conflict("库存更新失败，请刷新后重试");
        }

        InvTransaction tx = new InvTransaction();
        tx.setProductId(item.getProductId());
        tx.setBizType(BizTypeEnum.REVERSE.getCode());
        // 冲销流水仍指向原单据，保持溯源链完整（R3）
        tx.setBizOrderId(order.getId());
        tx.setBizOrderNo(order.getOrderNo());
        // 有符号：入库冲销为负（与原 INBOUND 的正数相反，D37）
        tx.setQuantity(q.negate());
        tx.setBeforeQuantity(curQty);
        tx.setAfterQuantity(qb);
        // 结存单价记「变动后的均价」，与入库过账同口径：流水页要能读出均价从 9.3333 变回 7.9999
        tx.setUnitCost(newCost);
        // D57：amount 取写库前后 total_amount 的差值（4 位精度，禁止裁到 2 位），
        // 与入库/出库同一手法，保证 SUM(amount) == total_amount 是构造性成立
        tx.setAmount(newTotal.subtract(curTotal));
        // 操作人 = 冲销人（D35），不是制单人、也不是原审核人
        tx.setCreateBy(UserContext.getUserId());
        invTransactionMapper.insert(tx);

        // 刻意不更新 biz_order_item.unit_cost：冲销不碰明细快照（那是审核那一刻的历史事实）
    }

    /**
     * 取<b>本单据</b>的原流水 {@code before_quantity}，按商品分组、按流水 id 升序入队。
     *
     * <p><b>两个限定条件缺一不可</b>：
     * <ol>
     *   <li>{@code biz_order_id = 本单 id} —— 不限定就会把别的单据的流水也排进队列，
     *       基准直接串到别的单上；</li>
     *   <li>{@code biz_type = INBOUND}（<b>白名单</b>，不是排除 REVERSE）——
     *       本单若已被冲销过，库里会多出一条 REVERSE 流水，它的 {@code before_quantity}
     *       是「冲销前的库存」，拿它当基准会得到一个错误的「一致」结论。
     *       白名单写法同时挡住了将来新增的任何 biz_type。</li>
     * </ol>
     *
     * <p><b>配对前提（改审核逻辑前必读）</b>：第 i 条明细行 ↔ 该商品第 i 条流水（按 id 升序）。
     * 这个对应关系成立，是因为 {@code auditInboundOrder} 就是<b>按明细的 sort、id 顺序逐行写流水</b>的。
     * 若将来有人把审核改成乱序过账、或批量插入打乱了写入顺序，这里会<b>静默错配</b>
     * —— 表现是 BR-RV-07 随机误报「数据异常」，而不是明显的崩溃。
     */
    private Map<Long, LinkedList<BigDecimal>> loadBeforeQuantitySnapshots(Long orderId) {
        List<InvTransaction> txs = invTransactionMapper.selectList(
                new LambdaQueryWrapper<InvTransaction>()
                        .eq(InvTransaction::getBizOrderId, orderId)
                        .eq(InvTransaction::getBizType, BizTypeEnum.INBOUND.getCode())
                        .orderByAsc(InvTransaction::getId));
        Map<Long, LinkedList<BigDecimal>> map = new HashMap<>();
        for (InvTransaction tx : txs) {
            map.computeIfAbsent(tx.getProductId(), k -> new LinkedList<>())
                    .addLast(tx.getBeforeQuantity());
        }
        return map;
    }

    /** 取一个快照值；队列空或值是 {@code null} 都返回 {@code null} → 跳过 BR-RV-07（历史数据兜底）。 */
    private BigDecimal pollSnapshot(Map<Long, LinkedList<BigDecimal>> snapshots, Long productId) {
        LinkedList<BigDecimal> queue = snapshots.get(productId);
        if (queue == null || queue.isEmpty()) {
            return null;
        }
        return queue.pollFirst();
    }

    // ==================== 过账（M3 的核心） ====================

    /**
     * 单条明细过账：加库存 → 重算移动加权平均 → 写流水 → 回写 {@code unit_cost} 快照。
     *
     * <p><b>公式</b>（BR-IN-04）：
     * <pre>
     *   newQty   = oldQty + q
     *   newCost  = (oldQty × oldCost + q × unitPrice) / newQty   → setScale(4, HALF_UP)
     *   newTotal = newQty × newCost                              → setScale(4, HALF_UP)
     * </pre>
     * 演示主链路：{@code 100@18.00} → 18.0000；再 {@code 100@20.00} →
     * {@code (100×18 + 100×20)/200 = 19.0000}，{@code total=3800.0000}。
     *
     * <p><b>为什么 {@code total_amount} 必须重算</b>：增量扣减会在 4 位精度上累积舍入误差，
     * 最终出现「{@code quantity × avg_cost ≠ total_amount}」的不一致；重算永远自洽（D15）。
     *
     * @param order 已抢到 {@code status=2} 的单据（提供 id / 单号）
     * @param item  明细（提供商品、数量、入库单价）
     */
    private void postItem(BizOrder order, BizOrderItem item) {
        InvStock stock = invStockMapper.selectForUpdate(item.getProductId());
        if (stock == null) {
            // M2 建档必建库存行，缺失即数据异常 —— 明确报出来，不静默补建
            throw BizException.conflict("商品库存记录缺失，请联系管理员");
        }

        BigDecimal oldQty = nvl(stock.getQuantity());
        BigDecimal oldCost = nvl(stock.getAvgCost());
        BigDecimal oldTotal = nvl(stock.getTotalAmount());
        BigDecimal q = nvl(item.getQuantity());
        BigDecimal unitPrice = nvl(item.getUnitPrice());

        BigDecimal newQty = oldQty.add(q);
        BigDecimal newCost;
        if (newQty.compareTo(BigDecimal.ZERO) == 0) {
            // 防御性分支：入库只会让数量变大，理论上不会归零；真到 0 就不做除法（除零必炸）
            newCost = oldCost;
        } else {
            newCost = oldQty.multiply(oldCost)
                    .add(q.multiply(unitPrice))
                    .divide(newQty, COST_SCALE, RoundingMode.HALF_UP);
        }
        BigDecimal newTotal = newQty.multiply(newCost).setScale(COST_SCALE, RoundingMode.HALF_UP);

        if (invStockMapper.updateStockAfterInbound(item.getProductId(), newQty, newCost, newTotal) == 0) {
            // 行是刚 FOR UPDATE 锁到的，理论上必能更新；0 行说明有更奇怪的事，别静默过
            throw BizException.conflict("库存更新失败，请刷新后重试");
        }

        InvTransaction tx = new InvTransaction();
        tx.setProductId(item.getProductId());
        tx.setBizType(BizTypeEnum.INBOUND.getCode());
        tx.setBizOrderId(order.getId());
        tx.setBizOrderNo(order.getOrderNo());
        tx.setQuantity(q);
        tx.setBeforeQuantity(oldQty);
        tx.setAfterQuantity(newQty);
        // 结存单价记「变动后的均价」，不是入库单价：
        // 让流水页能看出「均价从 18 变成 19」，这是本项目最核心的演示点
        tx.setUnitCost(newCost);
        // 金额记「库存总值的本次增量」，保证 SUM(amount) 严格等于库存总值。
        // D57：amount 列是 DECIMAL(14,4)，与 total_amount 同精度，
        // 因此这里【不做 setScale(2)】—— 一做就会切掉第 3、4 位，
        // 在均价除不尽时（如 43/7=6.1429）"SUM 恒等"就不成立了。
        tx.setAmount(newTotal.subtract(oldTotal));
        // 操作人 = 审核人（BR-51-6 / D35），不是制单人
        tx.setCreateBy(UserContext.getUserId());
        invTransactionMapper.insert(tx);

        // 成本快照：此后任何路径都不得再改（修改只允许草稿，冲销不碰明细）
        bizOrderItemMapper.updateUnitCost(item.getId(), newCost);
    }

    // ==================== 组装 / 校验 ====================

    /** 单据头字段（单号 / 类型 / 状态 / 制单人不在此设置）。 */
    private void fillOrderHead(BizOrder order, InboundDTO dto) {
        order.setOrderDate(parseDay(dto.getOrderDate(), "单据日期"));

        Long supplierId = ParamUtil.parseId(dto.getSupplierId(), "供应商");
        BaseSupplier supplier = baseSupplierMapper.selectById(supplierId);
        if (supplier == null) {
            throw BizException.badRequest("所选供应商不存在或已被删除");
        }
        order.setPartnerId(supplierId);
        order.setRemark(StringUtils.hasText(dto.getRemark()) ? dto.getRemark().trim() : null);
    }

    /** 明细 DTO → 实体：先校验商品存在与精度，再算行金额。 */
    private List<BizOrderItem> buildItems(InboundDTO dto) {
        List<InboundItemDTO> rows = dto.getItems();
        if (rows == null || rows.isEmpty()) {
            // @NotEmpty 已在 DTO 拦一次，这里是服务层兜底（Service 可能被别的入口调用）
            throw BizException.badRequest("请至少添加一条明细");
        }
        List<BizOrderItem> items = new ArrayList<>(rows.size());
        int sort = 0;
        for (InboundItemDTO row : rows) {
            Long productId = ParamUtil.parseId(row.getProductId(), "商品");
            BaseProduct product = baseProductMapper.selectById(productId);
            if (product == null) {
                throw BizException.badRequest("所选商品不存在或已被删除");
            }

            BigDecimal quantity = normalizeQuantity(row.getQuantity());
            BigDecimal unitPrice = normalizePrice(row.getUnitPrice(), "入库单价");

            BizOrderItem item = new BizOrderItem();
            item.setProductId(productId);
            // 名称 / 规格 / 单位三个字段一起做快照（D57）：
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
     * <p>格式 {@code RK + yyyyMMdd + 6 位流水}。取当天最大单号后 6 位 +1；
     * 并发下仍可能两个请求取到同一个号，靠 {@code uk_order_no} 抛
     * {@link DuplicateKeyException}，重取重试（最多 3 次）。
     *
     * <p>MySQL 的唯一键冲突是<b>语句级</b>错误，不会让整个事务失效，
     * 因此可以直接在同一事务里重试，不需要 REQUIRES_NEW。
     */
    private void insertWithOrderNo(BizOrder order) {
        for (int attempt = 1; attempt <= NO_RETRY; attempt++) {
            order.setOrderNo(nextOrderNo());
            try {
                bizOrderMapper.insert(order);
                return;
            } catch (DuplicateKeyException e) {
                log.warn("[入库单] 单号冲突，第 {} 次重试：{}", attempt, order.getOrderNo());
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

    /**
     * 取单据并校验它<b>确实是入库单</b>。
     *
     * <p>只查 id 不查类型会留一条真实的越界路径：{@code PUT /api/inbound-orders/{出库单id}}
     * 会把出库单当成入库单改掉（改完 {@code order_type} 仍是 OUTBOUND，但明细被整体替换、
     * 金额被重算成入库口径），而且全程不报错。用订单类型兜一道，返回 404 ——
     * 「这张单不该出现在这个入口」，比 409 更准确（与 M4 出库的 {@code requireOrder} 对称）。
     */
    private BizOrder requireOrder(Long id) {
        BizOrder order = bizOrderMapper.selectById(id);
        if (order == null || !ORDER_TYPE.equals(order.getOrderType())) {
            throw BizException.notFound("入库单不存在或已被删除");
        }
        return order;
    }

    // ==================== 工具 ====================

    private void fillStatusLabel(InboundVO vo) {
        vo.setStatusLabel(labelOf(vo.getStatus()));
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
            throw BizException.badRequest("请填写入库数量");
        }
        if (quantity.compareTo(BigDecimal.ZERO) <= 0) {
            throw BizException.badRequest("入库数量必须大于 0");
        }
        if (quantity.stripTrailingZeros().scale() > QTY_SCALE) {
            throw BizException.badRequest("入库数量最多支持 3 位小数");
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
