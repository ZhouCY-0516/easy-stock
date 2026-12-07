package com.easystock.controller;

import com.easystock.common.Result;
import com.easystock.domain.vo.DashboardSummaryVO;
import com.easystock.service.DashboardService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/** 工作台接口 {@code /api/dashboard}（{@code #5}）。 */
@Tag(name = "工作台", description = "首页 KPI 汇总（#5）")
@RestController
@RequestMapping("/api/dashboard")
@RequiredArgsConstructor
public class DashboardController {

    private final DashboardService dashboardService;

    @Operation(summary = "#5 工作台 KPI 汇总",
            description = "一次返回今日 / 本月 KPI、近 7 日趋势、近 30 日 TOP5 与待办卡片。"
                    + "monthProfit 非 ADMIN 为 null（D10）；stockTotalAmount 仅 SALES 为 null（D45）。"
                    + "需要权限 dashboard:view。")
    @GetMapping("/summary")
    public Result<DashboardSummaryVO> summary() {
        return Result.ok(dashboardService.summary());
    }
}
