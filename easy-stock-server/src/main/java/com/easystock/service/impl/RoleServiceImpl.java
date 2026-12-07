package com.easystock.service.impl;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.easystock.aspect.Log;
import com.easystock.common.BizException;
import com.easystock.domain.entity.SysPermission;
import com.easystock.domain.entity.SysRole;
import com.easystock.domain.entity.SysRolePermission;
import com.easystock.domain.vo.PermissionTreeVO;
import com.easystock.domain.vo.RolePermissionIdsVO;
import com.easystock.domain.vo.RoleVO;
import com.easystock.mapper.SysPermissionMapper;
import com.easystock.mapper.SysRoleMapper;
import com.easystock.mapper.SysRolePermissionMapper;
import com.easystock.security.RequirePermission;
import com.easystock.service.RoleService;
import com.easystock.service.support.PermissionTreeSupport;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.stream.Collectors;

/**
 * 角色与权限服务实现 —— {@code #66}–{@code #69}。
 *
 * <p><b>ADMIN 基础权限白名单</b>：按 {@code perm_code} 判定，<b>不按 id 硬编码</b> ——
 * 重跑 {@code docs/sql/data.sql} 后 id 未必还是 10/71/180/181，但权限码是稳定的契约。
 *
 * <p><b>校验顺序</b>（{@code #69}）：角色存在 → 权限 id 全部真实存在 → ADMIN 基础权限完整性 → 落库。
 * 前两步是 400（入参问题），第三步是 409（业务冲突）。
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class RoleServiceImpl implements RoleService {

    /** 角色码常量。 */
    private static final String ROLE_CODE_ADMIN = "ADMIN";

    /**
     * ADMIN 不可被清空的基础权限（与 {@code mock/user.mock.ts} 的 ADMIN_BASE_PERMISSIONS 同口径）。
     * 缺了它们管理员会把自己锁在门外 —— 进不去系统就再也改不回来。
     */
    private static final List<String> ADMIN_BASE_PERMISSION_CODES = List.of(
            "dashboard:view",
            "user:list",
            "user:edit",
            "role:edit"
    );

    private final SysRoleMapper sysRoleMapper;

    private final SysPermissionMapper sysPermissionMapper;

    private final SysRolePermissionMapper sysRolePermissionMapper;

    private final PermissionTreeSupport permissionTreeSupport;

    // ==================== #66 角色列表 ====================

    @Override
    @RequirePermission("role:edit")
    public List<RoleVO> listRoles() {
        List<SysRole> roles = sysRoleMapper.selectList(new LambdaQueryWrapper<SysRole>()
                .orderByAsc(SysRole::getId));
        if (roles == null) {
            return Collections.emptyList();
        }
        return roles.stream().map(this::toVO).collect(Collectors.toList());
    }

    // ==================== #67 权限树 ====================

    @Override
    @RequirePermission("role:edit")
    public List<PermissionTreeVO> listPermissionTree() {
        return permissionTreeSupport.buildFullTree();
    }

    // ==================== #68 角色已授权权限 ====================

    @Override
    @RequirePermission("role:edit")
    public RolePermissionIdsVO getRolePermissions(Long roleId) {
        SysRole role = requireRole(roleId);
        List<SysRolePermission> relations = sysRolePermissionMapper.selectList(
                new LambdaQueryWrapper<SysRolePermission>()
                        .eq(SysRolePermission::getRoleId, role.getId())
                        .orderByAsc(SysRolePermission::getId));
        List<Long> ids = relations == null
                ? new ArrayList<>()
                : relations.stream()
                        .map(SysRolePermission::getPermissionId)
                        .filter(id -> id != null)
                        .collect(Collectors.toList());

        RolePermissionIdsVO vo = new RolePermissionIdsVO();
        vo.setPermissionIds(ids);
        return vo;
    }

    // ==================== #69 保存角色权限 ====================

    @Override
    @Log(module = "角色权限", operation = "保存角色权限")
    @RequirePermission("role:edit")
    @Transactional(rollbackFor = Exception.class)
    public void updateRolePermissions(Long roleId, RolePermissionIdsVO body) {
        SysRole role = requireRole(roleId);

        List<Long> requested = body == null || body.getPermissionIds() == null
                ? new ArrayList<>()
                : body.getPermissionIds().stream()
                        .filter(id -> id != null)
                        // 去重：uk_role_perm(role_id, permission_id) 撞上会变成 500 而不是 409
                        .collect(Collectors.collectingAndThen(
                                Collectors.toCollection(LinkedHashSet::new),
                                ArrayList::new));

        // ① 全部 id 必须真实存在（权限表没有 del_flag，不存在即非法入参 → 400）
        Set<Long> validIds = loadAllPermissionIds();
        List<Long> invalid = requested.stream()
                .filter(id -> !validIds.contains(id))
                .collect(Collectors.toList());
        if (!invalid.isEmpty()) {
            throw BizException.badRequest("存在无效的权限 id：" + invalid.size() + " 个");
        }

        // ② ADMIN 基础权限完整性（409，message 直接列出缺哪些）
        if (ROLE_CODE_ADMIN.equals(role.getRoleCode())) {
            assertAdminBasePermissions(requested);
        }

        // ③ 全量覆盖：先删旧关系，再批量插。两步在同一个事务里，
        //    中间失败整体回滚，不会出现「删了旧的没插新的」把角色清空的中间态。
        sysRolePermissionMapper.delete(new LambdaQueryWrapper<SysRolePermission>()
                .eq(SysRolePermission::getRoleId, role.getId()));
        for (Long permissionId : requested) {
            SysRolePermission relation = new SysRolePermission();
            relation.setRoleId(role.getId());
            relation.setPermissionId(permissionId);
            sysRolePermissionMapper.insert(relation);
        }
        log.info("[角色权限] 角色 {}({}) 已重新授权 {} 项", role.getRoleCode(), role.getId(), requested.size());
    }

    // ==================== 私有 ====================

    private SysRole requireRole(Long roleId) {
        SysRole role = roleId == null ? null : sysRoleMapper.selectById(roleId);
        if (role == null) {
            throw BizException.notFound("角色不存在");
        }
        return role;
    }

    private Set<Long> loadAllPermissionIds() {
        List<SysPermission> all = sysPermissionMapper.selectList(new LambdaQueryWrapper<SysPermission>());
        if (all == null) {
            return Collections.emptySet();
        }
        return all.stream()
                .map(SysPermission::getId)
                .filter(id -> id != null)
                .collect(Collectors.toSet());
    }

    /**
     * ADMIN 基础权限闸门。用「权限 id → perm_code」的映射判定，不假设具体 id 值。
     */
    private void assertAdminBasePermissions(List<Long> permissionIds) {
        List<SysPermission> all = sysPermissionMapper.selectList(new LambdaQueryWrapper<SysPermission>());
        if (all == null || all.isEmpty()) {
            // 权限表是空的 = data.sql 没导。此时任何授权都无意义，直接 409 让人去导数据。
            throw BizException.conflict("权限数据未初始化，请先执行 docs/sql/data.sql");
        }
        Map<Long, String> codeById = all.stream()
                .filter(p -> p.getId() != null)
                .collect(Collectors.toMap(SysPermission::getId, SysPermission::getPermCode, (a, b) -> a));

        Set<String> granted = permissionIds.stream()
                .map(codeById::get)
                .filter(code -> code != null)
                .collect(Collectors.toSet());

        List<String> missing = ADMIN_BASE_PERMISSION_CODES.stream()
                .filter(code -> !granted.contains(code))
                .collect(Collectors.toList());
        if (!missing.isEmpty()) {
            throw BizException.conflict("管理员角色必须保留基础权限：" + String.join("、", missing));
        }
    }

    private RoleVO toVO(SysRole role) {
        RoleVO vo = new RoleVO();
        vo.setId(role.getId());
        vo.setRoleCode(role.getRoleCode());
        vo.setRoleName(role.getRoleName());
        vo.setDescription(role.getDescription());
        vo.setStatus(role.getStatus());
        vo.setCreateTime(role.getCreateTime());
        return vo;
    }
}
