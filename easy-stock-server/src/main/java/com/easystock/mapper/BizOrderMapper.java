package com.easystock.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.baomidou.mybatisplus.core.metadata.IPage;
import com.easystock.domain.entity.BizOrder;
import com.easystock.domain.vo.InboundVO;
import com.easystock.domain.vo.OutboundVO;
import com.easystock.domain.vo.StocktakeVO;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Select;
import org.apache.ibatis.annotations.Update;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;

/**
 * 单据主表 {@code biz_order} 数据访问。
 *
 * <p>列表 / 详情要联 {@code base_supplier}（供应商名）与 {@code sys_user}（制单人 / 审核人姓名），
 * 写在 {@code resources/mapper/BizOrderMapper.xml}（README §七：联表聚合写 XML）。
 *
 * <p><b>状态流转一律用带 {@code status} 条件的 UPDATE</b>（{@link #submit} / {@link #approve} /
 * {@link #reject} / {@link #deleteDraft}）：命中 0 行即表示「状态已不是我期望的那个」，
 * Service 据此抛 409。先 SELECT 再 UPDATE 会在两个请求之间留出竞态窗口 ——
 * 两个人同时点审核，库存就会被过账两次。
 */
public interface BizOrderMapper extends BaseMapper<BizOrder> {

    /** {@code #29} 入库单分页列表（不含明细，{@code items} 恒 null）。 */
    IPage<InboundVO> selectInboundPage(IPage<InboundVO> page,
                                       @Param("statuses") List<Integer> statuses,
                                       @Param("supplierId") Long supplierId,
                                       @Param("keyword") String keyword,
                                       @Param("startDate") LocalDate startDate,
                                       @Param("endDate") LocalDate endDate);

    /** {@code #30} 入库单详情（单头；明细由 {@code BizOrderItemMapper} 另查）。 */
    InboundVO selectInboundVOById(@Param("id") Long id);

    /** {@code #37} 出库单分页列表（不含明细，{@code items} 恒 null）。 */
    IPage<OutboundVO> selectOutboundPage(IPage<OutboundVO> page,
                                         @Param("statuses") List<Integer> statuses,
                                         @Param("customerId") Long customerId,
                                         @Param("keyword") String keyword,
                                         @Param("startDate") LocalDate startDate,
                                         @Param("endDate") LocalDate endDate);

    /** {@code #38} 出库单详情（单头；明细由 {@code BizOrderItemMapper} 另查）。 */
    OutboundVO selectOutboundVOById(@Param("id") Long id);

    /**
     * 取指定前缀下最大的单号，用于生成下一个流水号。
     *
     * <p>{@code MAX(order_no)} 依赖字符串比较：同前缀下 6 位补零定长，字典序 == 数值序。
     * 并发下仍可能撞号，靠 {@code uk_order_no} 唯一索引兜底 + 重试（见 Service）。
     */
    @Select("SELECT MAX(order_no) FROM biz_order WHERE order_no LIKE CONCAT(#{prefix}, '%')")
    String selectMaxOrderNo(@Param("prefix") String prefix);

    /** {@code #34} 草稿 → 待审核；命中 0 行说明已不是草稿。 */
    @Update("UPDATE biz_order SET status = 1, update_time = NOW() " +
            " WHERE id = #{id} AND status = 0 AND del_flag = 0")
    int submit(@Param("id") Long id);

    /** {@code #35} 待审核 → 已审核（UI「已完成」），同时落审核人与审核时间。 */
    @Update("UPDATE biz_order SET status = 2, audit_by = #{auditBy}, audit_time = NOW(), " +
            "       audit_remark = #{auditRemark}, update_time = NOW() " +
            " WHERE id = #{id} AND status = 1 AND del_flag = 0")
    int approve(@Param("id") Long id,
                @Param("auditBy") Long auditBy,
                @Param("auditRemark") String auditRemark);

