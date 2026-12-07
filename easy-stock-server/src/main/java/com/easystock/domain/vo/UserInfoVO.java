package com.easystock.domain.vo;

import lombok.Data;

import java.io.Serializable;
import java.util.ArrayList;
import java.util.List;

/**
 * 当前登录用户信息 —— 对齐 {@code openapi.yaml} 的 {@code UserInfoVO}。
 *
 * <p>{@code #1} 以 {@code data.userInfo} 返回，{@code #2} 直接以 {@code data} 返回。
 *
 * <p><b>README §六 第 2 条</b>：{@code permissions} 与 {@code menus} 必须同时下发，
 * 缺一个前端刷新后就会白屏 —— 路由守卫靠 {@code permissions}、侧边导航靠 {@code menus}。
 *
 * <p><b>决策 D50</b>：{@code permissions} <b>只含菜单型（perm_type=2）与按钮型（perm_type=3）</b>
 * 的叶子权限码，<b>不含目录型 {@code dir:*}</b>（{@code perm_type=1}）。
 * 目录是导航分组标识、不是可授予的能力，下发它只会往数组里混进无意义项。
 * 期望长度：ADMIN 34 / WAREHOUSE 20 / SALES 11。
 *
 * <p><b>口径提醒（D62）</b>：这三个数是<b>接口下发数</b>（已去目录）。
 * 库里 {@code sys_role_permission} 的行数是另一回事——ADMIN 是 <b>40</b>（多出 6 个
 * {@code dir:*} 目录），WAREHOUSE 20、SALES 11。验收必须注明按哪个口径数，
 * 否则 40 与 34 会来回扯。D62 之前 WAREHOUSE 下发 21，摘掉 {@code alert:scan} 后为 20。
 */
@Data
public class UserInfoVO implements Serializable {

    private static final long serialVersionUID = 1L;

    /** 用户 id（Long；D47 序列化为字符串）。 */
    private Long id;

    private String username;

    private String realName;

    /** 角色码 ADMIN / WAREHOUSE / SALES。 */
    private String roleCode;

    /** 角色名称 系统管理员 / 仓管员 / 销售员。 */
    private String roleName;

    /** 权限码集合（不含 dir:*），供前端 v-permission 做按钮级显隐。 */
    private List<String> permissions = new ArrayList<>();

    /** 动态路由菜单树。 */
    private List<MenuTreeVO> menus = new ArrayList<>();

    public void setPermissions(List<String> permissions) {
        this.permissions = permissions == null ? new ArrayList<>() : permissions;
    }

    public void setMenus(List<MenuTreeVO> menus) {
        this.menus = menus == null ? new ArrayList<>() : menus;
    }
}
