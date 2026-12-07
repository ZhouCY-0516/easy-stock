package com.easystock.domain.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;

import java.io.Serializable;
import java.time.LocalDateTime;

/**
 * 权限（菜单 + 按钮）表 {@code sys_permission} 实体。
 *
 * <p>{@code perm_type}：1 目录 / 2 菜单 / 3 按钮（与 {@code MenuTreeVO.permType} 同义）。
 *
 * <p><b>决策 D50</b>：目录型（{@code perm_type = 1}，即 {@code dir:*}）是<b>导航分组标识</b>，
 * 不是可授予的能力 —— 建菜单树时需要它，但下发 {@code permissions[]} 时必须过滤掉。
 * 过滤发生在 {@code AuthService} 的查询条件里，不写「黑名单排除某个 perm_code」。
 *
 * <p><b>决策 D49</b>：{@code log:view} 权限码已随 D44 从引导数据删除。
 * 若 {@code permissions[]} 里仍出现它，说明 {@code data.sql} 没重跑 —— 去查数据，不要写排除逻辑。
 *
 * <p>本表<b>没有</b> {@code del_flag}：权限是系统级字典数据，只能随 data.sql 重置，不做逻辑删除。
 */
@Data
@TableName("sys_permission")
public class SysPermission implements Serializable {

    private static final long serialVersionUID = 1L;

    /** 权限类型枚举值，避免在 Service 里散落 1/2/3 字面量。 */
    public static final int TYPE_DIR = 1;

    public static final int TYPE_MENU = 2;

    public static final int TYPE_BUTTON = 3;

    @TableId(value = "id", type = IdType.AUTO)
    private Long id;

    /** 父级权限 id，0 表示顶级目录 / 顶级菜单。 */
    private Long parentId;

    private String permName;

    /** 权限标识，唯一（uk_perm_code），后端 @RequirePermission 与前端 v-permission 共用。 */
    private String permCode;

    /** 1 目录 / 2 菜单 / 3 按钮。 */
    private Integer permType;

    /** 前端路由；目录与按钮为空。 */
    private String path;

    /** Element Plus 图标名。 */
    private String icon;

    /** 同级排序号。 */
    private Integer sort;

    private LocalDateTime createTime;
}
