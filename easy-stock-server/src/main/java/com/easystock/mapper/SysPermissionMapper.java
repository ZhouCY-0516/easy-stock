package com.easystock.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.easystock.domain.entity.SysPermission;

/**
 * {@code sys_permission} 数据访问。
 *
 * <p>本表无 {@code del_flag}，查询不加逻辑删除条件 —— 权限是系统级字典数据，
 * 只能随 {@code docs/sql/data.sql} 全量重置。
 */
public interface SysPermissionMapper extends BaseMapper<SysPermission> {
}
