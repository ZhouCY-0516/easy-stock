package com.easystock.domain.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import lombok.Data;

import java.io.Serializable;

/** 预警处理入参（{@code #55}）：处理说明必填，便于事后追溯「怎么处理的」。 */
@Data
public class AlertHandleDTO implements Serializable {

    private static final long serialVersionUID = 1L;

    @NotBlank(message = "请填写处理说明")
    @Size(max = 255, message = "长度不能超过 255")
    private String handleRemark;
}
