package com.easystock.mapper;

import com.baomidou.mybatisplus.core.metadata.IPage;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.easystock.domain.vo.ReportAggVO;
import org.apache.ibatis.annotations.Param;

import java.time.LocalDate;
import java.util.List;

/**
 * 销售 / 利润报表聚合查询（{@code #57}–{@code #60}），SQL 写在 {@code ReportMapper.xml}。
 *
 * <p><b>所有查询共用一条硬条件：{@code o.status = 2}</b>——已冲销单（status=3）
 * 是「发生过又撤销」的业务，不能再计入销量与利润（M5 收口时登记的待办，本轮落实）。
 * 草稿 / 待审核也未过账，一律不计。
 *
 * <p>成本一律取明细 {@code unit_cost}（审核那一刻的 inv_stock.avg_cost 快照），
 * 绝不拿当前均价重算——否则后续入库导致均价波动会污染历史利润。
 */
public interface ReportMapper {

    IPage<ReportAggVO> selectSalesRows(Page<ReportAggVO> page,
                                       @Param("groupBy") String groupBy,
                                       @Param("startDate") LocalDate startDate,
                                       @Param("endDate") LocalDate endDate,
                                       @Param("ownOnly") boolean ownOnly,
                                       @Param("userId") Long userId);

    /** BR-70-1：summary 单独一条聚合 SQL，与排名表共用筛选条件。 */
    ReportAggVO selectSalesSummary(@Param("startDate") LocalDate startDate,
                                   @Param("endDate") LocalDate endDate,
                                   @Param("ownOnly") boolean ownOnly,
                                   @Param("userId") Long userId);

    List<ReportAggVO> selectSalesTrend(@Param("metric") String metric,
                                       @Param("startDate") LocalDate startDate,
                                       @Param("endDate") LocalDate endDate,
                                       @Param("ownOnly") boolean ownOnly,
                                       @Param("userId") Long userId);

    ReportAggVO selectProfitSummary(@Param("startDate") LocalDate startDate,
                                    @Param("endDate") LocalDate endDate);

    IPage<ReportAggVO> selectProfitRows(Page<ReportAggVO> page,
                                        @Param("groupBy") String groupBy,
                                        @Param("startDate") LocalDate startDate,
                                        @Param("endDate") LocalDate endDate);

    List<ReportAggVO> selectProfitTrend(@Param("trendGroupBy") String trendGroupBy,
                                        @Param("startDate") LocalDate startDate,
                                        @Param("endDate") LocalDate endDate);
}
