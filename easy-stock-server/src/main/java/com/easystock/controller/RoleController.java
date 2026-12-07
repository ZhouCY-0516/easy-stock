package com.easystock.controller;

import com.easystock.common.ParamUtil;
import com.easystock.common.Result;
import com.easystock.domain.vo.PermissionTreeVO;
import com.easystock.domain.vo.RolePermissionIdsVO;
import com.easystock.domain.vo.RoleVO;
import com.easystock.service.RoleService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

/**
 * 角色与权限接口 —— {@code #66}–{@code #69}。
 *
 * <p><b>分组说明</b>：权限树路径是 {@code /api/permissions/tree}，但它在契约里的 tag 是「角色」，
 * 业务归属也是「角色授权的数据源」，因此一并放在本 Controller —— 与架构文档
 * 「14 个 Controller」的清单一致（不额外拆 PermissionController）。
 *
 * <p>四个接口全部需要 {@code role:edit}，注解标在 {@code RoleServiceImpl} 上。
 */
@Tag(name = "角色", description = "角色列表、权限树、角色权限读写（#66–#69）")
@RestController
@RequiredArgsConstructor
public class RoleController {

    private final RoleService roleService;

    /** {@code #66} 角色列表（不分页），供「用户-角色」下拉与「角色-权限」下拉使用。 */
    @Operation(summary = "#66 角色列表", description = "返回全部角色，不分页。需要权限 role:edit。")
    @GetMapping("/api/roles")
    public Result<List<RoleVO>> listRoles() {
        return Result.ok(roleService.listRoles());
    }

    /**
     * {@code #67} 权限树（目录 / 菜单 / 按钮三级全量）。
     * 与登录下发的菜单树同源同形，区别是<b>不按角色裁剪</b> —— 它要供 ADMIN 勾选任意一项。
     */
    @Operation(summary = "#67 权限树", description = "目录/菜单/按钮三级全量，不按角色裁剪。需要权限 role:edit。")
    @GetMapping("/api/permissions/tree")
    public Result<List<PermissionTreeVO>> permissionTree() {
        return Result.ok(roleService.listPermissionTree());
    }

    /** {@code #68} 角色已授权的权限 id 集合，供 el-tree 勾选回填。 */
    @Operation(summary = "#68 查询角色已授权权限", description = "返回 { permissionIds: [String] }（D47）。需要权限 role:edit。")
    @GetMapping("/api/roles/{id}/permissions")
    public Result<RolePermissionIdsVO> getRolePermissions(@PathVariable("id") String id) {
        return Result.ok(roleService.getRolePermissions(ParamUtil.parseId(id, "角色 id")));
    }

    /**
     * {@code #69} 保存角色权限（全量覆盖）。
     * 不允许清空 ADMIN 的 {@code dashboard:view} / {@code user:list} / {@code user:edit} / {@code role:edit}。
     */
    @Operation(summary = "#69 保存角色权限", description = "全量覆盖（先删后插）；不允许清空 ADMIN 基础权限（409）。需要权限 role:edit。")
    @PutMapping("/api/roles/{id}/permissions")
    public Result<Void> updateRolePermissions(@PathVariable("id") String id,
                                              @RequestBody RolePermissionIdsVO body) {
        if (body == null) {
            body = new RolePermissionIdsVO();
        }
        roleService.updateRolePermissions(ParamUtil.parseId(id, "角色 id"), body);
        return Result.ok();
    }
}
