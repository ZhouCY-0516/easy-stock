package com.easystock.domain.dto;

import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import lombok.Data;

import java.io.Serializable;
import java.math.BigDecimal;

/**
 * 盘点明细行保存入参（{@code #48} 的一行）。
 *
 * <p><b>唯独盘点明细带 {@code id}</b>（detail-design §4.3）：明细由后端生成，
 * 保存实盘数必须按行定位，不能用「整体替换」——替换会丢掉建单时的
 * {@code book_quantity} 账面快照，差异就无从算起。
 */
@Data
public class StocktakeSaveItemDTO implements Serializable {

    private static final long serialVersionUID = 1L;

    /** 明细行 id，必填，且必须属于本单（Service 校验）。 */
    @NotBlank(message = "明细行 id 不能为空")
    private String id;

    /** 实盘数，>= 0；最多 3 位小数由 Service 校验（D55 精度口径）。 */
    @NotNull(message = "请填写实盘数")
    @DecimalMin(value = "0", message = "实盘数不能小于 0")
    private BigDecimal quantity;

    @Size(max = 255, message = "长度不能超过 255")
    private String remark;
}
