package com.easystock.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.easystock.domain.entity.SysRolePermission;

/**
 * {@code sys_role_permission} 数据访问。
 *
 * <p>{@code #69} 的全量覆盖在这里体现为两步：
 * {@code delete(Wrapper.eq(role_id))} → {@code insert} 批量。
 * 两步都在 {@code RoleServiceImpl} 的同一个 {@code @Transactional} 里，
 * 中间失败整体回滚，不会出现「删了旧的没插新的」导致角色被清空。
 */
public interface SysRolePermissionMapper extends BaseMapper<SysRolePermission> {
}
