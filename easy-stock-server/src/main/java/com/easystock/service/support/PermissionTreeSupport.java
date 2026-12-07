package com.easystock.service.support;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.easystock.domain.entity.SysPermission;
import com.easystock.domain.vo.MenuTreeVO;
import com.easystock.domain.vo.PermissionTreeVO;
import com.easystock.mapper.SysPermissionMapper;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.stream.Collectors;

/**
 * 权限树 / 菜单树的构建器 —— {@code AuthService}（建菜单树）与 {@code RoleService}（建权限树）共用。
 *
 * <p>两棵树的差别，写在这里以免两处各写一套、将来对不上：
 *
 * <table>
 *   <caption>菜单树 vs 权限树</caption>
 *   <tr><th></th><th>菜单树 {@code menus[]}</th><th>权限树 {@code /api/permissions/tree}</th></tr>
 *   <tr><td>用途</td><td>登录下发，前端动态路由 + 侧边导航</td><td>P17 角色权限 Tab 的勾选数据源</td></tr>
 *   <tr><td>范围</td><td>仅目录(1) + 菜单(2)</td><td>目录(1) + 菜单(2) + 按钮(3) 全量</td></tr>
 *   <tr><td>裁剪</td><td><b>按角色持有的 perm_code 裁剪</b></td><td>不裁剪（ADMIN 要能勾任意一项）</td></tr>
 *   <tr><td>空目录</td><td>子菜单全被裁掉时<b>整枝隐藏</b></td><td>保留</td></tr>
 * </table>
 *
 * <p><b>为什么目录节点不从「角色已授权」里取</b>：
 * {@code docs/sql/data.sql} 只把菜单码与按钮码授给 WAREHOUSE / SALES，
 * <b>目录码 {@code dir:*} 不在授权清单里</b>（ADMIN 的「全量授予」除外）。
 * 因此目录必须作为<b>结构骨架</b>从 {@code sys_permission} 全量读取，
 * 否则仓管员的菜单树会退化成一串没有分组的平铺菜单。
 *
 * <p><b>D49 / R-9</b>：这里没有任何硬编码黑名单。导航不出现「操作日志」是因为
 * 数据层已无该权限码（data.sql 已删），不是靠代码排除 —— 数据即唯一真源。
 */
@Component
@RequiredArgsConstructor
public class PermissionTreeSupport {

    private final SysPermissionMapper sysPermissionMapper;

    /** 顶级节点的 parent_id。 */
    private static final Long ROOT_PARENT_ID = 0L;

    /**
     * 全量权限行（按 sort、id 升序），供菜单树与权限树两种构建共用。
     * 本表无 del_flag，不加逻辑删除条件。
     */
    public List<SysPermission> loadAllOrdered() {
        return sysPermissionMapper.selectList(new LambdaQueryWrapper<SysPermission>()
                .orderByAsc(SysPermission::getSort)
                .orderByAsc(SysPermission::getId));
    }

    /**
     * {@code #67} 权限树：目录 → 菜单 → 按钮三级全量，<b>不按角色裁剪</b>。
     */
    public List<PermissionTreeVO> buildFullTree() {
        List<SysPermission> all = loadAllOrdered();
        Map<Long, List<SysPermission>> byParent = groupByParent(all);
        return buildFullChildren(byParent, ROOT_PARENT_ID);
    }

    /**
     * 登录接口下发的菜单树：只保留角色持有的菜单，目录在子菜单被全部裁掉时一并隐藏。
     *
     * @param heldCodes 角色持有的全部权限码（含目录码也无所谓，目录不走这个集合判定）
     */
    public List<MenuTreeVO> buildMenuTree(Set<String> heldCodes) {
        Set<String> codes = heldCodes == null ? Collections.emptySet() : heldCodes;
        List<SysPermission> all = loadAllOrdered();

        // ① 先定「哪些节点进树」：目录全部进（作骨架），菜单按权限码且必须带 path
        Set<Long> keep = new LinkedHashSet<>();
        for (SysPermission p : all) {
            if (p.getPermType() == null) {
                continue;
            }
            if (p.getPermType() == SysPermission.TYPE_DIR) {
                keep.add(p.getId());
            } else if (p.getPermType() == SysPermission.TYPE_MENU
                    && hasText(p.getPath())
                    && codes.contains(p.getPermCode())) {
                keep.add(p.getId());
            }
            // 按钮(3) 不进菜单树
        }

        Map<Long, List<SysPermission>> byParent = all.stream()
                .filter(p -> p.getId() != null && keep.contains(p.getId()))
                .collect(Collectors.groupingBy(
                        SysPermission::getParentId,
                        LinkedHashMap::new,
                        Collectors.toList()));

        return buildMenuChildren(byParent, ROOT_PARENT_ID);
    }

    // ---------------- 私有：权限树 ----------------

    private List<PermissionTreeVO> buildFullChildren(Map<Long, List<SysPermission>> byParent, Long parentId) {
        List<SysPermission> children = byParent.getOrDefault(parentId, Collections.emptyList());
        List<PermissionTreeVO> vos = new ArrayList<>(children.size());
        for (SysPermission p : children) {
            PermissionTreeVO vo = new PermissionTreeVO();
            vo.setId(p.getId());
            vo.setParentId(p.getParentId());
            vo.setPermName(p.getPermName());
            vo.setPermCode(p.getPermCode());
            vo.setPermType(p.getPermType());
            vo.setPath(p.getPath());
            vo.setIcon(p.getIcon());
            vo.setSort(p.getSort());
            vo.setChildren(buildFullChildren(byParent, p.getId()));
            vos.add(vo);
        }
        return vos;
    }

    // ---------------- 私有：菜单树 ----------------

    private List<MenuTreeVO> buildMenuChildren(Map<Long, List<SysPermission>> byParent, Long parentId) {
        List<SysPermission> children = byParent.getOrDefault(parentId, Collections.emptyList());
        List<MenuTreeVO> vos = new ArrayList<>(children.size());
        for (SysPermission p : children) {
            Integer type = p.getPermType();
            List<MenuTreeVO> sub = type != null && type == SysPermission.TYPE_DIR
                    ? buildMenuChildren(byParent, p.getId())
                    : new ArrayList<>();

            // 目录在其所有子菜单都被裁掉时整枝隐藏（与 mock 的 filterMenu 同口径）
            if (type != null && type == SysPermission.TYPE_DIR && sub.isEmpty()) {
                continue;
            }

            MenuTreeVO vo = new MenuTreeVO();
            vo.setId(p.getId());
            vo.setParentId(p.getParentId());
            vo.setPermName(p.getPermName());
            vo.setPermCode(p.getPermCode());
            vo.setPermType(p.getPermType());
            vo.setPath(p.getPath());
            vo.setIcon(p.getIcon());
            vo.setSort(p.getSort());
            vo.setChildren(sub);
            vos.add(vo);
        }
        return vos;
    }

    private Map<Long, List<SysPermission>> groupByParent(List<SysPermission> all) {
        return all.stream()
                .filter(p -> p.getId() != null)
                .collect(Collectors.groupingBy(
                        p -> p.getParentId() == null ? ROOT_PARENT_ID : p.getParentId(),
                        LinkedHashMap::new,
                        Collectors.toList()));
    }

    private boolean hasText(String value) {
        return value != null && !value.isBlank();
    }
}
