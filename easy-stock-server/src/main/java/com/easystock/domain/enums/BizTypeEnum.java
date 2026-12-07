package com.easystock.domain.enums;

/**
 * 库存流水业务类型枚举 —— {@code inv_transaction.biz_type}。
 *
 * <p>{@code inv_transaction} 是<b>台账唯一真相</b>：只追加，禁止 UPDATE 与 DELETE
 * （架构 §2.1 数据层禁止项）。{@code quantity} 有符号：入库为正、出库为负、
 * {@code REVERSE} 与原变动相反（D37）。
 *
 * <p>冲销时按 <b>R1–R8</b> 规则逐条取反生成 {@code REVERSE} 流水，
 * 生成的条数必须等于原单据的流水条数（detail-design §3.4）。
 */
public enum BizTypeEnum {

    /** 采购入库：quantity 为正。 */
    INBOUND("INBOUND", "采购入库", 1),

    /** 销售出库：quantity 为负。 */
    OUTBOUND("OUTBOUND", "销售出库", -1),

    /** 盘盈：quantity 为正；盘盈不重算移动加权平均成本（D13）。 */
    STOCKTAKE_PROFIT("STOCKTAKE_PROFIT", "盘盈", 1),

    /** 盘亏：quantity 为负；盘亏不重算成本。 */
    STOCKTAKE_LOSS("STOCKTAKE_LOSS", "盘亏", -1),

    /**
     * 冲销回滚：与原流水数量符号相反。
     * {@code biz_order_id} / {@code biz_order_no} 仍指向<b>原单据</b>，保证溯源链完整（R3）。
     */
    REVERSE("REVERSE", "单据冲销", 0);

    private final String code;

    private final String label;

    /**
     * 该类型在<b>正常方向</b>下的数量符号：1 增加库存、-1 减少库存。
     * {@code REVERSE} 为 0 —— 它的符号取决于被冲销的原流水，不能在这里写死。
     */
    private final int quantitySign;

    BizTypeEnum(String code, String label, int quantitySign) {
        this.code = code;
        this.label = label;
        this.quantitySign = quantitySign;
    }

    public String getCode() {
        return code;
    }

    public String getLabel() {
        return label;
    }

    public int getQuantitySign() {
        return quantitySign;
    }

    /** 是否盘点类流水。 */
    public boolean isStocktake() {
        return this == STOCKTAKE_PROFIT || this == STOCKTAKE_LOSS;
    }

    /** 按 code 解析；未知值返回 null。库存流水查询支持逗号分隔多值，解析由 Service 负责。 */
    public static BizTypeEnum of(String code) {
        if (code == null) {
            return null;
        }
        for (BizTypeEnum item : values()) {
            if (item.code.equalsIgnoreCase(code.trim())) {
                return item;
            }
        }
        return null;
    }
}
