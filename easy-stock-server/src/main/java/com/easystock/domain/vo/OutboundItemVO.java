package com.easystock.domain.vo;

import lombok.Data;

import java.io.Serializable;
import java.math.BigDecimal;

/**
 * 出库明细行 VO —— 对齐 {@code openapi.yaml} 的 {@code OutboundItemVO}。
 *
 * <p>{@code productName} / {@code spec} / {@code unit} 都是 {@code biz_order_item} 里的
 * <b>历史快照</b>（D57）：商品改名、改规格、改单位都不影响历史单据。
 *
 * <p><b>{@code unitCost} 是出库单唯一比入库单多出来的明细字段</b>，也是本模块的演示核心：
 * 它是<b>审核那一刻</b>从 {@code inv_stock.avg_cost} 抄下来的移动加权平均成本快照，
 * 此后入库价再波动也污染不了这张单的利润（D12/D23）。
 * 演示口径：入库 {@code 100@18 + 100@20} → 均价 {@code 19.0000}，出库 185 件 →
 * {@code 185 × 19.0000 = 3515.00} 成本、{@code 4810.00 − 3515.00 = 1295.00} 毛利。
 *
 * <p><b>D58-4：非 ADMIN 一律 {@code null}，不是 0。</b>
 * 0 会被渲染成「成本 0 元、毛利 100%」，比看不到更糟 —— 那是假数据。
 * 前端拿到 null 就不渲染成本列 / 单元格，绝不对 null 调 {@code toFixed()}。
 */
@Data
public class OutboundItemVO implements Serializable {

    private static final long serialVersionUID = 1L;

    private Long id;

    private Long productId;

    /** 商品名称快照。 */
    private String productName;

    /** 规格快照（D57）。 */
    private String spec;

    /** 计量单位快照（D57）。库存不足的 409 文案要用它。 */
    private String unit;

    /** 销售单价（元，2 位）。 */
    private BigDecimal unitPrice;

    private BigDecimal quantity;

    /** 销售金额 = unitPrice × quantity（2 位）。 */
    private BigDecimal amount;

    /**
     * 结存成本单价快照（4 位），出库审核时从 {@code inv_stock.avg_cost} 抄下；
     * 未过账的行是 {@code 0.0000}（该列 NOT NULL DEFAULT 0），
     * <b>仅 ADMIN 可见</b>，其余角色由 Service 置 {@code null}。
     */
    private BigDecimal unitCost;

    private String remark;
}
