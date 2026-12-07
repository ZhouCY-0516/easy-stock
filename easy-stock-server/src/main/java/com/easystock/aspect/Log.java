package com.easystock.aspect;

import java.lang.annotation.Documented;
import java.lang.annotation.ElementType;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;

/**
 * 操作日志注解 —— 标注在需要留痕的业务方法上，由 {@code LogAspect} 环绕采集并写
 * {@code sys_operation_log} 表。
 *
 * <p>用法：
 * <pre>{@code
 * @Log(module = "销售出库", operation = "审核出库单")
 * @RequirePermission("outbound:audit")
 * public void audit(Long orderId, boolean pass, String remark) { ... }
 * }</pre>
 *
 * <p><b>决策 D44（本项目冻结口径）</b>：
 * 操作日志<b>只写 {@code sys_operation_log} 表，对外不提供任何查询接口</b>。
 * 即：不建 {@code LogController}、不写 {@code /api/logs}，接口总数守住 69。
 * 因此本注解纯粹是「写侧」的埋点，与前端页面无关。
 * <b>D49</b>：{@code log:view} 权限码已随 D44 一并从引导数据删除，不再存在于 {@code sys_permission}。
 */
@Documented
@Target(ElementType.METHOD)
@Retention(RetentionPolicy.RUNTIME)
public @interface Log {

    /** 模块名，对应 sys_operation_log.module，如「销售出库」。 */
    String module() default "";

    /** 操作描述，对应 sys_operation_log.operation，如「审核出库单」。 */
    String operation() default "";

    /**
     * 是否记录请求参数 JSON。涉及大报文（如批量导入）的方法可关掉，
     * 避免撑爆 {@code params} 的 2000 字符上限。
     */
    boolean recordParams() default true;
}
