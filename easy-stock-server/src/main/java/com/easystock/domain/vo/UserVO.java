package com.easystock.domain.vo;

import com.fasterxml.jackson.annotation.JsonFormat;
import lombok.Data;

import java.io.Serializable;
import java.time.LocalDateTime;

/**
 * 用户视图对象 —— 对齐 {@code openapi.yaml} 的 {@code UserVO}。
 *
 * <p><b>§4.1：不含 {@code password}</b> —— 明文与 BCrypt 哈希都不得返回前端。
 * 本类根本没有 password 字段，从类型上杜绝误返。
 *
 * <p><b>D47</b>：{@code id} / {@code roleId} 是 Long，序列化为字符串；
 * {@code status} 是数字（1/0），不串化。
 *
 * <p>时间字段显式 {@code @JsonFormat}：Spring Boot 默认的 {@code spring.jackson.date-format}
 * <b>对 {@code LocalDateTime} 不生效</b>（那只作用于 {@code java.util.Date}），
 * 不标注会输出 {@code 2025-06-15T08:55:10} 这种 ISO 形态，与契约的
 * {@code yyyy-MM-dd HH:mm:ss} 不符。
 */
@Data
public class UserVO implements Serializable {

    private static final long serialVersionUID = 1L;

    private Long id;

    private String username;

    private String realName;

    private String phone;

    private String email;

    private Long roleId;

    private String roleName;

    /** 1 启用 / 0 停用。 */
    private Integer status;

    /** 最近登录时间；从未登录为 null。 */
    @JsonFormat(pattern = "yyyy-MM-dd HH:mm:ss")
    private LocalDateTime lastLoginTime;

    @JsonFormat(pattern = "yyyy-MM-dd HH:mm:ss")
    private LocalDateTime createTime;
}
