package com.easystock.domain.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import lombok.Data;

import java.io.Serializable;

/**
 * 修改本人密码入参（{@code #4 PUT /api/auth/password}）。
 *
 * <p>旧密码错误返回 <b>409</b>（契约明写：「旧密码校验失败返回 409」），
 * 由 {@code AuthServiceImpl} 抛 {@code BizException.conflict}，不走这里的注解校验。
 *
 * <p>新密码长度 6-20（openapi 的 {@code minLength/maxLength}）。
 */
@Data
public class ChangePasswordDTO implements Serializable {

    private static final long serialVersionUID = 1L;

    @NotBlank(message = "请输入原密码")
    private String oldPassword;

    @NotBlank(message = "请输入新密码")
    @Size(min = 6, max = 20, message = "长度须为 6-20 位")
    private String newPassword;
}
