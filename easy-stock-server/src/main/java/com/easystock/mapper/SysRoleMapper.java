package com.easystock.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.easystock.domain.entity.SysRole;

/**
 * {@code sys_role} 数据访问。
 *
 * <p>{@code #66 GET /api/roles} 返回<b>全部角色</b>（不分页），
 * 供「用户-角色」下拉与「角色-权限」下拉使用。
 */
public interface SysRoleMapper extends BaseMapper<SysRole> {
}
