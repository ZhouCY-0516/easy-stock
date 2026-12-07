package com.easystock.domain.vo;

import com.easystock.common.PageResult;
import lombok.Data;

import java.io.Serializable;
import java.util.List;

/**
 * #60 的 data：分页利润榜单 + D20 ① 扩展字段 trend。
 *
 * <p><b>trend 仅在传入 trendGroupBy 时返回</b>：不传时为 null（Jackson 原样下发
 * {@code "trend": null}），契约允许 null / 不出现，且不改变扩展前的字段集合。
 */
@Data
public class ProfitPageVO extends PageResult<ProfitRowVO> implements Serializable {

    private static final long serialVersionUID = 1L;

    private List<ProfitTrendVO> trend;
}
