package com.easystock.controller;

import com.easystock.common.PageQuery;
import com.easystock.common.Result;
import com.easystock.domain.vo.ProfitPageVO;
import com.easystock.domain.vo.ProfitSummaryVO;
import com.easystock.domain.vo.SalesSummaryPageVO;
import com.easystock.domain.vo.SalesTrendVO;
import com.easystock.service.ReportService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

/** 报表接口 {@code /api/reports}（{@code #57}–{@code #60}）。 */
@Tag(name = "报表中心", description = "销售汇总 / 销售趋势 / 利润汇总 / 利润榜单（#57–#60）")
@RestController
@RequestMapping("/api/reports")
@RequiredArgsConstructor
public class ReportController {

    private final ReportService reportService;

    @Operation(summary = "#57 销售汇总报表",
            description = "排名表按 groupBy 聚合、amount 降序；summary 由后端聚合（BR-70-1）。"
                    + "WAREHOUSE 金额列为 null，非 ADMIN summary.grossProfit 为 null；SALES 仅本人单据。"
                    + "需要权限 report:sales。")
    @GetMapping("/sales/summary")
    public Result<SalesSummaryPageVO> salesSummary(PageQuery pageQuery,
                                                    @RequestParam(required = false) String startDate,
                                                    @RequestParam(required = false) String endDate,
                                                    @RequestParam(required = false) String groupBy) {
        return Result.ok(reportService.getSalesSummary(pageQuery, startDate, endDate, groupBy));
    }

    @Operation(summary = "#58 销售趋势",
            description = "按天返回 [{date,value}]，缺失日期补 0；type=AMOUNT / QUANTITY。"
                    + "需要权限 report:sales。")
    @GetMapping("/sales/trend")
    public Result<List<SalesTrendVO>> salesTrend(@RequestParam(required = false) String startDate,
                                                 @RequestParam(required = false) String endDate,
                                                 @RequestParam(required = false) String type) {
        return Result.ok(reportService.getSalesTrend(startDate, endDate, type));
    }

    @Operation(summary = "#59 利润汇总",
            description = "Σ明细 amount − Σ(明细 quantity × 审核时均价快照)；毛利率 0–1、除零返回 0。"
                    + "**仅 ADMIN**（report:profit），其他角色 403。")
    @GetMapping("/profit/summary")
    public Result<ProfitSummaryVO> profitSummary(@RequestParam(required = false) String startDate,
                                                 @RequestParam(required = false) String endDate) {
        return Result.ok(reportService.getProfitSummary(startDate, endDate));
    }

    @Operation(summary = "#60 利润榜单",
            description = "groupBy=PRODUCT/MONTH；传 trendGroupBy=DAY/MONTH 时才追加 trend（D20 ①）。"
                    + "**仅 ADMIN**（report:profit），其他角色 403。")
    @GetMapping("/profit/list")
    public Result<ProfitPageVO> profitList(PageQuery pageQuery,
                                           @RequestParam(required = false) String startDate,
                                           @RequestParam(required = false) String endDate,
                                           @RequestParam(required = false) String groupBy,
                                           @RequestParam(required = false) String trendGroupBy) {
        return Result.ok(reportService.getProfitList(pageQuery, startDate, endDate, groupBy, trendGroupBy));
    }
}
