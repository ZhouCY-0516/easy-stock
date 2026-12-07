package com.easystock.domain.vo;

import com.fasterxml.jackson.annotation.JsonFormat;
import lombok.Data;

import java.io.Serializable;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;

/**
 * 盘点单视图对象（来源 biz_order + biz_order_item，order_type = STOCKTAKE）。
 *
 * <p><b>{@code totalAmount} 的语义是「差异总额（可为负）」</b>，不是实付金额
 * （openapi §5.11 的字段使用对照表）。盘点不产生应收应付，discount / payable 恒 0。
 *
 * <p>列表接口 {@code items = null}，详情接口才是完整明细（与 InboundVO 同口径）。
 */
@Data
public class StocktakeVO implements Serializable {

    private static final long serialVersionUID = 1L;

    private Long id;

    /** 建单时按分类盘点；全盘为 null。 */
    private Long categoryId;

    private String orderNo;

    /** 盘点日期（系统当天，D48）。 */
    @JsonFormat(pattern = "yyyy-MM-dd")
    private LocalDate orderDate;

    /** 实盘数量合计。 */
    private BigDecimal totalQuantity;

    /** 差异总额（元，可为负）。 */
    private BigDecimal totalAmount;

    private Integer status;

    /** D22：status=2 下发「已完成」。 */
    private String statusLabel;

    private String createByName;

    @JsonFormat(pattern = "yyyy-MM-dd HH:mm:ss")
    private LocalDateTime createTime;

    private String auditByName;

    @JsonFormat(pattern = "yyyy-MM-dd HH:mm:ss")
    private LocalDateTime auditTime;

    private String remark;

    /** 列表接口恒 null；详情接口为完整明细。 */
    private List<StocktakeItemVO> items;
}
