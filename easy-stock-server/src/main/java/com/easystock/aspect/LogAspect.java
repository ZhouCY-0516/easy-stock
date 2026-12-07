package com.easystock.aspect;

import com.easystock.security.UserContext;
import com.fasterxml.jackson.databind.ObjectMapper;
import jakarta.servlet.http.HttpServletRequest;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.aspectj.lang.ProceedingJoinPoint;
import org.aspectj.lang.annotation.Around;
import org.aspectj.lang.annotation.Aspect;
import org.aspectj.lang.reflect.MethodSignature;
import org.springframework.core.annotation.Order;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Component;
import org.springframework.web.context.request.RequestContextHolder;
import org.springframework.web.context.request.ServletRequestAttributes;

import java.lang.reflect.Method;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.regex.Pattern;

/**
 * 操作日志切面 —— 环绕 {@link Log} 标注的方法，把「谁在何时动了什么」写进
 * {@code sys_operation_log} 表。
 *
 * <p><b>决策 D44（本项目冻结口径）</b>：
 * 本切面只负责<b>写</b>。对外<b>不提供</b> {@code /api/logs} 查询接口，也不建 {@code LogController}，
 * 接口总数守住 69。想看日志直接查表即可。
 *
 * <p><b>执行顺序（{@code @Order(2)}）</b>：必须<b>包在 {@code PermissionAspect}（{@code @Order(1)}）里面</b>，
 * 即先鉴权、后记日志。这样 401 / 403 请求不会被无差别记录，
 * 日志表里留下的都是「已通过鉴权、真正触达业务」的操作（架构 §8.4 落库纪律 2）。
 *
 * <p><b>三条落库纪律</b>：
 * <ol>
 *   <li>日志写入<b>不参与业务事务</b>：业务回滚不会带走日志，日志失败也不会拖垮业务
 *       （所以这里全 try-catch，绝不让日志异常冒泡）。</li>
 *   <li>只记录通过鉴权的请求（靠 {@code @Order} 保证）。</li>
 *   <li><b>参数必须脱敏</b>：任何含 {@code password} 字样的字段值一律替换为 {@code ******}，
 *       禁止明文入库（§7.3 敏感信息泄露）。</li>
 * </ol>
 *
 * <p>SQL 全部使用 {@code ?} 占位符，无 {@code ${}} 拼接（§7.6 禁止项）。
 *
 * <p>TODO: Mapper 层落地后改为调用 SysOperationLogMapper，不要再直写 JdbcTemplate。
 */
@Slf4j
@Aspect
@Order(2)
@Component
@RequiredArgsConstructor
public class LogAspect {

    /** params / error_msg 的字段长度上限，与 schema.sql 的 varchar(2000) 对齐。 */
    private static final int MAX_TEXT_LENGTH = 2000;

    /** 命中 password 字样的参数值一律替换。 */
    private static final Pattern PASSWORD_STRING_PATTERN =
            Pattern.compile("(\"[^\"]*[Pp]assword[^\"]*\"\\s*:\\s*)\"[^\"]*\"", Pattern.CASE_INSENSITIVE);

    private static final Pattern PASSWORD_OTHER_PATTERN =
            Pattern.compile("(\"[^\"]*[Pp]assword[^\"]*\"\\s*:\\s*)(true|false|null|-?\\d+(?:\\.\\d+)?)",
                    Pattern.CASE_INSENSITIVE);

    private static final String MASK = "\"******\"";

    private final JdbcTemplate jdbcTemplate;

    private final ObjectMapper objectMapper;

    /**
     * 写入 sys_operation_log。
     * <b>注意字段名与 schema.sql 逐个对齐</b>；本表只追加，无 del_flag / update_time。
     */
    private static final String SQL_INSERT_LOG =
            "INSERT INTO sys_operation_log " +
            "  (user_id, username, real_name, module, operation, request_method, request_url, " +
            "   method_signature, params, ip, user_agent, cost_ms, success, error_msg, create_time) " +
            "VALUES (?,?,?,?,?,?,?,?,?,?,?,?,?,?,?)";

