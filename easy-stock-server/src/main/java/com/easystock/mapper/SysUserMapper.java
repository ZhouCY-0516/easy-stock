package com.easystock.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.easystock.domain.entity.SysUser;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Select;

/**
 * {@code sys_user} 数据访问。单表 CRUD 全部走 MyBatis-Plus，仅账号重复校验手写一行 SQL。
 *
 * <p>逻辑删除由全局 {@code logic-delete-field: del_flag} +
 * 实体上的 {@code @TableLogic} 生效，查询自动带 {@code del_flag = 0}，
 * {@code deleteById} 自动变成 {@code UPDATE ... SET del_flag = 1}。
 */
public interface SysUserMapper extends BaseMapper<SysUser> {

    /**
     * 统计同名账号，<b>含已逻辑删除的行</b>。
     *
     * <p>为什么不能用 MP 的 {@code selectCount(Wrapper)}：实体带 {@code @TableLogic}，
     * MP 会自动追加 {@code AND del_flag = 0}，于是「已被删除的 admin」查不出来。
     * 而 {@code uk_username} 唯一索引是<b>跨 del_flag 生效</b>的 —— 若只查未删除行，
     * 「删掉 warehouse01 再用同名新建」会先通过后端校验、再撞唯一索引，
     * 被全局处理器兜成 500「系统繁忙」，而它其实是标准的业务冲突，应该返回 409。
     *
     * <p>用 {@code #{}} 占位符，无字符串拼接（架构 §7.6）。
     */
    @Select("SELECT COUNT(1) FROM sys_user WHERE username = #{username}")
    long countByUsernameIncludingDeleted(@Param("username") String username);

    /**
     * 统计「指定角色的启用状态账号」数量，用于「至少保留一个启用管理员」的 409 闸门。
     * 只数未删除且 status = 1 的。
     */
    @Select("SELECT COUNT(1) FROM sys_user WHERE del_flag = 0 AND status = 1 AND role_id = #{roleId}")
    long countEnabledByRoleId(@Param("roleId") Long roleId);
}
