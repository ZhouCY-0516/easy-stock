package com.easystock.domain.vo;

import lombok.Data;

import java.io.Serializable;
import java.math.BigDecimal;

/** 利润汇总（{@code #59}），仅 ADMIN 可见；成本取明细 unit_cost 快照。 */
@Data
public class ProfitSummaryVO implements Serializable {

    private static final long serialVersionUID = 1L;

    private BigDecimal totalSalesAmount;

    private BigDecimal totalCostAmount;

    private BigDecimal grossProfit;

    /** 0–1 小数（0.2692 = 26.92%），除零返回 0。 */
    private BigDecimal grossProfitRate;

    private int orderCount;

    private int productCount;
}