    @Around("@annotation(logAnnotation)")
    public Object around(ProceedingJoinPoint joinPoint, Log logAnnotation) throws Throwable {
        long start = System.currentTimeMillis();
        boolean success = true;
        String errorMsg = null;

        try {
            return joinPoint.proceed();
        } catch (Throwable throwable) {
            success = false;
            // 只存摘要，不存完整堆栈（字段上限 2000）
            errorMsg = truncate(throwable.getClass().getSimpleName() + ": " + throwable.getMessage());
            throw throwable;
        } finally {
            // 无论成功失败都要留痕；且这里的异常绝不能再往外抛
            try {
                saveLog(joinPoint, logAnnotation, System.currentTimeMillis() - start, success, errorMsg);
            } catch (Exception e) {
                log.error("[操作日志落库失败] 不影响主流程", e);
            }
        }
    }

    private void saveLog(ProceedingJoinPoint joinPoint,
                         Log logAnnotation,
                         long costMs,
                         boolean success,
                         String errorMsg) {
        UserContext.LoginUser current = UserContext.get();
        HttpServletRequest request = currentRequest();

        String module = logAnnotation.module();
        String operation = logAnnotation.operation();
        String methodSignature = methodSignature(joinPoint);

        String params = null;
        if (logAnnotation.recordParams()) {
            params = truncate(maskPassword(toJson(joinPoint.getArgs())));
        }

        jdbcTemplate.update(SQL_INSERT_LOG,
                current == null ? null : current.getUserId(),
                current == null ? null : current.getUsername(),
                current == null ? null : current.getRealName(),
                module,
                operation,
                request == null ? null : request.getMethod(),
                request == null ? methodSignature : request.getRequestURI(),
                methodSignature,
                params,
                request == null ? null : clientIp(request),
                request == null ? null : truncate(request.getHeader("User-Agent")),
                (int) Math.min(costMs, Integer.MAX_VALUE),
                success ? 1 : 0,
                errorMsg,
                LocalDateTime.now());
    }

    // ---------------- 工具方法 ----------------

    private HttpServletRequest currentRequest() {
        try {
            ServletRequestAttributes attributes =
                    (ServletRequestAttributes) RequestContextHolder.getRequestAttributes();
            return attributes == null ? null : attributes.getRequest();
        } catch (Exception e) {
            return null;
        }
    }

    /** 方法全限定签名，便于按代码位置定位日志。 */
    private String methodSignature(ProceedingJoinPoint joinPoint) {
        MethodSignature signature = (MethodSignature) joinPoint.getSignature();
        Method method = signature.getMethod();
        return method.getDeclaringClass().getName() + "#" + method.getName();
    }

    /**
     * 入参转 JSON。跳过 HttpServletRequest / Response 这类无法序列化的对象。
     */
    private String toJson(Object[] args) {
        if (args == null || args.length == 0) {
            return null;
        }
        List<Object> serializable = new ArrayList<>(args.length);
        for (Object arg : args) {
            if (arg instanceof HttpServletRequest || arg instanceof jakarta.servlet.http.HttpServletResponse) {
                continue;
            }
            serializable.add(arg);
        }
        if (serializable.isEmpty()) {
            return null;
        }
        try {
            return objectMapper.writeValueAsString(serializable);
        } catch (Exception e) {
            // 序列化不了就退化成类型列表，绝不让日志影响业务
            List<String> types = new ArrayList<>(serializable.size());
            for (Object item : serializable) {
                types.add(item == null ? "null" : item.getClass().getSimpleName());
            }
            return types.toString();
        }
    }

    /**
     * 脱敏：把 JSON 中所有字段名含 password 的值替换为 "******。
     * 覆盖 oldPassword / newPassword / confirmPassword 等变体。
     */
    private String maskPassword(String json) {
        if (json == null) {
            return null;
        }
        String masked = PASSWORD_STRING_PATTERN.matcher(json).replaceAll("$1" + MASK);
        return PASSWORD_OTHER_PATTERN.matcher(masked).replaceAll("$1" + MASK);
    }

    /** 取真实客户端 IP：优先代理头，回落 remoteAddr。 */
    private String clientIp(HttpServletRequest request) {
        String forwarded = request.getHeader("X-Forwarded-For");
        if (forwarded != null && !forwarded.isBlank()) {
            return forwarded.split(",")[0].trim();
        }
        String realIp = request.getHeader("X-Real-IP");
        if (realIp != null && !realIp.isBlank()) {
            return realIp;
        }
        return request.getRemoteAddr();
    }

    /** 按 varchar(2000) 截断，避免 DataIntegrityViolation。 */
    private String truncate(String text) {
        if (text == null) {
            return null;
        }
        return text.length() <= MAX_TEXT_LENGTH ? text : text.substring(0, MAX_TEXT_LENGTH);
    }
}
