package com.easystock.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.easystock.domain.entity.BizOrderItem;
import com.easystock.domain.vo.InboundItemVO;
import com.easystock.domain.vo.OutboundItemVO;
import com.easystock.domain.vo.StocktakeItemVO;
import org.apache.ibatis.annotations.Delete;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Update;

import java.math.BigDecimal;
import java.util.List;

/**
 * 单据明细 {@code biz_order_item} 数据访问。
 *
 * <p><b>本表无 {@code del_flag}</b>（D11），所以删除明细是物理 {@code DELETE}：
 * {@code #32} 修改时「整体替换」比逐行 diff 简单可靠（草稿态明细还没有任何外部引用）。
 *
 * <p><b>{@code spec} / {@code unit} 是明细行里的快照</b>（D57 已加这两列），
 * 不再联 {@code base_product} 取当前值 —— 只快照名称、规格取当前值会渲染出
 * 「名字是旧的、规格是新的」这种自相矛盾的一行。早期没有快照的行这两列是 NULL，
 * 如实下发 null，不用商品当前值去"补"。
 */
public interface BizOrderItemMapper extends BaseMapper<BizOrderItem> {

    /** {@code #30} 明细列表（{@code spec} / {@code unit} 读明细行的快照，D57）。 */
    List<InboundItemVO> selectItemVOsByOrderId(@Param("orderId") Long orderId);

    /**
     * {@code #38} 出库明细列表 —— 比入库多下发 {@code unit_cost}（结存均价快照，D58）。
     */
    List<OutboundItemVO> selectOutboundItemVOsByOrderId(@Param("orderId") Long orderId);

    /** {@code #32} 明细整体替换：先清空再全量插入。 */
    @Delete("DELETE FROM biz_order_item WHERE order_id = #{orderId}")
    int deleteByOrderId(@Param("orderId") Long orderId);

    /**
     * 过账时写入 <b>{@code unit_cost} 结存均价快照</b>。
     *
     * <p>只在「审核通过」这一条路径上调用一次；此后任何路径都不得再改
     * （修改只允许草稿态，冲销不碰明细）——否则历史单据的成本会被追溯改写。
     */
    @Update("UPDATE biz_order_item SET unit_cost = #{unitCost} WHERE id = #{id}")
    int updateUnitCost(@Param("id") Long id, @Param("unitCost") BigDecimal unitCost);

    /** {@code #47} 盘点明细：账面数 / 实盘数 / 差异三列都要下发。 */
    List<StocktakeItemVO> selectStocktakeItemVOsByOrderId(@Param("orderId") Long orderId);

    /**
     * 盘点过账时回写「差异额 + 过账均价快照」。
     *
     * <p>两列必须同一条 UPDATE 写：差异额按这一刻的 avgCost 算，
     * 均价快照也就是这一刻的值，拆成两条会留出不一致的窗口。
     */
    @Update("UPDATE biz_order_item SET amount = #{amount}, unit_cost = #{unitCost} WHERE id = #{id}")
    int updateStocktakePosting(@Param("id") Long id,
                               @Param("amount") BigDecimal amount,
                               @Param("unitCost") BigDecimal unitCost);
}
