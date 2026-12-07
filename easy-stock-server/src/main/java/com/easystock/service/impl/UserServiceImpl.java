package com.easystock.service.impl;

import cn.hutool.crypto.digest.BCrypt;
import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.core.metadata.IPage;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.easystock.aspect.Log;
import com.easystock.common.BizException;
import com.easystock.common.PageQuery;
import com.easystock.common.PageResult;
import com.easystock.common.ParamUtil;
import com.easystock.domain.dto.UserDTO;
import com.easystock.domain.dto.UserStatusDTO;
import com.easystock.domain.entity.SysRole;
import com.easystock.domain.entity.SysUser;
import com.easystock.domain.vo.UserVO;
import com.easystock.mapper.SysRoleMapper;
import com.easystock.mapper.SysUserMapper;
import com.easystock.security.RequirePermission;
import com.easystock.security.UserContext;
import com.easystock.service.UserService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.StringUtils;

import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.stream.Collectors;

/**
 * 用户服务实现 —— {@code #61}–{@code #65}。
 *
 * <p><b>权限注解标在实现类方法上</b>（而不是 Controller）：
 * 前端 {@code v-permission} 只做按钮显隐、可被绕过，真正的闸门在服务端；
 * 标在 Service 上意味着即使将来另有入口（定时任务、其它 Controller）也拦得住。
 *
 * <p><b>§4.1 安全底线</b>：{@code password} 只进不出 ——
 * 入库前 BCrypt 哈希，出库时 {@code UserVO} 里根本没有该字段。
 *
 * <p><b>停用 / 删除的 409 闸门</b>统一收敛到两个私有方法
 * （{@link #assertNotSelf} / {@link #assertNotLastAdmin}），避免四个写接口各写一套、
 * 将来改一处漏三处。
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class UserServiceImpl implements UserService {

    /** 角色码常量：判断「是不是管理员」一律用它，不要用 roleId 硬编码 1。 */
    private static final String ROLE_CODE_ADMIN = "ADMIN";

    private final SysUserMapper sysUserMapper;

    private final SysRoleMapper sysRoleMapper;

    // ==================== #61 用户分页列表 ====================

    @Override
    @RequirePermission("user:list")
    public PageResult<UserVO> listUsers(PageQuery pageQuery,
                                        String username,
                                        String realName,
                                        String roleId,
                                        String statusCsv) {
        Long roleIdValue = StringUtils.hasText(roleId) ? ParamUtil.parseId(roleId, "角色 id") : null;
        List<Integer> statuses = ParamUtil.parseCsvInts(statusCsv, "状态", 0, 1);

        LambdaQueryWrapper<SysUser> wrapper = new LambdaQueryWrapper<SysUser>()
                .like(StringUtils.hasText(username), SysUser::getUsername, username == null ? null : username.trim())
                .like(StringUtils.hasText(realName), SysUser::getRealName, realName == null ? null : realName.trim())
                .eq(roleIdValue != null, SysUser::getRoleId, roleIdValue)
                .in(statuses != null && !statuses.isEmpty(), SysUser::getStatus, statuses)
                .orderByAsc(SysUser::getId);

        Page<SysUser> page = pageQuery.toPage();
        IPage<SysUser> paged = sysUserMapper.selectPage(page, wrapper);

        // 角色名：按页内出现的 roleId 批量查一次，避免 N+1
        Map<Long, String> roleNames = loadRoleNames(paged.getRecords());

        List<UserVO> records = paged.getRecords().stream()
                .map(user -> toVO(user, roleNames))
                .collect(Collectors.toList());

        PageResult<UserVO> result = new PageResult<>();
        result.setRecords(records);
        result.setTotal((int) paged.getTotal());  // PageResult.total 是 int，见该字段注释（D47 只保护 ID）
        result.setPageNum((int) paged.getCurrent());
        result.setPageSize((int) paged.getSize());
        result.setPages((int) paged.getPages());
        return result;
    }

    // ==================== #62 新增用户 ====================

    @Override
    @Log(module = "用户管理", operation = "新增用户")
    @RequirePermission("user:edit")
    @Transactional(rollbackFor = Exception.class)
    public Long createUser(UserDTO dto) {
        String username = dto.getUsername().trim();
        String password = dto.getPassword();
        Long roleId = ParamUtil.parseId(dto.getRoleId(), "角色");

        // ① 密码：新增必填，6-20 位（空白串在这里是非法输入，与修改场景不同）
        if (!StringUtils.hasText(password)) {
            throw BizException.badRequest("请填写登录密码");
        }
        if (password.length() < 6 || password.length() > 20) {
            throw BizException.badRequest("密码长度须为 6-20 位");
        }

        // ② 角色必须真实存在且未删除
        SysRole role = sysRoleMapper.selectById(roleId);
        if (role == null) {
            throw BizException.badRequest("请选择角色");
        }

        // ③ 账号唯一（含已逻辑删除的行 —— 唯一索引是跨 del_flag 生效的）
        assertUsernameAvailable(username, null);

        SysUser user = new SysUser();
        user.setUsername(username);
        user.setPassword(BCrypt.hashpw(password, BCrypt.gensalt()));
        user.setRealName(dto.getRealName().trim());
        user.setPhone(blankToNull(dto.getPhone()));
        user.setEmail(blankToNull(dto.getEmail()));
        user.setRoleId(roleId);
        user.setStatus(dto.getStatus() == null ? 1 : normalizeStatus(dto.getStatus()));
        user.setCreateBy(currentUserIdOrNull());
        sysUserMapper.insert(user);
        return user.getId();
    }

    // ==================== #63 修改用户 ====================

    @Override
    @Log(module = "用户管理", operation = "修改用户")
    @RequirePermission("user:edit")
    @Transactional(rollbackFor = Exception.class)
    public void updateUser(Long id, UserDTO dto) {
        SysUser user = requireUser(id);

        String username = dto.getUsername().trim();
        assertUsernameAvailable(username, id);

        Long roleId = ParamUtil.parseId(dto.getRoleId(), "角色");
        SysRole role = sysRoleMapper.selectById(roleId);
        if (role == null) {
            throw BizException.badRequest("请选择角色");
        }

        // 状态：不传保持原值；传了必须是 0/1
        Integer newStatus = dto.getStatus() == null ? user.getStatus() : normalizeStatus(dto.getStatus());

        // 「停用」类闸门与 #65 同口径：改状态也等于在停用它
        if (newStatus != null && newStatus == 0) {
            assertNotSelf(id, "不能停用当前登录的账号");
            assertNotLastAdmin(id, user.getRoleId(), "系统至少需要保留一个启用状态的管理员");
        }

        // D51：改角色也不能把「最后一个启用管理员」改掉。
        // 不变式「系统至少需要保留一个启用状态的管理员」共有四条漏网路径 ——
        // 删除(#64)、停用(#65 / #63 改 status)、清空基础权限(#69)、改角色(#63 改 roleId)，
        // 四条必须口径一致，否则答辩被问「那改角色呢」就没法答。
        assertNotLastAdminRoleChange(id, user.getRoleId(), role);

        user.setUsername(username);
        user.setRealName(dto.getRealName().trim());
        user.setPhone(blankToNull(dto.getPhone()));
        user.setEmail(blankToNull(dto.getEmail()));
        user.setRoleId(roleId);
        user.setStatus(newStatus);

        // password 为空 = 不改密码（契约原话）
        if (StringUtils.hasText(dto.getPassword())) {
            String password = dto.getPassword();
            if (password.length() < 6 || password.length() > 20) {
                throw BizException.badRequest("密码长度须为 6-20 位");
            }
            user.setPassword(BCrypt.hashpw(password, BCrypt.gensalt()));
        }
        sysUserMapper.updateById(user);
    }

    // ==================== #64 删除用户 ====================

    @Override
    @Log(module = "用户管理", operation = "删除用户")
    @RequirePermission("user:edit")
    @Transactional(rollbackFor = Exception.class)
    public void deleteUser(Long id) {
        SysUser user = requireUser(id);
        assertNotSelf(id, "不能删除当前登录的账号");
        assertNotLastAdmin(id, user.getRoleId(), "系统至少需要保留一个启用状态的管理员，不能删除");
        sysUserMapper.deleteById(id);
    }

    // ==================== #65 启用 / 停用 ====================

    @Override
    @Log(module = "用户管理", operation = "启停用户")
    @RequirePermission("user:edit")
    @Transactional(rollbackFor = Exception.class)
    public void updateUserStatus(Long id, UserStatusDTO dto) {
        SysUser user = requireUser(id);
        int status = normalizeStatus(dto.getStatus());

        if (status == 0) {
            assertNotSelf(id, "不能停用当前登录的账号");
            assertNotLastAdmin(id, user.getRoleId(), "系统至少需要保留一个启用状态的管理员");
        }

        SysUser update = new SysUser();
        update.setId(id);
        update.setStatus(status);
        sysUserMapper.updateById(update);
    }

    // ==================== 私有：409 闸门 ====================

    /** 不允许对自己执行该操作。 */
    private void assertNotSelf(Long targetId, String message) {
        Long current = UserContext.getUserId();
        if (current != null && current.equals(targetId)) {
            throw BizException.conflict(message);
        }
    }

    /**
     * 不允许停掉 / 删掉「最后一个启用状态的管理员」。
     *
     * <p>判据：目标是 ADMIN 角色 <b>且</b> 库中启用状态（status=1、未删除）的 ADMIN 账号数 ≤ 1。
     * 只看启用中的 —— 若还有第二个启用管理员，删掉这个不会把系统锁死。
     */
    private void assertNotLastAdmin(Long targetId, Long targetRoleId, String message) {
        if (targetRoleId == null) {
            return;
        }
        SysRole role = sysRoleMapper.selectById(targetRoleId);
        if (role == null || !ROLE_CODE_ADMIN.equals(role.getRoleCode())) {
            return;
        }
        long enabledAdminCount = sysUserMapper.countEnabledByRoleId(targetRoleId);
        if (enabledAdminCount <= 1) {
            throw BizException.conflict(message);
        }
    }

    /**
     * <b>决策 D51</b>：不允许把「最后一个启用状态的管理员」的角色改成非 ADMIN。
     *
     * <p>判据：目标<b>当前</b>是 ADMIN 角色 <b>且</b> 新角色不是 ADMIN <b>且</b>
     * 库中启用状态的 ADMIN 账号数 ≤ 1。三个条件都成立才拦 ——
     * 若还有第二个启用管理员，或改完仍是 ADMIN，都不影响该不变式。
     *
     * <p>与 {@link #assertNotLastAdmin} 的区别：那个判「目标会不会从系统里消失/失效」，
     * 这个判「目标还在、但不再是管理员」。两条共用同一个计数 SQL，口径一致。
     */
    private void assertNotLastAdminRoleChange(Long targetId, Long currentRoleId, SysRole newRole) {
        if (currentRoleId == null || newRole == null) {
            return;
        }
        // 新角色仍是 ADMIN → 管理员数量不变，放行
        if (ROLE_CODE_ADMIN.equals(newRole.getRoleCode())) {
            return;
        }
        SysRole currentRole = sysRoleMapper.selectById(currentRoleId);
        if (currentRole == null || !ROLE_CODE_ADMIN.equals(currentRole.getRoleCode())) {
            return;
        }
        long enabledAdminCount = sysUserMapper.countEnabledByRoleId(currentRoleId);
        if (enabledAdminCount <= 1) {
            throw BizException.conflict("系统至少需要保留一个启用状态的管理员，不能修改其角色");
        }
    }

    /** 账号唯一性。{@code excludeId} 为 null 表示新增场景。 */
    private void assertUsernameAvailable(String username, Long excludeId) {
        long count = sysUserMapper.countByUsernameIncludingDeleted(username);
        if (count == 0) {
            return;
        }
        // 已存在的那一行若是自己（修改时不改账号），不算冲突
        if (excludeId != null) {
            SysUser existing = sysUserMapper.selectOne(
                    new LambdaQueryWrapper<SysUser>().eq(SysUser::getUsername, username));
            if (existing != null && excludeId.equals(existing.getId())) {
                return;
            }
        }
        throw BizException.conflict("账号「" + username + "」已存在，请更换");
    }

    // ==================== 私有：通用 ====================

    private SysUser requireUser(Long id) {
        SysUser user = sysUserMapper.selectById(id);
        if (user == null) {
            throw BizException.notFound("用户不存在或已被删除");
        }
        return user;
    }

    private int normalizeStatus(Integer status) {
        if (status == null || (status != 0 && status != 1)) {
            throw BizException.badRequest("状态值只能为 0（停用）或 1（启用）");
        }
        return status;
    }

    /** 批量查角色名（只查当前页出现的角色，避免全表）。 */
    private Map<Long, String> loadRoleNames(List<SysUser> users) {
        if (users == null || users.isEmpty()) {
            return Collections.emptyMap();
        }
        Set<Long> roleIds = users.stream()
                .map(SysUser::getRoleId)
                .filter(id -> id != null)
                .collect(Collectors.toSet());
        if (roleIds.isEmpty()) {
            return Collections.emptyMap();
        }
        List<SysRole> roles = sysRoleMapper.selectBatchIds(roleIds);
        return roles.stream()
                .filter(role -> role.getId() != null)
                .collect(Collectors.toMap(SysRole::getId, SysRole::getRoleName, (a, b) -> a, HashMap::new));
    }

    private UserVO toVO(SysUser user, Map<Long, String> roleNames) {
        UserVO vo = new UserVO();
        vo.setId(user.getId());
        vo.setUsername(user.getUsername());
        vo.setRealName(user.getRealName());
        vo.setPhone(user.getPhone());
        vo.setEmail(user.getEmail());
        vo.setRoleId(user.getRoleId());
        vo.setRoleName(user.getRoleId() == null ? null : roleNames.get(user.getRoleId()));
        vo.setStatus(user.getStatus());
        vo.setLastLoginTime(user.getLastLoginTime());
        vo.setCreateTime(user.getCreateTime());
        return vo;
    }

    private Long currentUserIdOrNull() {
        return UserContext.getUserId();
    }

    private String blankToNull(String value) {
        return StringUtils.hasText(value) ? value.trim() : null;
    }
}
