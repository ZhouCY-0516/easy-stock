package com.easystock.domain.vo;

import lombok.Data;

import java.io.Serializable;
import java.util.ArrayList;
import java.util.List;

/**
 * 前端动态路由菜单树节点 —— 对齐 {@code openapi.yaml} 的 {@code MenuTreeVO}。
 *
 * <p><b>§5.1 空集合约定</b>：{@code children} 叶子节点返回 {@code []}，<b>禁止 null</b>，
 * 因此默认值是 {@code new ArrayList<>()}，且 setter 把 null 兜成空集合。
 *
 * <p><b>D47</b>：{@code id} / {@code parentId} 是 {@code Long}，由 {@code JacksonConfig}
 * 全局转成字符串下发；顶级节点的 {@code parentId} 是 {@code 0}（下发成 {@code "0"}）。
 *
 * <p><b>D49 / R-9</b>：菜单树里<b>不会出现「操作日志」</b> —— 数据层已无该权限码，
 * 后端不做任何硬编码黑名单（README §六 第 8 条：数据即唯一真源）。
 */
@Data
public class MenuTreeVO implements Serializable {

    private static final long serialVersionUID = 1L;

    private Long id;

    private Long parentId;

    /** 权限 / 菜单名称，如「商品管理」。 */
    private String permName;

    /** 权限标识；目录型节点是 {@code dir:base} 这类分组码。 */
    private String permCode;

    /** 1 目录 / 2 菜单 / 3 按钮。菜单树里只有 1 与 2。 */
    private Integer permType;

    /** 前端路由路径；目录节点也可能带（如 /base），按钮类为 null。 */
    private String path;

    /** Element Plus 图标名；不做兜底（README §六 第 11 条）。 */
    private String icon;

    private Integer sort;

    /** 子节点；叶子为 []，绝不为 null。 */
    private List<MenuTreeVO> children = new ArrayList<>();

    public void setChildren(List<MenuTreeVO> children) {
        this.children = children == null ? new ArrayList<>() : children;
    }
}
