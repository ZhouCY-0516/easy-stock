package com.easystock.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.easystock.domain.entity.InvStock;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Select;
import org.apache.ibatis.annotations.Update;

import java.math.BigDecimal;

/**
 * 实时库存 {@code inv_stock} 数据访问。
 *
 * <p><b>{@link #selectForUpdate} 是并发安全的关键</b>：过账时先 {@code SELECT ... FOR UPDATE}
 * 把该商品的库存行锁住，再基于锁到的旧值算新均价、写回。没有这把行锁，
 * 两张入库单同时审核会各自读到同一个旧 {@code avg_cost}，后写的覆盖先写的 ——
 * 加权平均直接算错，而且错得毫无痕迹（库存数量可能还是对的）。
 *
 * <p><b>两套写入口径，别混用</b>：
 * <ul>
 *   <li>入库（M3）用 {@link #updateStockAfterInbound}：Service 算好三值整体覆盖，因为
 *       {@code avg_cost} 要按加权平均重算；</li>
 *   <li>出库（M4）用 {@link #deductStock}：<b>条件 UPDATE</b> 在库里完成扣减与重算，
 *       {@code quantity >= q} 命中 0 行即超卖，从根上堵住「先查再扣」的竞态。</li>
 * </ul>
 */
public interface InvStockMapper extends BaseMapper<InvStock> {

    /**
     * 按商品 id 取库存行并<b>加行锁</b>（必须在事务内调用，否则锁随即释放）。
     *
     * @return 库存行；商品没有库存行时返回 {@code null} —— 调用方应抛 409 而不是补建
     *         （M2 建档必建库存行，缺失就是数据异常，要露出来）
     */
    @Select("SELECT id, product_id, quantity, avg_cost, total_amount, version, update_time " +
            "  FROM inv_stock WHERE product_id = #{productId} FOR UPDATE")
    InvStock selectForUpdate(@Param("productId") Long productId);

    /**
     * 过账后写回库存三值（{@code quantity} / {@code avg_cost} / {@code total_amount}）。
     *
     * <p>三个值由 Service 用 {@code BigDecimal} 算好后整体覆盖，不做 SQL 里的
     * {@code quantity = quantity + ?} —— 因为 {@code total_amount} 必须按
     * {@code quantity × avg_cost} <b>重算</b>，增量式写法算不出来（且会累积舍入误差）。
     */
    @Update("UPDATE inv_stock SET quantity = #{quantity}, avg_cost = #{avgCost}, " +
            "       total_amount = #{totalAmount}, version = version + 1, update_time = NOW() " +
            " WHERE product_id = #{productId}")
    int updateStockAfterInbound(@Param("productId") Long productId,
                                @Param("quantity") BigDecimal quantity,
                                @Param("avgCost") BigDecimal avgCost,
                                @Param("totalAmount") BigDecimal totalAmount);

