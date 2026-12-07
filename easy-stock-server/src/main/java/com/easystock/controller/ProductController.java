package com.easystock.controller;

import com.easystock.common.PageQuery;
import com.easystock.common.PageResult;
import com.easystock.common.ParamUtil;
import com.easystock.common.Result;
import com.easystock.domain.dto.ProductDTO;
import com.easystock.domain.vo.ProductOptionVO;
import com.easystock.domain.vo.ProductVO;
import com.easystock.service.ProductService;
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
 * 商品接口 —— {@code /api/products}（{@code #11}–{@code #16}）。
 *
 * <p>权限注解标在 {@code ProductServiceImpl} 上，这里不重复标注（闸门只需一处）。
 *
 * <p>路径参数 {@code id} 按 {@code String} 接收再转 {@code Long}（D47）。
 */
@Tag(name = "商品", description = "商品档案、分页列表、下拉选项、详情、增删改（#11–#16）")
@RestController
@RequestMapping("/api/products")
@RequiredArgsConstructor
public class ProductController {

    private final ProductService productService;

    /** {@code #11} 商品分页列表；status 支持逗号分隔多值；alertOnly=true 只看预警商品。 */
    @Operation(summary = "#11 商品分页列表",
            description = "支持分类/关键字/状态筛选，status 支持逗号分隔多值，alertOnly=true 仅返回低于下限或高于上限的商品。需要权限 product:list。")
    @GetMapping
    public Result<PageResult<ProductVO>> list(PageQuery pageQuery,
                                              @RequestParam(required = false) String categoryId,
                                              @RequestParam(required = false) String keyword,
                                              @RequestParam(required = false) String status,
                                              @RequestParam(required = false) Boolean alertOnly) {
        return Result.ok(productService.listProducts(pageQuery, categoryId, keyword, status, alertOnly));
    }

    /** {@code #12} 商品下拉选项，限 20 条、仅「在售」，带库存。 */
    @Operation(summary = "#12 商品下拉选项",
            description = "最多 20 条，仅「在售」商品，带出当前可用库存便于前端即时判断是否超卖。需要权限 product:list。")
    @GetMapping("/select")
    public Result<List<ProductOptionVO>> select(@RequestParam(required = false) String keyword) {
        return Result.ok(productService.listProductOptions(keyword));
    }

    /** {@code #13} 商品详情，含 quantity 与 alertFlag。 */
    @Operation(summary = "#13 商品详情", description = "含当前可用库存 quantity 与预警标记 alertFlag。需要权限 product:list。")
    @GetMapping("/{id}")
    public Result<ProductVO> detail(@PathVariable("id") String id) {
        return Result.ok(productService.getProduct(ParamUtil.parseId(id, "商品 id")));
    }

    /** {@code #14} 新增商品；编码重复 409；同步建 quantity=0 的库存记录。 */
    @Operation(summary = "#14 新增商品",
            description = "编码重复返回 409；新增成功后同步在 inv_stock 插入 quantity=0 的库存记录。需要权限 product:create。")
    @PostMapping
    public Result<Long> create(@Valid @RequestBody ProductDTO dto) {
        return Result.ok(productService.createProduct(dto));
    }

    /** {@code #15} 修改商品；编码重复 409。 */
    @Operation(summary = "#15 修改商品", description = "编码重复返回 409；改阈值后下一次预警扫描即按新值判定。需要权限 product:update。")
    @PutMapping("/{id}")
    public Result<Void> update(@PathVariable("id") String id, @Valid @RequestBody ProductDTO dto) {
        productService.updateProduct(ParamUtil.parseId(id, "商品 id"), dto);
        return Result.ok();
    }

    /** {@code #16} 删除商品（逻辑删除）；存在历史单据明细 → 409。 */
    @Operation(summary = "#16 删除商品", description = "存在历史单据明细时返回 409，应改「停售」代替删除。需要权限 product:delete。")
    @DeleteMapping("/{id}")
    public Result<Void> delete(@PathVariable("id") String id) {
        productService.deleteProduct(ParamUtil.parseId(id, "商品 id"));
        return Result.ok();
    }
}
