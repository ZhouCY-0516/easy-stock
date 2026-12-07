package com.easystock.job;

import com.easystock.service.AlertService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

/**
 * 库存预警定时任务（架构 §6.4）：cron 取 {@code easy-stock.alert.cron}，
 * 与 {@code POST /api/alerts/scan} 共用 {@code AlertService.scan()} 的同一份逻辑，
 * 两条路径行为完全一致。
 *
 * <p>调用的是<b>不带权限注解</b>的核心方法：定时任务没有登录上下文，
 * 若误调 {@code scanByApi()} 会被权限切面判成 401。
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class StockAlertJob {

    private final AlertService alertService;

    @Scheduled(cron = "${easy-stock.alert.cron}")
    public void run() {
        try {
            int added = alertService.scan().getAdded();
            log.info("[库存预警扫描] 定时任务完成，新增 {} 条", added);
        } catch (Exception e) {
            // 定时任务是旁路，失败只记录、绝不能影响业务请求；异常明细只进日志
            log.error("[库存预警扫描] 定时任务失败", e);
        }
    }
}
