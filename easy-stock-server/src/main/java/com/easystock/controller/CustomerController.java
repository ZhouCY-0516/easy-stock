package com.easystock.controller;

import com.easystock.common.PageQuery;
import com.easystock.common.PageResult;
import com.easystock.common.ParamUtil;
import com.easystock.common.Result;
import com.easystock.domain.dto.CustomerDTO;
import com.easystock.domain.vo.CustomerOptionVO;
import com.easystock.domain.vo.CustomerVO;
import com.easystock.service.CustomerService;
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
 * 客户接口 —— {@code /api/customers}（{@code #23}–{@code #28}）。
 *
 * <p>权限注解标在 {@code CustomerServiceImpl} 上，这里不重复标注（闸门只需一处）。
 */
@Tag(name = "客户", description = "客户档案 CRUD（#23–#28）")
@RestController
@RequestMapping("/api/customers")
@RequiredArgsConstructor
public class CustomerController {

    private final CustomerService customerService;

    /** {@code #23} 客户分页列表；status 支持逗号分隔多值。 */
    @Operation(summary = "#23 客户分页列表", description = "关键字匹配名称或编码；status 支持逗号分隔多值。需要权限 customer:list。")
    @GetMapping
    public Result<PageResult<CustomerVO>> list(PageQuery pageQuery,
                                               @RequestParam(required = false) String keyword,
                                               @RequestParam(required = false) String status) {
        return Result.ok(customerService.listCustomers(pageQuery, keyword, status));
    }

    /** {@code #24} 客户下拉选项，仅启用项。 */
    @Operation(summary = "#24 客户下拉选项", description = "用于出库单往来对象下拉，仅返回启用项。需要权限 customer:list。")
    @GetMapping("/select")
    public Result<List<CustomerOptionVO>> select(@RequestParam(required = false) String keyword) {
        return Result.ok(customerService.listCustomerOptions(keyword));
    }

    /** {@code #25} 客户详情。 */
    @Operation(summary = "#25 客户详情", description = "需要权限 customer:list。")
    @GetMapping("/{id}")
    public Result<CustomerVO> detail(@PathVariable("id") String id) {
        return Result.ok(customerService.getCustomer(ParamUtil.parseId(id, "客户 id")));
    }

    /** {@code #26} 新增客户；编码重复 409。 */
    @Operation(summary = "#26 新增客户", description = "编码重复返回 409。需要权限 customer:edit。")
    @PostMapping
    public Result<Long> create(@Valid @RequestBody CustomerDTO dto) {
        return Result.ok(customerService.createCustomer(dto));
    }

    /** {@code #27} 修改客户；编码重复 409。 */
    @Operation(summary = "#27 修改客户", description = "编码重复返回 409。需要权限 customer:edit。")
    @PutMapping("/{id}")
    public Result<Void> update(@PathVariable("id") String id, @Valid @RequestBody CustomerDTO dto) {
        customerService.updateCustomer(ParamUtil.parseId(id, "客户 id"), dto);
        return Result.ok();
    }

    /** {@code #28} 删除客户（逻辑删除）；存在出库单引用 → 409。 */
    @Operation(summary = "#28 删除客户", description = "存在出库单引用时返回 409，建议改「停用」。需要权限 customer:edit。")
    @DeleteMapping("/{id}")
    public Result<Void> delete(@PathVariable("id") String id) {
        customerService.deleteCustomer(ParamUtil.parseId(id, "客户 id"));
        return Result.ok();
    }
}
