package com.easystock.config;

import io.swagger.v3.oas.models.OpenAPI;
import io.swagger.v3.oas.models.info.Contact;
import io.swagger.v3.oas.models.info.Info;
import io.swagger.v3.oas.models.security.SecurityRequirement;
import io.swagger.v3.oas.models.security.SecurityScheme;
import lombok.extern.slf4j.Slf4j;
import org.springdoc.core.models.GroupedOpenApi;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/**
 * Knife4j 4.x（OpenAPI3）接口文档配置。
 *
 * <p>用途：答辩现场打开 {@code http://localhost:8080/doc.html} 演示 69 个接口清单
 * （{@code docs/architecture-design.md} §4.5）。开关取自 {@code knife4j.enable}。
 *
 * <p>分组说明：这里只建<b>一个</b>分组，扫描 {@code com.easystock.controller} 下全部接口。
 * 后续若想按模块拆分展示（采购 / 销售 / 库存 / 报表），照此再 {@code GroupedOpenApi.Builder} 一组即可。
 *
 * <p>安全方案：全局声明 {@code Authorization: Bearer <token>}，
 * 这样在 {@code /doc.html} 上调试非登录接口时不必每次手敲 Header。
 *
 * <p><b>决策 D46 提醒</b>：文档页展示的是响应体结构；无论 code 是多少，HTTP 状态码都是 200。
 */
@Slf4j
@Configuration
@ConditionalOnProperty(prefix = "knife4j", name = "enable", havingValue = "true", matchIfMissing = true)
public class Knife4jConfig {

    /** Bearer 认证在 OpenAPI 中的方案名，Controller 侧可用 @SecurityRequirement 引用。 */
    public static final String SECURITY_SCHEME_NAME = "Authorization";

    @Value("${spring.application.name:easy-stock-server}")
    private String applicationName;

    @Bean
    public OpenAPI easyStockOpenAPI() {
        return new OpenAPI()
                .info(new Info()
                        .title("存易通 EasyStock · 接口文档")
                        .description("小微企业进销存系统后端接口。"
                                + "统一响应包装 {code, message, data}；"
                                + "<b>HTTP 状态码恒为 200，业务结果一律看 body.code</b>（决策 D46）；"
                                + "Long 型 ID 一律以字符串下发（决策 D47）。")
                        .version("v1.0.0")
                        .contact(new Contact().name("成都东软学院 · 软件工程期末作业").email("")))
                // 全局携带 Bearer token
                .addSecurityItem(new SecurityRequirement().addList(SECURITY_SCHEME_NAME))
                .schemaRequirement(SECURITY_SCHEME_NAME, new SecurityScheme()
                        .name(SECURITY_SCHEME_NAME)
                        .type(SecurityScheme.Type.HTTP)
                        .in(SecurityScheme.In.HEADER)
                        .scheme("bearer")
                        .bearerFormat("JWT")
                        .description("登录接口返回的 token，格式为：Bearer <token>"));
    }

    /**
     * 单一分组：扫描全部 Controller。
     * 骨架期 {@code com.easystock.controller} 包还不存在，分组会是空的，属正常现象。
     */
    @Bean
    public GroupedOpenApi easyStockApiGroup() {
        return GroupedOpenApi.builder()
                .group("01-全部接口")
                .displayName("EasyStock 全部接口（69 个）")
                .packagesToScan("com.easystock.controller")
                .pathsToMatch("/api/**")
                .build();
    }
}
