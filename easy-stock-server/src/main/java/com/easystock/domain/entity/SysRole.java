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
 * 角色表 {@code sys_role} 实体。
 *
 * <p>三个角色码 {@code ADMIN / WAREHOUSE / SALES} 由 {@code docs/sql/data.sql} 引导写入，
 * <b>没有页面可 CRUD</b>（决策 D40）。后端所有角色判断一律用 {@code roleCode}，
 * 不要用 {@code roleId} 硬编码 —— 重跑 data.sql 后 id 未必还是 1/2/3。
 *
 * <p>主键同为 {@code AUTO_INCREMENT}，显式 {@code IdType.AUTO} 覆盖全局雪花配置。
 */
@Data
@TableName("sys_role")
public class SysRole implements Serializable {

    private static final long serialVersionUID = 1L;

    @TableId(value = "id", type = IdType.AUTO)
    private Long id;

    /** 角色码，唯一（uk_role_code），代码判断依据。 */
    private String roleCode;

    private String roleName;

    private String description;

    /** 1 启用 / 0 停用。 */
    private Integer status;

    private LocalDateTime createTime;

    @TableLogic
    @TableField("del_flag")
    private Integer delFlag;
}
