package com.easystock.domain.vo;

import lombok.Data;

import java.io.Serializable;
import java.math.BigDecimal;

/**
 * 入库明细行 VO —— 对齐 {@code openapi.yaml} 的 {@code InboundItemVO}。
 *
 * <p>{@code productName} / {@code spec} / {@code unit} 三个字段都是
 * {@code biz_order_item} 里的<b>历史快照</b>（D57 为 spec/unit 加了列）：
 * 商品改名、改规格、改单位都不影响历史单据。
 * 只快照名称、规格取当前值会渲染出「名字是旧的、规格是新的」这种自相矛盾的行，D57 就是为堵这个。
 *
 * <p>{@code unitCost}（结存均价快照）<b>故意不下发</b>：它属成本口径，
 * 当前契约 {@code InboundItemVO} 没有这个字段，前端也不需要；将来成本报表要用时再单独加接口。
 */
@Data
public class InboundItemVO implements Serializable {

    private static final long serialVersionUID = 1L;

    private Long id;

    private Long productId;

    /** 商品名称快照。 */
    private String productName;

    /** 规格快照（D57：读 biz_order_item.spec，不联商品当前值）。 */
    private String spec;

    /** 单位快照（D57：读 biz_order_item.unit）。 */
    private String unit;

    /** 入库单价（实付口径）。 */
    private BigDecimal unitPrice;

    private BigDecimal quantity;

    /** 金额 = unitPrice × quantity（2 位）。 */
    private BigDecimal amount;

    private String remark;
}
