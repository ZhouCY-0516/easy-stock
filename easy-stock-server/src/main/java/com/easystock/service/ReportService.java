package com.easystock.service;

import com.easystock.common.PageQuery;
import com.easystock.domain.vo.ProfitPageVO;
import com.easystock.domain.vo.ProfitSummaryVO;
import com.easystock.domain.vo.SalesSummaryPageVO;
import com.easystock.domain.vo.SalesTrendVO;

import java.util.List;

/** 销售 / 利润报表服务（{@code #57}–{@code #60}）。 */
public interface ReportService {

    SalesSummaryPageVO getSalesSummary(PageQuery pageQuery, String startDate,
                                       String endDate, String groupBy);

    List<SalesTrendVO> getSalesTrend(String startDate, String endDate, String type);

    ProfitSummaryVO getProfitSummary(String startDate, String endDate);

    ProfitPageVO getProfitList(PageQuery pageQuery, String startDate, String endDate,
                               String groupBy, String trendGroupBy);
}
