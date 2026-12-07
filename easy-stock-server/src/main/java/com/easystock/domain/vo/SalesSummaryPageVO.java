package com.easystock.domain.vo;

import com.easystock.common.PageResult;
import lombok.Data;

import java.io.Serializable;

/** #57 的 data：分页排名表 + 后端聚合的 summary（D20 ②）。 */
@Data
public class SalesSummaryPageVO extends PageResult<SalesSummaryRowVO> implements Serializable {

    private static final long serialVersionUID = 1L;

    private SalesSummaryExtendVO summary;
}
