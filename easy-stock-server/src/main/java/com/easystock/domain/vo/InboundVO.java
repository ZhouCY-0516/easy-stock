package com.easystock.domain.vo;

import com.fasterxml.jackson.annotation.JsonFormat;
import lombok.Data;

import java.io.Serializable;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;

/**
 * 入库单视图对象 —— 对齐 {@code openapi.yaml} 的 {@code InboundVO}。
 *
 * <p><b>{@code statusLabel} 由后端下发</b>（D22）：{@code 2} 必须显示「已完成」而不是「已审核」，
 * 取值来自 {@code OrderStatusEnum.getUiLabel()}。前端<b>优先渲染该字段</b>，
 * 取不到才回落本地映射 —— 前后端各写一套映射，迟早有一天两边不一致。
 *
 * <p><b>{@code items} 的两种形态</b>：列表接口（{@code #29}）为减体积下发 {@code null}；
 * 详情接口（{@code #30}）返回完整明细。前端要靠「{@code items === null}」判断
 * 「这是列表数据，别当详情用」，所以这里<b>不能</b>把 null 兜底成 {@code []}。
 *
 * <p><b>D55</b>：数量 / 金额一律 {@code BigDecimal}，状态用 {@code Integer}，
 * 只有 ID 语义字段用 {@code Long}（D47 转字符串）。
 */
@Data
public class InboundVO implements Serializable {

    private static final long serialVersionUID = 1L;

    private Long id;

    /** 单据编号，规则 {@code RK + yyyyMMdd + 6 位流水}。 */
    private String orderNo;

    /** 供应商 id（{@code biz_order.partner_id}）。 */
    private Long supplierId;

    /** 供应商名称（联表取的当前名称，不是快照）。 */
    private String supplierName;

    /** 单据日期，格式 {@code yyyy-MM-dd}。 */
    @JsonFormat(pattern = "yyyy-MM-dd")
    private LocalDate orderDate;

    /** 明细数量合计（冗余字段）。 */
    private BigDecimal totalQuantity;

    /**
     * 商品<b>种类数</b>（{@code COUNT(DISTINCT product_id)}），<b>不是明细行数</b>。
     *
     * <p>为什么按去重算：同一商品允许分两行不同单价入库（如 10 件 @18、5 件 @20），
     * 那种情况是「1 种商品 2 行」。开单页底部显示「合计 N 种商品」，
     * 记录表这一列必须同口径 —— 否则「开单页说 1 种、记录页说 2 种」，用户会以为哪边有 bug。
     *
     * <p>为什么不能用 {@code totalQuantity} 推：那是数量合计，与种类数是两回事。
     * 列表接口的 {@code items} 恒为 null，前端算不出来，所以必须后端下发。
     *
     * <p><b>D55</b>：{@code Integer}，不是 {@code Long}（否则会被 D47 转成字符串）。
     */
    private Integer itemCount;

    /** 明细金额合计（实付口径，2 位）。 */
    private BigDecimal totalAmount;

    private BigDecimal discountAmount;

    /** 应付金额 = totalAmount − discountAmount。 */
    private BigDecimal payableAmount;

    /** 0 草稿 / 1 待审核 / 2 已完成 / 3 已冲销。 */
    private Integer status;

    /** D22 统一下发的状态文案；{@code 2} 是「已完成」。 */
    private String statusLabel;

    /** 制单人姓名；制单人账号被删时仍显示（联表不带 del_flag 过滤）。 */
    private String createByName;

    @JsonFormat(pattern = "yyyy-MM-dd HH:mm:ss")
    private LocalDateTime createTime;

    /** 审核人姓名；未审核（含被驳回回到草稿）为 null。 */
    private String auditByName;

    @JsonFormat(pattern = "yyyy-MM-dd HH:mm:ss")
    private LocalDateTime auditTime;

    private String remark;

    /** 明细；<b>列表接口为 null</b>，仅详情接口返回。 */
    private List<InboundItemVO> items;
}
