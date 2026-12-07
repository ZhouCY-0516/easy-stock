package com.easystock.service.impl;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.easystock.aspect.Log;
import com.easystock.common.BizException;
import com.easystock.common.ParamUtil;
import com.easystock.domain.dto.CategoryDTO;
import com.easystock.domain.entity.BaseCategory;
import com.easystock.domain.vo.CategoryOptionVO;
import com.easystock.domain.vo.CategoryTreeVO;
import com.easystock.mapper.BaseCategoryMapper;
import com.easystock.security.RequirePermission;
import com.easystock.service.CategoryService;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.StringUtils;

import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.stream.Collectors;

/**
 * 商品分类服务实现 —— {@code #6}–{@code #10}。
 *
 * <p><b>权限注解标在实现类方法上</b>（延续 M1 口径）：查询 {@code category:list}、
 * 写操作 {@code category:edit}。前端 {@code v-permission} 只做按钮显隐、可被绕过，
 * 真正的闸门在服务端。
 *
 * <p><b>删除保护（{@code #10}）</b>：存在子分类 或 已关联商品 → 409，
 * 两条都在提示里引导用户改「停用」。理由：分类是商品与报表的分组维度，
 * 物理删掉会让历史单据失去分组依据；停用既能从下拉里消失，又保留历史可追溯性。
 */
@Service
@RequiredArgsConstructor
public class CategoryServiceImpl implements CategoryService {

    private final BaseCategoryMapper baseCategoryMapper;

    // ==================== #6 分类树 ====================

    /**
     * 两级树。<b>停用分类一并返回</b>（契约原话），不做 status 过滤。
     *
     * <p><b>关键字 {@code q} 的语义</b>（契约只写了「分类编码或名称模糊」，没写清命中后要不要带父级）：
     * 我按「命中节点 + 其父级（作为上下文）+ 其直接子节点」返回。
     * 只返回命中节点会让二级分类在树里失去父级分组、前端渲染成一堆孤儿根节点；
     * 带上父级才是一棵能看懂的树。{@code q} 为空则返回全量。
     */
    @Override
    @RequirePermission("category:list")
    public List<CategoryTreeVO> listCategoryTree(String q) {
        List<BaseCategory> all = baseCategoryMapper.selectList(new LambdaQueryWrapper<BaseCategory>()
                .orderByAsc(BaseCategory::getSort)
                .orderByAsc(BaseCategory::getId));
        if (all == null || all.isEmpty()) {
            return Collections.emptyList();
        }

        Set<Long> keep = new LinkedHashSet<>();
        if (StringUtils.hasText(q)) {
            String keyword = q.trim();
            List<BaseCategory> matched = all.stream()
                    .filter(c -> contains(c.getCategoryCode(), keyword) || contains(c.getCategoryName(), keyword))
                    .collect(Collectors.toList());
            // 命中节点自身
            matched.forEach(c -> keep.add(c.getId()));
            // 命中的父级（让二级分类有归属分组）
            for (BaseCategory c : matched) {
                if (c.getParentId() != null && !BaseCategory.ROOT_PARENT_ID.equals(c.getParentId())) {
                    keep.add(c.getParentId());
                }
            }
            // 命中的直接子节点（展开一级分类时能看到它下面的东西）
            Set<Long> matchedIds = matched.stream().map(BaseCategory::getId).collect(Collectors.toSet());
            for (BaseCategory c : all) {
                if (c.getParentId() != null && matchedIds.contains(c.getParentId())) {
                    keep.add(c.getId());
                }
            }
        } else {
            all.forEach(c -> keep.add(c.getId()));
        }

        Map<Long, List<BaseCategory>> byParent = all.stream()
                .filter(c -> c.getId() != null && keep.contains(c.getId()))
                .collect(Collectors.groupingBy(
                        c -> c.getParentId() == null ? BaseCategory.ROOT_PARENT_ID : c.getParentId(),
                        LinkedHashMap::new,
                        Collectors.toList()));

        return buildChildren(byParent, BaseCategory.ROOT_PARENT_ID, new LinkedHashSet<>());
    }

