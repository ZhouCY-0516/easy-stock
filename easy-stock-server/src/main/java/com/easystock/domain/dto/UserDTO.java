package com.easystock.domain.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import lombok.Data;

import java.io.Serializable;

/**
 * 用户新增 / 修改入参（{@code #62 POST} / {@code #63 PUT}）。
 *
 * <p>字段对齐 {@code docs/api/openapi.yaml} 的 {@code components.schemas.UserDTO}。
 *
 * <p><b>D47</b>：{@code roleId} 用 {@code String} 接收 —— 前端 TS 类型就是 string，
 * 且雪花 ID 超 2^53 时 Number 会丢精度。这里不用 Long 接收，避免 Jackson 反序列化的精度问题。
 *
 * <p><b>password 的双重语义</b>（契约原话）：
 * <ul>
 *   <li>新增：必填，6-20 位；</li>
 *   <li>修改：<b>留空表示不修改密码</b>。</li>
 * </ul>
 * 因此这里<b>不给 password 加 {@code @Size(min = 6)}</b> —— 空串在修改场景是合法输入，
 * 加了会把「不改密码」误判成 400。长度校验下沉到 Service，按「非空白才校验」的规则判。
 */
@Data
public class UserDTO implements Serializable {

    private static final long serialVersionUID = 1L;

    @NotBlank(message = "请输入登录账号")
    @Size(min = 4, max = 20, message = "长度须为 4-20 位")
    private String username;

    /**
     * 登录密码。新增必填（6-20 位）；修改时留空 / null 表示不修改密码。
     * 长度校验见 Service（空白串是合法输入，不能靠注解判）。
     */
    private String password;

    @NotBlank(message = "请填写姓名")
    @Size(max = 50, message = "长度不能超过 50")
    private String realName;

    @Size(max = 20, message = "长度不能超过 20")
    private String phone;

    @Size(max = 100, message = "长度不能超过 100")
    private String email;

    /** 角色 id，必填。字符串形态（D47）。 */
    @NotBlank(message = "请选择角色")
    private String roleId;

    /** 1 启用 / 0 停用；不传时新增默认 1、修改保持原值。 */
    private Integer status;
}
