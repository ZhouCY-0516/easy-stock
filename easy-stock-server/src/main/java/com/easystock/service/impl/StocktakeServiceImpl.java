package com.easystock.service.impl;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.core.metadata.IPage;
import com.easystock.aspect.Log;
import com.easystock.common.BizException;
import com.easystock.common.PageQuery;
import com.easystock.common.PageResult;
import com.easystock.common.ParamUtil;
import com.easystock.domain.dto.AuditDTO;
import com.easystock.domain.dto.StocktakeCreateDTO;
import com.easystock.domain.dto.StocktakeSaveDTO;
import com.easystock.domain.dto.StocktakeSaveItemDTO;
import com.easystock.domain.entity.BaseCategory;
import com.easystock.domain.entity.BaseProduct;
import com.easystock.domain.entity.BizOrder;
import com.easystock.domain.entity.BizOrderItem;
import com.easystock.domain.entity.InvStock;
import com.easystock.domain.entity.InvTransaction;
import com.easystock.domain.enums.BizTypeEnum;
import com.easystock.domain.enums.OrderStatusEnum;
import com.easystock.domain.enums.OrderTypeEnum;
import com.easystock.domain.vo.StocktakeItemVO;
import com.easystock.domain.vo.StocktakeVO;
import com.easystock.mapper.BaseCategoryMapper;
import com.easystock.mapper.BaseProductMapper;
import com.easystock.mapper.BizOrderItemMapper;
import com.easystock.mapper.BizOrderMapper;
import com.easystock.mapper.InvStockMapper;
import com.easystock.mapper.InvTransactionMapper;
import com.easystock.security.RequirePermission;
import com.easystock.security.UserContext;
import com.easystock.service.StocktakeService;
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
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * 盘点单服务实现（{@code #45}–{@code #51}）。
 *
 * <p><b>D13 是本类的核心</b>：盘盈 / 盘亏只改 {@code quantity}，{@code avg_cost}
 * 一列原样保留，{@code total_amount = 新数量 × 原均价} 派生（4 位 HALF_UP）。
 * 分子分母同比例放大 / 缩小，均价不变——盘盈是「账面找回」，不是一次新的采购。
 *
 * <p><b>过账顺序</b>：先用带 {@code status = 1} 的 UPDATE 抢状态（幂等闸门），
 * 再逐行加行锁调整库存并写流水，任何一步失败整单回滚。库存调整用
 * 「Java 算好三值 + SQL 常量赋值」，不在 SQL 里引用列名做加减（D59-1）。
 *
 * <p><b>为什么走增量而不是「最终绝对值 = 实盘数」</b>：detail-design §1.4 节点④ 描述了
 * 绝对校准，但若建单到审核之间夹了别的出库，绝对赋值会把那笔出库的影响抹掉且不报错——
 * 与 M5 D17 拒绝「取快照赋值」是同一个理由。这里用 {@code 当前 + diff} 的增量式，
 * 并在盘亏方向加 {@code quantity >= loss} 的库层闸门，既对齐演示数字，也不吞掉别人的变动。
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class StocktakeServiceImpl implements StocktakeService {

    private static final String ORDER_TYPE = OrderTypeEnum.STOCKTAKE.getCode();

    private static final String PARTNER_TYPE = "NONE";

    private static final String NO_PREFIX = OrderTypeEnum.STOCKTAKE.getNoPrefix();

    private static final int QTY_SCALE = 3;

    private static final int PRICE_SCALE = 2;

    private static final int COST_SCALE = 4;

    private static final int NO_RETRY = 3;

    private static final DateTimeFormatter DAY = DateTimeFormatter.ofPattern("yyyy-MM-dd");

    private static final DateTimeFormatter NO_DAY = DateTimeFormatter.ofPattern("yyyyMMdd");

    private final BizOrderMapper bizOrderMapper;
    private final BizOrderItemMapper bizOrderItemMapper;
    private final InvStockMapper invStockMapper;
    private final InvTransactionMapper invTransactionMapper;
    private final BaseProductMapper baseProductMapper;
    private final BaseCategoryMapper baseCategoryMapper;

    // ==================== #45 列表 ====================

    @Override
    @RequirePermission("stocktake:list")
    public PageResult<StocktakeVO> listStocktakes(PageQuery pageQuery, String statusCsv,
                                                  String keyword, String startDate, String endDate) {
        List<Integer> statuses = ParamUtil.parseCsvInts(statusCsv, "单据状态", 0, 3);
        LocalDate start = parseOptionalDay(startDate, "开始日期");
        LocalDate end = parseOptionalDay(endDate, "结束日期");
        if (start != null && end != null && start.isAfter(end)) {
            throw BizException.badRequest("开始日期不能晚于结束日期");
        }
        IPage<StocktakeVO> page = bizOrderMapper.selectStocktakePage(
                pageQuery.toPage(), statuses,
                StringUtils.hasText(keyword) ? keyword.trim() : null, start, end);
        page.getRecords().forEach(vo -> vo.setStatusLabel(labelOf(vo.getStatus())));
        // items 恒 null（契约：列表减体积），不能兜底成 []
        return PageResult.of(page);
    }

    // ==================== #47 详情 ====================

    @Override
    @RequirePermission("stocktake:list")
    public StocktakeVO getStocktake(Long id) {
        StocktakeVO vo = bizOrderMapper.selectStocktakeVOById(id);
        if (vo == null) {
            throw BizException.notFound("盘点单不存在或已被删除");
        }
        vo.setStatusLabel(labelOf(vo.getStatus()));
        List<StocktakeItemVO> items = bizOrderItemMapper.selectStocktakeItemVOsByOrderId(id);
        vo.setItems(items == null ? Collections.emptyList() : items);
        return vo;
    }

    // ==================== #46 新建 ====================

    @Override
    @Log(module = "库存盘点", operation = "新建盘点单")
    @RequirePermission("stocktake:edit")
    @Transactional(rollbackFor = Exception.class)
    public Long createStocktake(StocktakeCreateDTO dto) {
        Long categoryId = null;
        if (StringUtils.hasText(dto.getCategoryId())) {
            categoryId = ParamUtil.parseId(dto.getCategoryId(), "分类 id");
            BaseCategory category = baseCategoryMapper.selectById(categoryId);
            if (category == null || !Integer.valueOf(1).equals(category.getStatus())) {
                throw BizException.badRequest("分类不存在或已停用");
            }
        }

        LambdaQueryWrapper<BaseProduct> productQuery = new LambdaQueryWrapper<BaseProduct>()
                .eq(BaseProduct::getStatus, 1);
        if (categoryId != null) {
            productQuery.eq(BaseProduct::getCategoryId, categoryId);
        }
        productQuery.orderByAsc(BaseProduct::getId);
        List<BaseProduct> products = baseProductMapper.selectList(productQuery);
        if (products == null || products.isEmpty()) {
            throw BizException.conflict("没有可盘点的商品");
        }

        List<BizOrderItem> items = new ArrayList<>();
        for (int i = 0; i < products.size(); i++) {
            BaseProduct product = products.get(i);
            InvStock stock = invStockMapper.selectOne(new LambdaQueryWrapper<InvStock>()
                    .eq(InvStock::getProductId, product.getId()));
            BigDecimal book = stock == null || stock.getQuantity() == null
                    ? BigDecimal.ZERO.setScale(QTY_SCALE, RoundingMode.UNNECESSARY)
                    : stock.getQuantity().setScale(QTY_SCALE, RoundingMode.HALF_UP);
            BigDecimal price = nvl(product.getPurchasePrice()).setScale(PRICE_SCALE, RoundingMode.HALF_UP);
            // 盘点金额走「差异额」口径：diff × 当前均价（D13 / openapi StocktakeVO.totalAmount）。
            // unit_price 只是参考进货价，不参与差异额——它 18.00 而均价 19.0000，
            // 用错会算出 -36 而不是契约要求的 -38。
            BigDecimal currentAvg = stock == null
                    ? BigDecimal.ZERO.setScale(COST_SCALE, RoundingMode.UNNECESSARY)
                    : nvl(stock.getAvgCost()).setScale(COST_SCALE, RoundingMode.HALF_UP);

            BizOrderItem item = new BizOrderItem();
            // 明细三件套一律取商品快照，不存"当前值"的引用（D57）
            item.setProductId(product.getId());
            item.setProductName(product.getProductName());
            item.setSpec(product.getSpec());
            item.setUnit(product.getUnit());
            item.setUnitPrice(price);
            item.setBookQuantity(book);
            // 建单时实盘数默认等于账面数，差异 0；用户保存时才改成真实盘点值
            item.setQuantity(book);
            item.setDiffQuantity(BigDecimal.ZERO.setScale(QTY_SCALE, RoundingMode.UNNECESSARY));
            // 建单时差异 0 → 差异额 0.00，不是「实盘数 × 参考进货价」
            item.setAmount(differenceAmount(item.getDiffQuantity(), currentAvg));
            item.setSort(i + 1);
            items.add(item);
        }

        BizOrder order = new BizOrder();
        order.setOrderType(ORDER_TYPE);
        order.setPartnerType(PARTNER_TYPE);
        order.setPartnerId(0L);
        order.setCategoryId(categoryId);
        // D48：盘点单不传 orderDate，由后端取系统当天
        order.setOrderDate(LocalDate.now());
        order.setTotalQuantity(sum(items, BizOrderItem::getQuantity, QTY_SCALE));
        // 差异总额 = Σ(各明细差异额)，建单时全为 0.00
        order.setTotalAmount(sum(items, BizOrderItem::getAmount, PRICE_SCALE));
        order.setDiscountAmount(BigDecimal.ZERO.setScale(PRICE_SCALE, RoundingMode.UNNECESSARY));
        order.setPayableAmount(BigDecimal.ZERO.setScale(PRICE_SCALE, RoundingMode.UNNECESSARY));
        order.setStatus(OrderStatusEnum.DRAFT.getCode());
        order.setCreateBy(UserContext.getUserId());
        order.setRemark(dto.getRemark());

        insertWithOrderNo(order);
        for (BizOrderItem item : items) {
            item.setOrderId(order.getId());
            item.setId(null);
            bizOrderItemMapper.insert(item);
        }
        return order.getId();
    }

    // ==================== #48 保存实盘数 ====================

    @Override
    @Log(module = "库存盘点", operation = "保存盘点实盘数")
    @RequirePermission("stocktake:edit")
    @Transactional(rollbackFor = Exception.class)
    public void saveStocktakeResult(Long id, StocktakeSaveDTO dto) {
        BizOrder order = requireOrder(id);
        assertDraft(order, "保存");

        Map<Long, StocktakeSaveItemDTO> incoming = new HashMap<>();
        Set<Long> seen = new HashSet<>();
        for (StocktakeSaveItemDTO row : dto.getItems()) {
            Long rowId = ParamUtil.parseId(row.getId(), "明细行 id");
            if (!seen.add(rowId)) {
                throw BizException.badRequest("盘点明细行重复");
            }
            BigDecimal qty = normalizeActualQuantity(row.getQuantity());
            row.setQuantity(qty);
            incoming.put(rowId, row);
        }

        List<BizOrderItem> items = bizOrderItemMapper.selectList(new LambdaQueryWrapper<BizOrderItem>()
                .eq(BizOrderItem::getOrderId, id)
                .orderByAsc(BizOrderItem::getSort)
                .orderByAsc(BizOrderItem::getId));
        if (items == null || items.isEmpty()) {
            throw BizException.conflict("盘点单没有明细，无法保存，请联系管理员");
        }
        for (Long rowId : incoming.keySet()) {
            boolean belongs = items.stream().anyMatch(item -> rowId.equals(item.getId()));
            if (!belongs) {
                throw BizException.badRequest("盘点明细不属于该单据");
            }
        }

        for (BizOrderItem item : items) {
            StocktakeSaveItemDTO row = incoming.get(item.getId());
            if (row == null) {
                continue;
            }
            BigDecimal diff = row.getQuantity().subtract(nvl(item.getBookQuantity()))
                    .setScale(QTY_SCALE, RoundingMode.HALF_UP);
            // 保存阶段也用「当前均价」算差异额（不是参考进货价）。
            // 过账时会再按过账那一刻的均价重算一次并回写，保证单据头 = 明细 = 流水。
            InvStock stock = invStockMapper.selectOne(new LambdaQueryWrapper<InvStock>()
                    .eq(InvStock::getProductId, item.getProductId()));
            if (stock == null) {
                throw BizException.conflict("商品【" + item.getProductName() + "】库存记录缺失，请联系管理员");
            }
            BigDecimal avg = nvl(stock.getAvgCost()).setScale(COST_SCALE, RoundingMode.HALF_UP);
            BigDecimal amount = differenceAmount(diff, avg);

            BizOrderItem patch = new BizOrderItem();
            patch.setId(item.getId());
            patch.setQuantity(row.getQuantity());
            patch.setDiffQuantity(diff);
            patch.setAmount(amount);
            patch.setRemark(row.getRemark());
            bizOrderItemMapper.updateById(patch);
            item.setQuantity(row.getQuantity());
            item.setDiffQuantity(diff);
            item.setAmount(amount);
        }

        order.setTotalQuantity(sum(items, BizOrderItem::getQuantity, QTY_SCALE));
        order.setTotalAmount(sum(items, BizOrderItem::getAmount, PRICE_SCALE));
        bizOrderMapper.updateById(order);
    }

    // ==================== #49 删除（仅草稿） ====================

    @Override
    @Log(module = "库存盘点", operation = "删除盘点单")
    @RequirePermission("stocktake:edit")
    @Transactional(rollbackFor = Exception.class)
    public void deleteStocktake(Long id) {
        BizOrder order = requireOrder(id);
        assertDraft(order, "删除");
        if (bizOrderMapper.deleteDraft(id) == 0) {
            throw BizException.conflict("单据状态已变更，只有草稿可以删除，请刷新后重试");
        }
    }

    // ==================== #50 提交 ====================

    @Override
    @Log(module = "库存盘点", operation = "提交盘点单")
    @RequirePermission("stocktake:edit")
    @Transactional(rollbackFor = Exception.class)
    public void submitStocktake(Long id) {
        BizOrder order = requireOrder(id);
        assertDraft(order, "提交");
        List<BizOrderItem> items = bizOrderItemMapper.selectList(new LambdaQueryWrapper<BizOrderItem>()
                .eq(BizOrderItem::getOrderId, id));
        if (items == null || items.isEmpty()) {
            throw BizException.conflict("盘点单没有明细，无法提交，请联系管理员");
        }
        for (BizOrderItem item : items) {
            // 这里必须判原始值：nvl() 会把 null 变成 0，用它判空等于永远放行
            if (item.getQuantity() == null) {
                throw BizException.conflict("请先填写所有商品的实盘数");
            }
        }
        if (bizOrderMapper.submit(id) == 0) {
            throw BizException.conflict("单据状态已变更，只有草稿可以提交，请刷新后重试");
        }
    }

    // ==================== #51 审核 / 驳回（过账） ====================

    @Override
    @Log(module = "库存盘点", operation = "审核盘点单")
    @RequirePermission("stocktake:audit")
    @Transactional(rollbackFor = Exception.class)
    public void auditStocktake(Long id, AuditDTO dto) {
        BizOrder order = requireOrder(id);
        if (!Integer.valueOf(OrderStatusEnum.PENDING.getCode()).equals(order.getStatus())) {
            throw BizException.conflict("单据当前状态为「" + labelOf(order.getStatus())
                    + "」，只有待审核的单据可以审核");
        }

        Long currentUserId = UserContext.getUserId();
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

        // 幂等闸门：先抢 1 → 2，两个管理员同时点审核只有一个能过账
        if (bizOrderMapper.approve(id, currentUserId, dto.getRemark()) == 0) {
            throw BizException.conflict("单据状态已变更，只有待审核的单据可以审核，请刷新后重试");
        }

        List<BizOrderItem> items = bizOrderItemMapper.selectList(new LambdaQueryWrapper<BizOrderItem>()
                .eq(BizOrderItem::getOrderId, id)
                .orderByAsc(BizOrderItem::getSort)
                .orderByAsc(BizOrderItem::getId));
        if (items == null || items.isEmpty()) {
            throw BizException.conflict("盘点单没有明细，无法过账，请联系管理员");
        }
        for (BizOrderItem item : items) {
            BigDecimal diff = nvl(item.getDiffQuantity());
            if (diff.compareTo(BigDecimal.ZERO) == 0) {
                // 无差异行：不写流水、不动库存、不推 version（detail-design §1.4 节点⑥）
                continue;
            }
            applyDifference(order, item, diff, currentUserId);
        }

        // 回写盘点单差异总额：必须与逐行差异额、逐笔流水金额同源。
        // 用【新建的 patch 实体】而不是上面那个 order——order 是审核前读出来的 status=1，
        // 直接 updateById 会把 approve() 刚抢到的 status=2 覆盖回待审核（并发闸门失效）。
        BizOrder headPatch = new BizOrder();
        headPatch.setId(id);
        headPatch.setTotalAmount(sum(items, BizOrderItem::getAmount, PRICE_SCALE));
        bizOrderMapper.updateById(headPatch);
    }

    /**
     * 单行差异过账：D13 均价原样保留，总值按「新数量 × 原均价」派生。
     *
     * <p>盘亏的超卖闸门给两层：Service 锁内先判（给人话文案），SQL 再带
     * {@code quantity >= loss}（万一有人去掉锁也不会写进负数库存）。
     */
    private void applyDifference(BizOrder order, BizOrderItem item, BigDecimal diff, Long operatorId) {
        Long productId = item.getProductId();
        String productName = item.getProductName();
        InvStock stock = invStockMapper.selectForUpdate(productId);
        if (stock == null) {
            throw BizException.conflict("商品【" + productName + "】库存记录缺失，请联系管理员");
        }
        BigDecimal beforeQty = nvl(stock.getQuantity());
        BigDecimal beforeTotal = nvl(stock.getTotalAmount());
        BigDecimal loss = diff.abs();
        String shortage = "商品【" + productName + "】账面数量已变化，实盘数小于当前库存，请重新盘点";
        if (diff.compareTo(BigDecimal.ZERO) < 0 && beforeQty.compareTo(loss) < 0) {
            throw BizException.conflict(shortage);
        }

        BigDecimal afterQty = beforeQty.add(diff).setScale(QTY_SCALE, RoundingMode.HALF_UP);
        if (afterQty.compareTo(BigDecimal.ZERO) < 0) {
            throw BizException.conflict(shortage);
        }
        // D13：均价只做精度归一化，绝不重算
        BigDecimal avg = nvl(stock.getAvgCost()).setScale(COST_SCALE, RoundingMode.HALF_UP);
        BigDecimal afterTotal = afterQty.multiply(avg).setScale(COST_SCALE, RoundingMode.HALF_UP);

        int rows = diff.compareTo(BigDecimal.ZERO) > 0
                ? invStockMapper.applyStocktakeProfit(productId, afterQty, avg, afterTotal, stock.getVersion())
                : invStockMapper.applyStocktakeLoss(productId, afterQty, avg, afterTotal, stock.getVersion(), loss);
        if (rows == 0) {
            throw BizException.conflict(shortage);
        }

        InvTransaction tx = new InvTransaction();
        tx.setProductId(productId);
        tx.setBizType(diff.compareTo(BigDecimal.ZERO) > 0
                ? BizTypeEnum.STOCKTAKE_PROFIT.getCode()
                : BizTypeEnum.STOCKTAKE_LOSS.getCode());
        tx.setBizOrderId(order.getId());
        tx.setBizOrderNo(order.getOrderNo());
        tx.setQuantity(diff);
        tx.setBeforeQuantity(beforeQty);
        tx.setAfterQuantity(afterQty);
        tx.setUnitCost(avg);
        // D59-2：流水金额取写库前后总值差值，SUM(amount) == total_amount 构造性成立
        tx.setAmount(afterTotal.subtract(beforeTotal));
        tx.setCreateBy(operatorId);
        invTransactionMapper.insert(tx);

        // 过账瞬间按同一 avg 重算明细差异额并落均价快照：
        // 单据头 total_amount = Σ(明细 amount) = Σ(流水 amount)，三处不再各算各的。
        BigDecimal differenceAmount = differenceAmount(diff, avg);
        item.setAmount(differenceAmount);
        bizOrderItemMapper.updateStocktakePosting(item.getId(), differenceAmount, avg);
    }

    // ==================== 工具 ====================

    private BizOrder requireOrder(Long id) {
        BizOrder order = bizOrderMapper.selectById(id);
        if (order == null || !ORDER_TYPE.equals(order.getOrderType())) {
            throw BizException.notFound("盘点单不存在或已被删除");
        }
        return order;
    }

    private void assertDraft(BizOrder order, String action) {
        if (!Integer.valueOf(OrderStatusEnum.DRAFT.getCode()).equals(order.getStatus())) {
            throw BizException.conflict("单据当前状态为「" + labelOf(order.getStatus())
                    + "」，只有草稿可以" + action);
        }
    }

    private String labelOf(Integer status) {
        OrderStatusEnum e = OrderStatusEnum.of(status);
        return e == null ? null : e.getUiLabel();
    }

    private BigDecimal normalizeActualQuantity(BigDecimal quantity) {
        if (quantity.stripTrailingZeros().scale() > QTY_SCALE) {
            throw BizException.badRequest("实盘数最多支持 3 位小数");
        }
        return quantity.setScale(QTY_SCALE, RoundingMode.UNNECESSARY);
    }

    private BigDecimal sum(List<BizOrderItem> items,
                           java.util.function.Function<BizOrderItem, BigDecimal> getter,
                           int scale) {
        BigDecimal total = BigDecimal.ZERO;
        for (BizOrderItem item : items) {
            BigDecimal value = getter.apply(item);
            total = total.add(value == null ? BigDecimal.ZERO : value);
        }
        return total.setScale(scale, RoundingMode.HALF_UP);
    }

    /**
     * 差异额 = 差异数量 × <b>当前均价</b>，可为负（盘亏）/ 正（盘盈）。
     *
     * <p><b>不用 {@code unitPrice}</b>：那是参考进货价（18.00），与过账均价（19.0000）
     * 是两回事。演示基线若用前者会算出 −36，而契约 example 与流水金额都是 −38（D13）。
     * 单据头 / 明细 / 流水三处都调用这一个方法，从源头杜绝再次分叉。
     *
     * <p>金额列是 {@code DECIMAL(12,2)}，这里按 2 位 HALF_UP 下发；
     * 流水 {@code amount} 保持 4 位（D57）。演示均价整除时两者逐位一致。
     */
    private BigDecimal differenceAmount(BigDecimal diff, BigDecimal avgCost) {
        return nvl(diff).multiply(nvl(avgCost)).setScale(PRICE_SCALE, RoundingMode.HALF_UP);
    }

    private BigDecimal nvl(BigDecimal value) {
        return value == null ? BigDecimal.ZERO : value;
    }

    private LocalDate parseOptionalDay(String value, String fieldName) {
        if (!StringUtils.hasText(value)) {
            return null;
        }
        try {
            return LocalDate.parse(value.trim(), DAY);
        } catch (DateTimeParseException e) {
            throw BizException.badRequest(fieldName + "格式不正确");
        }
    }

    private void insertWithOrderNo(BizOrder order) {
        for (int attempt = 1; attempt <= NO_RETRY; attempt++) {
            order.setOrderNo(NO_PREFIX + LocalDate.now().format(NO_DAY)
                    + String.format("%06d", nextSequence()));
            try {
                bizOrderMapper.insert(order);
                return;
            } catch (DuplicateKeyException e) {
                log.warn("[盘点单] 单号冲突，第 {} 次重试：{}", attempt, order.getOrderNo());
            }
        }
        throw BizException.conflict("单据编号生成冲突，请重试");
    }

    private int nextSequence() {
        String prefix = NO_PREFIX + LocalDate.now().format(NO_DAY);
        String max = bizOrderMapper.selectMaxOrderNo(prefix);
        int seq = 1;
        if (StringUtils.hasText(max) && max.length() > prefix.length()) {
            String tail = max.substring(prefix.length());
            if (!tail.matches("\\d{1,6}")) {
                throw new BizException(500, "单据编号序列异常，请联系管理员");
            }
            seq = Integer.parseInt(tail) + 1;
        }
        if (seq > 999_999) {
            throw BizException.conflict("当日单据数量已达上限（999999），请联系管理员");
        }
        return seq;
    }
}
