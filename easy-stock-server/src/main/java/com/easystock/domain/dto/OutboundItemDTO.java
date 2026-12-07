package com.easystock.domain.dto;

import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import lombok.Data;

import java.io.Serializable;
import java.math.BigDecimal;

/**
 * 出库明细行入参（{@code OutboundDTO.items[]}）。
 *
 * <p>字段对齐 {@code openapi.yaml} 的 {@code OutboundItemDTO}，required：
 * {@code productId} / {@code quantity} / {@code unitPrice}。
 *
 * <p><b>两条边界值规则（D21）</b>：
 * <ul>
 *   <li>{@code quantity} <b>必须 > 0</b> —— 0 或负数的出库行没有业务含义；</li>
 *   <li>{@code unitPrice} <b>允许 0</b>、不允许负数 —— 0 元用于赠品 / 样品 / 促销搭赠，
 *       提示文案按契约写「单价不能为负数」，<b>不要</b>改成「单价必须大于 0」，
 *       那会把 0 元赠品挡在门外（BR-33-4）。</li>
 * </ul>
 *
 * <p><b>为什么不在入参里校验库存</b>（D29）：开单时库存数来自前端缓存，
 * 并发下必然误判 —— 保存草稿与提交审核<b>都不校验库存</b>，
 * 超卖只在审核过账那一刻由后端 CAS 判 409。这里加一条「数量必须 ≤ 可用库存」，
 * 就等于把防超卖建立在过期数据上。
 *
 * <p>{@code unitCost}（结存均价快照）<b>不在入参里</b>：它只能由过账算法从
 * {@code inv_stock.avg_cost} 取，让前端传等于允许伪造毛利。
 */
@Data
public class OutboundItemDTO implements Serializable {

    private static final long serialVersionUID = 1L;

    /** 商品 id（D47：字符串接收）。 */
    @NotBlank(message = "请选择商品")
    private String productId;

    /** 出库数量，必须 > 0。 */
    @NotNull(message = "请填写出库数量")
    @DecimalMin(value = "0", inclusive = false, message = "出库数量必须大于 0")
    private BigDecimal quantity;

    /** 销售单价，>= 0（D21：允许 0 元赠品 / 搭赠）。 */
    @NotNull(message = "请填写销售单价")
    @DecimalMin(value = "0", message = "单价不能为负数")
    private BigDecimal unitPrice;

    @Size(max = 255, message = "长度不能超过 255")
    private String remark;
}
