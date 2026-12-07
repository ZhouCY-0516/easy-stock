package com.easystock.mapper;

import com.baomidou.mybatisplus.core.metadata.IPage;
import com.easystock.domain.vo.StockVO;
import org.apache.ibatis.annotations.Param;

/**
 * 实时库存列表（{@code #52}）—— 联表聚合写 XML（README §七）。
 *
 * <p>以 {@code inv_stock} 驱动：商品建档时必定同步插入一条库存行，
 * 所以这里不会漏商品；分类名联 base_category，阈值与名称联 base_product。
 */
public interface InventoryMapper {

    IPage<StockVO> selectStockPage(IPage<StockVO> page,
                                   @Param("categoryId") Long categoryId,
                                   @Param("keyword") String keyword,
                                   @Param("alertOnly") boolean alertOnly);
}
