package com.easystock.security;

import java.lang.annotation.Documented;
import java.lang.annotation.ElementType;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;

/**
 * 方法级权限注解 —— 后端鉴权的<b>唯一权威</b>。
 *
 * <p>用法（贴在 Service 或 Controller 方法上）：
 * <pre>{@code
 * @RequirePermission("outbound:audit")
 * public void audit(Long orderId, boolean pass, String remark) { ... }
 * }</pre>
 *
 * <p>取值必须来自 {@code sys_permission.perm_code}（见 {@code docs/sql/data.sql} 的按钮权限清单，
 * 如 {@code product:create} / {@code inbound:audit} / {@code outbound:submit} / {@code alert:handle}）。
 *
 * <p><b>为什么它是权威</b>（{@code docs/site-spec.md} §2.3）：
 * 前端 {@code v-permission} 只做按钮显隐（体验优化层），可以被绕过；
 * 真正拦住越权请求的是 {@code PermissionAspect} 读本注解做的服务端比对。
 *
 * <p><b>决策 D44 / D49</b>：{@code /api/logs} 接口已删除，
 * {@code log:view} 权限码也已从 {@code sys_permission} 引导数据中移除（D49）；
 * 因此本注解<b>不会</b>出现 {@code @RequirePermission("log:view")}。
 * 联调时若发现 {@code permissions[]} 里仍有它，是 {@code data.sql} 没重跑，
 * 重跑引导数据即可，<b>不要在代码里写排除逻辑把它掩掉</b>。
 */
@Documented
@Target({ElementType.METHOD, ElementType.TYPE})
@Retention(RetentionPolicy.RUNTIME)
public @interface RequirePermission {

    /**
     * 权限码，例如 {@code "outbound:audit"}。
     * 留空表示「只需登录即可」，切面只校验登录态不校验权限码。
     */
    String value() default "";

    /** 无权限时的提示文案；默认用 ErrorCode.FORBIDDEN 的通用文案。 */
    String message() default "";
}
