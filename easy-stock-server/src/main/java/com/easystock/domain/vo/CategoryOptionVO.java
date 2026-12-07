package com.easystock.domain.vo;

import lombok.Data;

import java.io.Serializable;

/**
 * 分类下拉选项（{@code #7 GET /api/categories/select}）—— 对齐 {@code openapi.yaml} 的 {@code CategoryOptionVO}。
 *
 * <p><b>只返回启用项</b>（{@code status = 1}）：它用于商品表单的父级下拉与列表筛选，
 * 开单下拉不能选到停用项。这条与 {@code #6} 的「停用分类也返回」正好是两种口径，
 * 别混用 —— 树是给人看的（可见但置灰），下拉是给选的（不可选就不出现）。
 */
@Data
public class CategoryOptionVO implements Serializable {

    private static final long serialVersionUID = 1L;

    private Long id;

    private String categoryName;
}
