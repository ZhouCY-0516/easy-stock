package com.easystock.domain.vo;

import lombok.Data;

import java.io.Serializable;

/**
 * 供应商下拉选项（{@code #18 GET /api/suppliers/select}）—— 对齐 {@code openapi.yaml} 的 {@code SupplierOptionVO}。
 *
 * <p><b>只返回启用项</b>：它用于入库单往来对象下拉，开单下拉不能选到停用项
 * （与 {@code #17} 列表「停用也返回、前端置灰」是两种口径，别混用）。
 */
@Data
public class SupplierOptionVO implements Serializable {

    private static final long serialVersionUID = 1L;

    private Long id;

    private String supplierName;
}
