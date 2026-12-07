package com.easystock.domain.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;

import java.io.Serializable;

/**
 * 角色权限关联表 {@code sys_role_permission} 实体。
 *
 * <p>{@code #69 PUT /api/roles/{id}/permissions} 是<b>全量覆盖</b>语义：
 * 先按 {@code role_id} 物理删除旧关系，再批量插入新关系。
 * 本表没有 {@code del_flag}，删就是真删（关联表无独立生命周期，逻辑删除只会制造脏数据）。
 *
 * <p>唯一键 {@code uk_role_perm(role_id, permission_id)} 保证不会重复授权；
 * 插入前在 Service 侧对 {@code permissionIds} 去重，避免撞唯一键变成 500。
 */
@Data
@TableName("sys_role_permission")
public class SysRolePermission implements Serializable {

    private static final long serialVersionUID = 1L;

    @TableId(value = "id", type = IdType.AUTO)
    private Long id;

    private Long roleId;

    private Long permissionId;
}
