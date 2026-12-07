package com.easystock.domain.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import lombok.Data;

import java.io.Serializable;

/**
 * 供应商新增 / 修改入参（{@code #20 POST} / {@code #21 PUT}）。
 *
 * <p>字段对齐 {@code openapi.yaml} 的 {@code components.schemas.SupplierDTO}，
 * required：{@code supplierCode} / {@code supplierName}。
 */
@Data
public class SupplierDTO implements Serializable {

    private static final long serialVersionUID = 1L;

    @NotBlank(message = "请填写供应商编码")
    @Size(max = 50, message = "长度不能超过 50")
    private String supplierCode;

    @NotBlank(message = "请填写供应商名称")
    @Size(max = 100, message = "长度不能超过 100")
    private String supplierName;

    private String contact;

    @Size(max = 20, message = "长度不能超过 20")
    private String phone;

    private String address;

    private String email;

    /** 银行账号，用于付款备注核对。 */
    private String bankAccount;

    /** 1 启用 / 0 停用。 */
    private Integer status;

    @Size(max = 255, message = "长度不能超过 255")
    private String remark;
}
