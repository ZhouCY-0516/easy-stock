package com.easystock.service.impl;

import com.easystock.domain.vo.DashboardSummaryVO;
import com.easystock.domain.vo.DashboardTodoVO;
import com.easystock.domain.vo.DashboardTopProductVO;
import com.easystock.domain.vo.DashboardTrendVO;
import com.easystock.mapper.DashboardMapper;
import com.easystock.security.RequirePermission;
import com.easystock.security.UserContext;
import com.easystock.service.DashboardService;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * 工作台 KPI 汇总实现（{@code #5}）。
 *
 * <p><b>BR-12-3</b>：统计只计 {@code status = 2} 的出库单；草稿、待审核、已冲销都不算。
 * M5 冲销把单据改成 3 之后，已冲销的销售自动退出 KPI，不需要额外补偿逻辑。
 *
 * <p><b>两个 null 口径</b>：{@code monthProfit} 非 ADMIN 为 null（D10）；
 * {@code stockTotalAmount} 只有 SALES 为 null（D45），WAREHOUSE 必须看到数值。
 */
@Service
@RequiredArgsConstructor
public class DashboardServiceImpl implements DashboardService {

    private static final BigDecimal ZERO = BigDecimal.ZERO.setScale(2);

    private static final int TREND_DAYS = 7;

    private final DashboardMapper dashboardMapper;

    @Override
    @RequirePermission("dashboard:view")
    public DashboardSummaryVO summary() {
        LocalDate today = LocalDate.now();
        LocalDate monthStart = today.withDayOfMonth(1);
        LocalDate monthEnd = today.withDayOfMonth(today.lengthOfMonth());
        LocalDate trendStart = today.minusDays(TREND_DAYS - 1L);

        String roleCode = UserContext.getRoleCode();
        boolean admin = "ADMIN".equals(roleCode);
        boolean sales = "SALES".equals(roleCode);

        DashboardSummaryVO vo = new DashboardSummaryVO();
        vo.setTodaySalesAmount(zeroIfNull(dashboardMapper.sumSalesByDay(today)));
        vo.setTodayOrderCount(dashboardMapper.countOrdersByDay(today));
        vo.setMonthSalesAmount(zeroIfNull(dashboardMapper.sumSalesBetween(monthStart, monthEnd)));
        // D10：利润只给 ADMIN；null 不是 0，前端据此不渲染整张卡
        vo.setMonthProfit(admin
                ? zeroIfNull(dashboardMapper.sumGrossProfitBetween(monthStart, monthEnd)) : null);
        // D45：成本类只对 SALES 隐藏，WAREHOUSE 是核心作业角色，要看得到
        vo.setStockTotalAmount(sales ? null : zeroIfNull(dashboardMapper.sumStockTotal()));
        vo.setAlertPendingCount(dashboardMapper.countPendingAlerts());
        vo.setPendingAuditCount(sales
                ? dashboardMapper.countPendingAuditByUser(UserContext.getUserId())
                : dashboardMapper.countPendingAudit());

        vo.setTrend(buildTrend(trendStart, today));
        List<DashboardTopProductVO> tops = dashboardMapper.topProductsBetween(monthStart, monthEnd);
        vo.setTopProducts(tops == null ? Collections.emptyList() : tops);
        vo.setTodoList(buildTodos(vo.getPendingAuditCount(), vo.getAlertPendingCount(), roleCode));
        return vo;
    }

    /** 近 7 日缺的日期必须补 0（BR-12-2），否则前端折线会断。 */
    private List<DashboardTrendVO> buildTrend(LocalDate start, LocalDate end) {
        Map<String, BigDecimal> byDay = new HashMap<>();
        List<DashboardTrendVO> rows = dashboardMapper.trendBetween(start, end);
        if (rows != null) {
            for (DashboardTrendVO row : rows) {
                byDay.put(row.getDate(), zeroIfNull(row.getAmount()));
            }
        }
        List<DashboardTrendVO> result = new ArrayList<>();
        for (LocalDate day = start; !day.isAfter(end); day = day.plusDays(1)) {
            DashboardTrendVO point = new DashboardTrendVO();
            point.setDate(day.toString());
            point.setAmount(byDay.getOrDefault(day.toString(), ZERO));
            result.add(point);
        }
        return result;
    }

    private List<DashboardTodoVO> buildTodos(int auditCount, int alertCount, String roleCode) {
        List<DashboardTodoVO> todos = new ArrayList<>();
        // SALES 没有审核权，不给它「待我审核」的卡片（P02 工作台按角色渲染）
        boolean canAudit = UserContext.hasPermission("inbound:audit")
                || UserContext.hasPermission("outbound:audit")
                || UserContext.hasPermission("stocktake:audit");
        if (canAudit) {
            DashboardTodoVO audit = new DashboardTodoVO();
            audit.setType("AUDIT");
            audit.setTitle("待审核单据");
            audit.setCount(auditCount);
            // ADMIN 从采购入库进，仓管从销售出库进——都是各自真正能审核的那一页
            audit.setUrl("WAREHOUSE".equals(roleCode) ? "/sale/outbound" : "/purchase/inbound");
            todos.add(audit);
        }
        if (UserContext.hasPermission("alert:view")) {
            DashboardTodoVO alert = new DashboardTodoVO();
            alert.setType("ALERT");
            alert.setTitle("待处理库存预警");
            alert.setCount(alertCount);
            alert.setUrl("/inventory/alert");
            todos.add(alert);
        }
        return todos;
    }

    private BigDecimal zeroIfNull(BigDecimal value) {
        return value == null ? ZERO : value;
    }
}