    // ==================== #7 下拉选项（仅启用） ====================

    @Override
    @RequirePermission("category:list")
    public List<CategoryOptionVO> listCategoryOptions() {
        List<BaseCategory> list = baseCategoryMapper.selectList(new LambdaQueryWrapper<BaseCategory>()
                .eq(BaseCategory::getStatus, 1)
                .orderByAsc(BaseCategory::getSort)
                .orderByAsc(BaseCategory::getId));
        if (list == null) {
            return Collections.emptyList();
        }
        return list.stream().map(c -> {
            CategoryOptionVO vo = new CategoryOptionVO();
            vo.setId(c.getId());
            vo.setCategoryName(c.getCategoryName());
            return vo;
        }).collect(Collectors.toList());
    }

    // ==================== #8 新增 ====================

    @Override
    @Log(module = "商品分类", operation = "新增分类")
    @RequirePermission("category:edit")
    @Transactional(rollbackFor = Exception.class)
    public Long createCategory(CategoryDTO dto) {
        // 新增：parentId 必填，顶级传 "0"
        if (!StringUtils.hasText(dto.getParentId())) {
            throw BizException.badRequest("请选择上级分类（顶级传 0）");
        }
        Long parentId = ParamUtil.parseIdAllowZero(dto.getParentId(), "上级分类 id");
        assertParentExists(parentId);

        assertCodeAvailable(dto.getCategoryCode().trim(), null);

        BaseCategory entity = new BaseCategory();
        entity.setParentId(parentId);
        entity.setCategoryCode(dto.getCategoryCode().trim());
        entity.setCategoryName(dto.getCategoryName().trim());
        entity.setSort(dto.getSort() == null ? 0 : dto.getSort());
        entity.setStatus(dto.getStatus() == null ? 1 : normalizeStatus(dto.getStatus()));
        entity.setRemark(blankToNull(dto.getRemark()));
        baseCategoryMapper.insert(entity);
        return entity.getId();
    }

    // ==================== #9 修改 ====================

    @Override
    @Log(module = "商品分类", operation = "修改分类")
    @RequirePermission("category:edit")
    @Transactional(rollbackFor = Exception.class)
    public void updateCategory(Long id, CategoryDTO dto) {
        BaseCategory entity = requireCategory(id);
        assertCodeAvailable(dto.getCategoryCode().trim(), id);

        // parentId 不传 = 不改父级（契约原话）
        Long parentId = entity.getParentId();
        if (StringUtils.hasText(dto.getParentId())) {
            parentId = ParamUtil.parseIdAllowZero(dto.getParentId(), "上级分类 id");
            assertParentExists(parentId);
            // 不允许把自己挂到自己下面，否则树会成环
            if (parentId.equals(id)) {
                throw BizException.badRequest("上级分类不能是自己");
            }
        }

        entity.setParentId(parentId);
        entity.setCategoryCode(dto.getCategoryCode().trim());
        entity.setCategoryName(dto.getCategoryName().trim());
        entity.setSort(dto.getSort() == null ? entity.getSort() : dto.getSort());
        entity.setStatus(dto.getStatus() == null ? entity.getStatus() : normalizeStatus(dto.getStatus()));
        entity.setRemark(blankToNull(dto.getRemark()));
        baseCategoryMapper.updateById(entity);
    }

    // ==================== #10 删除 ====================

