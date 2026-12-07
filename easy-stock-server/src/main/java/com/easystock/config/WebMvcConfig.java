package com.easystock.config;

import com.easystock.security.JwtInterceptor;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Configuration;
import org.springframework.web.servlet.config.annotation.CorsRegistry;
import org.springframework.web.servlet.config.annotation.InterceptorRegistry;
import org.springframework.web.servlet.config.annotation.WebMvcConfigurer;

import java.util.Arrays;
import java.util.List;

/**
 * Web MVC 配置 —— CORS + JWT 拦截器注册（架构 §1.2 的「③ 网关/拦截层」）。
 *
 * <p><b>CORS</b>：精确配置来源，<b>不使用 {@code "*"}</b>（§7.6 明令禁止
 * {@code allowedOrigins("*")} 配 {@code allowCredentials(true)}）。
 * 来源取自 {@code easy-stock.cors.allowed-origins}，开发环境默认 {@code http://localhost:5173}。
 * 开发环境推荐再叠一层 Vite proxy（{@code /api → http://localhost:8080}），从源头消灭跨域。
 *
 * <p><b>拦截器</b>：{@code JwtInterceptor} 只拦 {@code /api/**}，并排除：
 * <ul>
 *   <li>{@code /api/auth/login} —— 登录是拿 token 的唯一入口，必须放行。</li>
 *   <li>Knife4j 资源 —— 答辩现场要打开 {@code /doc.html} 演示 69 个接口。</li>
 *   <li>{@code /error} —— 否则容器兜底会被 401 二次改写。</li>
 * </ul>
 *
 * <p><b>决策 D46 无关项</b>：本类只决定「要不要鉴权」，不决定响应码。
 */
@Slf4j
@Configuration
@RequiredArgsConstructor
public class WebMvcConfig implements WebMvcConfigurer {

    private final JwtInterceptor jwtInterceptor;

    /** 允许跨域的来源，逗号分隔。为空则不注册 CORS 映射。 */
    @Value("${easy-stock.cors.allowed-origins:http://localhost:5173,http://127.0.0.1:5173}")
    private String allowedOrigins;

    /** 需要放行的路径（登录 + 接口文档 + 错误兜底）。 */
    private static final List<String> EXCLUDE_PATTERNS = Arrays.asList(
            "/api/auth/login",
            "/doc.html",
            "/webjars/**",
            "/swagger-resources/**",
            "/v3/api-docs/**",
            "/swagger-ui/**",
            "/favicon.ico",
            "/error"
    );

    @Override
    public void addCorsMappings(CorsRegistry registry) {
        String[] origins = Arrays.stream(allowedOrigins.split(","))
                .map(String::trim)
                .filter(s -> !s.isEmpty())
                .toArray(String[]::new);
        if (origins.length == 0) {
            log.warn("[CORS] 未配置 easy-stock.cors.allowed-origins，跳过 CORS 注册");
            return;
        }
        registry.addMapping("/api/**")
                .allowedOriginPatterns(origins)
                .allowedMethods("GET", "POST", "PUT", "DELETE", "OPTIONS")
                .allowedHeaders("*")
                .exposedHeaders("Authorization")
                .allowCredentials(true)
                .maxAge(3600);
        log.info("[CORS] /api/** 允许来源：{}", Arrays.toString(origins));
    }

    @Override
    public void addInterceptors(InterceptorRegistry registry) {
        registry.addInterceptor(jwtInterceptor)
                .addPathPatterns("/api/**")
                .excludePathPatterns(EXCLUDE_PATTERNS);
    }
}
