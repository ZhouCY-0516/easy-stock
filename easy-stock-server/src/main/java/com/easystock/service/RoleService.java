package com.easystock.service;

import com.easystock.domain.vo.PermissionTreeVO;
import com.easystock.domain.vo.RolePermissionIdsVO;
import com.easystock.domain.vo.RoleVO;

import java.util.List;

/**
 * 角色与权限服务（模块 M8）—— 对应 {@code #66}–{@code #69}。
 *
 * <p>四个接口全部需要 {@code role:edit} 权限（契约原样）。
 *
 * <p><b>{@code #69} 的两条硬规则</b>：
 * <ol>
 *   <li><b>全量覆盖</b>：先删旧关系再批量插，不是增量合并；</li>
 *   <li><b>ADMIN 基础权限不可清空</b>：{@code dashboard:view} / {@code user:list} /
 *       {@code user:edit} / {@code role:edit} 缺任一即 409。
 *       理由见 README §8.1-4：不给 ADMIN 开「超级权限直通」，那就必须在保存侧挡住
 *       「管理员把自己锁在门外」这条死路。</li>
 * </ol>
 */
public interface RoleService {

    /** {@code #66} 角色列表（不分页）。 */
    List<RoleVO> listRoles();

    /** {@code #67} 权限树（目录 / 菜单 / 按钮三级全量，不按角色裁剪）。 */
    List<PermissionTreeVO> listPermissionTree();

    /** {@code #68} 角色已授权的权限 id 集合。角色不存在返回 404。 */
    RolePermissionIdsVO getRolePermissions(Long roleId);

    /** {@code #69} 保存角色权限（全量覆盖）。不允许清空 ADMIN 基础权限。 */
    void updateRolePermissions(Long roleId, RolePermissionIdsVO body);
}
