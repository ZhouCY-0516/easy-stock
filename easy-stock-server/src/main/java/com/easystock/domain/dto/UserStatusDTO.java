package com.easystock.domain.dto;

import jakarta.validation.constraints.NotNull;
import lombok.Data;

import java.io.Serializable;

/**
 * 启停用户入参（{@code #65 PUT /api/users/{id}/status}）。
 *
 * <p>{@code status}：1 启用 / 0 停用。传其他值返回 400（与 mock 口径一致），
 * 不做「非 0 即 1」的静默纠正 —— 静默纠正是把入参错误藏起来的做法。
 *
 * <p>「停用自己」与「停用唯一启用管理员」是 <b>409</b>，在 Service 里判，不在这里。
 */
@Data
public class UserStatusDTO implements Serializable {

    private static final long serialVersionUID = 1L;

    @NotNull(message = "请选择要变更的状态")
    private Integer status;
}
