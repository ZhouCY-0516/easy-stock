package com.easystock.domain.vo;

import lombok.Data;

import java.io.Serializable;
import java.util.ArrayList;
import java.util.List;

/**
 * 商品分类树节点（{@code #6 GET /api/categories/tree}）—— 对齐 {@code openapi.yaml} 的 {@code CategoryTreeVO}。
 *
 * <p>两级树：一级分类 {@code parentId = "0"}，二级分类挂在一级下。
 * <b>停用分类一并返回</b>（契约原话：「停用分类一并返回，由前端决定是否置灰」），
 * 后端不在这里做 status 过滤 —— 过滤是 {@code #7 /categories/select} 的职责。
 *
 * <p>{@code children} 是契约 required 字段，一级叶子也必须下发 {@code []}（§5.1 空集合约定）。
 */
@Data
public class CategoryTreeVO implements Serializable {

    private static final long serialVersionUID = 1L;

    private Long id;

    private Long parentId;

    private String categoryCode;

    private String categoryName;

    private Integer sort;

    /** 1 启用 / 0 停用。 */
    private Integer status;

    /** 二级分类；一级叶子为 []。 */
    private List<CategoryTreeVO> children = new ArrayList<>();

    public void setChildren(List<CategoryTreeVO> children) {
        this.children = children == null ? new ArrayList<>() : children;
    }
}
