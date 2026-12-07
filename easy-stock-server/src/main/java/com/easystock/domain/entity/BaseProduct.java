package com.easystock.domain.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableField;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableLogic;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;

import java.io.Serializable;
import java.math.BigDecimal;
import java.time.LocalDateTime;

/**
 * 商品表 {@code base_product} 实体（预警阈值直接放本表，不单独建规则表）。
 *
 * <p>字段逐个对齐 {@code docs/sql/schema.sql} 的 base_product DDL。
 *
 * <p><b>主键策略</b>：{@code AUTO_INCREMENT}，显式 {@code IdType.AUTO} 覆盖全局雪花配置（M1 已踩过的坑）。
 *
 * <p><b>精度（D12 / D15 相关）</b>：{@code minStock} / {@code maxStock} 是 {@code decimal(14,3)}，
 * {@code purchasePrice} / {@code salePrice} 是 {@code decimal(12,2)}，一律用 {@code BigDecimal}。
 * <b>Service 里禁止 {@code setScale} 强行改精度</b> —— 库里存几位就下发几位，
 * 交由前端 {@code toFixed} 决定展示位数；强行改会在演示现场与库值对不上。
 */
@Data
@TableName("base_product")
public class BaseProduct implements Serializable {

    private static final long serialVersionUID = 1L;

    @TableId(value = "id", type = IdType.AUTO)
    private Long id;

    /** 分类 ID（逻辑外键 → base_category.id）。 */
    private Long categoryId;

    /** 商品编码，唯一（uk_product_code）。 */
    private String productCode;

    private String productName;

    /** 规格型号。 */
    private String spec;

    /** 单位（个/箱/kg）。 */
    private String unit;

    private String barcode;

    /** 参考进货价（元）。 */
    private BigDecimal purchasePrice;

    /** 参考销售价（元）。 */
    private BigDecimal salePrice;

    /** 安全库存下限，低于触发 LOW 预警。 */
    private BigDecimal minStock;

    /** 安全库存上限，高于触发 HIGH 预警；0 表示不做上限预警。 */
    private BigDecimal maxStock;

    /** 1 在售 / 0 停售（停售不可开单）。 */
    private Integer status;

    private String imageUrl;

    private String remark;

    private LocalDateTime createTime;

    private LocalDateTime updateTime;

    @TableLogic
    @TableField("del_flag")
    private Integer delFlag;
}
