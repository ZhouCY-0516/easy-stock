package com.easystock.domain.vo;

import lombok.Data;

import java.io.Serializable;
import java.math.BigDecimal;

/**
 * 报表聚合查询的<b>内部</b>行结构（不直接下发前端）。
 *
 * <p>六条报表 SQL 的聚合列各有不同，但都是同一组「金额 / 数量 / 计数」的子集；
 * 用一个内部 VO 承接，比给每条 SQL 建一个只差两列的类更省事。
 * Service 再按契约装配成 {@code SalesSummaryPageVO} / {@code ProfitSummaryVO} 等外部 VO。
 *
 * <p>别名一律 snake_case → camelCase（MyBatis 已开 map-underscore-to-camel-case）。
 */
@Data
public class ReportAggVO implements Serializable {

    private static final long serialVersionUID = 1L;

    private String groupKey;

    private String date;

    private BigDecimal quantity;

    private BigDecimal amount;

    private BigDecimal avgPrice;

    private BigDecimal salesAmount;

    /** #59 汇总专用别名 total_sales_amount。 */
    private BigDecimal totalSalesAmount;

    /** #59 汇总专用别名 total_cost_amount。 */
    private BigDecimal totalCostAmount;

    private BigDecimal totalQuantity;

    private BigDecimal grossProfit;

    private BigDecimal costAmount;

    /** 毛利趋势里算毛利率的分母（销售额），不与 salesAmount 混用别名以免歧义。 */
    private BigDecimal sales;

    private BigDecimal value;

    private int orderCount;

    private int productCount;
}
