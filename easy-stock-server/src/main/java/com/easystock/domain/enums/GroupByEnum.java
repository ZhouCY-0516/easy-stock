package com.easystock.domain.enums;

/**
 * 报表分组维度枚举 —— 销量报表 {@code groupBy} 参数的取值白名单。
 *
 * <p>取值来自 {@code docs/api/openapi.yaml} #57：
 * {@code PRODUCT 商品 / CATEGORY 分类 / CUSTOMER 客户 / MONTH 月份}，默认 {@code PRODUCT}。
 * 利润报表（#60）只用 {@code PRODUCT / MONTH}（利润按客户分组无意义），
 * 因此额外提供 {@link #isSupportedByProfit()} 供 Service 做白名单校验，非法值返回 400。
 *
 * <p><b>与 {@code trendGroupBy} 的区别</b>（D20）：
 * {@code groupBy} 是<b>排名表</b>的分组维度，{@code trendGroupBy}（DAY / MONTH）是<b>趋势图</b>的时间粒度，
 * 两者正交，不要混用同一个枚举。{@code trendGroupBy} 的取值在趋势实现时另建枚举或直接校验白名单。
 */
public enum GroupByEnum {

    /** 按商品分组。 */
    PRODUCT("PRODUCT", "按商品"),

    /** 按分类分组。 */
    CATEGORY("CATEGORY", "按分类"),

    /** 按客户分组。 */
    CUSTOMER("CUSTOMER", "按客户"),

    /** 按月份分组，返回 yyyy-MM。 */
    MONTH("MONTH", "按月");

    private final String code;

    private final String label;

    GroupByEnum(String code, String label) {
        this.code = code;
        this.label = label;
    }

    public String getCode() {
        return code;
    }

    public String getLabel() {
        return label;
    }

    /** 利润报表是否支持该维度（仅 PRODUCT / MONTH）。 */
    public boolean isSupportedByProfit() {
        return this == PRODUCT || this == MONTH;
    }

    /** 按 code 解析；未知值返回 null，由调用方抛 400「分组维度不合法」。 */
    public static GroupByEnum of(String code) {
        if (code == null) {
            return null;
        }
        for (GroupByEnum item : values()) {
            if (item.code.equalsIgnoreCase(code.trim())) {
                return item;
            }
        }
        return null;
    }
}
