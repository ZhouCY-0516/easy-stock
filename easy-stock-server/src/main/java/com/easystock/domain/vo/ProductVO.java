package com.easystock.domain.vo;

import com.fasterxml.jackson.annotation.JsonFormat;
import lombok.Data;

import java.io.Serializable;
import java.math.BigDecimal;
import java.time.LocalDateTime;

/**
 * 商品视图对象 —— 对齐 {@code openapi.yaml} 的 {@code ProductVO}。
 *
 * <p><b>两个派生字段</b>：
 * <ul>
 *   <li>{@code categoryName} —— 联 {@code base_category} 冗余，列表可直接渲染，前端不必再查一次；</li>
 *   <li>{@code quantity} —— LEFT JOIN {@code inv_stock} 的当前可用库存，
 *       <b>无库存记录时为 {@code 0}，不是 {@code null}</b>（契约与派单口径一致：
 *       前端要靠它判断是否超卖，null 会直接把比较逻辑搞崩）。</li>
 *   <li>{@code alertFlag} —— 由后端比对 {@code minStock} / {@code maxStock} 得出
 *       {@code LOW} / {@code HIGH} / {@code NORMAL}，前端不自己算（与 D32「业务结论后端下发」同理）。</li>
 * </ul>
 *
 * <p><b>精度</b>：{@code minStock} / {@code maxStock} 是 {@code decimal(14,3)}、
 * 价格是 {@code decimal(12,2)}，一律 {@code BigDecimal} 且<b>不做 {@code setScale}</b> ——
 * 库里存几位就下发几位，展示位数交给前端 {@code toFixed}。
 *
 * <p><b>D54（SALES 不下发参考进货价）</b>：{@code purchasePrice} 在
 * {@code roleCode == "SALES"} 时下发 {@code null}（<b>字段在、值为 null</b>，不是省略、不是 0），
 * 与 D45 同一手法，前端据此隐藏而不必猜。ADMIN / WAREHOUSE 照常返回数值。
 * 只裁这一个字段：{@code salePrice} / {@code minStock} / {@code maxStock} / {@code quantity} 一律不动。
 * 角色取自 {@code UserContext}（登录态），<b>绝不从请求参数取</b>（可伪造）。
 *
 * <p><b>D53（{@code barcode} / {@code imageUrl} 必须回传）</b>：这两个字段
 * {@code ProductDTO} 建单时能填，若 VO 不回传就成了数据黑洞 ——
 * 前端编辑时读到空值、二次保存会把库里的条码洗成空。{@code imageUrl} 只存外链/已有路径，
 * 本期不做图片上传。
 */
@Data
public class ProductVO implements Serializable {

    private static final long serialVersionUID = 1L;

    private Long id;

    private Long categoryId;

    /** 分类名称（联表冗余）。 */
    private String categoryName;

    private String productCode;

    private String productName;

    private String spec;

    private String unit;

    /** 商品条码（D53：建单可填，必须回传）。 */
    private String barcode;

    /** 图片地址（D53：外链/已有路径，本期不做上传）。 */
    private String imageUrl;

    /** 参考进货价（元）；SALES 角色下为 null（D54）。 */
    private BigDecimal purchasePrice;

    /** 参考销售价（元）。 */
    private BigDecimal salePrice;

    /** 安全库存下限。 */
    private BigDecimal minStock;

    /** 安全库存上限；0 / null 表示不做上限预警。 */
    private BigDecimal maxStock;

    /** 当前可用库存；无 inv_stock 记录时为 0。 */
    private BigDecimal quantity;

    /** NORMAL 正常 / LOW 低于下限 / HIGH 高于上限。 */
    private String alertFlag;

    /** 1 在售 / 0 停售。 */
    private Integer status;

    private String remark;

    @JsonFormat(pattern = "yyyy-MM-dd HH:mm:ss")
    private LocalDateTime createTime;
}
