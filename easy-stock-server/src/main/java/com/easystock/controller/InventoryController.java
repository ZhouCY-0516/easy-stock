package com.easystock.controller;

import com.easystock.common.PageQuery;
import com.easystock.common.PageResult;
import com.easystock.common.Result;
import com.easystock.domain.vo.StockVO;
import com.easystock.domain.vo.TransactionVO;
import com.easystock.service.InventoryService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/** 库存接口 {@code /api/inventory}（{@code #52} / {@code #53}）。 */
@Tag(name = "库存", description = "实时库存与库存流水台账（#52–#53）")
@RestController
@RequestMapping("/api/inventory")
@RequiredArgsConstructor
public class InventoryController {

    private final InventoryService inventoryService;

    @Operation(summary = "#52 实时库存分页列表",
            description = "alertOnly=true 仅返回低于下限或高于上限的商品；alertFlag 由后端下发。"
                    + "均价 / 总值对 SALES 返回 null（D45）。需要权限 inventory:view。")
    @GetMapping("/stocks")
    public Result<PageResult<StockVO>> stocks(PageQuery pageQuery,
                                              @RequestParam(required = false) String categoryId,
                                              @RequestParam(required = false) String keyword,
                                              @RequestParam(required = false) String alertOnly) {
        return Result.ok(inventoryService.listStocks(pageQuery, categoryId, keyword, alertOnly));
    }

    @Operation(summary = "#53 库存流水台账分页列表",
            description = "bizType 支持逗号分隔多值（INBOUND,OUTBOUND,STOCKTAKE_PROFIT,STOCKTAKE_LOSS,REVERSE）。"
                    + "台账只追加不修改。需要权限 transaction:view。")
    @GetMapping("/transactions")
    public Result<PageResult<TransactionVO>> transactions(PageQuery pageQuery,
                                                          @RequestParam(required = false) String productId,
                                                          @RequestParam(required = false) String bizType,
                                                          @RequestParam(required = false) String startDate,
                                                          @RequestParam(required = false) String endDate) {
        return Result.ok(inventoryService.listTransactions(pageQuery, productId, bizType, startDate, endDate));
    }
}
