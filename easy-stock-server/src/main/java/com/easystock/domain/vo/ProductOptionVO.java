package com.easystock.domain.vo;

import lombok.Data;

import java.io.Serializable;
import java.math.BigDecimal;

/**
 * 商品下拉选项（{@code #12 GET /api/products/select}）—— 对齐 {@code openapi.yaml} 的 {@code ProductOptionVO}。
 *
 * <p>限 20 条、<b>仅「在售」商品</b>：它服务于开单时快速选择商品，停售商品不可开单，
 * 就不该出现在下拉里。
 *
 * <p>带 {@code quantity}（当前可用库存）是为了让前端在开单时即时提示「可用 N 箱」——
 * 注意这只是<b>参考提示</b>，真正的超卖闸门在后端过账时（D29：前端禁止本地预判拦截）。
 */
@Data
public class ProductOptionVO implements Serializable {

    private static final long serialVersionUID = 1L;

    private Long id;

    private String productName;

    private String productCode;

    private String spec;

    private String unit;

    private BigDecimal salePrice;

    private BigDecimal purchasePrice;

    /** 当前可用库存；无 inv_stock 记录时为 0。 */
    private BigDecimal quantity;
}
