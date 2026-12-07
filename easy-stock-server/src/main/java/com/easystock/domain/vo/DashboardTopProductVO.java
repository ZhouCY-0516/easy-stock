package com.easystock.domain.vo;

import lombok.Data;

import java.io.Serializable;
import java.math.BigDecimal;

/** 工作台近 30 日热销商品 TOP5。 */
@Data
public class DashboardTopProductVO implements Serializable {

    private static final long serialVersionUID = 1L;

    private String productName;

    private BigDecimal quantity;

    private BigDecimal amount;
}
