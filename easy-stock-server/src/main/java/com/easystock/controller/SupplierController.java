package com.easystock.controller;

import com.easystock.common.PageQuery;
import com.easystock.common.PageResult;
import com.easystock.common.ParamUtil;
import com.easystock.common.Result;
import com.easystock.domain.dto.SupplierDTO;
import com.easystock.domain.vo.SupplierOptionVO;
import com.easystock.domain.vo.SupplierVO;
import com.easystock.service.SupplierService;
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

import java.util.List;

/**
 * 供应商接口 —— {@code /api/suppliers}（{@code #17}–{@code #22}）。
 *
 * <p>权限注解标在 {@code SupplierServiceImpl} 上，这里不重复标注（闸门只需一处）。
 */
@Tag(name = "供应商", description = "供应商档案 CRUD（#17–#22）")
@RestController
@RequestMapping("/api/suppliers")
@RequiredArgsConstructor
public class SupplierController {

    private final SupplierService supplierService;

    /** {@code #17} 供应商分页列表；status 支持逗号分隔多值。 */
    @Operation(summary = "#17 供应商分页列表", description = "关键字匹配名称或编码；status 支持逗号分隔多值。需要权限 supplier:list。")
    @GetMapping
    public Result<PageResult<SupplierVO>> list(PageQuery pageQuery,
                                               @RequestParam(required = false) String keyword,
                                               @RequestParam(required = false) String status) {
        return Result.ok(supplierService.listSuppliers(pageQuery, keyword, status));
    }

    /** {@code #18} 供应商下拉选项，仅启用项。 */
    @Operation(summary = "#18 供应商下拉选项", description = "用于入库单往来对象下拉，仅返回启用项。需要权限 supplier:list。")
    @GetMapping("/select")
    public Result<List<SupplierOptionVO>> select(@RequestParam(required = false) String keyword) {
        return Result.ok(supplierService.listSupplierOptions(keyword));
    }

    /** {@code #19} 供应商详情。 */
    @Operation(summary = "#19 供应商详情", description = "需要权限 supplier:list。")
    @GetMapping("/{id}")
    public Result<SupplierVO> detail(@PathVariable("id") String id) {
        return Result.ok(supplierService.getSupplier(ParamUtil.parseId(id, "供应商 id")));
    }

    /** {@code #20} 新增供应商；编码重复 409。 */
    @Operation(summary = "#20 新增供应商", description = "编码重复返回 409。需要权限 supplier:edit。")
    @PostMapping
    public Result<Long> create(@Valid @RequestBody SupplierDTO dto) {
        return Result.ok(supplierService.createSupplier(dto));
    }

    /** {@code #21} 修改供应商；编码重复 409。 */
    @Operation(summary = "#21 修改供应商", description = "编码重复返回 409。需要权限 supplier:edit。")
    @PutMapping("/{id}")
    public Result<Void> update(@PathVariable("id") String id, @Valid @RequestBody SupplierDTO dto) {
        supplierService.updateSupplier(ParamUtil.parseId(id, "供应商 id"), dto);
        return Result.ok();
    }

    /** {@code #22} 删除供应商（逻辑删除）；存在入库单引用 → 409。 */
    @Operation(summary = "#22 删除供应商", description = "存在入库单引用时返回 409，建议改「停用」。需要权限 supplier:edit。")
    @DeleteMapping("/{id}")
    public Result<Void> delete(@PathVariable("id") String id) {
        supplierService.deleteSupplier(ParamUtil.parseId(id, "供应商 id"));
        return Result.ok();
    }
}
