package com.easystock.domain.vo;

import lombok.Data;

import java.io.Serializable;
import java.math.BigDecimal;

/** 销售汇总排名表行（{@code #57} records 元素），按 amount 降序。 */
@Data
public class SalesSummaryRowVO implements Serializable {

    private static final long serialVersionUID = 1L;

    private int rank;

    private String groupKey;

    private BigDecimal quantity;

    /** WAREHOUSE 为 null（D20 / D45 隐藏金额列），不是 0。 */
    private BigDecimal amount;

    private int orderCount;

    /** amount / quantity，1 位口径由 2 位 BigDecimal 承载；除零返回 0；WAREHOUSE 为 null。 */
    private BigDecimal avgPrice;
}
