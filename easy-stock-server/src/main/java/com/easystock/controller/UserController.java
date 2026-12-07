package com.easystock.controller;

import com.easystock.common.PageQuery;
import com.easystock.common.PageResult;
import com.easystock.common.ParamUtil;
import com.easystock.common.Result;
import com.easystock.domain.dto.UserDTO;
import com.easystock.domain.dto.UserStatusDTO;
import com.easystock.domain.vo.UserVO;
import com.easystock.service.UserService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/**
 * 用户接口 —— {@code /api/users}（{@code #61}–{@code #65}）。
 *
 * <p>权限注解标在 {@code UserServiceImpl} 上（列表 {@code user:list}、写 {@code user:edit}），
 * 这里不重复标注 —— 闸门只需一处，标在 Controller 会让「另开入口绕过」成为可能。
 *
 * <p>路径参数 {@code id} 按 {@code String} 接收再转 {@code Long}（D47），
 * 非法值由 {@code ParamUtil.parseId} 转成 400，不会冒出 {@code NumberFormatException}。
 */
@Tag(name = "用户", description = "用户 CRUD 与启停（#61–#65）")
@RestController
@RequestMapping("/api/users")
@RequiredArgsConstructor
public class UserController {

    private final UserService userService;

    /**
     * {@code #61} 用户分页列表。<b>不含 password</b>。
     *
     * <p>{@code status} 支持逗号分隔多值（§5.1 / D18③），如 {@code status=1,0}。
     */
    @Operation(summary = "#61 用户分页列表", description = "不含 password；status 支持逗号分隔多值。需要权限 user:list。")
    @GetMapping
    public Result<PageResult<UserVO>> list(PageQuery pageQuery,
                                           @RequestParam(required = false) String username,
                                           @RequestParam(required = false) String realName,
                                           @RequestParam(required = false) String roleId,
                                           @RequestParam(required = false) String status) {
        return Result.ok(userService.listUsers(pageQuery, username, realName, roleId, status));
    }

    /** {@code #62} 新增用户。账号重复 409；密码 BCrypt 加密存储。 */
    @Operation(summary = "#62 新增用户", description = "账号重复返回 409；返回新建 id（D47：字符串）。需要权限 user:edit。")
    @PostMapping
    public Result<Long> create(@Valid @RequestBody UserDTO dto) {
        return Result.ok(userService.createUser(dto));
    }

    /** {@code #63} 修改用户。{@code password} 为空表示不改密码。 */
    @Operation(summary = "#63 修改用户", description = "password 为空表示不改密码。需要权限 user:edit。")
    @PutMapping("/{id}")
    public Result<Void> update(@PathVariable("id") String id, @Valid @RequestBody UserDTO dto) {
        userService.updateUser(ParamUtil.parseId(id, "用户 id"), dto);
        return Result.ok();
    }

    /** {@code #64} 删除用户（逻辑删除）。禁止删自己与唯一启用管理员 → 409。 */
    @Operation(summary = "#64 删除用户", description = "逻辑删除；禁止删除自己与唯一启用管理员（409）。需要权限 user:edit。")
    @DeleteMapping("/{id}")
    public Result<Void> delete(@PathVariable("id") String id) {
        userService.deleteUser(ParamUtil.parseId(id, "用户 id"));
        return Result.ok();
    }

    /** {@code #65} 启用 / 停用用户。停用自己或唯一启用管理员 → 409。 */
    @Operation(summary = "#65 启用/停用用户", description = "停用自己或唯一启用管理员返回 409。需要权限 user:edit。")
    @PutMapping("/{id}/status")
    public Result<Void> updateStatus(@PathVariable("id") String id, @Valid @RequestBody UserStatusDTO dto) {
        userService.updateUserStatus(ParamUtil.parseId(id, "用户 id"), dto);
        return Result.ok();
    }
}
