package com.easystock.domain.vo;

import lombok.Data;

import java.io.Serializable;
import java.util.ArrayList;
import java.util.List;

/**
 * 角色已授权的权限 id 集合 —— 对齐 {@code openapi.yaml} 的 {@code RolePermissionIdsVO}。
 *
 * <p>它同时是 {@code #68} 的响应体与 {@code #69} 的请求体（契约里两个 operation 引用同一个 schema）。
 *
 * <p><b>D47</b>：{@code permissionIds} 元素是 {@code Long}，由 {@code JacksonConfig}
 * 全局转字符串下发（{@code ["1", "2", "10"]}），与 el-tree 的 checked-keys（字符串）能直接对上。
 * 请求体同样按字符串数组接收，Service 内再转 Long。
 *
 * <p>无授权时返回 {@code []}，不是 null（§5.1 空集合约定）。
 */
@Data
public class RolePermissionIdsVO implements Serializable {

    private static final long serialVersionUID = 1L;

    private List<Long> permissionIds = new ArrayList<>();

    public void setPermissionIds(List<Long> permissionIds) {
        this.permissionIds = permissionIds == null ? new ArrayList<>() : permissionIds;
    }
}
