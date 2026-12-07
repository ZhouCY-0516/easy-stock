package com.easystock.domain.dto;

import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import lombok.Data;

import java.io.Serializable;

/**
 * 客户新增 / 修改入参（{@code #26 POST} / {@code #27 PUT}）。
 *
 * <p>字段对齐 {@code openapi.yaml} 的 {@code components.schemas.CustomerDTO}，
 * required：{@code customerCode} / {@code customerName}。
 *
 * <p>与 {@link SupplierDTO} 的差别：多一个 {@code level}（客户等级 1-5，可选）、
 * 少一个 {@code bankAccount}。
 */
@Data
public class CustomerDTO implements Serializable {

    private static final long serialVersionUID = 1L;

    @NotBlank(message = "请填写客户编码")
    @Size(max = 50, message = "长度不能超过 50")
    private String customerCode;

    @NotBlank(message = "请填写客户名称")
    @Size(max = 100, message = "长度不能超过 100")
    private String customerName;

    private String contact;

    @Size(max = 20, message = "长度不能超过 20")
    private String phone;

    private String address;

    private String email;

    /** 客户等级 1-5（可选）。 */
    @Min(value = 1, message = "只能为 1-5")
    @Max(value = 5, message = "只能为 1-5")
    private Integer level;

    /** 1 启用 / 0 停用。 */
    private Integer status;

    @Size(max = 255, message = "长度不能超过 255")
    private String remark;
}
