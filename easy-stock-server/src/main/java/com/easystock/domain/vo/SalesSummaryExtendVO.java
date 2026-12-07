package com.easystock.domain.vo;

import lombok.Data;

import java.io.Serializable;
import java.math.BigDecimal;

/**
 * #57 在 PageResult 之外追加的 KPI 汇总（D20 ②）。
 *
 * <p><b>BR-70-1</b>：由后端聚合，与排名表共用同一套筛选条件。
 * 前端只拿到当前页明细，自己累加必然偏小，所以在前端算汇总属缺陷。
 */
@Data
public class SalesSummaryExtendVO implements Serializable {

    private static final long serialVersionUID = 1L;

    /** WAREHOUSE 为 null（D45）；SALES 仅本人单据口径。 */
    private BigDecimal salesAmount;

    private int orderCount;

    private BigDecimal totalQuantity;

    /** BR-70-3：只有 ADMIN 有数值，其余角色 null（禁止 0 占位）。 */
    private BigDecimal grossProfit;
}
