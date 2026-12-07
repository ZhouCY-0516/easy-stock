package com.easystock.service;

import com.easystock.common.PageQuery;
import com.easystock.common.PageResult;
import com.easystock.domain.vo.StockVO;
import com.easystock.domain.vo.TransactionVO;

/** 实时库存与库存流水服务（{@code #52} / {@code #53}）。 */
public interface InventoryService {

    PageResult<StockVO> listStocks(PageQuery pageQuery, String categoryId,
                                   String keyword, String alertOnly);

    PageResult<TransactionVO> listTransactions(PageQuery pageQuery, String productId,
                                               String bizTypeCsv, String startDate, String endDate);
}
