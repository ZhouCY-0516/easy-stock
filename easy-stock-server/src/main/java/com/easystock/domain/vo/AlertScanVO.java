package com.easystock.domain.vo;

import lombok.Data;

import java.io.Serializable;

/** 手动扫描结果（{@code #56}）。计数用 int，避免 D47 把 long 转成字符串。 */
@Data
public class AlertScanVO implements Serializable {

    private static final long serialVersionUID = 1L;

    /** 本次扫描涉及的商品数。 */
    private int scanned;

    /** 本次新增的预警记录数（已有未处理记录的不重复写）。 */
    private int added;
}
