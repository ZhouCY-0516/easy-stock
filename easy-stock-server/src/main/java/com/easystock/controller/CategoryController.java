package com.easystock.controller;

import com.easystock.common.ParamUtil;
import com.easystock.common.Result;
import com.easystock.domain.dto.CategoryDTO;
import com.easystock.domain.vo.CategoryOptionVO;
import com.easystock.domain.vo.CategoryTreeVO;
import com.easystock.service.CategoryService;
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
 * 商品分类接口 —— {@code /api/categories}（{@code #6}–{@code #10}）。
 *
 * <p>权限注解标在 {@code CategoryServiceImpl} 上（查询 {@code category:list}、写 {@code category:edit}），
 * 这里不重复标注 —— 闸门只需一处。
 *
 * <p>路径参数 {@code id} 按 {@code String} 接收再转 {@code Long}（D47），
 * 非法值由 {@code ParamUtil.parseId} 转成 400。
 */
@Tag(name = "商品分类", description = "两级分类树、下拉选项、增删改（#6–#10）")
@RestController
@RequestMapping("/api/categories")
@RequiredArgsConstructor
public class CategoryController {

    private final CategoryService categoryService;

    /** {@code #6} 分类两级树；停用分类一并返回，由前端决定是否置灰。 */
    @Operation(summary = "#6 查询分类两级树", description = "停用分类一并返回。keyword 参数名是 q。需要权限 category:list。")
    @GetMapping("/tree")
    public Result<List<CategoryTreeVO>> tree(@RequestParam(required = false) String q) {
        return Result.ok(categoryService.listCategoryTree(q));
    }

    /** {@code #7} 分类下拉选项，<b>仅启用项</b>。 */
    @Operation(summary = "#7 分类下拉选项", description = "仅返回启用的分类，用于商品表单父级下拉与列表筛选。需要权限 category:list。")
    @GetMapping("/select")
    public Result<List<CategoryOptionVO>> select() {
        return Result.ok(categoryService.listCategoryOptions());
    }

    /** {@code #8} 新增分类；一级分类 parentId 传 0；编码重复 409。 */
    @Operation(summary = "#8 新增分类", description = "一级分类 parentId 传 0；编码重复返回 409。需要权限 category:edit。")
    @PostMapping
    public Result<Long> create(@Valid @RequestBody CategoryDTO dto) {
        return Result.ok(categoryService.createCategory(dto));
    }

    /** {@code #9} 修改分类；不变更父级时 parentId 可不传；编码重复 409。 */
    @Operation(summary = "#9 修改分类", description = "不变更父级时 parentId 可不传；编码重复返回 409。需要权限 category:edit。")
    @PutMapping("/{id}")
    public Result<Void> update(@PathVariable("id") String id, @Valid @RequestBody CategoryDTO dto) {
        categoryService.updateCategory(ParamUtil.parseId(id, "分类 id"), dto);
        return Result.ok();
    }

    /** {@code #10} 删除分类（逻辑删除）；存在子分类或已关联商品 → 409。 */
    @Operation(summary = "#10 删除分类", description = "存在子分类或已关联商品时返回 409，引导改用停用。需要权限 category:edit。")
    @DeleteMapping("/{id}")
    public Result<Void> delete(@PathVariable("id") String id) {
        categoryService.deleteCategory(ParamUtil.parseId(id, "分类 id"));
        return Result.ok();
    }
}