    /**
     * {@code #43} 出库的<b>原子条件扣减</b>（防超卖第一层，D58-1）。
     *
     * <p><b>三个条件缺一不可</b>：
     * <ul>
     *   <li>{@code quantity >= #{quantity}} —— 库存不够就一行不动，绝不允许扣成负数；</li>
     *   <li>{@code version = #{version}} —— CAS 兜底（调用方已先 {@code FOR UPDATE} 锁行，
     *       这条在锁内恒成立，留着是为了万一将来有人去掉锁，也不会静默写坏）；</li>
     *   <li>{@code product_id} —— 唯一键定位到那一行。</li>
     * </ul>
     * <b>影响行数为 0 即判定超卖/冲突</b>，由 Service 抛 409（BR-49-3：库存不够全系统只有 409 一种码）。
     *
     * <p><b>⚠ SET 子句的顺序是有讲究的，不能按「先改数量再算金额」的直觉写</b>：
     * MySQL 的 {@code UPDATE} 从左到右求值，<b>后面的表达式看到的是前面刚改过的值</b>。
     * 若写成 {@code SET quantity = quantity - q, total_amount = ROUND((quantity - q) * avg_cost, 4)}，
     * 第二个表达式里的 {@code quantity} 已经是 {@code 旧值 - q}，于是算出
     * {@code (旧值 - 2q) × 均价} —— 实测 {@code 200 出 85 × 19.0000} 会得到
     * <b>{@code -3230.0000}</b> 而不是 {@code 285.0000}，而且不报错。
     * 所以<b>必须先算 {@code total_amount}（此时 {@code quantity} 还是旧值），再改 {@code quantity}</b>。
     *
     * <p><b>为什么是「重算式」而不是「减式」</b>（D58-1）：出库不改 {@code avg_cost}，
     * {@code total_amount = (quantity − q) × avg_cost} 能继续保住
     * {@code quantity × avg_cost == total_amount} 这条恒等式；写成
     * {@code total_amount = total_amount − q × avg_cost} 会在 4 位精度上逐单累积残差，
     * 且库存出到 0 时会留下 {@code 0.0001} 的幽灵价值。
     *
     * @param productId 商品 id
     * @param quantity  本次出库数量（正数；写库时做减法）
     * @param version   调用方 {@code FOR UPDATE} 读到的版本号
     * @return 影响行数；{@code 0} 表示库存不足或版本已变，调用方必须抛 409 并整单回滚
     */
    @Update("UPDATE inv_stock " +
            "   SET total_amount = ROUND((quantity - #{quantity}) * avg_cost, 4), " +
            "       quantity = quantity - #{quantity}, " +
            "       version = version + 1, " +
            "       update_time = NOW() " +
            " WHERE product_id = #{productId} " +
            "   AND quantity >= #{quantity} " +
            "   AND version = #{version}")
    int deductStock(@Param("productId") Long productId,
                    @Param("quantity") BigDecimal quantity,
                    @Param("version") Integer version);

    /**
     * {@code #36} 入库冲销回滚库存：<b>三个最终值由 Service 在 Java 里算好后整体覆盖</b>。
     *
     * <p><b>为什么这里坚持「常量赋值」而不是「SQL 内做减法」</b>：
     * MySQL 的 {@code UPDATE} 从左到右求值，后面的表达式看到的是前面刚改过的值（D59-1，
     * {@link #deductStock} 的注释里有实测数字）。冲销要同时写 {@code quantity} /
     * {@code avg_cost} / {@code total_amount} 三个互相依赖的值，只要其中任何一个表达式引用列名，
     * 就重新落回那个坑里。这里直接把算好的常量绑进去，<b>顺序无关，也不可能算错</b>。
     *
     * <p>两个条件各管一件事，缺一不可：
     * <ul>
     *   <li>{@code version = #{version}} —— 调用方已 {@code FOR UPDATE} 锁行，锁内恒成立；
     *       留着是为了万一将来有人去掉锁，也不会静默写坏（与 {@link #deductStock} 同口径）；</li>
     *   <li>{@code quantity >= #{q}} —— <b>BR-RV-03 负库存闸门的库层兜底</b>。
     *       Service 已在锁内判过 {@code Q_B < 0}，这里再判一次是「可防御」而非「可信」：
     *       万一将来有人在 Service 里漏了那道闸，这一条会让 UPDATE 命中 0 行，而不是写进负数库存。</li>
     * </ul>
     *
     * @param quantity  冲销后的库存数量（{@code Q_B = 当前 − q}，已校验 ≥ 0）
     * @param avgCost   冲销后重算的均价（分母 ≤ 0 时传 0，4 位）
     * @param totalAmount 派生值 {@code quantity × avgCost}（4 位）
     * @param version   调用方锁内读到的版本号
     * @param q         本次冲销数量（正数，仅用于 {@code quantity >= q} 兜底）
     * @return 影响行数；{@code 0} 表示版本已变或库存不足以回滚，调用方抛 409 并整单回滚
     */
    @Update("UPDATE inv_stock " +
            "   SET quantity = #{quantity}, " +
            "       avg_cost = #{avgCost}, " +
            "       total_amount = #{totalAmount}, " +
            "       version = version + 1, " +
            "       update_time = NOW() " +
            " WHERE product_id = #{productId} " +
            "   AND version = #{version} " +
            "   AND quantity >= #{q}")
    int reverseStockInbound(@Param("productId") Long productId,
                            @Param("quantity") BigDecimal quantity,
                            @Param("avgCost") BigDecimal avgCost,
                            @Param("totalAmount") BigDecimal totalAmount,
                            @Param("version") Integer version,
                            @Param("q") BigDecimal q);

