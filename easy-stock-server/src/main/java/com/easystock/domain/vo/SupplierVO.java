package com.easystock.domain.vo;

import com.fasterxml.jackson.annotation.JsonFormat;
import lombok.Data;

import java.io.Serializable;
import java.time.LocalDateTime;

/**
 * 供应商视图对象 —— 对齐 {@code openapi.yaml} 的 {@code SupplierVO}。
 *
 * <p>与 {@link CustomerVO} 同构：客户多一个 {@code level}，供应商多一个 {@code bankAccount}。
 */
@Data
public class SupplierVO implements Serializable {

    private static final long serialVersionUID = 1L;

    private Long id;

    private String supplierCode;

    private String supplierName;

    private String contact;

    private String phone;

    private String address;

    private String email;

    /** 银行账号，用于付款备注核对。 */
    private String bankAccount;

    /** 1 启用 / 0 停用。 */
    private Integer status;

    private String remark;

    @JsonFormat(pattern = "yyyy-MM-dd HH:mm:ss")
    private LocalDateTime createTime;
}
