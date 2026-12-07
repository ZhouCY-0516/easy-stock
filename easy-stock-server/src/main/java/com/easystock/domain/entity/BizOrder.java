package com.easystock.domain.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableField;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableLogic;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;

import java.io.Serializable;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;

/**
 * 单据主表 {@code biz_order} 实体 —— 三类单据（入库 / 出库 / 盘点）共用的「单据头」（D6）。
 *
 * <p>M3 只用到 {@code order_type = 'INBOUND'} 这一支；{@code partner_type} 固定写
 * {@code 'SUPPLIER'}、{@code partner_id} 存供应商 id。出库 / 盘点由后续模块复用同一张表，
 * 用 {@code order_type} 区分语义（架构 §9.2：状态机、单号生成器、审核逻辑只写一套）。
 *
 * <p><b>金额双口径（不要混）</b>：
 * <ul>
 *   <li>{@code totalAmount}（{@code DECIMAL(12,2)}）—— 明细金额合计，<b>实付口径</b>；</li>
 *   <li>{@code payableAmount} = {@code totalAmount - discountAmount}，同样是实付口径；</li>
 *   <li>库存侧的「库存价值」在 {@code inv_stock.total_amount}（{@code DECIMAL(14,4)}），
 *       两者<b>本来就不相等</b>，禁止互相对齐（D15）。</li>
 * </ul>
 *
 * <p><b>主键策略</b>：{@code AUTO_INCREMENT}，显式 {@code IdType.AUTO} 覆盖全局雪花配置。
 * <b>逻辑删除</b>：{@code del_flag}（仅草稿可删，见 #33）。
 */
@Data
@TableName("biz_order")
public class BizOrder implements Serializable {

    private static final long serialVersionUID = 1L;

    @TableId(value = "id", type = IdType.AUTO)
    private Long id;

    /** INBOUND / OUTBOUND / STOCKTAKE，见 {@code OrderTypeEnum}。 */
    private String orderType;

    /** 单据编号：{@code RK + yyyyMMdd + 6 位流水}，{@code uk_order_no} 唯一。 */
    private String orderNo;

    /** SUPPLIER / CUSTOMER / NONE（盘点单）。入库单固定 SUPPLIER。 */
    private String partnerType;

    /** 往来对象 id（入库=供应商 id）。 */
    private Long partnerId;

    /** 单据日期（业务日期，不是录入时间 —— 列表排序以它为准）。 */
    private LocalDate orderDate;

    /** 明细数量合计，冗余存储避免列表页每行再聚合一次。 */
    private BigDecimal totalQuantity;

    /** 明细金额合计（实付口径，2 位小数）。 */
    private BigDecimal totalAmount;

    /** 整单优惠金额。 */
    private BigDecimal discountAmount;

    /** 应付/应收 = totalAmount - discountAmount。 */
    private BigDecimal payableAmount;

    /**
     * 出库成本额 = Σ(明细 {@code quantity × unit_cost})，<b>出库审核过账时写入</b>（D58）。
     *
     * <p><b>NULL 有语义</b>：草稿 / 待审核 / 被驳回的单据尚未过账，成本额<b>不存在</b>，
     * 因此列默认 NULL 而不是 0 —— 0 会被渲染成「成本 0.00、毛利 100%」，
     * 那是彻头彻尾的假数据（D58-4：前端遇 null 渲染 {@code —}，遇 0 会当真）。
     *
     * <p>入库单不使用该字段（入库成本进的是 {@code inv_stock.avg_cost}，不在单据头上）。
     */
    private BigDecimal costAmount;

    /** 毛利 = {@code payableAmount - costAmount}，同样只在出库过账时写入；未过账为 NULL（D58）。 */
    private BigDecimal grossProfit;

    /** 0 草稿 / 1 待审核 / 2 已审核（UI「已完成」）/ 3 已冲销，见 {@code OrderStatusEnum}。 */
    private Integer status;

    /** 预留：订单生成出入库单的追溯链，M3 不使用。 */
    private Long sourceOrderId;

    /**
     * 盘点分类（仅 STOCKTAKE 使用）；全盘为 null。
     *
     * <p>M6 新增列：{@code StocktakeVO.categoryId} 要求详情回显建单时的分类，
     * 而 partner_id 固定 0、source_order_id 另有语义，都不能挪作它用，
     * 因此在统一单据主表上加一列可空字段（而非另建盘点主表，D6 统一单据模型）。
     */
    private Long categoryId;

    /** 制单人（D16 内控：制单人不得审核自己的单）。 */
    private Long createBy;

    /** 审核人；驳回时<b>不写</b>（驳回后回到草稿态，写上去会让 VO 的「审核人」误导）。 */
    private Long auditBy;

    private LocalDateTime auditTime;

    /** 审核 / 驳回意见；驳回时必填。 */
    private String auditRemark;

    private String remark;

    private LocalDateTime createTime;

    private LocalDateTime updateTime;

    @TableLogic
    @TableField("del_flag")
    private Integer delFlag;
}
