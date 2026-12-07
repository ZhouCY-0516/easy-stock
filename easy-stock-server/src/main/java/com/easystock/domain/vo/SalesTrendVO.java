package com.easystock.domain.vo;

import lombok.Data;

import java.io.Serializable;
import java.math.BigDecimal;

/** 销售趋势点（{@code #58}），按天；缺失日期补 0。 */
@Data
public class SalesTrendVO implements Serializable {

    private static final long serialVersionUID = 1L;

    /** yyyy-MM-dd。 */
    private String date;

    /** AMOUNT 时为金额，QUANTITY 时为数量。 */
    private BigDecimal value;
}
