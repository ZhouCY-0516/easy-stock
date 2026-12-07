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
 * 客户表 {@code base_customer} 实体。
 *
 * <p>字段逐个对齐 {@code docs/sql/schema.sql} 的 base_customer DDL。
 * 与 {@link BaseSupplier} <b>高度同构</b>：本表多一个 {@code level}（客户等级 1-5），
 * 供应商多一个 {@code bankAccount}，其余字段一一对应。
 *
 * <p><b>主键策略</b>：{@code AUTO_INCREMENT}，显式 {@code IdType.AUTO} 覆盖全局雪花配置。
 */
@Data
@TableName("base_customer")
public class BaseCustomer implements Serializable {

    private static final long serialVersionUID = 1L;

    @TableId(value = "id", type = IdType.AUTO)
    private Long id;

    /** 客户编码，唯一（uk_customer_code）。 */
    private String customerCode;

    private String customerName;

    /** 联系人。 */
    private String contact;

    private String phone;

    private String address;

    private String email;

    /** 客户等级 1-5（可选）。 */
    private Integer level;

    /** 1 启用 / 0 停用。 */
    private Integer status;

    private String remark;

    private LocalDateTime createTime;

    private LocalDateTime updateTime;

    @TableLogic
    @TableField("del_flag")
    private Integer delFlag;
}
