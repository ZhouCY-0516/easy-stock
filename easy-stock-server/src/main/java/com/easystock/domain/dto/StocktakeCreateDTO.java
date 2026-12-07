package com.easystock.domain.dto;

import jakarta.validation.constraints.Size;
import lombok.Data;

import java.io.Serializable;

/**
 * 新建盘点单入参（{@code #46}）。
 *
 * <p><b>没有 items</b>：盘点明细由后端按商品生成并快照账面数，前端不可增删
 * （openapi {@code StocktakeCreateDTO} / detail-design §2.1）。{@code categoryId}
 * 为空或不传表示全盘；{@code remark} 只在建单时能写（D48）。
 */
@Data
public class StocktakeCreateDTO implements Serializable {

    private static final long serialVersionUID = 1L;

    /** 分类 id；空 = 全盘。 */
    private String categoryId;

    @Size(max = 255, message = "长度不能超过 255")
    private String remark;
}
