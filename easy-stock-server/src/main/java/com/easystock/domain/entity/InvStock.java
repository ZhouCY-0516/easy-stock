package com.easystock.domain.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;

import java.io.Serializable;
import java.math.BigDecimal;
import java.time.LocalDateTime;

/**
 * 实时库存 {@code inv_stock} 实体 —— 当前可用库存的<b>快照表</b>（不是台账，台账是 {@code inv_transaction}）。
 *
 * <p><b>三个数值必须永远满足恒等式</b>（D15）：{@code quantity × avgCost == totalAmount}。
 * 之所以能成立，是因为 {@code totalAmount} 是 {@code DECIMAL(14,4)}（4 位）、
 * {@code avgCost} 也是 4 位，乘积存得下、不丢精度。所以：
 * <ul>
 *   <li>{@code totalAmount} <b>每次用 {@code quantity × avgCost} 重算</b>，禁止增量加减
 *       （增量会在 4 位精度上累积误差，最终恒等式对不上）；</li>
 *   <li>不要为了「对齐单据金额」去调整它 —— 单据金额是实付口径（2 位），两者本就不等。</li>
 * </ul>
 *
 * <p><b>{@code quantity = 0} 时 {@code avgCost} 保留最后一次加权均价</b>（主理人裁定 A）：
 * 盘盈要按当前单位成本计价，清零会导致「盘盈入库零成本 → 库存金额不增 → 后续毛利虚高」的账务错误。
 * {@code totalAmount} 此时自然是 0（{@code 0 × 19.0000 = 0.0000}），账仍然自洽。
 *
 * <p><b>主键策略</b>：{@code AUTO_INCREMENT}，显式 {@code IdType.AUTO}。
 * <b>无逻辑删除</b>：库存行随商品建档而生，商品软删后本行留着（无害，且有历史价值）。
 */
@Data
@TableName("inv_stock")
public class InvStock implements Serializable {

    private static final long serialVersionUID = 1L;

    @TableId(value = "id", type = IdType.AUTO)
    private Long id;

    /** 商品 id，{@code uk_product_id} 唯一 —— 一个商品只有一行。 */
    private Long productId;

    /** 当前可用库存（3 位小数）。 */
    private BigDecimal quantity;

    /** 移动加权平均成本（4 位小数）。 */
    private BigDecimal avgCost;

    /** 库存总值 = quantity × avgCost（4 位小数）。 */
    private BigDecimal totalAmount;

    /** 手工版本号（乐观锁备用）；M3 过账用行锁而非版本号，仍照常 +1 便于排查。 */
    private Integer version;

    private LocalDateTime updateTime;
}
