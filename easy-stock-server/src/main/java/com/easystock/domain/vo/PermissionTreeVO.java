package com.easystock.domain.vo;

import lombok.Data;

import java.io.Serializable;
import java.util.ArrayList;
import java.util.List;

/**
 * 权限树节点 —— 对齐 {@code openapi.yaml} 的 {@code PermissionTreeVO}。
 *
 * <p>{@code #67 GET /api/permissions/tree} 返回<b>完整权限树</b>（目录 / 菜单 / 按钮三级），
 * 与登录接口下发的 {@code MenuTreeVO} 同源同形 —— 区别只在于：
 * <ul>
 *   <li>菜单树：只含目录 + 菜单，且按当前角色权限裁剪；</li>
 *   <li>权限树：含全部 40 条（6 目录 / 14 菜单 / 20 按钮），<b>不按角色裁剪</b>，
 *       因为它是「角色授权勾选的数据源」，ADMIN 要能看到并勾上任意一项。</li>
 * </ul>
 *
 * <p>{@code children} 是契约的 required 字段，叶子也必须下发 {@code []}。
 */
@Data
public class PermissionTreeVO implements Serializable {

    private static final long serialVersionUID = 1L;

    private Long id;

    /** 父级，0 为顶级菜单。 */
    private Long parentId;

    private String permName;

    private String permCode;

    /** 1 目录 / 2 菜单 / 3 按钮。 */
    private Integer permType;

    /** 前端路由，按钮类为 null。 */
    private String path;

    private String icon;

    private Integer sort;

    /** 子节点；叶子为 []，绝不为 null。 */
    private List<PermissionTreeVO> children = new ArrayList<>();

    public void setChildren(List<PermissionTreeVO> children) {
        this.children = children == null ? new ArrayList<>() : children;
    }
}
