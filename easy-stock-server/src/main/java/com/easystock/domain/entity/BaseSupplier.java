package com.easystock.domain.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableField;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableLogic;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;

import java.io.Serializable;
import java.time.LocalDateTime;

/**
 * 供应商表 {@code base_supplier} 实体。
 *
 * <p>字段逐个对齐 {@code docs/sql/schema.sql} 的 base_supplier DDL。
 * 与 {@code base_customer} <b>高度同构</b>：客户表多一个 {@code level}（客户等级），其余字段一一对应。
 *
 * <p><b>主键策略</b>：{@code AUTO_INCREMENT}，显式 {@code IdType.AUTO} 覆盖全局雪花配置。
 */
@Data
@TableName("base_supplier")
public class BaseSupplier implements Serializable {

    private static final long serialVersionUID = 1L;

    @TableId(value = "id", type = IdType.AUTO)
    private Long id;

    /** 供应商编码，唯一（uk_supplier_code）。 */
    private String supplierCode;

    private String supplierName;

    /** 联系人。 */
    private String contact;

    private String phone;

    private String address;

    private String email;

    /** 银行账号，用于付款备注核对。 */
    private String bankAccount;

    /** 1 启用 / 0 停用。 */
    private Integer status;

    private String remark;

    private LocalDateTime createTime;

    private LocalDateTime updateTime;

    @TableLogic
    @TableField("del_flag")
    private Integer delFlag;
}
