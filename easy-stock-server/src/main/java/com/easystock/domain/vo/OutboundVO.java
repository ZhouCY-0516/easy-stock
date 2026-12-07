package com.easystock.domain.vo;

import com.fasterxml.jackson.annotation.JsonFormat;
import lombok.Data;

import java.io.Serializable;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;

/**
 * 出库单视图对象 —— 对齐 {@code openapi.yaml} 的 {@code OutboundVO}。
 *
 * <p>与 {@code InboundVO} 的差别：
 * <ul>
 *   <li>往来对象是客户（{@code customerId} / {@code customerName}）；</li>
 *   <li>多两个<b>成本口径</b>字段 {@code costAmount} / {@code grossProfit}（D58）；</li>
 *   <li>明细行的 {@code unitCost} 也属成本口径，同样只给 ADMIN。</li>
 * </ul>
 *
 * <p><b>三个成本字段的可见性（D58-4）</b>：非 ADMIN 一律 {@code null}，<b>不是 0</b>。
 * 判定依据是 {@code UserContext.getRoleCode()}，不是前端传参 —— 请求参数可以伪造。
 * 前端纪律：非 ADMIN 整列不渲染；ADMIN 下遇 null 渲染 {@code —}。
 *
 * <p><b>{@code costAmount} / {@code grossProfit} 未过账时天然是 null</b>
 * （{@code biz_order.cost_amount} 列默认 NULL，只有审核通过那一刻才写）——
 * 草稿单也是「ADMIN 但拿到 null」的合法场景，前端必须扛得住。
 *
 * <p><b>{@code items} 的两种形态</b>：列表（{@code #37}）为 {@code null}，
 * 详情（{@code #38}）返回完整明细。前端靠 {@code items === null} 判断「这是列表数据」，
 * 所以这里<b>不能</b>把 null 兜底成 {@code []}。
 *
 * <p><b>D55</b>：金额一律 {@code BigDecimal}，{@code itemCount} / {@code status} 用
 * {@code Integer}，只有 ID 语义字段用 {@code Long}（D47 转字符串）。
 */
@Data
public class OutboundVO implements Serializable {

    private static final long serialVersionUID = 1L;

    private Long id;

    /** 单据编号，规则 {@code CK + yyyyMMdd + 6 位流水}。 */
    private String orderNo;

    /** 客户 id（{@code biz_order.partner_id}）。 */
    private Long customerId;

    /** 客户名称（联表取的当前名称，不是快照）。 */
    private String customerName;

    /** 单据日期，格式 {@code yyyy-MM-dd}。 */
    @JsonFormat(pattern = "yyyy-MM-dd")
    private LocalDate orderDate;

    /** 明细数量合计（冗余字段）。 */
    private BigDecimal totalQuantity;

    /**
     * 商品<b>种类数</b>（{@code COUNT(DISTINCT product_id)}），<b>不是明细行数</b>。
     *
     * <p>与 {@code InboundVO.itemCount} 同口径（D58-2 / D57-4）：同一商品分两行不同单价出库
     * 算 <b>1 种</b>。列表的 {@code items} 恒为 null，前端算不出来，只能后端下发。
     *
     * <p><b>D55</b>：{@code Integer}，不是 {@code Long}（否则会被 D47 转成字符串）。
     */
    private Integer itemCount;

    /** 销售总额（2 位）。 */
    private BigDecimal totalAmount;

    private BigDecimal discountAmount;

    /** 应收金额 = totalAmount − discountAmount。 */
    private BigDecimal payableAmount;

    /** 0 草稿 / 1 待审核 / 2 已完成 / 3 已冲销。 */
    private Integer status;

    /** D22 统一下发的状态文案；{@code 2} 是「已完成」。 */
    private String statusLabel;

    /** 出库成本额 = Σ(quantity × unitCost)，2 位；<b>仅 ADMIN</b>，未过账为 null。 */
    private BigDecimal costAmount;

    /** 毛利 = payableAmount − costAmount；<b>仅 ADMIN</b>，未过账为 null。 */
    private BigDecimal grossProfit;

    /**
     * 毛利率 = grossProfit ÷ payableAmount，0–1 小数、4 位 HALF_UP（如 0.2692 = 26.92%）。
     *
     * <p><b>后端算好下发</b>（开发约定第 7 条）：原先 P09 在前端用两个字段自除，
     * 属「业务结论在前端算」，用户裁定方案 1 改为后端补字段、前端只读。
     *
     * <p>两种 null 不能混：非 ADMIN 一律 null（与 grossProfit 同步裁剪，BR-70-4 禁止 0 兜底）；
     * ADMIN 下未过账（grossProfit 本身为 null）也为 null。
     * 分母 ≤ 0 时按 openapi:2228「除零返回 0」处理，下发 {@code 0.0000}——
     * 这是契约明文规定的数值口径，不是「无权限兜底」，与 BR-70-4 不冲突。
     */
    private BigDecimal grossProfitRate;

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
    private List<OutboundItemVO> items;
}
