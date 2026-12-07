package com.easystock.config;

import com.fasterxml.jackson.databind.SerializationFeature;
import com.fasterxml.jackson.databind.module.SimpleModule;
import com.fasterxml.jackson.databind.ser.std.ToStringSerializer;
import com.fasterxml.jackson.datatype.jsr310.JavaTimeModule;
import org.springframework.boot.autoconfigure.jackson.Jackson2ObjectMapperBuilderCustomizer;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

import java.util.TimeZone;

/**
 * Jackson 全局序列化配置 —— <b>决策 D47（ID 序列化）</b> 的落地位置。
 *
 * <p>规则：
 * <ul>
 *   <li><b>所有 {@code Long}（含 {@code long} 基本类型）一律序列化为字符串下发</b>。
 *       原因：主键走 MyBatis-Plus 雪花 ID（{@code assign_id}），数值会超过 JS 的安全整数上限
 *       {@code 2^53}，前端用 Number 接收会丢精度（末几位变成 0）。
 *       见 {@code docs/api/openapi.yaml} 的 {@code ResultOfId}：id 以 {@code '1900000000000000001'} 示例。</li>
 *   <li><b>金额与数量仍是数字，绝不串化</b>。它们的类型是 {@code BigDecimal}（对应
 *       {@code decimal(12,2)} / {@code decimal(14,3)} / 成本类 {@code decimal(12,4)}），
 *       本配置不注册任何 BigDecimal 序列化器，因此保持数字；
 *       同时开启 {@code WRITE_BIGDECIMAL_AS_PLAIN}，避免大数值被写成科学计数法。</li>
 *   <li>时间统一 {@code Asia/Shanghai}，与 JDBC 的 {@code serverTimezone} 保持一致，
 *       否则会出现「存进去 8 点、取出来 16 点」的经典时差问题。</li>
 * </ul>
 *
 * <p><b>决策 D45（成本裁剪）</b>：这里<b>不设置</b> {@code serializationInclusion(NON_NULL)}。
 * 成本类字段无权限时必须原样下发 {@code null}，序列化层不能把 null 抹掉或兜底成 0。
 *
 * <p><b>⚠ 改这个文件前必须知道的一个坑</b>：
 * {@code builder.modules(Module...)} 是<b>整体赋值</b>而不是「追加」。一旦显式调用它，
 * Spring 就不会再注册 well-known modules（{@code Jdk8Module} / {@code JavaTimeModule} /
 * {@code ParameterNamesModule}）。本类早期只传了 Long 模块，导致 {@code JavaTimeModule} 从未注册，
 * 所有带 {@code LocalDateTime} 的 VO 一律 500（已实测命中 {@code #61 GET /api/users}、
 * {@code #66 GET /api/roles}）。因此现在把 {@code JavaTimeModule} 一并列出。
 * <b>后续若要再加模块，必须继续往 {@code builder.modules(...)} 的入参里加，
 * 不要另开一个 {@code Jackson2ObjectMapperBuilderCustomizer} 再调一次 {@code modules(...)}
 * —— 后者会把这里的 Long→String 模块顶掉，直接违反 D47。</b>
 */
@Configuration
public class JacksonConfig {

    @Bean
    public Jackson2ObjectMapperBuilderCustomizer easyStockJacksonCustomizer() {
        return builder -> {
            SimpleModule longModule = new SimpleModule("easy-stock-long-to-string");
            // D47：Long / long 全部转字符串
            longModule.addSerializer(Long.class, ToStringSerializer.instance);
            longModule.addSerializer(Long.TYPE, ToStringSerializer.instance);
            // 明确不注册 BigDecimal 序列化器 —— 金额与数量保持数字（D47、BR-STK-04）

            // ⚠ 这里必须把 JavaTimeModule 一起列进来，不能只写 modules(longModule)。
            //   原因（踩过的坑，见本文件底部注释）：Jackson2ObjectMapperBuilder#modules(Module...)
            //   是「整体赋值」，一旦显式设置，Spring 就不再注册 well-known modules
            //   （Jdk8Module / JavaTimeModule / ParameterNamesModule）。此前只传 longModule，
            //   结果任何带 LocalDateTime 的 VO 都返回 500：
            //   InvalidDefinitionException: Java 8 date/time type java.time.LocalDateTime
            //   not supported by default（已实测命中 #61 GET /api/users、#66 GET /api/roles）。
            builder.modules(longModule, new JavaTimeModule());

            // 金额以普通十进制输出，杜绝 1E+3 这类科学计数法
            builder.featuresToEnable(SerializationFeature.WRITE_BIGDECIMAL_AS_PLAIN);

            // 关掉时间戳输出：未标 @JsonFormat 的 LocalDateTime 至少输出成 ISO 字符串
            // （2025-06-15T08:55:10），而不是 [2025,6,15,8,55,10] 数组 —— 数组形态前端没法用。
            // 契约要求的 yyyy-MM-dd HH:mm:ss 由各 VO 字段上的 @JsonFormat 保证。
            builder.featuresToDisable(SerializationFeature.WRITE_DATES_AS_TIMESTAMPS);

            // 时间口径与库一致
            builder.timeZone(TimeZone.getTimeZone("Asia/Shanghai"));
        };
    }
}
