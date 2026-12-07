package com.easystock.domain.vo;

import lombok.Data;

import java.io.Serializable;

/**
 * 登录响应 {@code data}（{@code #1}）—— 对齐 {@code openapi.yaml} 的 {@code LoginVO}。
 *
 * <p>{@code expiresIn} 固定 28800 秒（8 小时，D48：不新增续期接口）。
 * {@code tokenType} 固定 {@code Bearer}，前端拼 {@code Authorization: Bearer <token>}。
 */
@Data
public class LoginVO implements Serializable {

    private static final long serialVersionUID = 1L;

    /** JWT 令牌。 */
    private String token;

    /** 固定值 Bearer。 */
    private String tokenType = "Bearer";

    /**
     * 有效期（秒），固定 28800。
     *
     * <p>类型是 {@code Integer} 而不是 {@code Long}：契约写的是 {@code integer/int32}，
     * 而 {@code JacksonConfig} 会把 {@code Long} 序列化成字符串（D47 为防 JS 精度丢失）。
     * 这里不是 ID，不该被 D47 波及 —— 用 {@code Integer} 从类型上就不可能命中那个序列化器，
     * 也就不需要再挂 {@code @JsonSerialize} 豁免。{@code PageResult.total} 是 {@code long}
     * 基本类型、躲不开，那处只能靠注解豁免。
     */
    private Integer expiresIn = 28800;

    private UserInfoVO userInfo;
}
