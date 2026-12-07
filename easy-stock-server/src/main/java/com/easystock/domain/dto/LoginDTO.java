package com.easystock.domain.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import lombok.Data;

import java.io.Serializable;

/**
 * 登录入参（{@code #1 POST /api/auth/login}）。
 *
 * <p>字段对齐 {@code docs/api/openapi.yaml} 的 {@code components.schemas.LoginDTO}：
 * {@code username}（maxLength 50）、{@code password}（maxLength 100）。
 *
 * <p><b>校验失败一律 400</b>（由 {@code GlobalExceptionHandler} 转），
 * 但「账号或密码不正确」是 <b>401</b>、「账号已停用」是 <b>409</b> —— 两者都在 Service 里判定，
 * 不在注解层，因为它们不是参数格式问题而是业务结论（与 mock/auth.mock.ts 口径一致）。
 */
@Data
public class LoginDTO implements Serializable {

    private static final long serialVersionUID = 1L;

    @NotBlank(message = "请输入登录账号")
    @Size(max = 50, message = "长度不能超过 50")
    private String username;

    /** 登录密码明文；后端 BCrypt 比对，明文永不落库、永不返回。 */
    @NotBlank(message = "请输入登录密码")
    @Size(max = 100, message = "长度不能超过 100")
    private String password;
}
