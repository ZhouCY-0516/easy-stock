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
 * 入库单新增 / 修改入参（{@code #31 POST} / {@code #32 PUT}）。
 *
 * <p>字段对齐 {@code openapi.yaml} 的 {@code InboundDTO}，required：
 * {@code orderDate} / {@code supplierId} / {@code items}。
 *
 * <p><b>为什么没有 {@code status} 字段</b>：新建一律落 {@code 0 草稿}，
 * 状态只能通过 {@code submit} / {@code audit} 两个动作推进。让前端能传状态，
 * 等于把状态机交给客户端 —— 那是最容易被绕过的闸门（D29 同一思路）。
 *
 * <p><b>D47</b>：{@code supplierId} / 明细 {@code productId} 用 {@code String} 接收（前端 TS 是 string）。
 */
@Data
public class InboundDTO implements Serializable {

    private static final long serialVersionUID = 1L;

    /** 单据日期，格式 {@code yyyy-MM-dd}（业务日期，不是录入时间）。 */
    @NotBlank(message = "请选择单据日期")
    @Pattern(regexp = "^\\d{4}-\\d{2}-\\d{2}$", message = "单据日期格式应为 yyyy-MM-dd")
    private String orderDate;

    /** 供应商 id，必填；落库 {@code partner_type = 'SUPPLIER'}。 */
    @NotBlank(message = "请选择供应商")
    private String supplierId;

    @Size(max = 255, message = "长度不能超过 255")
    private String remark;

    /**
     * 整单优惠金额，<b>必填</b>（D61）—— 无优惠请显式填 {@code 0}。
     *
     * <p><b>为什么从「默认 0」改成「必填」</b>：漏传字段时后端会静默当成 0，
     * 而 {@code #32 修改} 是 PUT 全量替换语义，前端「打开草稿 → 点保存」就会把
     * 已经填好的 50 元优惠洗成 0，接口还返回 200 —— 这是「不报错但数据变错」，
     * 比报 500 难查得多（同类坑：D58-1 的减式残差、D59-1 的 SET 求值顺序）。
     * 改成必填后，漏传当场 400，问题暴露在提交那一刻而不是对账时。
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
    private List<InboundItemDTO> items;
}
