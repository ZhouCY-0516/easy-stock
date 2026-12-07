package com.easystock.domain.vo;

import lombok.Data;

import java.io.Serializable;
import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.List;

/**
 * 工作台 KPI 汇总（{@code #5}）。
 *
 * <p><b>两个 null 口径别混</b>：
 * <ul>
 *   <li>{@code monthProfit}：非 ADMIN 一律 null（D10 利润只看管理员）；</li>
 *   <li>{@code stockTotalAmount}：<b>只有 SALES</b> 为 null（D45 成本裁剪），
 *       WAREHOUSE 必须看到数值——实时库存是仓管的核心作业页。</li>
 * </ul>
 * 一律发 null，禁止用 0 或空串兜底。
 */
@Data
public class DashboardSummaryVO implements Serializable {

    private static final long serialVersionUID = 1L;

    private BigDecimal todaySalesAmount;

    private int todayOrderCount;

    private BigDecimal monthSalesAmount;

    private BigDecimal monthProfit;

    private BigDecimal stockTotalAmount;

    private int alertPendingCount;

    private int pendingAuditCount;

    private List<DashboardTrendVO> trend = new ArrayList<>();

    private List<DashboardTopProductVO> topProducts = new ArrayList<>();

    private List<DashboardTodoVO> todoList = new ArrayList<>();
}
