package com.easystock.domain.vo;

import com.fasterxml.jackson.annotation.JsonFormat;
import lombok.Data;

import java.io.Serializable;
import java.math.BigDecimal;
import java.time.LocalDateTime;

/** 库存流水台账视图对象（{@code #53}，来源 inv_transaction，只追加）。 */
@Data
public class TransactionVO implements Serializable {

    private static final long serialVersionUID = 1L;

    private Long id;

    private Long productId;

    private String productName;

    private String bizType;

    private String bizOrderNo;

    /** 有符号变动量：入库 / 盘盈为正，出库 / 盘亏为负。 */
    private BigDecimal quantity;

    private BigDecimal beforeQuantity;

    private BigDecimal afterQuantity;

    /** 变动那一刻的结存均价，4 位（D12）。 */
    private BigDecimal unitCost;

    /** 本次变动对库存总值的增量，4 位（D57）；SUM(amount) == total_amount。 */
    private BigDecimal amount;

    private String createByName;

    @JsonFormat(pattern = "yyyy-MM-dd HH:mm:ss")
    private LocalDateTime createTime;
}
