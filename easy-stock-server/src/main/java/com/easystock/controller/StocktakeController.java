package com.easystock.controller;

import com.easystock.common.PageQuery;
import com.easystock.common.PageResult;
import com.easystock.common.ParamUtil;
import com.easystock.common.Result;
import com.easystock.domain.dto.AuditDTO;
import com.easystock.domain.dto.StocktakeCreateDTO;
import com.easystock.domain.dto.StocktakeSaveDTO;
import com.easystock.domain.vo.StocktakeVO;
import com.easystock.service.StocktakeService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/** 盘点单接口 {@code /api/stocktakes}（{@code #45}–{@code #51}，7 个 operation）。 */
@Tag(name = "库存盘点", description = "盘点单 7 个接口（#45–#51）：建单 → 录实盘 → 提交 → 仅管理员确认调整")
@RestController
@RequestMapping("/api/stocktakes")
@RequiredArgsConstructor
public class StocktakeController {

    private final StocktakeService stocktakeService;

    @Operation(summary = "#45 盘点单分页列表",
            description = "status 支持逗号分隔多值；列表不含 items。需要权限 stocktake:list。")
    @GetMapping
    public Result<PageResult<StocktakeVO>> list(PageQuery pageQuery,
                                                @RequestParam(required = false) String status,
                                                @RequestParam(required = false) String keyword,
                                                @RequestParam(required = false) String startDate,
                                                @RequestParam(required = false) String endDate) {
        return Result.ok(stocktakeService.listStocktakes(pageQuery, status, keyword, startDate, endDate));
    }

    @Operation(summary = "#46 新建盘点单",
            description = "后端按商品生成明细并快照账面数；categoryId 不传表示全盘。需要权限 stocktake:edit。")
    @PostMapping
    public Result<Long> create(@Valid @RequestBody StocktakeCreateDTO dto) {
        return Result.ok(stocktakeService.createStocktake(dto));
    }

    @Operation(summary = "#47 盘点单详情", description = "含 bookQuantity / quantity / diffQuantity。需要权限 stocktake:list。")
    @GetMapping("/{id}")
    public Result<StocktakeVO> detail(@PathVariable("id") String id) {
        return Result.ok(stocktakeService.getStocktake(ParamUtil.parseId(id, "盘点单 id")));
    }

    @Operation(summary = "#48 保存盘点实盘数",
            description = "仅草稿可保存；后端计算 diffQuantity = quantity − bookQuantity。需要权限 stocktake:edit。")
    @PutMapping("/{id}")
    public Result<Void> save(@PathVariable("id") String id, @Valid @RequestBody StocktakeSaveDTO dto) {
        stocktakeService.saveStocktakeResult(ParamUtil.parseId(id, "盘点单 id"), dto);
        return Result.ok();
    }

    @Operation(summary = "#49 删除盘点单", description = "仅草稿可删（逻辑删除）。需要权限 stocktake:edit。")
    @DeleteMapping("/{id}")
    public Result<Void> delete(@PathVariable("id") String id) {
        stocktakeService.deleteStocktake(ParamUtil.parseId(id, "盘点单 id"));
        return Result.ok();
    }

    @Operation(summary = "#50 提交盘点单",
            description = "草稿 → 待审核；未填写实盘数的明细返回 409。需要权限 stocktake:edit。")
    @PostMapping("/{id}/submit")
    public Result<Void> submit(@PathVariable("id") String id) {
        stocktakeService.submitStocktake(ParamUtil.parseId(id, "盘点单 id"));
        return Result.ok();
    }

    @Operation(summary = "#51 审核 / 驳回盘点单",
            description = "pass=true：待审核 → 已完成，同事务内按差异写 STOCKTAKE_PROFIT / STOCKTAKE_LOSS 流水并校正库存；"
                    + "均价始终不重算（D13）。pass=false：回退草稿，remark 必填。"
                    + "**仅 ADMIN**（D19；仓管直调 403）。")
    @PostMapping("/{id}/audit")
    public Result<Void> audit(@PathVariable("id") String id, @Valid @RequestBody AuditDTO dto) {
        stocktakeService.auditStocktake(ParamUtil.parseId(id, "盘点单 id"), dto);
        return Result.ok();
    }
}
