package com.easystock.domain.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableField;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableLogic;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;

import java.io.Serializable;
import java.time.LocalDateTime;

/**
 * 用户表 {@code sys_user} 实体。
 *
 * <p>字段逐个对齐 {@code docs/sql/schema.sql} 的 sys_user DDL。
 *
 * <p><b>主键策略注意</b>：本表是 {@code AUTO_INCREMENT}（与业务单据表的雪花 ID 不同），
 * 因此这里显式声明 {@code IdType.AUTO} 覆盖 {@code application.yml} 的全局
 * {@code mybatis-plus.global-config.db-config.id-type: assign_id}。
 * 不覆盖会导致插入时 MP 仍去生成雪花 ID，自增列反而拿不到值。
 *
 * <p><b>安全约束</b>（§4.1）：{@code password} 字段<b>只在本实体内流转</b>，
 * 绝不出现在任何 VO / DTO 的出参里 —— 明文与 BCrypt 哈希都不得返回前端。
 */
@Data
@TableName("sys_user")
public class SysUser implements Serializable {

    private static final long serialVersionUID = 1L;

    @TableId(value = "id", type = IdType.AUTO)
    private Long id;

    /** 登录账号，唯一（uk_username）。 */
    private String username;

    /** BCrypt 哈希；明文永不落库、永不返回前端。 */
    private String password;

    private String realName;

    private String phone;

    private String email;

    /** 角色 ID，单选一角色（逻辑外键 → sys_role.id）。 */
    private Long roleId;

    /** 1 启用 / 0 停用。 */
    private Integer status;

    private LocalDateTime lastLoginTime;

    private String lastLoginIp;

    /** 创建人（新建用户时取 UserContext.getUserId()）。 */
    private Long createBy;

    private LocalDateTime createTime;

    private LocalDateTime updateTime;

    /** 逻辑删除标记：1 已删除。全局 logic-delete-field 已声明，此处再显式标注一次便于阅读。 */
    @TableLogic
    @TableField("del_flag")
    private Integer delFlag;
}
