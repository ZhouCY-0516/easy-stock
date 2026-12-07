package com.easystock.domain.vo;

import lombok.Data;

import java.io.Serializable;
import java.math.BigDecimal;

/** 工作台近 7 日销售趋势点（缺失日期补 0，BR-12-2）。 */
@Data
public class DashboardTrendVO implements Serializable {

    private static final long serialVersionUID = 1L;

    /** yyyy-MM-dd。 */
    private String date;

    private BigDecimal amount;
}
