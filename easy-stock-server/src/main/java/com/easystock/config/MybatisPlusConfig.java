package com.easystock.config;

import com.baomidou.mybatisplus.annotation.DbType;
import com.baomidou.mybatisplus.core.handlers.MetaObjectHandler;
import com.baomidou.mybatisplus.extension.plugins.MybatisPlusInterceptor;
import com.baomidou.mybatisplus.extension.plugins.inner.PaginationInnerInterceptor;
import org.apache.ibatis.reflection.MetaObject;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.transaction.annotation.EnableTransactionManagement;

import java.time.LocalDateTime;

/**
 * MyBatis-Plus 配置 —— 分页插件 + 元对象自动填充。
 *
 * <p>对齐 {@code docs/architecture-design.md} §5.3：
 * 分页由 {@code PaginationInnerInterceptor(DbType.MYSQL)} 实现，
 * Mapper 方法入参 {@code Page<T>}、返回 {@code IPage<T>}，
 * Controller 侧统一用 {@code PageResult.of(IPage)} 装配（数组字段固定 {@code records}）。
 *
 * <p>元对象填充说明（{@code MetaObjectHandler}）：
 * <ul>
 *   <li>插入时自动填 {@code createTime} / {@code updateTime} / {@code delFlag=0}。</li>
 *   <li>更新时自动填 {@code updateTime}。</li>
 *   <li>用 {@code strictXxxFill} 而非 {@code setFieldValByName}：实体里没有该字段时静默跳过，
 *       因此 {@code inv_transaction}（只追加、无 update_time）、{@code biz_order_item}
 *       （D11 无 del_flag）这类「字段不齐」的表不会被误填。</li>
 * </ul>
 *
 * <p>全局逻辑删除字段 {@code del_flag}（1/0）与雪花主键 {@code assign_id} 在
 * {@code application.yml} 的 {@code mybatis-plus.global-config.db-config} 下配置，此处不重复声明。
 * 雪花 ID 正是 <b>D47</b>「ID 序列化为 String」的由来。
 */
@Configuration
@EnableTransactionManagement
public class MybatisPlusConfig {

    /**
     * 分页插件。放在同一个拦截器链里，后续如需再加乐观锁 / 防全表更新插件，
     * 继续 {@code addInnerInterceptor} 即可。
     */
    @Bean
    public MybatisPlusInterceptor mybatisPlusInterceptor() {
        MybatisPlusInterceptor interceptor = new MybatisPlusInterceptor();
        PaginationInnerInterceptor pagination = new PaginationInnerInterceptor(DbType.MYSQL);
        // 单页上限：超过则回落到该值，防止 pageSize 被恶意放大拖垮数据库
        pagination.setMaxLimit(500L);
        // 溢出总页数时回到首页，避免「查第 99 页返回空列表」的体验问题
        pagination.setOverflow(true);
        interceptor.addInnerInterceptor(pagination);
        return interceptor;
    }

    /** 自动填充 create_time / update_time / del_flag。 */
    @Bean
    public MetaObjectHandler auditMetaObjectHandler() {
        return new AuditMetaObjectHandler();
    }

    /**
     * 审计字段自动填充实现。
     * 作为内部类放在配置里，避免骨架期为一个 20 行的处理器再单开一个包。
     */
    static class AuditMetaObjectHandler implements MetaObjectHandler {

        @Override
        public void insertFill(MetaObject metaObject) {
            LocalDateTime now = LocalDateTime.now();
            // strictInsertFill：字段不存在或已有值时跳过，绝不覆盖调用方显式传入的值
            this.strictInsertFill(metaObject, "createTime", LocalDateTime.class, now);
            this.strictInsertFill(metaObject, "updateTime", LocalDateTime.class, now);
            this.strictInsertFill(metaObject, "delFlag", Integer.class, 0);
        }

        @Override
        public void updateFill(MetaObject metaObject) {
            this.strictUpdateFill(metaObject, "updateTime", LocalDateTime.class, LocalDateTime.now());
        }
    }
}
