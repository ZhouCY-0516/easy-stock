package com.easystock.service;

import com.easystock.domain.dto.ChangePasswordDTO;
import com.easystock.domain.dto.LoginDTO;
import com.easystock.domain.vo.LoginVO;
import com.easystock.domain.vo.UserInfoVO;

/**
 * 认证服务（模块 M1）—— 对应 {@code /api/auth} 的 4 个接口（#1–#4）。
 *
 * <p><b>职责边界</b>：
 * <ul>
 *   <li>{@code JwtInterceptor} 负责「解析 token 你是谁」；本服务负责「签发 token」。</li>
 *   <li>权限码<b>不写进 JWT</b> —— 由拦截器每次请求实时查库，
 *       保证管理员在角色权限页改完权限后，用户下次请求即生效，无需重新登录。</li>
 * </ul>
 */
public interface AuthService {

    /**
     * {@code #1} 登录：校验账号密码 → 签发 JWT → 组装权限码与菜单树。
     *
     * @param dto      登录入参
     * @param clientIp 客户端 IP，写入 {@code sys_user.last_login_ip}；由 Controller 传入，
     *                 Service 不感知 {@code HttpServletRequest}（架构 §二 业务层禁止项）
     * @return 登录响应（token + userInfo）
     */
    LoginVO login(LoginDTO dto, String clientIp);

    /**
     * {@code #2} 获取当前登录用户信息。前端刷新页面发现「有 token 但 Pinia 为空」时调用，
     * 用来重建 {@code permissions} 与 {@code menus}。
     */
    UserInfoVO getCurrentUserInfo();

    /**
     * {@code #3} 登出。JWT 无状态，后端<b>不做黑名单</b>（D48：不新增续期接口，也不引入 Redis），
     * 因此只清理线程上下文，token 的自然失效交给 8 小时有效期。
     */
    void logout();

    /**
     * {@code #4} 修改当前登录用户的密码。旧密码错误返回 <b>409</b>。
     */
    void changePassword(ChangePasswordDTO dto);
}
