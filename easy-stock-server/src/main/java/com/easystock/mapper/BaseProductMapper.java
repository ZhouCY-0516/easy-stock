package com.easystock.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.baomidou.mybatisplus.core.metadata.IPage;
import com.easystock.domain.entity.BaseProduct;
import com.easystock.domain.vo.ProductOptionVO;
import com.easystock.domain.vo.ProductVO;
import org.apache.ibatis.annotations.Insert;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Select;

import java.util.List;

/**
 * {@code base_product} 数据访问。
 *
 * <p>单表 CRUD 走 MyBatis-Plus；<b>列表 / 下拉 / 详情三处需要联 {@code inv_stock} 带库存、
 * 联 {@code base_category} 带分类名</b>，因此写在本包的 XML 里
 * （{@code resources/mapper/BaseProductMapper.xml}，README §七 的「联表聚合写 XML」约定）。
 *
 * <p>⚠ 手写 SQL 里必须自己带 {@code del_flag = 0}：MP 的逻辑删除只作用于
 * BaseMapper 的内置方法，XML 里的自定义 SQL 不会自动追加。
 */
public interface BaseProductMapper extends BaseMapper<BaseProduct> {

    /**
     * {@code #11} 商品分页列表（联分类名 + 库存）。
     * 分页由 MyBatis-Plus 的 {@code PaginationInnerInterceptor} 拦截 {@code IPage} 入参实现。
     */
    IPage<ProductVO> selectProductPage(IPage<ProductVO> page,
                                       @Param("categoryId") Long categoryId,
                                       @Param("keyword") String keyword,
                                       @Param("statuses") List<Integer> statuses,
                                       @Param("alertOnly") Boolean alertOnly);

    /** {@code #12} 商品下拉选项（限 20 条，带库存便于前端判断是否超卖）。 */
    List<ProductOptionVO> selectProductOptions(@Param("keyword") String keyword);

    /** {@code #13} 商品详情（同样要带 categoryName 与 quantity）。 */
    ProductVO selectProductVOById(@Param("id") Long id);

    /**
     * 统计同编码行数，<b>含已逻辑删除的行</b>。
     *
     * <p>与 {@code BaseCategoryMapper#countByCodeIncludingDeleted} 同理：
     * {@code uk_product_code} 唯一索引跨 {@code del_flag} 生效，只看未删除行会让
     * 「软删后同名重建」先过校验再撞索引，被兜成 500 —— 它其实应该是 409。
     */
    @Select("SELECT COUNT(1) FROM base_product WHERE product_code = #{productCode}")
    long countByCodeIncludingDeleted(@Param("productCode") String productCode);

    /**
     * 统计该商品出现在多少条<b>未删除单据</b>的明细里 —— 删除商品的 409 闸门。
     *
     * <p>{@code biz_order_item} 没有 {@code del_flag}（D11：明细随主单走），
     * 因此以主单 {@code biz_order.del_flag = 0} 为准：草稿被删掉的明细不算「历史单据」。
     */
    @Select("SELECT COUNT(1) FROM biz_order_item i " +
            " INNER JOIN biz_order o ON o.id = i.order_id " +
            " WHERE o.del_flag = 0 AND i.product_id = #{productId}")
    long countOrderItemsByProductId(@Param("productId") Long productId);

    /**
     * {@code #14} 商品建档时同步生成一条 {@code quantity = 0} 的库存记录。
     *
     * <p>契约原话：「新增成功后同步在 inv_stock 插入一条 quantity=0 的库存记录」。
     * 不写这条，实时库存页会漏掉该商品（列表是 {@code inv_stock} 驱动的），
     * 且后续入库过账没有可 UPDATE 的行。
     *
     * <p>放在商品 Mapper 而不是单开 {@code InvStockMapper}：本条 SQL 属于「商品建档」这一步业务，
     * 单开一个 Mapper 会与后续库存模块（M6）的文件产生重叠写入风险。
     *
     * <p>用普通 INSERT 而非 INSERT IGNORE：product_id 刚由自增生成、不可能已存在，
     * 若真撞了 {@code uk_product_id}，那是数据异常，让它报出来而不是静默吞掉（D14 精神）。
     */
    @Insert("INSERT INTO inv_stock (product_id, quantity, avg_cost, total_amount, version) " +
            "VALUES (#{productId}, 0, 0, 0, 0)")
    int insertZeroStock(@Param("productId") Long productId);
}
