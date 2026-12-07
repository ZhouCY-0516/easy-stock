package com.easystock.domain.vo;

import lombok.Data;

import java.io.Serializable;
import java.math.BigDecimal;

/** 利润榜单行（{@code #60} records 元素）。 */
@Data
public class ProfitRowVO implements Serializable {

    private static final long serialVersionUID = 1L;

    private int rank;

    /** PRODUCT 时为商品名，MONTH 时为 yyyy-MM。 */
    private String groupKey;

    private BigDecimal quantity;

    private BigDecimal salesAmount;

    private BigDecimal costAmount;

    private BigDecimal grossProfit;

    /** 0–1，除零返回 0。 */
    private BigDecimal grossProfitRate;
}
