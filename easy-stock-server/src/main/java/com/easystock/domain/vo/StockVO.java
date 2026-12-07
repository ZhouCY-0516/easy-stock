package com.easystock.domain.vo;

import lombok.Data;

import java.io.Serializable;
import java.math.BigDecimal;

/**
 * 实时库存视图对象（{@code #52}，来源 inv_stock 联 base_product / base_category）。
 *
 * <p><b>D45 列级裁剪</b>：{@code avgCost} / {@code totalAmount} 对 SALES 为
 * {@code null}（不是 0），由 Service 按角色置空；ADMIN 与 WAREHOUSE 保留数值。
 *
 * <p>{@code alertFlag} 是后端算好的业务结论（NORMAL / LOW / HIGH），
 * 前端不自己比阈值（开发约定第 7 条）。
 */
@Data
public class StockVO implements Serializable {

    private static final long serialVersionUID = 1L;

    private Long productId;

    private String productCode;

    private String productName;

    private String spec;

    private String unit;

    private String categoryName;

    private BigDecimal quantity;

    private BigDecimal avgCost;

    private BigDecimal totalAmount;

    private BigDecimal minStock;

    private BigDecimal maxStock;

    /** NORMAL / LOW / HIGH。 */
    private String alertFlag;
}
