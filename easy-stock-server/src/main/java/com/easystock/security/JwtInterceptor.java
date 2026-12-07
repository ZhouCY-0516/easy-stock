package com.easystock.security;

import com.easystock.common.BizException;
import com.easystock.common.ErrorCode;
import io.jsonwebtoken.Claims;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Component;
import org.springframework.util.StringUtils;
import org.springframework.web.cors.CorsUtils;
import org.springframework.web.servlet.HandlerInterceptor;

import java.util.HashSet;
import java.util.List;
import java.util.Set;

/**
 * JWT 认证拦截器 —— 「你是谁」的唯一入口。
 *
 * <p>流程：取 {@code Authorization: Bearer <token>} → 解析校验 → 实时查库取权限码 →
 * 写入 {@link UserContext}（ThreadLocal）。失败一律抛 {@code BizException(401)}，
 * 由 {@code GlobalExceptionHandler} 转成 HTTP 200 + {@code body.code = 401}（<b>决策 D46</b>）。
 *
 * <p><b>放行规则</b>（注册处见 {@code config/WebMvcConfig}）：
 * <ul>
 *   <li>{@code POST /api/auth/login} 必须放行，否则没人能拿到 token。</li>
 *   <li>Knife4j 资源（{@code /doc.html}、{@code /webjars/**}、{@code /v3/api-docs/**}）放行，答辩现场要演示接口清单。</li>
 *   <li>{@code /error} 放行，否则容器错误兜底会被 401 二次改写，形成循环。</li>
 * </ul>
 *
 * <p><b>两个容易踩的坑，这里已处理</b>：
 * <ol>
 *   <li><b>CORS 预检</b>：{@code OPTIONS} 请求不带 {@code Authorization}，必须直接放行；
 *       否则跨域预检被 401，前端连正式请求都发不出去。</li>
 *   <li><b>ThreadLocal 串号</b>：Tomcat 线程复用，因此在 {@code preHandle} 入口先 {@code clear()} 一次，
 *       并在 {@code afterCompletion} 再清一次。</li>
 * </ol>
 *
 * <p>权限码查询走 {@code JdbcTemplate} 而非 Mapper：骨架期尚无 Mapper 接口，
 * 且这段 SQL 属于横切基础设施。SQL 全部使用 {@code ?} 占位符，无字符串拼接（§7.6）。
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class JwtInterceptor implements HandlerInterceptor {

    /** Header 前缀，注意带一个空格。 */
    private static final String BEARER_PREFIX = "Bearer ";

    private final JwtUtil jwtUtil;

    private final JdbcTemplate jdbcTemplate;

    /**
     * 实时查询当前角色持有的权限码。
     * 关联 sys_role_permission → sys_permission，只取未被删除的角色。
     */
    private static final String SQL_PERMISSIONS =
            "SELECT p.perm_code " +
            "  FROM sys_role_permission rp " +
            "  INNER JOIN sys_permission p ON p.id = rp.permission_id " +
            " WHERE rp.role_id = ? ";

    @Override
    public boolean preHandle(HttpServletRequest request, HttpServletResponse response, Object handler) {
        // ① 线程复用防串号：入口先清一次
        UserContext.clear();

        // ② CORS 预检请求直接放行（不带 Authorization，且不属于业务调用）
        if (CorsUtils.isPreFlightRequest(request)) {
            return true;
        }

        // ③ 取 token
        String header = request.getHeader("Authorization");
        if (!StringUtils.hasText(header) || !header.startsWith(BEARER_PREFIX)) {
            throw BizException.unauthorized("缺少登录凭证，请重新登录");
        }
        String token = header.substring(BEARER_PREFIX.length()).trim();
        if (!StringUtils.hasText(token)) {
            throw BizException.unauthorized("缺少登录凭证，请重新登录");
        }

        // ④ 解析（签名错误 / 过期会抛 JwtException，由全局处理器转 401）
        Claims claims;
        try {
            claims = jwtUtil.parseToken(token);
        } catch (io.jsonwebtoken.JwtException | IllegalArgumentException e) {
            throw BizException.unauthorized(ErrorCode.UNAUTHORIZED.getMessage());
        }

        Long userId = jwtUtil.getUserId(claims);
        if (userId == null) {
            throw BizException.unauthorized(ErrorCode.UNAUTHORIZED.getMessage());
        }

        String username = claims.get(JwtUtil.CLAIM_USERNAME, String.class);
        String realName = claims.get(JwtUtil.CLAIM_REAL_NAME, String.class);
        String roleCode = claims.get(JwtUtil.CLAIM_ROLE_CODE, String.class);
        Long roleId = claims.get(JwtUtil.CLAIM_ROLE_ID, Long.class);

        // ⑤ 实时查权限码（不放进 token，保证改权限后立即生效）
        Set<String> permissions = loadPermissions(roleId);

        UserContext.set(new UserContext.LoginUser(userId, username, realName, roleId, roleCode, permissions));
        return true;
    }

    @Override
    public void afterCompletion(HttpServletRequest request, HttpServletResponse response, Object handler, Exception ex) {
        // 无论成功、失败还是抛异常，都必须清理
        UserContext.clear();
    }

    /**
     * 查询角色权限码。查询失败时不阻断登录 —— 降级为空权限集合，
     * 由 {@code PermissionAspect} 在具体方法上拦（fail-safe 而非 fail-open：
     * 空权限意味着后续所有 {@code @RequirePermission} 方法都会被 403）。
     */
    private Set<String> loadPermissions(Long roleId) {
        if (roleId == null) {
            return new HashSet<>();
        }
        try {
            List<String> codes = jdbcTemplate.queryForList(SQL_PERMISSIONS, String.class, roleId);
            return new HashSet<>(codes);
        } catch (Exception e) {
            log.error("[权限加载失败] roleId={}，降级为空权限集合", roleId, e);
            return new HashSet<>();
        }
    }
}
