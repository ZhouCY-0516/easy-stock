package com.easystock.domain.enums;

/**
 * 单据状态枚举 —— <b>决策 D7 状态机四态</b>。
 *
 * <p>取值 0/1/2/3，与 {@code biz_order.status} 一一对应：
 * <pre>
 *   0 草稿 ──submit──&gt; 1 待审核 ──audit(pass=true)──&gt; 2 已审核 ──reverse──&gt; 3 已冲销
 *                          │                              │
 *                          └──audit(pass=false)──&gt; 0     └──（终态，出边为空）
 * </pre>
 *
 * <p><b>「已审核」与「已完成」的关系</b>：后端枚举与接口文档保留「已审核」，
 * 但界面统一显示<b>「已完成」</b>且用绿色（D7）。为避免前后端各写一套映射，
 * 本枚举额外提供 {@link #getUiLabel()}：{@code AUDITED} 返回「已完成」，其余返回自身描述。
 *
 * <p><b>关于「4 已作废」</b>：{@code design-spec.md} 的状态色值表出现过第 5 态「已作废（仅后端枚举存在）」，
 * 但 {@code site-spec.md} 权威版与 {@code architecture-design.md} §七 均为四态。
 * <b>本枚举按四态实现（0–3），不含 4</b>；是否补「已作废」请由主理人裁决，本骨架不做自行修补。
 */
public enum OrderStatusEnum {

    /** 0 草稿：可编辑、可删除、可提交。 */
    DRAFT(0, "草稿"),

    /** 1 待审核：已提交，等待审核；此时库存尚未变动。 */
    PENDING(1, "待审核"),

    /** 2 已审核（UI 文案「已完成」）：库存已变动，可冲销。 */
    AUDITED(2, "已审核"),

    /** 3 已冲销：终态，库存已回滚，任何写操作一律 409。 */
    REVERSED(3, "已冲销");

    private final int code;

    private final String label;

    OrderStatusEnum(int code, String label) {
        this.code = code;
        this.label = label;
    }

    public int getCode() {
        return code;
    }

    public String getLabel() {
        return label;
    }

    /**
     * 前端唯一口径的展示文案。
     * {@code AUDITED} → 「已完成」，其余 → 自身 label（D7）。
     */
    public String getUiLabel() {
        return this == AUDITED ? "已完成" : this.label;
    }

    /** 是否终态（出边为空）。 */
    public boolean isFinal() {
        return this == REVERSED;
    }

    /** 该状态下库存是否已发生变动。 */
    public boolean isStockAffected() {
        return this == AUDITED;
    }

    /** 按 code 解析；未知值返回 null，由调用方抛 400，不做静默兜底。 */
    public static OrderStatusEnum of(Integer code) {
        if (code == null) {
            return null;
        }
        for (OrderStatusEnum item : values()) {
            if (item.code == code) {
                return item;
            }
        }
        return null;
    }
}
