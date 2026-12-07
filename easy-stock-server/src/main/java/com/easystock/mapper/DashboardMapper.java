package com.easystock.mapper;

import com.easystock.domain.vo.DashboardTopProductVO;
import com.easystock.domain.vo.DashboardTrendVO;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Select;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;

/**
 * 工作台 KPI 聚合 SQL（{@code #5}）。
 *
 * <p><b>BR-12-3</b>：所有销售类统计只算 {@code status = 2}（已完成）的出库单，
 * 草稿 / 待审核 / 已冲销一律不计入。M5 冲销会把单据改成 3，
 * 若这里只判「非空」就会把已冲销的销售重复算进 KPI。
 *
 * <p>空统计一律用 {@code COALESCE(SUM(...), 0)} 返回 0，绝不让 Java 侧接到 null
 * 再自行兜底 —— 统计口径只有一处，前端不做二次计算（开发约定第 7 条）。
 */
public interface DashboardMapper {

    @Select("SELECT COALESCE(SUM(total_amount), 0) FROM biz_order " +
            " WHERE order_type = 'OUTBOUND' AND status = 2 AND del_flag = 0 " +
            "   AND order_date = #{day}")
    BigDecimal sumSalesByDay(@Param("day") LocalDate day);

    @Select("SELECT COUNT(*) FROM biz_order " +
            " WHERE order_type = 'OUTBOUND' AND status = 2 AND del_flag = 0 " +
            "   AND order_date = #{day}")
    int countOrdersByDay(@Param("day") LocalDate day);

    @Select("SELECT COALESCE(SUM(total_amount), 0) FROM biz_order " +
            " WHERE order_type = 'OUTBOUND' AND status = 2 AND del_flag = 0 " +
            "   AND order_date BETWEEN #{start} AND #{end}")
    BigDecimal sumSalesBetween(@Param("start") LocalDate start, @Param("end") LocalDate end);

    /**
     * 本月毛利 = Σ(明细金额) − Σ(明细数量 × 过账均价快照)。
     *
     * <p>用明细行而不是单据头的 gross_profit 聚合，是为了与 requirements §3.2 的口径逐字一致；
     * 两者在 discount = 0 时数值相等，但明细口径在有多张单据、不同折扣时仍然正确。
     */
    @Select("SELECT COALESCE(SUM(i.amount - i.quantity * i.unit_cost), 0) " +
            "  FROM biz_order_item i " +
            " INNER JOIN biz_order o ON o.id = i.order_id " +
            " WHERE o.order_type = 'OUTBOUND' AND o.status = 2 AND o.del_flag = 0 " +
            "   AND o.order_date BETWEEN #{start} AND #{end}")
    BigDecimal sumGrossProfitBetween(@Param("start") LocalDate start, @Param("end") LocalDate end);

    @Select("SELECT COALESCE(SUM(total_amount), 0) FROM inv_stock")
    BigDecimal sumStockTotal();

    @Select("SELECT COUNT(*) FROM stock_alert_record WHERE status = 0")
    int countPendingAlerts();

    /** 全部待审核单据（ADMIN / WAREHOUSE 口径）。 */
    @Select("SELECT COUNT(*) FROM biz_order WHERE status = 1 AND del_flag = 0")
    int countPendingAudit();

    /** SALES 只统计本人制单的待审核单据（requirements §3.2 第 6 条）。 */
    @Select("SELECT COUNT(*) FROM biz_order WHERE status = 1 AND del_flag = 0 AND create_by = #{userId}")
    int countPendingAuditByUser(@Param("userId") Long userId);

    /** 有销售的日期才返回一行；缺的日期由 Service 补 0（BR-12-2）。 */
    @Select("SELECT DATE_FORMAT(o.order_date, '%Y-%m-%d') AS date, " +
            "       SUM(o.total_amount) AS amount " +
            "  FROM biz_order o " +
            " WHERE o.order_type = 'OUTBOUND' AND o.status = 2 AND o.del_flag = 0 " +
            "   AND o.order_date BETWEEN #{start} AND #{end} " +
            " GROUP BY o.order_date ORDER BY o.order_date")
    List<DashboardTrendVO> trendBetween(@Param("start") LocalDate start, @Param("end") LocalDate end);

    @Select("SELECT p.product_name AS productName, " +
            "       SUM(i.quantity) AS quantity, SUM(i.amount) AS amount " +
            "  FROM biz_order_item i " +
            " INNER JOIN biz_order o ON o.id = i.order_id " +
            "  LEFT JOIN base_product p ON p.id = i.product_id " +
            " WHERE o.order_type = 'OUTBOUND' AND o.status = 2 AND o.del_flag = 0 " +
            "   AND o.order_date BETWEEN #{start} AND #{end} " +
            " GROUP BY i.product_id, p.product_name " +
            " ORDER BY quantity DESC LIMIT 5")
    List<DashboardTopProductVO> topProductsBetween(@Param("start") LocalDate start,
                                                   @Param("end") LocalDate end);
}