    @Override
    @Log(module = "商品分类", operation = "删除分类")
    @RequirePermission("category:edit")
    @Transactional(rollbackFor = Exception.class)
    public void deleteCategory(Long id) {
        BaseCategory entity = requireCategory(id);

        // 闸门 1：存在子分类
        long children = baseCategoryMapper.countChildrenByParentId(id);
        if (children > 0) {
            throw BizException.conflict("该分类下存在 " + children + " 个子分类，不能删除，可改为「停用」");
        }
        // 闸门 2：已关联商品
        long products = baseCategoryMapper.countProductsByCategoryId(id);
        if (products > 0) {
            throw BizException.conflict("该分类下已关联 " + products + " 个商品，不能删除，可改为「停用」");
        }
        baseCategoryMapper.deleteById(id);
    }

    // ==================== 私有 ====================

    /**
     * 按 parentId 分组递归装配。
     *
     * <p><b>必须递归</b>：契约是「两级树」，但两级指的是 <i>根 + 子级</i>，
     * 子级要挂在根的 {@code children} 里才算树。只装配根一层会把二级分类整层丢掉
     * （它们 {@code parentId != 0}，既不在根列表里、也不在任何 {@code children} 里）——
     * 实测踩过：建了「父/子」两个分类，{@code GET /tree} 只回父、子分类凭空消失。
     *
     * <p>{@code visited} 防脏数据成环：{@code parentId} 是指向自己的普通列（无外键），
     * 一旦有人把 A 的父设成 A 的子，裸递归会栈溢出。加一层「已出现过的 id 不再展开」即可。
     */
    private List<CategoryTreeVO> buildChildren(Map<Long, List<BaseCategory>> byParent,
                                               Long parentId,
                                               Set<Long> visited) {
        List<BaseCategory> children = byParent.getOrDefault(parentId, Collections.emptyList());
        List<CategoryTreeVO> vos = new ArrayList<>(children.size());
        for (BaseCategory c : children) {
            if (c.getId() == null || !visited.add(c.getId())) {
                continue;
            }
            CategoryTreeVO vo = new CategoryTreeVO();
            vo.setId(c.getId());
            vo.setParentId(c.getParentId());
            vo.setCategoryCode(c.getCategoryCode());
            vo.setCategoryName(c.getCategoryName());
            vo.setSort(c.getSort());
            vo.setStatus(c.getStatus());
            vo.setChildren(buildChildren(byParent, c.getId(), visited));
            vos.add(vo);
        }
        return vos;
    }

    private BaseCategory requireCategory(Long id) {
        BaseCategory entity = baseCategoryMapper.selectById(id);
        if (entity == null) {
            throw BizException.notFound("分类不存在或已被删除");
        }
        return entity;
    }

    /** 上级分类必须真实存在且未删除；顶级（0）直接放行。 */
    private void assertParentExists(Long parentId) {
        if (BaseCategory.ROOT_PARENT_ID.equals(parentId)) {
            return;
        }
        BaseCategory parent = baseCategoryMapper.selectById(parentId);
        if (parent == null) {
            throw BizException.badRequest("上级分类不存在");
        }
    }

    /** 编码唯一（含已删除行 —— 唯一索引跨 del_flag 生效）。 */
    private void assertCodeAvailable(String categoryCode, Long excludeId) {
        long count = baseCategoryMapper.countByCodeIncludingDeleted(categoryCode);
        if (count == 0) {
            return;
        }
        if (excludeId != null) {
            BaseCategory existing = baseCategoryMapper.selectOne(
                    new LambdaQueryWrapper<BaseCategory>().eq(BaseCategory::getCategoryCode, categoryCode));
            if (existing != null && excludeId.equals(existing.getId())) {
                return;
            }
        }
        throw BizException.conflict("分类编码「" + categoryCode + "」已存在，请更换");
    }

    private int normalizeStatus(Integer status) {
        if (status == null || (status != 0 && status != 1)) {
            throw BizException.badRequest("状态值只能为 0（停用）或 1（启用）");
        }
        return status;
    }

    private boolean contains(String value, String keyword) {
        return value != null && value.contains(keyword);
    }

    private String blankToNull(String value) {
        return StringUtils.hasText(value) ? value.trim() : null;
    }
}
