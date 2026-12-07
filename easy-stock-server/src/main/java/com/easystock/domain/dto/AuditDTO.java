package com.easystock.domain.dto;

import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import lombok.Data;

import java.io.Serializable;

/**
 * 单据审核入参（{@code #35}，{@code #43} / {@code #51} 复用同一结构）。
 *
 * <p>{@code pass = true} → 状态 {@code 1 → 2} 并过账；{@code pass = false} → 状态回退 {@code 1 → 0}。
 *
 * <p><b>驳回必须写意见</b>：不写意见的驳回，制单人打开单据只看到「已退回」却不知道为什么，
 * 只能去问审核人 —— 这是把沟通成本转嫁给用户。这条校验放在 Service
 * （{@code pass=false} 且 {@code remark} 为空 → 400），因为「必填」是条件性的，
 * 用 {@code @NotBlank} 会把「审核通过时不必填」也当成错误。
 */
@Data
public class AuditDTO implements Serializable {

    private static final long serialVersionUID = 1L;

    /** 是否审核通过，必填。 */
    @NotNull(message = "请选择审核结果")
    private Boolean pass;

    /** 审核 / 驳回意见；{@code pass = false} 时必填（由 Service 校验）。 */
    @Size(max = 255, message = "长度不能超过 255")
    private String remark;
}
