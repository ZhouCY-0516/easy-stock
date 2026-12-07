package com.easystock.domain.vo;

import lombok.Data;

import java.io.Serializable;

/**
 * 客户下拉选项（{@code #24 GET /api/customers/select}）—— 对齐 {@code openapi.yaml} 的 {@code CustomerOptionVO}。
 *
 * <p><b>只返回启用项</b>：它用于出库单往来对象下拉，开单下拉不能选到停用项
 * （与 {@code #23} 列表「停用也返回、前端置灰」是两种口径，别混用）。
 */
@Data
public class CustomerOptionVO implements Serializable {

    private static final long serialVersionUID = 1L;

    private Long id;

    private String customerName;
}