    /**
     * {@code #44} 出库冲销回滚库存：库存加回，<b>{@code avg_cost} 原样不动</b>（BR-RV-02）。
     *
     * <p>与 {@link #reverseStockInbound} 的唯一差别是<b>没有 {@code quantity >= q} 条件</b> ——
     * 加库存不存在「加成负数」的可能，BR-RV-03 的负库存闸门只对入库冲销有意义
     * （架构 §6.4.3：负库存闸门「仅入库冲销需要」）。
     * 硬塞一条会让语义变味，将来有人读到会以为出库冲销也可能冲成负库存。
     *
     * @param quantity    冲销后的库存数量（{@code Q_B = 当前 + q}）
     * @param avgCost     均价（出库冲销不重算，直接传当前值）
     * @param totalAmount 派生值 {@code quantity × avgCost}（4 位）
     */
    @Update("UPDATE inv_stock " +
            "   SET quantity = #{quantity}, " +
            "       avg_cost = #{avgCost}, " +
            "       total_amount = #{totalAmount}, " +
            "       version = version + 1, " +
            "       update_time = NOW() " +
            " WHERE product_id = #{productId} " +
            "   AND version = #{version}")
    int reverseStockOutbound(@Param("productId") Long productId,
                             @Param("quantity") BigDecimal quantity,
                             @Param("avgCost") BigDecimal avgCost,
                             @Param("totalAmount") BigDecimal totalAmount,
                             @Param("version") Integer version);

    // ==================== M6：盘点纠平（D13：均价原样保留） ====================

    /**
     * 盘盈：数量增加、总值按<b>原均价</b>派生，均价一列根本不参与赋值（不是"重算后碰巧相同"）。
     *
     * <p>三值全部由 Service 在 Java 里算好后按常量绑定（D59-1：MySQL UPDATE 从左到右求值，
     * 任何引用列名的表达式都可能读到刚被改过的值）。{@code version} 条件与
     * {@link #selectForUpdate} 的 FOR UPDATE 配合，双保险。
     */
    @Update("UPDATE inv_stock " +
            "   SET quantity = #{quantity}, " +
            "       avg_cost = #{avgCost}, " +
            "       total_amount = #{totalAmount}, " +
            "       version = version + 1, " +
            "       update_time = NOW() " +
            " WHERE product_id = #{productId} AND version = #{version}")
    int applyStocktakeProfit(@Param("productId") Long productId,
                             @Param("quantity") BigDecimal quantity,
                             @Param("avgCost") BigDecimal avgCost,
                             @Param("totalAmount") BigDecimal totalAmount,
                             @Param("version") Integer version);

    /**
     * 盘亏：比盘盈多一条 {@code quantity >= loss} 的库层兜底。
     *
     * <p>建单后若又有别的出库把库存拿走了，实盘数可能大于实时库存，
     * 此时绝不允许把库存扣成负数——命中 0 行由 Service 抛 409「请重新盘点」并整单回滚。
     */
    @Update("UPDATE inv_stock " +
            "   SET quantity = #{quantity}, " +
            "       avg_cost = #{avgCost}, " +
            "       total_amount = #{totalAmount}, " +
            "       version = version + 1, " +
            "       update_time = NOW() " +
            " WHERE product_id = #{productId} " +
            "   AND version = #{version} " +
            "   AND quantity >= #{loss}")
    int applyStocktakeLoss(@Param("productId") Long productId,
                           @Param("quantity") BigDecimal quantity,
                           @Param("avgCost") BigDecimal avgCost,
                           @Param("totalAmount") BigDecimal totalAmount,
                           @Param("version") Integer version,
                           @Param("loss") BigDecimal loss);
}
