package com.easystock;

import org.mybatis.spring.annotation.MapperScan;
import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.scheduling.annotation.EnableScheduling;

/**
 * 存易通 EasyStock 后端启动类。
 *
 * <p>职责：作为 Spring Boot 应用的唯一入口，扫描 {@code com.easystock} 根包下的全部组件。
 *
 * <p>本阶段（T-B1 骨架期）说明：
 * <ul>
 *   <li>{@code @EnableScheduling} 放在启动类上，等价于架构文档 §2.3 提到的 {@code ScheduleConfig}；
 *       后续 {@code job/StockAlertJob}（库存预警扫描，cron 取自
 *       {@code easy-stock.alert.cron}）落地时无需再改启动类。<b>决策 D40 之外新增的开关已在交付说明中列出。</b></li>
 *   <li>{@code @MapperScan} 指向 {@code com.easystock.mapper}。该包在骨架期尚不存在，
 *       MyBatis-Plus 启动时会打印一行 “No MyBatis mapper was found” 的 warn 日志，<b>不影响启动</b>；
 *       后续按模块补 Mapper 接口即可自动生效，不必回头改配置。</li>
 * </ul>
 *
 * <p>端口 8080、Context Path 为空、接口前缀 {@code /api} —— 见 {@code application.yml} 与
 * {@code docs/architecture-design.md} §4.5.1。
 */
@EnableScheduling
@MapperScan("com.easystock.mapper")
@SpringBootApplication
public class EasyStockApplication {

    public static void main(String[] args) {
        SpringApplication.run(EasyStockApplication.class, args);
    }
}
