package com.easystock.domain.vo;

import com.fasterxml.jackson.annotation.JsonFormat;
import lombok.Data;

import java.io.Serializable;
import java.time.LocalDateTime;

/**
 * 客户视图对象 —— 对齐 {@code openapi.yaml} 的 {@code CustomerVO}。
 *
 * <p>与 {@link SupplierVO} 同构：本表多一个 {@code level}，供应商多一个 {@code bankAccount}。
 */
@Data
public class CustomerVO implements Serializable {

    private static final long serialVersionUID = 1L;

    private Long id;

    private String customerCode;

    private String customerName;

    private String contact;

    private String phone;

    private String address;

    private String email;

    /** 客户等级 1-5（可选）；未填为 null，不兜底成 0（D45 精神：无值就是 null）。 */
    private Integer level;

    /** 1 启用 / 0 停用。 */
    private Integer status;

    private String remark;

    @JsonFormat(pattern = "yyyy-MM-dd HH:mm:ss")
    private LocalDateTime createTime;
}
