package com.easystock.domain.dto;

import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import lombok.Data;

import java.io.Serializable;
import java.math.BigDecimal;

/**
 * 商品新增 / 修改入参（{@code #14 POST} / {@code #15 PUT}）。
 *
 * <p>字段对齐 {@code openapi.yaml} 的 {@code components.schemas.ProductDTO}，
 * required：{@code productCode} / {@code productName} / {@code categoryId} /
 * {@code unit} / {@code purchasePrice} / {@code salePrice} / {@code minStock}。
 *
 * <p><b>D21（单价允许 0，不允许负数与空）</b>：{@code purchasePrice} / {@code salePrice}
 * 用 {@code @DecimalMin("0")} 而不是 {@code @DecimalMin("0.01")}。
 * 0 元用于赠品、随单附送、0 元出库等真实场景；把「必须 > 0」当硬校验是过度约束。
 *
 * <p><b>D47</b>：{@code categoryId} 用 {@code String} 接收（前端 TS 是 string）。
 */
@Data
public class ProductDTO implements Serializable {

    private static final long serialVersionUID = 1L;

    @NotBlank(message = "请填写商品编码")
    @Size(max = 50, message = "长度不能超过 50")
    private String productCode;

    @NotBlank(message = "请填写商品名称")
    @Size(max = 200, message = "长度不能超过 200")
    private String productName;

    /** 所属分类 id，必填。 */
    @NotBlank(message = "请选择商品分类")
    private String categoryId;

    @Size(max = 100, message = "长度不能超过 100")
    private String spec;

    @NotBlank(message = "请填写单位")
    @Size(max = 20, message = "长度不能超过 20")
    private String unit;

    /** 参考进货价，必填，>= 0（D21：允许 0，不允许负数）。 */
    @NotNull(message = "请填写参考进货价")
    @DecimalMin(value = "0", message = "不能为负数")
    private BigDecimal purchasePrice;

    /** 参考销售价，必填，>= 0。 */
    @NotNull(message = "请填写参考销售价")
    @DecimalMin(value = "0", message = "不能为负数")
    private BigDecimal salePrice;

    /** 安全库存下限，必填，>= 0。 */
    @NotNull(message = "请填写安全库存下限")
    @DecimalMin(value = "0", message = "不能为负数")
    private BigDecimal minStock;

    /** 安全库存上限，可选；> 0 才做上限预警。 */
    @DecimalMin(value = "0", message = "不能为负数")
    private BigDecimal maxStock;

    @Size(max = 50, message = "长度不能超过 50")
    private String barcode;

    @Size(max = 255, message = "长度不能超过 255")
    private String imageUrl;

    /** 1 在售 / 0 停售。 */
    private Integer status;

    @Size(max = 255, message = "长度不能超过 255")
    private String remark;
}
