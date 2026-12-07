package com.easystock.service.impl;

import cn.hutool.crypto.digest.BCrypt;
import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.easystock.aspect.Log;
import com.easystock.common.BizException;
import com.easystock.common.ErrorCode;
import com.easystock.domain.dto.ChangePasswordDTO;
import com.easystock.domain.dto.LoginDTO;
import com.easystock.domain.entity.SysPermission;
import com.easystock.domain.entity.SysRole;
import com.easystock.domain.entity.SysRolePermission;
import com.easystock.domain.entity.SysUser;
import com.easystock.domain.vo.LoginVO;
import com.easystock.domain.vo.UserInfoVO;
import com.easystock.mapper.SysPermissionMapper;
import com.easystock.mapper.SysRoleMapper;
import com.easystock.mapper.SysRolePermissionMapper;
import com.easystock.mapper.SysUserMapper;
import com.easystock.security.JwtUtil;
import com.easystock.security.UserContext;
import com.easystock.service.AuthService;
import com.easystock.service.support.PermissionTreeSupport;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.StringUtils;

import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.List;
import java.util.Set;
import java.util.stream.Collectors;

/**
 * 认证服务实现 —— {@code #1} 登录 / {@code #2} 用户信息 / {@code #3} 登出 / {@code #4} 改密。
 *
 * <p><b>三条易错点，这里逐条处理</b>：
 * <ol>
 *   <li><b>登录失败不要用 400</b>：账号密码错是 401（前端清 token 跳登录），
 *       账号已停用是 409（前端原样弹文案）。与 {@code mock/auth.mock.ts} 同口径。</li>
 *   <li><b>权限码不进 JWT</b>：token 只带 userId / username / realName / roleId / roleCode。
 *       权限每次请求由 {@code JwtInterceptor} 实时查库，改完角色权限立即生效。</li>
 *   <li><b>密码用 BCrypt 比对</b>，与 {@code AdminBootstrap} 的 {@code BCrypt.hashpw} 同源
 *       （Hutool 实现）。明文不落库、不进日志。</li>
 * </ol>
 *
 * <p><b>决策 D50</b>：{@code permissions[]} 过滤掉 {@code perm_type = 1} 的目录型权限码，
 * ADMIN 下发 34 条。过滤写在装配逻辑里（{@link #loadPermissionCodes}，按 {@code perm_type} 判），
 * <b>不是</b>「排除某个 perm_code」的黑名单——数据即唯一真源。
 * 注意 {@code JwtInterceptor} 里的 {@code SQL_PERMISSIONS} <b>不做</b>这层过滤，
 * 它供 {@code @RequirePermission} 比对用，含目录码无副作用（没有接口以 {@code dir:*} 鉴权）。
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class AuthServiceImpl implements AuthService {

    private final SysUserMapper sysUserMapper;

    private final SysRoleMapper sysRoleMapper;

    private final SysRolePermissionMapper sysRolePermissionMapper;

    private final SysPermissionMapper sysPermissionMapper;

    private final PermissionTreeSupport permissionTreeSupport;

    private final JwtUtil jwtUtil;

    // ==================== #1 登录 ====================

    /**
     * 登录。<b>唯一匿名接口</b>，因此不带 {@code @RequirePermission}。
     *
     * <p>失败分支：账号或密码错 → 401；账号停用 → 409；账号无有效角色 → 409。
     * 全部抛 {@code BizException}，由 {@code GlobalExceptionHandler} 转成 HTTP 200 + body.code。
     */
    @Override
    @Log(module = "认证", operation = "登录")
    @Transactional(rollbackFor = Exception.class)
    public LoginVO login(LoginDTO dto, String clientIp) {
        String username = dto.getUsername().trim();

        SysUser user = sysUserMapper.selectOne(new LambdaQueryWrapper<SysUser>()
                .eq(SysUser::getUsername, username));
        if (user == null || !matches(dto.getPassword(), user.getPassword())) {
            // 401：前端清空 token → router.replace('/login')
            throw BizException.unauthorized("账号或密码不正确");
        }
        if (user.getStatus() != null && user.getStatus() == 0) {
            // 409：业务冲突，前端原样展示该文案
            throw BizException.conflict("该账号已停用，请联系系统管理员");
        }

        SysRole role = user.getRoleId() == null ? null : sysRoleMapper.selectById(user.getRoleId());
        if (role == null) {
            // 有账号没角色 = 数据异常，不是参数问题；给人话让管理员能处置
            throw BizException.conflict("该账号未分配有效角色，请联系系统管理员");
        }

        // ① 装配 userInfo（权限码 + 菜单树）
        UserInfoVO userInfo = buildUserInfo(user, role);

        // ② 签发 token（只带身份，不带权限）
        String token = jwtUtil.generateToken(
                user.getId(), user.getUsername(), user.getRealName(),
                role.getId(), role.getRoleCode());

        // ③ 回写最近登录时间/IP
        SysUser update = new SysUser();
        update.setId(user.getId());
        update.setLastLoginTime(LocalDateTime.now());
        update.setLastLoginIp(StringUtils.hasText(clientIp) ? clientIp : null);
        sysUserMapper.updateById(update);

        LoginVO vo = new LoginVO();
        vo.setToken(token);
        vo.setTokenType("Bearer");
        // 契约是 integer/int32，故 LoginVO.expiresIn 用 Integer（见该字段注释：不是 ID，不该被 D47 转成字符串）
        vo.setExpiresIn((int) jwtUtil.getExpireSeconds());
        vo.setUserInfo(userInfo);
        return vo;
    }

    // ==================== #2 当前用户信息 ====================

    /**
     * 刷新页面后重建用户态。
     *
     * <p>这里<b>重新查库</b>而不是照搬 token 里的身份快照：
     * 用户在另一个浏览器被停用 / 删除后，本接口应当立即反映出来，而不是继续放行。
     */
    @Override
    public UserInfoVO getCurrentUserInfo() {
        SysUser user = requireCurrentUser();
        SysRole role = user.getRoleId() == null ? null : sysRoleMapper.selectById(user.getRoleId());
        if (role == null) {
            throw BizException.conflict("该账号未分配有效角色，请联系系统管理员");
        }
        return buildUserInfo(user, role);
    }

    // ==================== #3 登出 ====================

    /**
     * 登出。JWT 无状态、后端无黑名单（D48：不新增续期接口，也不引入 Redis），
     * 因此只清线程上下文；前端仍需自行清 token 与 Pinia 再跳 /login。
     */
    @Override
    @Log(module = "认证", operation = "退出登录", recordParams = false)
    public void logout() {
        UserContext.clear();
    }

    // ==================== #4 修改密码 ====================

    /**
     * 修改本人密码。旧密码错误返回 <b>409</b>（契约明写）。
     *
     * <p>{@code recordParams = false}：改密报文里全是口令，虽然 {@code LogAspect} 已做脱敏，
     * 这里再关一道，避免脱敏正则漏网时明文进 {@code sys_operation_log.params}。
     */
    @Override
    @Log(module = "认证", operation = "修改密码", recordParams = false)
    @Transactional(rollbackFor = Exception.class)
    public void changePassword(ChangePasswordDTO dto) {
        SysUser user = requireCurrentUser();

        if (!matches(dto.getOldPassword(), user.getPassword())) {
            throw BizException.conflict("原密码不正确，请重新输入");
        }
        if (dto.getOldPassword().equals(dto.getNewPassword())) {
            throw BizException.conflict("新密码不能与原密码相同");
        }

        SysUser update = new SysUser();
        update.setId(user.getId());
        update.setPassword(BCrypt.hashpw(dto.getNewPassword(), BCrypt.gensalt()));
        sysUserMapper.updateById(update);
    }

    // ==================== 私有工具 ====================

    /** 取当前登录用户在库中的最新状态；未登录 / 已删除一律 401。 */
    private SysUser requireCurrentUser() {
        UserContext.LoginUser current = UserContext.get();
        if (current == null || current.getUserId() == null) {
            throw BizException.unauthorized(ErrorCode.UNAUTHORIZED.getMessage());
        }
        SysUser user = sysUserMapper.selectById(current.getUserId());
        if (user == null) {
            throw BizException.unauthorized("账号不存在或已被删除");
        }
        return user;
    }

    /** BCrypt 比对。哈希为空 / 格式非法时按「不匹配」处理，绝不吞成 500。 */
    private boolean matches(String plain, String hashed) {
        if (plain == null || hashed == null || hashed.isBlank()) {
            return false;
        }
        try {
            return BCrypt.checkpw(plain, hashed);
        } catch (Exception e) {
            log.warn("[密码比对失败] 哈希格式非法，按不匹配处理");
            return false;
        }
    }

    /** 组装 UserInfoVO：权限码（去目录）+ 菜单树（按角色裁剪）。 */
    private UserInfoVO buildUserInfo(SysUser user, SysRole role) {
        UserInfoVO vo = new UserInfoVO();
        vo.setId(user.getId());
        vo.setUsername(user.getUsername());
        vo.setRealName(user.getRealName());
        vo.setRoleCode(role.getRoleCode());
        vo.setRoleName(role.getRoleName());
        vo.setPermissions(loadPermissionCodes(role.getId()));
        vo.setMenus(permissionTreeSupport.buildMenuTree(loadAllHeldCodes(role.getId())));
        return vo;
    }

    /**
     * {@code #2 / #1} 下发的权限码集合 —— <b>决策 D50</b>：只含菜单型(2)与按钮型(3)，
     * <b>不含目录型(1) 的 {@code dir:*}</b>。
     * 期望条数：ADMIN 34（库表 40 行 − 6 个目录）/ WAREHOUSE 20 / SALES 11
     * （D62 从 WAREHOUSE 摘掉 {@code alert:scan} 后由 21 变 20）。
     */
    private List<String> loadPermissionCodes(Long roleId) {
        List<SysPermission> perms = loadRolePermissions(roleId);
        return perms.stream()
                .filter(p -> p.getPermType() != null && p.getPermType() != SysPermission.TYPE_DIR)
                .sorted(Comparator.comparing(SysPermission::getSort, Comparator.nullsLast(Comparator.naturalOrder()))
                        .thenComparing(SysPermission::getId, Comparator.nullsLast(Comparator.naturalOrder())))
                .map(SysPermission::getPermCode)
                .collect(Collectors.toList());
    }

    /** 角色持有的全部权限码（含目录码），供菜单树裁剪使用。 */
    private Set<String> loadAllHeldCodes(Long roleId) {
        return loadRolePermissions(roleId).stream()
                .map(SysPermission::getPermCode)
                .collect(Collectors.toSet());
    }

    /** 查角色 → 权限关系 → 权限行。角色无任何授权时返回空集合，不是 null。 */
    private List<SysPermission> loadRolePermissions(Long roleId) {
        if (roleId == null) {
            return Collections.emptyList();
        }
        List<SysRolePermission> relations = sysRolePermissionMapper.selectList(
                new LambdaQueryWrapper<SysRolePermission>()
                        .eq(SysRolePermission::getRoleId, roleId));
        if (relations == null || relations.isEmpty()) {
            return Collections.emptyList();
        }
        List<Long> permIds = relations.stream()
                .map(SysRolePermission::getPermissionId)
                .filter(id -> id != null)
                .distinct()
                .collect(Collectors.toList());
        if (permIds.isEmpty()) {
            return Collections.emptyList();
        }
        List<SysPermission> perms = sysPermissionMapper.selectBatchIds(permIds);
        return perms == null ? new ArrayList<>() : perms;
    }
}
