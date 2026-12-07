package com.easystock.security;

import java.util.Collections;
import java.util.Set;

/**
 * 当前登录用户的线程上下文（ThreadLocal）。
 *
 * <p>由 {@code JwtInterceptor} 在鉴权通过后写入，供 {@code PermissionAspect}、
 * {@code LogAspect} 与各 Service 读取（如「制单人 = 当前用户」）。
 *
 * <p><b>使用纪律</b>（{@code docs/architecture-design.md} §2.1 横切层禁止项）：
 * <ul>
 *   <li>用完必须在 {@code finally} 中 {@link #clear()}；本项目中由
 *       {@code JwtInterceptor#afterCompletion} 统一清理，且 {@code preHandle} 入口先清一次，
 *       防止线程池复用导致的串号（Tomcat 线程是复用的，这是最容易埋雷的地方）。</li>
 *   <li>Service 层<b>不得</b>通过它感知 HTTP 协议；它只承载「谁在操作」这一事实。</li>
 * </ul>
 *
 * <p>权限码集合来自 {@code sys_role_permission} 的<b>实时</b>查询结果，不放进 JWT，
 * 这样管理员在「角色权限配置」页改完权限，用户下次请求即生效，无需重新登录。
 */
public final class UserContext {

    private static final ThreadLocal<LoginUser> CONTEXT = new ThreadLocal<>();

    private UserContext() {
    }

    /** 写入当前用户（通常在拦截器鉴权通过后调用）。 */
    public static void set(LoginUser loginUser) {
        CONTEXT.set(loginUser);
    }

    /** 读取当前用户；未登录或已清理时返回 null。 */
    public static LoginUser get() {
        return CONTEXT.get();
    }

    /** 清理，必须调用。 */
    public static void clear() {
        CONTEXT.remove();
    }

    /** 当前用户 ID；未登录返回 null。 */
    public static Long getUserId() {
        LoginUser user = get();
        return user == null ? null : user.getUserId();
    }

    /** 当前用户角色码（ADMIN / WAREHOUSE / SALES）；未登录返回 null。 */
    public static String getRoleCode() {
        LoginUser user = get();
        return user == null ? null : user.getRoleCode();
    }

    /** 是否拥有指定权限码。未登录一律 false。 */
    public static boolean hasPermission(String permissionCode) {
        LoginUser user = get();
        return user != null && user.hasPermission(permissionCode);
    }

    /**
     * 当前登录用户的快照。
     * 字段与 {@code sys_user} + {@code sys_role} 对应，冗余 {@code username} / {@code realName}
     * 是为了写 {@code sys_operation_log} 时即使账号被删也能留下可读痕迹。
     */
    public static class LoginUser {

        /** 用户 ID（Long；下发前端时由 Jackson 转 String，见 D47）。 */
        private Long userId;

        private String username;

        private String realName;

        /** 角色 ID（sys_user.role_id 单选一角色）。 */
        private Long roleId;

        /** 角色码：ADMIN / WAREHOUSE / SALES —— 代码判断的依据，不要用 roleId 硬编码。 */
        private String roleCode;

        /** 该角色持有的权限码集合，取自 sys_permission.perm_code。 */
        private Set<String> permissions = Collections.emptySet();

        public LoginUser() {
        }

        public LoginUser(Long userId, String username, String realName, Long roleId, String roleCode, Set<String> permissions) {
            this.userId = userId;
            this.username = username;
            this.realName = realName;
            this.roleId = roleId;
            this.roleCode = roleCode;
            this.permissions = permissions == null ? Collections.emptySet() : permissions;
        }

        public boolean hasPermission(String permissionCode) {
            return permissionCode != null && permissions.contains(permissionCode);
        }

        public Long getUserId() {
            return userId;
        }

        public void setUserId(Long userId) {
            this.userId = userId;
        }

        public String getUsername() {
            return username;
        }

        public void setUsername(String username) {
            this.username = username;
        }

        public String getRealName() {
            return realName;
        }

        public void setRealName(String realName) {
            this.realName = realName;
        }

        public Long getRoleId() {
            return roleId;
        }

        public void setRoleId(Long roleId) {
            this.roleId = roleId;
        }

        public String getRoleCode() {
            return roleCode;
        }

        public void setRoleCode(String roleCode) {
            this.roleCode = roleCode;
        }

        public Set<String> getPermissions() {
            return permissions;
        }

        public void setPermissions(Set<String> permissions) {
            this.permissions = permissions == null ? Collections.emptySet() : permissions;
        }
    }
}
