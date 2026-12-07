package com.easystock.domain.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;

import java.io.Serializable;
import java.math.BigDecimal;

/**
 * 单据明细 {@code biz_order_item} 实体（三类单据共用，D6）。
 *
 * <p><b>没有 {@code del_flag}</b>（决策 D11）：明细随主单走 —— 主单逻辑删除后，
 * 明细靠 {@code order_id} 就查不到了，再给明细加一列只会让「哪些明细算数」多一种可能。
 * 因此本表<b>不能</b>用 MP 的逻辑删除，删除明细一律用物理 {@code DELETE}（见 {@code #32} 整体替换）。
 *
 * <p><b>三个价格字段各有各的用途，别混</b>：
 * <ul>
 *   <li>{@code unitPrice} —— 本单成交单价（入库=进货价），实付口径；</li>
 *   <li>{@code amount} —— {@code unitPrice × quantity}，2 位，实付口径；</li>
 *   <li>{@code unitCost} —— <b>过账瞬间的结存均价快照</b>（{@code DECIMAL(12,4)}），
 *       成本口径。它一旦写入就<b>不可变</b>：修改只允许草稿态（草稿还没过账，自然是 null），
 *       冲销是「新增反向流水 + 改状态」，也不碰它。否则历史单据的成本会被追溯改写。</li>
 * </ul>
 *
 * <p>{@code bookQuantity} / {@code diffQuantity} 只有盘点单用，M3 一律写 0。
 */
@Data
@TableName("biz_order_item")
public class BizOrderItem implements Serializable {

    private static final long serialVersionUID = 1L;

    @TableId(value = "id", type = IdType.AUTO)
    private Long id;

    private Long orderId;

    private Long productId;

    /** 商品名称快照 —— 商品改名不污染历史单据。 */
    private String productName;

    /**
     * 规格快照（D57）。
     *
     * <p><b>为什么必须快照</b>：若这一列存「当前值」而 {@code productName} 存快照，
     * 商品从「A4复印纸/规格 A4」改成「A4复印纸/规格 A3」后，历史单据会渲染出
     * 「A4复印纸 ｜ 规格 A3」这种自相矛盾的一行 —— 名字是旧的、规格是新的。
     * 行内一致性比「少加两列」重要。
     */
    private String spec;

    /** 计量单位快照（D57，同上）。 */
    private String unit;

    private BigDecimal unitPrice;

    private BigDecimal quantity;

    private BigDecimal amount;

    /** 账面数量（仅盘点单）。 */
    private BigDecimal bookQuantity;

    /** 差异数量（仅盘点单）。 */
    private BigDecimal diffQuantity;

    /** 结存均价快照（过账时写入，4 位）；草稿态为 null。 */
    private BigDecimal unitCost;

    private String remark;

    private Integer sort;
}
