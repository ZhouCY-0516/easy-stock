package com.easystock.domain.vo;

import lombok.Data;

import java.io.Serializable;
import java.math.BigDecimal;

/** 毛利趋势点（{@code #60} D20 ① 扩展），按天 / 按月；缺失日期补 0。 */
@Data
public class ProfitTrendVO implements Serializable {

    private static final long serialVersionUID = 1L;

    /** DAY → yyyy-MM-dd；MONTH → yyyy-MM。 */
    private String date;

    private BigDecimal grossProfit;

    /** 0–1，除零返回 0。 */
    private BigDecimal grossProfitRate;
}
