package com.easystock.domain.vo;

import com.fasterxml.jackson.annotation.JsonFormat;
import lombok.Data;

import java.io.Serializable;
import java.math.BigDecimal;
import java.time.LocalDateTime;

/** 库存预警记录视图对象（{@code #54}，来源 stock_alert_record）。 */
@Data
public class AlertVO implements Serializable {

    private static final long serialVersionUID = 1L;

    private Long id;

    private Long productId;

    private String productName;

    /** LOW 低于下限 / HIGH 超过上限。 */
    private String alertType;

    private BigDecimal currentQuantity;

    private BigDecimal minStock;

    private BigDecimal maxStock;

    /** 缺口量：扫描时由后端算好下发，前端不做减法。 */
    private BigDecimal diffQuantity;

    /** 0 未处理 / 1 已处理。 */
    private Integer status;

    @JsonFormat(pattern = "yyyy-MM-dd HH:mm:ss")
    private LocalDateTime createTime;

    private String handleRemark;

    private String handleByName;

    @JsonFormat(pattern = "yyyy-MM-dd HH:mm:ss")
    private LocalDateTime handleTime;
}
