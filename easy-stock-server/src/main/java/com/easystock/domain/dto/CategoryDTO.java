package com.easystock.domain.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import lombok.Data;

import java.io.Serializable;

/**
 * 分类新增 / 修改入参（{@code #8 POST} / {@code #9 PUT}）。
 *
 * <p>字段对齐 {@code openapi.yaml} 的 {@code components.schemas.CategoryDTO}。
 *
 * <p><b>{@code parentId} 的双重语义</b>（契约原话）：新增必填（顶级传 {@code "0"}）；
 * 修改时若不变动父级<b>可不传</b>。因此这里<b>不加 {@code @NotBlank}</b> ——
 * 修改场景留空是合法输入，加了会把「只改个名称」误判成 400。必填校验下沉到 Service。
 *
 * <p><b>D47</b>：{@code parentId} 用 {@code String} 接收（前端 TS 是 string）。
 */
@Data
public class CategoryDTO implements Serializable {

    private static final long serialVersionUID = 1L;

    /** 父分类 id；顶级传 "0"。新增必填，修改可不传（表示不改父级）。 */
    private String parentId;

    @NotBlank(message = "请填写分类编码")
    @Size(max = 50, message = "长度不能超过 50")
    private String categoryCode;

    @NotBlank(message = "请填写分类名称")
    @Size(max = 100, message = "长度不能超过 100")
    private String categoryName;

    /** 同级排序号，数字越小越靠前。 */
    private Integer sort;

    /** 1 启用 / 0 停用。 */
    private Integer status;

    @Size(max = 255, message = "长度不能超过 255")
    private String remark;
}
