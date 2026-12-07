package com.easystock.bootstrap;

import cn.hutool.crypto.digest.BCrypt;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.core.annotation.Order;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Component;

import java.util.List;

/**
 * 系统引导：创建第一个管理员账号（<b>决策 D40</b>）。
 *
 * <p><b>决策 D40（数据三层边界）</b>三层分别是：
 * <ol>
 *   <li>表结构 —— {@code docs/sql/schema.sql}；</li>
 *   <li>系统引导数据 —— {@code docs/sql/data.sql} + 本类（BCrypt 哈希在 SQL 里算不出来，只能由后端生成）；</li>
 *   <li>业务数据 —— 一律由页面录入，<b>禁止写业务种子数据脚本</b>。</li>
 * </ol>
 * 本类只做第 2 层里「SQL 做不了的那一步」，绝不写入任何商品 / 单据 / 库存等业务数据。
 *
 * <p>TODO: Mapper 层落地后改为调用 SysUserMapper，不要再直写 JdbcTemplate。
 *
 * <p><b>幂等性（硬性要求）</b>：
 * 启动时检查 {@code sys_user} 是否已存在 {@code ADMIN} 角色账号或同名 {@code admin} 账号，
 * <b>已存在则直接跳过，绝不覆盖已有密码</b> —— 否则每次重启都会把管理员口令重置回初始值，
 * 用户改过的密码会被静默抹掉。
 *
 * <p><b>口令处理</b>：用 Hutool 的 {@code BCrypt} 做加盐慢哈希（等价于 Spring Security 的
 * {@code BCryptPasswordEncoder}），明文不落库、不进日志。
 * 初始口令取自配置项 {@code easy-stock.bootstrap.admin-password}，<b>不硬编码</b>。
 */
@Slf4j
@Component
@Order(1)
@RequiredArgsConstructor
public class AdminBootstrap implements ApplicationRunner {

    /** 统计「已是 ADMIN 角色的未删除账号」数量。 */
    private static final String SQL_COUNT_ADMIN_USER =
            "SELECT COUNT(1) FROM sys_user u " +
            " INNER JOIN sys_role r ON r.id = u.role_id " +
            " WHERE u.del_flag = 0 AND r.role_code = ? ";

    /** 统计同名账号（防止 admin 账号存在但角色被改，导致唯一索引冲突）。 */
    private static final String SQL_COUNT_BY_USERNAME =
            "SELECT COUNT(1) FROM sys_user WHERE del_flag = 0 AND username = ? ";

    /** 查 ADMIN 角色 ID。 */
    private static final String SQL_ROLE_ID =
            "SELECT id FROM sys_role WHERE del_flag = 0 AND role_code = ? ";

    /** 建号。create_time / update_time / del_flag 显式给值，不依赖后续才补的自动填充。 */
    private static final String SQL_INSERT_ADMIN =
            "INSERT INTO sys_user " +
            "  (username, password, real_name, role_id, status, create_time, update_time, del_flag) " +
            "VALUES (?,?,?,?,1,NOW(),NOW(),0)";

    private final JdbcTemplate jdbcTemplate;

    @Value("${easy-stock.bootstrap.admin-username:admin}")
    private String adminUsername;

    /**
     * 管理员初始口令，与 docs 五处文档口径一致（123456）；演示环境使用，上线前应修改（D40）。
     * ⚠ 修改时必须同时改本注解的默认值与 application.yml 的 easy-stock.bootstrap.admin-password，
     * 两处不同步会导致「不配该键时回落成旧默认值」。
     */
    @Value("${easy-stock.bootstrap.admin-password:123456}")
    private String adminPassword;

    @Value("${easy-stock.bootstrap.admin-real-name:系统管理员}")
    private String adminRealName;

    @Override
    public void run(ApplicationArguments args) {
        try {
            bootstrapAdmin();
        } catch (Exception e) {
            // 引导失败不阻断启动：库还没建、data.sql 没导时本就该失败，
            // 但让应用起来才能打开 /doc.html 排查。
            log.error("[AdminBootstrap] 首个管理员引导失败，不影响应用启动。请确认已执行 "
                    + "docs/sql/schema.sql 与 docs/sql/data.sql", e);
        }
    }

    private void bootstrapAdmin() {
        // ① 幂等闸门 1：已有 ADMIN 角色账号 → 跳过
        Integer adminCount = jdbcTemplate.queryForObject(SQL_COUNT_ADMIN_USER, Integer.class, "ADMIN");
        if (adminCount != null && adminCount > 0) {
            log.info("[AdminBootstrap] 已存在 ADMIN 角色账号，跳过初始化（不会覆盖已有密码）");
            return;
        }

        // ② 幂等闸门 2：同名账号已存在（可能被改成其他角色）→ 跳过，避免撞唯一索引 uk_username
        Integer sameNameCount = jdbcTemplate.queryForObject(SQL_COUNT_BY_USERNAME, Integer.class, adminUsername);
        if (sameNameCount != null && sameNameCount > 0) {
            log.warn("[AdminBootstrap] 账号 [{}] 已存在但不是 ADMIN 角色，跳过初始化（不会覆盖已有密码）", adminUsername);
            return;
        }

        // ③ 找 ADMIN 角色；找不到说明 data.sql 还没导，交给用户先执行 SQL
        //    用 queryForList 而非 queryForObject：后者在 0 行时抛 EmptyResultDataAccessException，
        //    「没导 data.sql」是预期内的正常状态，不该以异常形式出现。
        List<Long> roleIds = jdbcTemplate.queryForList(SQL_ROLE_ID, Long.class, "ADMIN");
        if (roleIds.isEmpty()) {
            log.warn("[AdminBootstrap] 未找到 ADMIN 角色，跳过建号。请先执行 docs/sql/data.sql");
            return;
        }
        Long roleId = roleIds.get(0);

        // ④ BCrypt 加密后落库（明文永不入库、永不进日志）
        String hash = BCrypt.hashpw(adminPassword, BCrypt.gensalt());
        int rows = jdbcTemplate.update(SQL_INSERT_ADMIN, adminUsername, hash, adminRealName, roleId);

        if (rows > 0) {
            log.info("[AdminBootstrap] 已创建首个管理员账号 [{}]（角色 ADMIN，初始口令取自配置项，请登录后修改）",
                    adminUsername);
        }
    }
}
