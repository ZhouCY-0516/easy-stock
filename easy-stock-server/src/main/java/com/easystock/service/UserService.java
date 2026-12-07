package com.easystock.service;

import com.easystock.common.PageQuery;
import com.easystock.common.PageResult;
import com.easystock.domain.dto.UserDTO;
import com.easystock.domain.dto.UserStatusDTO;
import com.easystock.domain.vo.UserVO;

/**
 * 用户服务（模块 M8）—— 对应 {@code /api/users} 的 5 个接口（#61–#65）。
 *
 * <p>权限：列表 {@code user:list}，写操作一律 {@code user:edit}
 * （契约原样，{@code @RequirePermission} 标在实现类上）。
 *
 * <p><b>四条业务闸门（全部 409，message 必须是人话，前端原样弹）</b>：
 * <ol>
 *   <li>不能删除当前登录的账号；</li>
 *   <li>不能删除唯一启用状态的管理员；</li>
 *   <li>不能停用当前登录的账号；</li>
 *   <li>不能停用唯一启用状态的管理员。</li>
 * </ol>
 */
public interface UserService {

    /**
     * {@code #61} 用户分页列表。<b>不含 password</b>。
     *
     * @param pageQuery 分页入参（pageNum / pageSize）
     * @param username  账号模糊
     * @param realName  姓名模糊
     * @param roleId    角色 id（字符串形态，D47）
     * @param statusCsv 状态多值，逗号分隔，如 {@code "1,0"}（§5.1 / D18③）
     */
    PageResult<UserVO> listUsers(PageQuery pageQuery,
                                 String username,
                                 String realName,
                                 String roleId,
                                 String statusCsv);

    /** {@code #62} 新增用户。账号重复 409，密码 BCrypt 存储。返回新建 id。 */
    Long createUser(UserDTO dto);

    /** {@code #63} 修改用户。{@code password} 为空表示不改密码。 */
    void updateUser(Long id, UserDTO dto);

    /** {@code #64} 删除用户（逻辑删除）。禁止删自己与唯一管理员。 */
    void deleteUser(Long id);

    /** {@code #65} 启用 / 停用用户。禁止停用自己与唯一管理员。 */
    void updateUserStatus(Long id, UserStatusDTO dto);
}
