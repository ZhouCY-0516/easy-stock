package com.easystock.service.impl;

import com.baomidou.mybatisplus.core.metadata.IPage;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.easystock.common.BizException;
import com.easystock.common.PageQuery;
import com.easystock.common.PageResult;
import com.easystock.domain.enums.GroupByEnum;
import com.easystock.domain.vo.ProfitPageVO;
import com.easystock.domain.vo.ProfitRowVO;
import com.easystock.domain.vo.ProfitSummaryVO;
import com.easystock.domain.vo.ProfitTrendVO;
import com.easystock.domain.vo.ReportAggVO;
import com.easystock.domain.vo.SalesSummaryExtendVO;
import com.easystock.domain.vo.SalesSummaryPageVO;
import com.easystock.domain.vo.SalesSummaryRowVO;
import com.easystock.domain.vo.SalesTrendVO;
import com.easystock.mapper.ReportMapper;
import com.easystock.security.RequirePermission;
import com.easystock.security.UserContext;
import com.easystock.service.ReportService;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.util.StringUtils;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDate;
import java.time.YearMonth;
import java.time.format.DateTimeFormatter;
import java.time.format.DateTimeParseException;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * 报表服务实现（{@code #57}–{@code #60}）。
 *
 * <p><b>本轮最硬的一条</b>：所有聚合 SQL 都带 {@code o.status = 2}，
 * M5 冲销后单据变成 status=3，销量与利润必须当场退出报表——
 * 这是 M5 封板时登记、M7 落实的待办。
 *
 * <p><b>BR-70-1</b>：{@code summary} 由单独一条 SQL 聚合，不累加当前页明细；
 * 角色裁剪全部在 Service 完成（请求参数可以伪造，角色只从 UserContext 取）。
 */
@Service
@RequiredArgsConstructor
public class ReportServiceImpl implements ReportService {

    private static final DateTimeFormatter DAY = DateTimeFormatter.ofPattern("yyyy-MM-dd");

    private static final BigDecimal ZERO_2 = BigDecimal.ZERO.setScale(2);

    private static final BigDecimal ZERO_3 = BigDecimal.ZERO.setScale(3);

    private static final BigDecimal ZERO_4 = BigDecimal.ZERO.setScale(4);

    /** 趋势补 0 的上限，防止恶意日期跨度把内存打满。超出时只返回库里实际有的日期点。 */
    private static final int MAX_TREND_POINTS = 400;

    private final ReportMapper reportMapper;

    // ==================== #57 销售汇总 ====================

    @Override
    @RequirePermission("report:sales")
    public SalesSummaryPageVO getSalesSummary(PageQuery pageQuery, String startDate,
                                              String endDate, String groupBy) {
        LocalDate start = parseDay(startDate, "开始日期");
        LocalDate end = parseDay(endDate, "结束日期");
        assertRange(start, end);
        GroupByEnum dimension = parseGroupBy(groupBy, false);

        boolean salesOnly = isSales();
        Page<ReportAggVO> page = pageQuery.toPage();
        IPage<ReportAggVO> paged = reportMapper.selectSalesRows(
                page, dimension.getCode(), start, end, salesOnly, UserContext.getUserId());

        SalesSummaryPageVO result = new SalesSummaryPageVO();
        PageResult<ReportAggVO> raw = PageResult.of(paged);
        List<SalesSummaryRowVO> rows = new ArrayList<>();
        int base = (raw.getPageNum() - 1) * raw.getPageSize();
        for (int i = 0; i < raw.getRecords().size(); i++) {
            ReportAggVO agg = raw.getRecords().get(i);
            SalesSummaryRowVO row = new SalesSummaryRowVO();
            row.setRank(base + i + 1);
            row.setGroupKey(agg.getGroupKey());
            row.setQuantity(nvl(agg.getQuantity(), ZERO_3));
            // D20 / D45：WAREHOUSE 隐藏金额列；SALES 看得到自己的金额
            row.setAmount(isWarehouse() ? null : nvl(agg.getAmount(), ZERO_2));
            row.setOrderCount(agg.getOrderCount());
            row.setAvgPrice(isWarehouse() ? null : nvl(agg.getAvgPrice(), ZERO_2));
            rows.add(row);
        }
        result.setRecords(rows);
        result.setTotal(raw.getTotal());
        result.setPageNum(raw.getPageNum());
        result.setPageSize(raw.getPageSize());
        result.setPages(raw.getPages());

        ReportAggVO agg = reportMapper.selectSalesSummary(
                start, end, salesOnly, UserContext.getUserId());
        SalesSummaryExtendVO summary = new SalesSummaryExtendVO();
        if (agg == null) {
            agg = new ReportAggVO();
        }
        summary.setSalesAmount(isWarehouse() ? null : nvl(agg.getSalesAmount(), ZERO_2));
        summary.setOrderCount(agg.getOrderCount());
        summary.setTotalQuantity(nvl(agg.getTotalQuantity(), ZERO_3));
        // BR-70-3：非 ADMIN 一律 null，不能用 0 占位
        summary.setGrossProfit(isAdmin() ? nvl(agg.getGrossProfit(), ZERO_2) : null);
        result.setSummary(summary);
        return result;
    }

    // ==================== #58 销售趋势 ====================

    @Override
    @RequirePermission("report:sales")
    public List<SalesTrendVO> getSalesTrend(String startDate, String endDate, String type) {
        LocalDate start = parseDay(startDate, "开始日期");
        LocalDate end = parseDay(endDate, "结束日期");
        if (end == null) {
            end = LocalDate.now();
        }
        if (start == null) {
            start = end.minusDays(6);
        }
        assertRange(start, end);
        String metric = parseMetric(type);
        boolean salesOnly = isSales();

        List<ReportAggVO> rows = reportMapper.selectSalesTrend(
                metric, start, end, salesOnly, UserContext.getUserId());
        Map<String, BigDecimal> byDay = new HashMap<>();
        if (rows != null) {
            for (ReportAggVO row : rows) {
                byDay.put(row.getDate(), nvl(row.getValue(), ZERO_2));
            }
        }
        if (start.datesUntil(end.plusDays(1)).count() > MAX_TREND_POINTS) {
            // 跨度过大时不补 0：宁可少点，也不能一次性生成几万个点把前端打爆
            List<SalesTrendVO> only = new ArrayList<>();
            for (ReportAggVO row : rows == null ? Collections.<ReportAggVO>emptyList() : rows) {
                SalesTrendVO point = new SalesTrendVO();
                point.setDate(row.getDate());
                point.setValue(nvl(row.getValue(), ZERO_2));
                only.add(point);
            }
            return only;
        }
        List<SalesTrendVO> result = new ArrayList<>();
        for (LocalDate day = start; !day.isAfter(end); day = day.plusDays(1)) {
            SalesTrendVO point = new SalesTrendVO();
            point.setDate(day.format(DAY));
            point.setValue(byDay.getOrDefault(day.format(DAY), ZERO_2));
            result.add(point);
        }
        return result;
    }

    // ==================== #59 利润汇总 ====================

    @Override
    @RequirePermission("report:profit")
    public ProfitSummaryVO getProfitSummary(String startDate, String endDate) {
        LocalDate start = parseDay(startDate, "开始日期");
        LocalDate end = parseDay(endDate, "结束日期");
        assertRange(start, end);

        ReportAggVO agg = reportMapper.selectProfitSummary(start, end);
        if (agg == null) {
            agg = new ReportAggVO();
        }
        BigDecimal sales = nvl(agg.getTotalSalesAmount(), ZERO_2);
        BigDecimal cost = nvl(agg.getTotalCostAmount(), ZERO_2);
        BigDecimal gross = sales.subtract(cost).setScale(2, RoundingMode.HALF_UP);

        ProfitSummaryVO vo = new ProfitSummaryVO();
        vo.setTotalSalesAmount(sales);
        vo.setTotalCostAmount(cost);
        vo.setGrossProfit(gross);
        vo.setGrossProfitRate(rate(gross, sales));
        vo.setOrderCount(agg.getOrderCount());
        vo.setProductCount(agg.getProductCount());
        return vo;
    }

    // ==================== #60 利润榜单 ====================

    @Override
    @RequirePermission("report:profit")
    public ProfitPageVO getProfitList(PageQuery pageQuery, String startDate, String endDate,
                                      String groupBy, String trendGroupBy) {
        LocalDate start = parseDay(startDate, "开始日期");
        LocalDate end = parseDay(endDate, "结束日期");
        assertRange(start, end);
        GroupByEnum dimension = parseGroupBy(groupBy, true);
        String trendGranularity = parseTrendGroupBy(trendGroupBy);

        Page<ReportAggVO> page = pageQuery.toPage();
        IPage<ReportAggVO> paged = reportMapper.selectProfitRows(
                page, dimension.getCode(), start, end);
        PageResult<ReportAggVO> raw = PageResult.of(paged);
        List<ProfitRowVO> rows = new ArrayList<>();
        int base = (raw.getPageNum() - 1) * raw.getPageSize();
        for (int i = 0; i < raw.getRecords().size(); i++) {
            ReportAggVO agg = raw.getRecords().get(i);
            ProfitRowVO row = new ProfitRowVO();
            row.setRank(base + i + 1);
            row.setGroupKey(agg.getGroupKey());
            row.setQuantity(nvl(agg.getQuantity(), ZERO_3));
            row.setSalesAmount(nvl(agg.getSalesAmount(), ZERO_2));
            row.setCostAmount(nvl(agg.getCostAmount(), ZERO_2));
            row.setGrossProfit(nvl(agg.getGrossProfit(), ZERO_2));
            row.setGrossProfitRate(rate(row.getGrossProfit(), row.getSalesAmount()));
            rows.add(row);
        }

        ProfitPageVO result = new ProfitPageVO();
        result.setRecords(rows);
        result.setTotal(raw.getTotal());
        result.setPageNum(raw.getPageNum());
        result.setPageSize(raw.getPageSize());
        result.setPages(raw.getPages());
        // D20 ①：没传 trendGroupBy 就不下发 trend（保持扩展前的字段集合）
        if (trendGranularity != null) {
            result.setTrend(buildProfitTrend(start, end, trendGranularity));
        }
        return result;
    }

    /** 毛利趋势：DAY 按天、MONTH 按月，缺失日期补 0（openapi:2228）。 */
    private List<ProfitTrendVO> buildProfitTrend(LocalDate rawStart, LocalDate rawEnd, String granularity) {
        LocalDate end = rawEnd == null ? LocalDate.now() : rawEnd;
        LocalDate start = rawStart == null
                ? ("MONTH".equals(granularity) ? end.minusMonths(5).withDayOfMonth(1) : end.minusDays(6))
                : rawStart;
        List<ReportAggVO> rows = reportMapper.selectProfitTrend(granularity, start, end);
        Map<String, ReportAggVO> byDate = new LinkedHashMap<>();
        if (rows != null) {
            for (ReportAggVO row : rows) {
                byDate.put(row.getDate(), row);
            }
        }
        List<ProfitTrendVO> result = new ArrayList<>();
        if ("MONTH".equals(granularity)) {
            YearMonth from = YearMonth.from(start.withDayOfMonth(1));
            YearMonth to = YearMonth.from(end.withDayOfMonth(1));
            for (YearMonth month = from; !month.isAfter(to); month = month.plusMonths(1)) {
                result.add(trendPoint(month.toString(), byDate.get(month.toString())));
                if (result.size() >= MAX_TREND_POINTS) {
                    break;
                }
            }
        } else {
            if (start.datesUntil(end.plusDays(1)).count() > MAX_TREND_POINTS) {
                for (ReportAggVO row : rows == null ? Collections.<ReportAggVO>emptyList() : rows) {
                    result.add(trendPoint(row.getDate(), row));
                }
                return result;
            }
            for (LocalDate day = start; !day.isAfter(end); day = day.plusDays(1)) {
                result.add(trendPoint(day.format(DAY), byDate.get(day.format(DAY))));
            }
        }
        return result;
    }

    private ProfitTrendVO trendPoint(String date, ReportAggVO agg) {
        ProfitTrendVO point = new ProfitTrendVO();
        point.setDate(date);
        BigDecimal gross = agg == null ? ZERO_2 : nvl(agg.getGrossProfit(), ZERO_2);
        BigDecimal sales = agg == null ? ZERO_2 : nvl(agg.getSales(), ZERO_2);
        point.setGrossProfit(gross);
        point.setGrossProfitRate(rate(gross, sales));
        return point;
    }

    /** 毛利率 0–1，4 位 HALF_UP；分母 ≤ 0 按 openapi:2228 返回 0（不是 null）。 */
    private BigDecimal rate(BigDecimal grossProfit, BigDecimal salesAmount) {
        if (salesAmount == null || salesAmount.compareTo(BigDecimal.ZERO) <= 0) {
            return ZERO_4;
        }
        return nvl(grossProfit, ZERO_2).divide(salesAmount, 4, RoundingMode.HALF_UP);
    }

    // ==================== 工具 ====================

    private LocalDate parseDay(String value, String fieldName) {
        if (!StringUtils.hasText(value)) {
            return null;
        }
        try {
            return LocalDate.parse(value.trim(), DAY);
        } catch (DateTimeParseException e) {
            throw BizException.badRequest(fieldName + "格式不正确");
        }
    }

    private void assertRange(LocalDate start, LocalDate end) {
        if (start != null && end != null && start.isAfter(end)) {
            throw BizException.badRequest("开始日期不能晚于结束日期");
        }
    }

    private GroupByEnum parseGroupBy(String value, boolean profitOnly) {
        GroupByEnum group = GroupByEnum.of(StringUtils.hasText(value) ? value : GroupByEnum.PRODUCT.getCode());
        if (group == null || (profitOnly && !group.isSupportedByProfit())) {
            throw BizException.badRequest("分组维度不合法");
        }
        return group;
    }

    private String parseMetric(String value) {
        if (!StringUtils.hasText(value)) {
            return "AMOUNT";
        }
        String metric = value.trim().toUpperCase();
        if (!"AMOUNT".equals(metric) && !"QUANTITY".equals(metric)) {
            throw BizException.badRequest("趋势口径不合法");
        }
        return metric;
    }

    private String parseTrendGroupBy(String value) {
        if (!StringUtils.hasText(value)) {
            return null;
        }
        String granularity = value.trim().toUpperCase();
        if (!"DAY".equals(granularity) && !"MONTH".equals(granularity)) {
            throw BizException.badRequest("趋势时间粒度不合法");
        }
        return granularity;
    }

    private boolean isAdmin() {
        return "ADMIN".equals(UserContext.getRoleCode());
    }

    private boolean isWarehouse() {
        return "WAREHOUSE".equals(UserContext.getRoleCode());
    }

    private boolean isSales() {
        return "SALES".equals(UserContext.getRoleCode());
    }

    private BigDecimal nvl(BigDecimal value, BigDecimal fallback) {
        return value == null ? fallback : value;
    }
}
