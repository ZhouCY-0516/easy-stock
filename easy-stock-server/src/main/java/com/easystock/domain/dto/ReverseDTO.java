package com.easystock.domain.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import lombok.Data;

import java.io.Serializable;

/**
 * 单据冲销入参（{@code #36} 入库冲销 / {@code #44} 出库冲销共用）。
 *
 * <p>只有 {@code reason} 一个字段，但它是<b>必填</b>的：
 * 冲销会覆盖 {@code biz_order.audit_remark}，原审核意见就此消失，
 * 若冲销原因也为空，这张单在历史记录里就变成「一笔没有来由的作废」——
 * 事后既查不到谁批准的、也查不到为什么冲。
 *
 * <p><b>为什么不用 {@code AuditDTO}</b>：{@code AuditDTO.pass} 对冲销没有意义
 * （冲销没有「通过 / 不通过」两条路），复用它会让前端传一个恒为 {@code true} 的字段，
 * 也让「驳回必须写 remark」那条条件校验混进来。
 */
@Data
public class ReverseDTO implements Serializable {

    private static final long serialVersionUID = 1L;

    /**
     * 冲销原因，必填，最长 255（与 {@code biz_order.audit_remark} 列宽一致），
     * <b>原样写入 {@code biz_order.audit_remark}</b>（覆盖原审核意见）。
     */
    @NotBlank(message = "请填写冲销原因")
    @Size(max = 255, message = "长度不能超过 255")
    private String reason;
}
