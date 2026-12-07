package com.easystock.domain.vo;

import com.fasterxml.jackson.annotation.JsonFormat;
import lombok.Data;

import java.io.Serializable;
import java.time.LocalDateTime;

/**
 * 角色视图对象 —— 对齐 {@code openapi.yaml} 的 {@code RoleVO}。
 *
 * <p>{@code #66 GET /api/roles} 返回全部角色（不分页），
 * 供「用户-角色」下拉与「角色-权限」下拉使用。
 */
@Data
public class RoleVO implements Serializable {

    private static final long serialVersionUID = 1L;

    private Long id;

    /** 角色码 ADMIN / WAREHOUSE / SALES —— 后端代码判断依据。 */
    private String roleCode;

    private String roleName;

    private String description;

    /** 1 启用 / 0 停用。 */
    private Integer status;

    @JsonFormat(pattern = "yyyy-MM-dd HH:mm:ss")
    private LocalDateTime createTime;
}