    /** {@code #35} 待审核 → 草稿（驳回）；<b>不写</b> audit_by / audit_time，避免 VO 的「审核人」误导。 */
    @Update("UPDATE biz_order SET status = 0, audit_remark = #{auditRemark}, update_time = NOW() " +
            " WHERE id = #{id} AND status = 1 AND del_flag = 0")
    int reject(@Param("id") Long id, @Param("auditRemark") String auditRemark);

    /** {@code #33} 仅草稿可逻辑删除；非草稿命中 0 行。 */
    @Update("UPDATE biz_order SET del_flag = 1, update_time = NOW() " +
            " WHERE id = #{id} AND status = 0 AND del_flag = 0")
    int deleteDraft(@Param("id") Long id);

    /**
     * {@code #43} 出库过账收尾：写入成本额与毛利（D58）。
     *
     * <p><b>为什么单独一条 UPDATE 而不是塞进 {@link #approve}</b>：成本额要等明细逐行过账
     * 全部成功后才算得出来，而状态必须<b>先</b>从 1 抢到 2（否则两个人同时点审核，
     * 库存会被扣两次）。所以顺序是「抢状态 → 逐行过账 → 回写成本汇总」，
     * 三步在同一个事务里，任何一步失败整单回滚。
     *
     * <p>{@code WHERE status = 2} 是防御性的自我校验：走到这里状态必然已经是 2，
     * 若命中 0 行说明事务内的状态被人动过，宁可报错也不要写进一张状态不对的单子。
     */
    @Update("UPDATE biz_order SET cost_amount = #{costAmount}, gross_profit = #{grossProfit}, " +
            "       update_time = NOW() " +
            " WHERE id = #{id} AND order_type = 'OUTBOUND' AND status = 2 AND del_flag = 0")
    int updateCostSummary(@Param("id") Long id,
                          @Param("costAmount") BigDecimal costAmount,
                          @Param("grossProfit") BigDecimal grossProfit);

    /**
     * {@code #36 / #44} 冲销收口：{@code 2 已完成 → 3 已冲销}，并把冲销原因覆盖进
     * {@code audit_remark}（{@code ReverseDTO.reason} 原样写入）。
     *
     * <p><b>为什么把状态 UPDATE 放在逐行回滚库存之前</b>（与 {@link #approve} 同一手法）：
     * 这一条 UPDATE 同时充当<b>并发闸门与幂等闸门</b> —— 两个人同时点冲销，
     * 只有一个能命中 {@code status = 2}，另一个拿到 0 行立刻 409，连库存行都不会去碰。
     * 若反过来「先回滚库存、最后改状态」，两个请求会先在库存行上串行排队，
     * 第二个进来时库存已被改过，只能靠 BR-RV-07 报「数据异常」——
     * 把<b>重复点击</b>说成<b>数据损坏</b>，文案与事实不符（D30 同一思路）。
     *
     * <p><b>刻意不改 {@code audit_by} / {@code audit_time}</b>：冲销不是一次新的审核，
     * 审核人仍是当初审核的那个人；冲销操作人另有 {@code inv_transaction.create_by} 留痕（D35）。
     * 改了会让「谁审的」这件事永久失真。
     *
     * @return 影响行数；{@code 0} 表示状态已不是 2（已冲销 / 被驳回 / 不存在），调用方抛 409
     */
    @Update("UPDATE biz_order SET status = 3, audit_remark = #{reason}, update_time = NOW() " +
            " WHERE id = #{id} AND status = 2 AND del_flag = 0")
    int reverse(@Param("id") Long id, @Param("reason") String reason);

    // ==================== M6：盘点单（order_type = STOCKTAKE） ====================

    /** {@code #45} 盘点单分页列表（不含明细，items 恒 null）。 */
    IPage<StocktakeVO> selectStocktakePage(IPage<StocktakeVO> page,
                                           @Param("statuses") List<Integer> statuses,
                                           @Param("keyword") String keyword,
                                           @Param("startDate") LocalDate startDate,
                                           @Param("endDate") LocalDate endDate);

    /** {@code #47} 盘点单单头（明细由 {@code BizOrderItemMapper} 另查）。 */
    StocktakeVO selectStocktakeVOById(@Param("id") Long id);
}
