package com.easystock.domain.dto;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotEmpty;
import lombok.Data;

import java.io.Serializable;
import java.util.List;

/** 盘点实盘数保存入参（{@code #48}）。 */
@Data
public class StocktakeSaveDTO implements Serializable {

    private static final long serialVersionUID = 1L;

    @NotEmpty(message = "请填写盘点明细")
    private List<@Valid StocktakeSaveItemDTO> items;
}
