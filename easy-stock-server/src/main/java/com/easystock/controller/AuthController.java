package com.easystock.controller;

import com.easystock.common.Result;
import com.easystock.domain.dto.ChangePasswordDTO;
import com.easystock.domain.dto.LoginDTO;
import com.easystock.domain.vo.LoginVO;
import com.easystock.domain.vo.UserInfoVO;
import com.easystock.service.AuthService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * 认证接口 —— {@code /api/auth}（{@code #1}–{@code #4}）。
 *
 * <p><b>唯一匿名接口是 {@code #1 登录}</b>；其余三个由 {@code JwtInterceptor} 保证登录态
 * （排除路径见 {@code WebMvcConfig}），不需要 {@code @RequirePermission}。
 *
 * <p><b>D46</b>：无论业务成功与否，HTTP 状态码恒为 200，结果看 {@code body.code}。
 */
@Tag(name = "认证", description = "登录、获取当前用户信息、登出、修改密码（#1–#4）")
@RestController
@RequestMapping("/api/auth")
@RequiredArgsConstructor
public class AuthController {

    private final AuthService authService;

    /**
     * {@code #1} 登录。<b>唯一不需要 token 的接口</b>。
     *
     * <p>失败分支：账号或密码错 → 401；账号停用 / 无有效角色 → 409。
     */
    @Operation(summary = "#1 用户登录", description = "唯一匿名接口。返回 JWT、当前用户信息与动态路由菜单树。")
    @PostMapping("/login")
    public Result<LoginVO> login(@Valid @RequestBody LoginDTO dto, HttpServletRequest request) {
        return Result.ok(authService.login(dto, clientIp(request)));
    }

    /**
     * {@code #2} 刷新页面后重建用户态：必须同时下发 {@code permissions} 与 {@code menus}，
     * 缺一个前端就会白屏（README §六 第 2 条）。
     */
    @Operation(summary = "#2 获取当前登录用户信息", description = "含权限码集合与菜单树；权限码不含目录型 dir:*（D50）。")
    @GetMapping("/userInfo")
    public Result<UserInfoVO> userInfo() {
        return Result.ok(authService.getCurrentUserInfo());
    }

    /** {@code #3} 登出。JWT 无状态，后端不维护黑名单，前端需自行清 token 再跳登录页。 */
    @Operation(summary = "#3 退出登录", description = "后端无状态，仅清理线程上下文；前端清空 token 与 Pinia 后跳转 /login。")
    @PostMapping("/logout")
    public Result<Void> logout() {
        authService.logout();
        return Result.ok();
    }

    /** {@code #4} 修改本人密码。旧密码错误返回 409。 */
    @Operation(summary = "#4 修改当前登录用户密码", description = "旧密码校验失败返回 409；新密码 6-20 位。")
    @PutMapping("/password")
    public Result<Void> changePassword(@Valid @RequestBody ChangePasswordDTO dto) {
        authService.changePassword(dto);
        return Result.ok();
    }

    /**
     * 取真实客户端 IP，写入 {@code sys_user.last_login_ip}。
     * 放在 Controller 层：Service 不感知 {@code HttpServletRequest}（架构 §二 业务层禁止项）。
     */
    private String clientIp(HttpServletRequest request) {
        if (request == null) {
            return null;
        }
        String forwarded = request.getHeader("X-Forwarded-For");
        if (forwarded != null && !forwarded.isBlank()) {
            return forwarded.split(",")[0].trim();
        }
        String realIp = request.getHeader("X-Real-IP");
        if (realIp != null && !realIp.isBlank()) {
            return realIp;
        }
        return request.getRemoteAddr();
    }
}
