package com.easystock.domain.vo;

import lombok.Data;

import java.io.Serializable;

/** 工作台待办卡片（AUDIT 待审核单据 / ALERT 待处理预警）。 */
@Data
public class DashboardTodoVO implements Serializable {

    private static final long serialVersionUID = 1L;

    /** AUDIT / ALERT。 */
    private String type;

    private String title;

    /** 计数用 int（D55：Long 会被 D47 串化成字符串）。 */
    private int count;

    /** 点击后跳转的前端路由。 */
    private String url;
}
