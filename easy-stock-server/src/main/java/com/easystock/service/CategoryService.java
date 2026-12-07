package com.easystock.service;

import com.easystock.domain.dto.CategoryDTO;
import com.easystock.domain.vo.CategoryOptionVO;
import com.easystock.domain.vo.CategoryTreeVO;

import java.util.List;

/**
 * 商品分类服务（模块 M2）—— 对应 {@code /api/categories} 的 5 个接口（#6–#10）。
 *
 * <p>权限：查询 {@code category:list}，写操作 {@code category:edit}
 * （权限表里分类只有一个按钮码，没有单独的 create/update/delete —— 与商品的三码不同）。
 * 注解标在实现类方法上（M1 口径：闸门只需一处）。
 */
public interface CategoryService {

    /**
     * {@code #6} 分类两级树。<b>停用分类一并返回</b>，由前端决定是否置灰。
     *
     * @param q 关键字（分类编码或名称模糊），为空返回全量
     */
    List<CategoryTreeVO> listCategoryTree(String q);

    /** {@code #7} 分类下拉选项，<b>仅启用项</b>。 */
    List<CategoryOptionVO> listCategoryOptions();

    /** {@code #8} 新增分类。编码重复 409。返回新建 id。 */
    Long createCategory(CategoryDTO dto);

    /** {@code #9} 修改分类。parentId 不传表示不改父级；编码重复 409。 */
    void updateCategory(Long id, CategoryDTO dto);

    /** {@code #10} 删除分类（逻辑删除）。存在子分类或已关联商品 → 409，引导改用「停用」。 */
    void deleteCategory(Long id);
}
