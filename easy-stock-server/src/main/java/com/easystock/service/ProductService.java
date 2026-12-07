package com.easystock.service;

import com.easystock.common.PageQuery;
import com.easystock.common.PageResult;
import com.easystock.domain.dto.ProductDTO;
import com.easystock.domain.vo.ProductOptionVO;
import com.easystock.domain.vo.ProductVO;

import java.util.List;

/**
 * 商品服务（模块 M2）—— 对应 {@code /api/products} 的 6 个接口（#11–#16）。
 *
 * <p>权限与分类不同：商品在权限表里有<b>三个</b>按钮码 ——
 * {@code product:list}（查）、{@code product:create}（增）、
 * {@code product:update}（改）、{@code product:delete}（删）。
 * 注解标在实现类方法上（M1 口径）。
 */
public interface ProductService {

    /**
     * {@code #11} 商品分页列表。
     *
     * @param pageQuery 分页入参
     * @param categoryId 分类 id（字符串形态，D47）
     * @param keyword   关键字，商品名称或编码模糊
     * @param statusCsv 状态多值，逗号分隔
     * @param alertOnly true 时仅返回低于下限或高于上限的商品
     */
    PageResult<ProductVO> listProducts(PageQuery pageQuery,
                                       String categoryId,
                                       String keyword,
                                       String statusCsv,
                                       Boolean alertOnly);

    /** {@code #12} 商品下拉选项，限 20 条、仅「在售」。 */
    List<ProductOptionVO> listProductOptions(String keyword);

    /** {@code #13} 商品详情，含 quantity 与 alertFlag。 */
    ProductVO getProduct(Long id);

    /** {@code #14} 新增商品；编码重复 409；同步建 quantity=0 的库存记录。返回新建 id。 */
    Long createProduct(ProductDTO dto);

    /** {@code #15} 修改商品；编码重复 409。 */
    void updateProduct(Long id, ProductDTO dto);

    /** {@code #16} 删除商品（逻辑删除）；存在历史单据明细 → 409。 */
    void deleteProduct(Long id);
}
