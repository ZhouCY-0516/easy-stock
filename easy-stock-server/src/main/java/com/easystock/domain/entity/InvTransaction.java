package com.easystock.domain.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;

import java.io.Serializable;
import java.math.BigDecimal;
import java.time.LocalDateTime;

/**
 * 库存流水 {@code inv_transaction} 实体 —— <b>台账，唯一真相</b>。
 *
 * <p><b>只追加，禁止 UPDATE / DELETE</b>（架构 §2.1 数据层禁止项）。
 * 因此本实体没有 {@code updateTime}，也没有 {@code delFlag}：一条流水写错了只能靠反向流水冲销，
 * 不能改、不能删。
 *
 * <p><b>M3 写入口径（主理人定死，极易写错）</b>：
 * <ul>
 *   <li>{@code quantity} —— 入库为正（{@code +q}），有符号；</li>
 *   <li>{@code unitCost} —— <b>变动后的结存均价</b>（{@code newCost}），<b>不是</b>本次入库单价。
 *       记入库单价的话，流水页永远看不到「均价从 18 变成 19」这个本项目最核心的演示点；
 *       入库单价存在 {@code biz_order_item.unit_price} 里，两个数在不同表、各有各的用途；</li>
 *   <li>{@code amount} —— <b>库存总值的本次增量</b>（{@code newTotal − oldTotal}），
 *       这样「流水金额合计 == 当前库存总值」这条性质成立，答辩时可讲。</li>
 * </ul>
 *
 * <p><b>精度（D57）</b>：{@code amount} 已从 {@code DECIMAL(12,2)} 改为 {@code DECIMAL(14,4)}，
 * 与 {@code inv_stock.totalAmount} 同精度 —— 于是 {@code SUM(amount) == total_amount}
 * 是<b>严格恒等</b>，不是「整数价场景下成立」。写入时<b>禁止</b> {@code setScale(2)}：
 * 一旦截到 2 位，均价除不尽时（{@code 43/7 = 6.1429}）恒等式当场破功。
 * 页面展示保留 2 位是前端的事（存储高精度、展示低精度，同 D12/D15 手法）。
 */
@Data
@TableName("inv_transaction")
public class InvTransaction implements Serializable {

    private static final long serialVersionUID = 1L;

    @TableId(value = "id", type = IdType.AUTO)
    private Long id;

    private Long productId;

    /** INBOUND / OUTBOUND / STOCKTAKE_PROFIT / STOCKTAKE_LOSS / REVERSE，见 {@code BizTypeEnum}。 */
    private String bizType;

    /** 来源单据 id；冲销流水仍指向<b>原单据</b>，保证溯源链完整。 */
    private Long bizOrderId;

    /** 来源单据号快照（单据被改名/删号也能读）。 */
    private String bizOrderNo;

    /** 变动数量（有符号：入库为正、出库为负）。 */
    private BigDecimal quantity;

    /** 变动前结存。 */
    private BigDecimal beforeQuantity;

    /** 变动后结存。 */
    private BigDecimal afterQuantity;

    /** 本次变动的结存单价（= 变动后的 avg_cost），4 位。 */
    private BigDecimal unitCost;

    /** 本次变动的库存总值增量（= afterTotal − beforeTotal），4 位（D57）。 */
    private BigDecimal amount;

    /** 操作人 = 单据审核人（BR-51-6 / D35），不是制单人。 */
    private Long createBy;

    private LocalDateTime createTime;
}
