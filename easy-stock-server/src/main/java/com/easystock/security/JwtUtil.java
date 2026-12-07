package com.easystock.security;

import io.jsonwebtoken.Claims;
import io.jsonwebtoken.JwtException;
import io.jsonwebtoken.Jwts;
import io.jsonwebtoken.security.Keys;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

import javax.crypto.SecretKey;
import java.nio.charset.StandardCharsets;
import java.util.Date;
import java.util.HashMap;
import java.util.Map;

/**
 * JWT 签发与解析工具（jjwt 0.12.6）。
 *
 * <p>约定：
 * <ul>
 *   <li>有效期 {@code expiresIn = 28800 秒（8 小时）}，由配置项 {@code jwt.expire-hours = 8} 换算而来。</li>
 *   <li>密钥取自配置项 {@code jwt.secret}，<b>不得硬编码在 Java 代码里</b>
 *       （{@code docs/site-spec.md} §6.2）。泄露等同于可伪造任意角色 token。</li>
 *   <li>token 只承载身份（userId / username / realName / roleId / roleCode），
 *       <b>不承载权限码集合</b> —— 权限在 {@code JwtInterceptor} 里实时查库，
 *       保证管理员改完角色权限后立即生效。</li>
 * </ul>
 *
 * <p><b>决策 D46</b>：解析失败时抛出 {@code JwtException} / {@code IllegalArgumentException}，
 * 由 {@code GlobalExceptionHandler} 统一转成 HTTP 200 + {@code body.code = 401}。
 */
@Slf4j
@Component
public class JwtUtil {

    /** 默认有效期（秒）：8 小时。配置读取失败时兜底，保证启动不会因为少一个键就崩。 */
    public static final long DEFAULT_EXPIRE_SECONDS = 28800L;

    /** Claim 键名常量，避免在拦截器里散落字符串字面量。 */
    public static final String CLAIM_USERNAME = "username";
    public static final String CLAIM_REAL_NAME = "realName";
    public static final String CLAIM_ROLE_ID = "roleId";
    public static final String CLAIM_ROLE_CODE = "roleCode";

    private final SecretKey secretKey;

    private final long expireSeconds;

    public JwtUtil(@Value("${jwt.secret}") String secret,
                   @Value("${jwt.expire-hours:8}") long expireHours) {
        // HS256 要求密钥长度 >= 32 字节；太短会在 Keys.hmacShaKeyFor 处直接抛异常
        this.secretKey = Keys.hmacShaKeyFor(secret.getBytes(StandardCharsets.UTF_8));
        this.expireSeconds = expireHours > 0 ? expireHours * 3600L : DEFAULT_EXPIRE_SECONDS;
    }

    /** 有效期（秒），默认 28800。 */
    public long getExpireSeconds() {
        return expireSeconds;
    }

    /**
     * 签发 token。
     *
     * @param userId   用户 ID（作为 JWT 的 subject）
     * @param username 登录账号
     * @param realName 姓名
     * @param roleId   角色 ID
     * @param roleCode 角色码 ADMIN / WAREHOUSE / SALES
     * @return 紧凑型 JWT 字符串
     */
    public String generateToken(Long userId, String username, String realName, Long roleId, String roleCode) {
        Map<String, Object> claims = new HashMap<>(8);
        claims.put(CLAIM_USERNAME, username);
        claims.put(CLAIM_REAL_NAME, realName);
        claims.put(CLAIM_ROLE_ID, roleId);
        claims.put(CLAIM_ROLE_CODE, roleCode);

        Date now = new Date();
        Date expiration = new Date(now.getTime() + expireSeconds * 1000L);

        return Jwts.builder()
                .claims(claims)
                .subject(String.valueOf(userId))
                .issuedAt(now)
                .expiration(expiration)
                .signWith(secretKey)
                .compact();
    }

    /** 解析 token；签名错误 / 过期 / 格式非法一律抛 JwtException，由全局处理器转 401。 */
    public Claims parseToken(String token) {
        return Jwts.parser()
                .verifyWith(secretKey)
                .build()
                .parseSignedClaims(token)
                .getPayload();
    }

    /** 从 Claims 中取用户 ID。 */
    public Long getUserId(Claims claims) {
        String subject = claims.getSubject();
        return subject == null ? null : Long.valueOf(subject);
    }

    /** 静默校验（不抛异常），用于「只想知道还有效吗」的场景。 */
    public boolean isTokenValid(String token) {
        try {
            parseToken(token);
            return true;
        } catch (JwtException | IllegalArgumentException e) {
            return false;
        }
    }
}
