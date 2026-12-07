package com.easystock.domain.vo;

import lombok.Data;

import java.io.Serializable;
import java.math.BigDecimal;

/** 盘点明细行（{@code #47}，来源 biz_order_item，order_type = STOCKTAKE）。 */
@Data
public class StocktakeItemVO implements Serializable {

    private static final long serialVersionUID = 1L;

    private Long id;

    private Long productId;

    private String productName;

    private String spec;

    private String unit;

    /** 参考进货价（base_product.purchase_price 快照），不是成本价。 */
    private BigDecimal unitPrice;

    /** 建单时的账面库存快照。 */
    private BigDecimal bookQuantity;

    /** 实盘数（用户录入；未录入时等于账面数）。 */
    private BigDecimal quantity;

    /** 差异 = 实盘 − 账面，正为盘盈、负为盘亏，由后端算出。 */
    private BigDecimal diffQuantity;

    /**
     * 差异额 = 差异数量 × 当前均价（盘亏为负、盘盈为正），不是「实盘数 × 参考进货价」。
     *
     * <p>与单据头 {@code totalAmount}、对应流水 {@code amount} 同源，
     * 答辩可逐位核对三处一致。openapi 的 StocktakeItemVO 未列该字段，
     * 这里按主理人裁定补充下发（纯新增字段，既有字段口径不变）。
     */
    private BigDecimal amount;

    private String remark;
}
