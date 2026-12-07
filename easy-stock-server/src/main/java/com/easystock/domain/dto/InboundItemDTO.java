package com.easystock.domain.dto;

import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import lombok.Data;

import java.io.Serializable;
import java.math.BigDecimal;

/**
 * 入库明细行入参（{@code InboundDTO.items[]}）。
 *
 * <p>字段对齐 {@code openapi.yaml} 的 {@code InboundItemDTO}，required：
 * {@code productId} / {@code quantity} / {@code unitPrice}。
 *
 * <p><b>两条边界值规则（D21）</b>：
 * <ul>
 *   <li>{@code quantity} <b>必须 > 0</b> —— 0 或负数的入库行没有业务含义，
 *       允许它会污染加权平均（除以 0 或让数量反向）；</li>
 *   <li>{@code unitPrice} <b>允许 0</b>、不允许负数 —— 0 元用于赠品、样品、0 成本调入，
 *       提示文案按契约写「不能为负数」，不要擅自改成「必须大于 0」。</li>
 * </ul>
 *
 * <p>{@code unitCost}（结存均价快照）<b>不在入参里</b>：它只能由过账算法算出，
 * 让前端传等于允许伪造成本。
 */
@Data
public class InboundItemDTO implements Serializable {

    private static final long serialVersionUID = 1L;

    /** 商品 id（D47：字符串接收）。 */
    @NotBlank(message = "请选择商品")
    private String productId;

    /** 入库数量，必须 > 0。 */
    @NotNull(message = "请填写入库数量")
    @DecimalMin(value = "0", inclusive = false, message = "入库数量必须大于 0")
    private BigDecimal quantity;

    /** 入库单价，>= 0（D21：允许 0 元赠品/样品）。 */
    @NotNull(message = "请填写入库单价")
    @DecimalMin(value = "0", message = "单价不能为负数")
    private BigDecimal unitPrice;

    @Size(max = 255, message = "长度不能超过 255")
    private String remark;
}
