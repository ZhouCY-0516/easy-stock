package com.easystock.security;

import com.easystock.common.BizException;
import com.easystock.common.ErrorCode;
import lombok.extern.slf4j.Slf4j;
import org.aspectj.lang.ProceedingJoinPoint;
import org.aspectj.lang.annotation.Around;
import org.aspectj.lang.annotation.Aspect;
import org.aspectj.lang.reflect.MethodSignature;
import org.springframework.core.annotation.Order;
import org.springframework.stereotype.Component;

import java.lang.reflect.Method;

/**
 * 权限切面 —— 解析方法上的 {@link RequirePermission} 并与当前用户权限码集合比对。
 *
 * <p><b>职责边界</b>：认证（你是谁）由 {@code JwtInterceptor} 负责，
 * 授权（你能不能做）由本切面负责，两者代码互不耦合（架构 §1.3 关键设计点 1）。
 *
 * <p><b>执行顺序（{@code @Order(1)}）</b>：
 * 本切面必须<b>包在 {@code LogAspect}（{@code @Order(2)}）外面</b>，
 * 即先鉴权、后记日志。这样 403 请求不会进 {@code LogAspect}，
 * {@code sys_operation_log} 表里留下的都是「已通过鉴权、真正触达业务」的操作
 * （架构 §8.4 落库纪律 2）。
 *
 * <p><b>越权防护</b>：不做任何角色码的「超级管理员直通」后门。
 * ADMIN 的全部权限已由 {@code docs/sql/data.sql} 显式授予（41 条），
 * 权限判断只有一个入口 —— 权限码集合比对，避免出现「两处口径不一致」的漏洞。
 */
@Slf4j
@Aspect
@Order(1)
@Component
public class PermissionAspect {

    /**
     * 环绕通知：读取方法上的 {@code @RequirePermission}，比对 {@code UserContext} 中的权限集合。
     */
    @Around("@annotation(requirePermission)")
    public Object around(ProceedingJoinPoint joinPoint, RequirePermission requirePermission) throws Throwable {
        UserContext.LoginUser current = UserContext.get();

        // ① 未登录：理论上到不了这里（拦截器已拦），兜住以防拦截器排除路径被误配
        if (current == null) {
            throw BizException.unauthorized(ErrorCode.UNAUTHORIZED.getMessage());
        }

        // ② 注解留空 = 只需登录，不校验具体权限码
        String required = requirePermission.value();
        if (required == null || required.isBlank()) {
            return joinPoint.proceed();
        }

        // ③ 权限码不在集合内 → 403
        if (!current.hasPermission(required)) {
            String message = requirePermission.message().isBlank()
                    ? ErrorCode.FORBIDDEN.getMessage()
                    : requirePermission.message();
            log.warn("[越权拦截] user={}(role={}) 尝试访问需要权限 [{}] 的方法 {}",
                    current.getUsername(), current.getRoleCode(), required, methodSignature(joinPoint));
            throw new PermissionDeniedException(message);
        }

        return joinPoint.proceed();
    }

    /** 取方法全限定签名，便于日志定位。 */
    private String methodSignature(ProceedingJoinPoint joinPoint) {
        MethodSignature signature = (MethodSignature) joinPoint.getSignature();
        Method method = signature.getMethod();
        return method.getDeclaringClass().getName() + "#" + method.getName();
    }
}
