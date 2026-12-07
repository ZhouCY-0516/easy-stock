package com.easystock.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.easystock.domain.entity.InvTransaction;
import com.baomidou.mybatisplus.core.metadata.IPage;
import com.easystock.domain.vo.TransactionVO;
import org.apache.ibatis.annotations.Param;

import java.time.LocalDateTime;
import java.util.List;

/**
 * 库存流水 {@code inv_transaction} 数据访问。
 *
 * <p>只有一个动作：{@code insert}。本表是台账，<b>不提供任何 UPDATE / DELETE 方法</b> ——
 * 不是忘了写，是架构 §2.1 明令禁止（台账只追加，写错了靠反向流水冲销）。
 * 需要"改"的时候请加方法前先想清楚：这是在改账，不是改数据。
 */
public interface InvTransactionMapper extends BaseMapper<InvTransaction> {

    /**
     * {@code #53} 台账分页列表（联商品名 / 操作人姓名）。
     *
     * <p>只有这一条查询方法；没有任何 UPDATE / DELETE —— 台账只追加（架构 §2.1）。
     */
    IPage<TransactionVO> selectTransactionPage(IPage<TransactionVO> page,
                                               @Param("productId") Long productId,
                                               @Param("bizTypes") List<String> bizTypes,
                                               @Param("startTime") LocalDateTime startTime,
                                               @Param("endTime") LocalDateTime endTime);
}
