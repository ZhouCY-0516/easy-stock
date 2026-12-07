package com.easystock.domain.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;

import java.io.Serializable;
import java.math.BigDecimal;
import java.time.LocalDateTime;

/**
 * 库存预警记录 {@code stock_alert_record}（架构 §6.4 定时任务写入）。
 *
 * <p><b>阈值快照</b>：{@code minStock} / {@code maxStock} 是触发那一刻的阈值，
 * 不是引用 {@code base_product} 的当前值 —— 商品阈值后来被改过，历史预警
 * 仍要能讲清楚「当时为什么报警」。{@code diffQuantity} 缺口同理，由扫描时算好下发，
 * 前端不做减法（开发约定第 7 条）。
 *
 * <p>本表没有 {@code del_flag}：记录只追加，处理后改 {@code status}，不删除。
 */
@Data
@TableName("stock_alert_record")
public class StockAlertRecord implements Serializable {

    private static final long serialVersionUID = 1L;

    @TableId(value = "id", type = IdType.AUTO)
    private Long id;

    private Long productId;

    private String productName;

    /** LOW 低于下限 / HIGH 超过上限，见 {@code AlertTypeEnum}。 */
    private String alertType;

    private BigDecimal currentQuantity;

    private BigDecimal minStock;

    private BigDecimal maxStock;

    /** 缺口量（LOW = 下限 − 当前；HIGH = 当前 − 上限），扫描时由后端算好。 */
    private BigDecimal diffQuantity;

    /** 0 未处理 / 1 已处理。 */
    private Integer status;

    private String handleRemark;

    private Long handleBy;

    private LocalDateTime handleTime;

    private LocalDateTime createTime;
}
