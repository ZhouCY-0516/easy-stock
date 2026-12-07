package com.easystock.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.easystock.domain.entity.BaseCategory;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Select;

/**
 * {@code base_category} 数据访问。单表 CRUD 走 MyBatis-Plus，三条校验 SQL 手写。
 *
 * <p>全部使用 {@code #{}} 占位符，无字符串拼接（架构 §7.6 禁止项）。
 */
public interface BaseCategoryMapper extends BaseMapper<BaseCategory> {

    /**
     * 统计同编码行数，<b>含已逻辑删除的行</b>。
     *
     * <p>为什么不能用 MP 的 {@code selectCount(Wrapper)}：实体带 {@code @TableLogic}，
     * MP 会自动追加 {@code AND del_flag = 0}，于是「已被删除的分类」查不出来。
     * 而 {@code uk_category_code} 唯一索引是<b>跨 del_flag 生效</b>的 ——
     * 只看未删除行会导致「删掉 OFFICE 再用同名新建」先通过后端校验、再撞唯一索引，
     * 被全局处理器兜成 500「系统繁忙」，而它其实是标准的业务冲突，应该返回 409。
     * 手法与 M1 的 {@code SysUserMapper#countByUsernameIncludingDeleted} 一致。
     */
    @Select("SELECT COUNT(1) FROM base_category WHERE category_code = #{categoryCode}")
    long countByCodeIncludingDeleted(@Param("categoryCode") String categoryCode);

    /** 统计未删除的子分类数量 —— 删除分类的 409 闸门之一。 */
    @Select("SELECT COUNT(1) FROM base_category WHERE del_flag = 0 AND parent_id = #{parentId}")
    long countChildrenByParentId(@Param("parentId") Long parentId);

    /** 统计关联到该分类的未删除商品数量 —— 删除分类的 409 闸门之二。 */
    @Select("SELECT COUNT(1) FROM base_product WHERE del_flag = 0 AND category_id = #{categoryId}")
    long countProductsByCategoryId(@Param("categoryId") Long categoryId);
}
