package com.easystock.domain.enums;

/**
 * 单据类型枚举 —— 统一单据模型（<b>决策 D6</b>）的类型判别字段。
 *
 * <p>三类单据共用 {@code biz_order} + {@code biz_order_item} 两张表，
 * 用 {@code order_type} 区分业务语义；表头字段重合度超 80%，抽象后状态机、
 * 单号生成器、审核/冲销逻辑各只写一套（架构 §9.2）。
 *
 * <p>单号前缀（{@code biz_order.order_no}）：{@code RK/CK/PD + yyyyMMdd + 6 位流水}。
 */
public enum OrderTypeEnum {

    /** 采购入库单：库存增加，重算移动加权平均成本（BR-IN-04）。 */
    INBOUND("INBOUND", "采购入库单", "RK"),

    /** 销售出库单：库存减少，不重算成本（BR-OUT-03 防超卖）。 */
    OUTBOUND("OUTBOUND", "销售出库单", "CK"),

    /** 盘点单：账面数 vs 实盘数，盘盈/盘亏生成调整流水（D13 盘盈不重算成本）。 */
    STOCKTAKE("STOCKTAKE", "盘点单", "PD");

    private final String code;

    private final String label;

    /** 单号前缀。 */
    private final String noPrefix;

    OrderTypeEnum(String code, String label, String noPrefix) {
        this.code = code;
        this.label = label;
        this.noPrefix = noPrefix;
    }

    public String getCode() {
        return code;
    }

    public String getLabel() {
        return label;
    }

    public String getNoPrefix() {
        return noPrefix;
    }

    /** 按 code 解析；未知值返回 null，由调用方决定抛 400 还是 404，不做静默兜底。 */
    public static OrderTypeEnum of(String code) {
        if (code == null) {
            return null;
        }
        for (OrderTypeEnum item : values()) {
            if (item.code.equalsIgnoreCase(code.trim())) {
                return item;
            }
        }
        return null;
    }
}
