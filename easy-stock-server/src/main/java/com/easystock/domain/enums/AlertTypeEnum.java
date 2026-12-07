package com.easystock.domain.enums;

/**
 * 库存预警类型枚举 —— {@code stock_alert_record.alert_type}。
 *
 * <p>阈值直接放在 {@code base_product.min_stock} / {@code max_stock}（不单独建规则表），
 * 由 {@code StockAlertJob} 每日 09:00 扫描（cron 取自 {@code easy-stock.alert.cron}），
 * 或由 {@code POST /api/alerts/scan} 手动触发（答辩现场靠它立刻造出预警数据）。
 */
public enum AlertTypeEnum {

    /** 低于安全库存下限：quantity &lt; min_stock。 */
    LOW("LOW", "库存不足"),

    /** 超过安全库存上限：quantity &gt; max_stock。 */
    HIGH("HIGH", "库存超限");

    private final String code;

    private final String label;

    AlertTypeEnum(String code, String label) {
        this.code = code;
        this.label = label;
    }

    public String getCode() {
        return code;
    }

    public String getLabel() {
        return label;
    }

    /** 按 code 解析；未知值返回 null。query 参数校验时应在 Service 走白名单，非法值抛 400。 */
    public static AlertTypeEnum of(String code) {
        if (code == null) {
            return null;
        }
        for (AlertTypeEnum item : values()) {
            if (item.code.equalsIgnoreCase(code.trim())) {
                return item;
            }
        }
        return null;
    }
}
