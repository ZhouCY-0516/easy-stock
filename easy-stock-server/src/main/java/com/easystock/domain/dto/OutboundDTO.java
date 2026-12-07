package com.easystock.domain.dto;

import jakarta.validation.Valid;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import lombok.Data;

import java.io.Serializable;
import java.math.BigDecimal;
import java.util.List;

/**
 * 出库单新增 / 修改入参（{@code #39 POST} / {@code #40 PUT}）。
 *
 * <p>字段对齐 {@code openapi.yaml} 的 {@code OutboundDTO}，required：
 * {@code orderDate} / {@code customerId} / {@code items}。
 *
 * <p>与 {@code InboundDTO} 的差别只有两处：往来对象是<b>客户</b>（{@code customerId}），
 * 单据金额叫<b>应收</b>（{@code payableAmount = totalAmount - discountAmount}）。
 * 其余闸门完全同构，<b>故意不复制一套新规则</b> —— 两张单子对同一件事必须有两种理解，
 * 是最典型的「用着用着就不一致」。
 *
 * <p><b>为什么没有 {@code status} 字段</b>：新建一律落 {@code 0 草稿}，
 * 状态只能通过 {@code submit} / {@code audit} 推进。让前端传状态等于把状态机交给客户端。
 */
@Data
public class OutboundDTO implements Serializable {

    private static final long serialVersionUID = 1L;

    /** 单据日期，格式 {@code yyyy-MM-dd}（业务日期，不是录入时间）。 */
    @NotBlank(message = "请选择单据日期")
    @Pattern(regexp = "^\\d{4}-\\d{2}-\\d{2}$", message = "单据日期格式应为 yyyy-MM-dd")
    private String orderDate;

    /** 客户 id，必填；落库 {@code partner_type = 'CUSTOMER'}。 */
    @NotBlank(message = "请选择客户")
    private String customerId;

    @Size(max = 255, message = "长度不能超过 255")
    private String remark;

    /**
     * 整单优惠金额，<b>必填</b>（D61）—— 无优惠请显式填 {@code 0}。
     *
     * <p><b>为什么不是「默认 0」</b>：{@code #40 修改} 是 PUT 全量替换语义，
     * 漏传字段会被静默当成 0。实测「建单带 50 优惠 → 省略字段 PUT」的结果是
     * {@code discountAmount 50.00 → 0.00}、{@code payableAmount 2.00 → 52.00}，
     * 而接口返回 200：用户只是打开草稿点了保存，就丢了 50 元优惠。
     * 改成必填后漏传当场 400，问题暴露在提交那一刻（与 D58-1 / D59-1 同一类「静默改错数据」的防治思路）。
     *
     * <p>取值约束：允许 0（无优惠），不允许负数（D21）；
     * 「不能大于明细合计」要拿算出来的总额比，属业务校验，放在 Service。
     */
    @NotNull(message = "请填写整单优惠金额（无优惠请填 0）")
    @DecimalMin(value = "0", message = "优惠金额不能为负数")
    private BigDecimal discountAmount;

    /** 明细行，至少 1 条。 */
    @NotEmpty(message = "请至少添加一条明细")
    @Valid
    private List<OutboundItemDTO> items;
}
