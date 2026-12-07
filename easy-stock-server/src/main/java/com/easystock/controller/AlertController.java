package com.easystock.controller;

import com.easystock.common.PageQuery;
import com.easystock.common.PageResult;
import com.easystock.common.ParamUtil;
import com.easystock.common.Result;
import com.easystock.domain.dto.AlertHandleDTO;
import com.easystock.domain.vo.AlertScanVO;
import com.easystock.domain.vo.AlertVO;
import com.easystock.service.AlertService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/** 库存预警接口 {@code /api/alerts}（{@code #54}–{@code #56}）。 */
@Tag(name = "库存预警", description = "预警记录 / 处理 / 手动扫描（#54–#56）")
@RestController
@RequestMapping("/api/alerts")
@RequiredArgsConstructor
public class AlertController {

    private final AlertService alertService;

    @Operation(summary = "#54 预警记录分页列表",
            description = "status / alertType 均支持逗号分隔多值。需要权限 alert:view。")
    @GetMapping
    public Result<PageResult<AlertVO>> list(PageQuery pageQuery,
                                            @RequestParam(required = false) String status,
                                            @RequestParam(required = false) String alertType,
                                            @RequestParam(required = false) String keyword) {
        return Result.ok(alertService.listAlerts(pageQuery, status, alertType, keyword));
    }

    @Operation(summary = "#55 处理预警",
            description = "未处理 → 已处理，写处理人 / 时间 / 说明；重复处理 409。需要权限 alert:handle。")
    @PostMapping("/{id}/handle")
    public Result<Void> handle(@PathVariable("id") String id, @Valid @RequestBody AlertHandleDTO dto) {
        alertService.handleAlert(ParamUtil.parseId(id, "预警记录 id"), dto);
        return Result.ok();
    }

    @Operation(summary = "#56 手动扫描库存预警",
            description = "立即执行一次定时扫描逻辑；缺口由后端算好落库。"
                    + "**仓管无此权限**（D50），仅 ADMIN 可手动触发。")
    @PostMapping("/scan")
    public Result<AlertScanVO> scan() {
        return Result.ok(alertService.scanByApi());
    }
}
