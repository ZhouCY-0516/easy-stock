package com.easystock.service.impl;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.core.metadata.IPage;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.easystock.aspect.Log;
import com.easystock.common.BizException;
import com.easystock.common.PageQuery;
import com.easystock.common.PageResult;
import com.easystock.common.ParamUtil;
import com.easystock.domain.dto.SupplierDTO;
import com.easystock.domain.entity.BaseSupplier;
import com.easystock.domain.vo.SupplierOptionVO;
import com.easystock.domain.vo.SupplierVO;
import com.easystock.mapper.BaseSupplierMapper;
import com.easystock.security.RequirePermission;
import com.easystock.service.SupplierService;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.StringUtils;

import java.util.Collections;
import java.util.List;
import java.util.stream.Collectors;

/**
 * 供应商服务实现 —— {@code #17}–{@code #22}。
 *
 * <p>权限注解标在实现类方法上（M1 口径）：查 {@code supplier:list}、写 {@code supplier:edit}。
 *
 * <p><b>删除保护（{@code #22}）</b>：存在引用该供应商的未删除单据 → 409，引导改用「停用」。
 * 理由：单据头只存 {@code partner_id}，物理删掉会让历史入库单的往来对象变成孤儿。
 */
@Service
@RequiredArgsConstructor
public class SupplierServiceImpl implements SupplierService {

    private final BaseSupplierMapper baseSupplierMapper;

    // ==================== #17 分页列表 ====================

    @Override
    @RequirePermission("supplier:list")
    public PageResult<SupplierVO> listSuppliers(PageQuery pageQuery, String keyword, String statusCsv) {
        List<Integer> statuses = ParamUtil.parseCsvInts(statusCsv, "状态", 0, 1);

        LambdaQueryWrapper<BaseSupplier> wrapper = new LambdaQueryWrapper<BaseSupplier>()
                .and(StringUtils.hasText(keyword), w -> w
                        .like(BaseSupplier::getSupplierName, keyword.trim())
                        .or()
                        .like(BaseSupplier::getSupplierCode, keyword.trim()))
                .in(statuses != null && !statuses.isEmpty(), BaseSupplier::getStatus, statuses)
                .orderByAsc(BaseSupplier::getId);

        Page<BaseSupplier> page = pageQuery.toPage();
        IPage<BaseSupplier> paged = baseSupplierMapper.selectPage(page, wrapper);

        PageResult<SupplierVO> result = new PageResult<>();
        result.setRecords(paged.getRecords().stream().map(this::toVO).collect(Collectors.toList()));
        result.setTotal((int) paged.getTotal());  // PageResult.total 是 int，见该字段注释（D47 只保护 ID）
        result.setPageNum((int) paged.getCurrent());
        result.setPageSize((int) paged.getSize());
        result.setPages((int) paged.getPages());
        return result;
    }

    // ==================== #18 下拉选项（仅启用） ====================

    @Override
    @RequirePermission("supplier:list")
    public List<SupplierOptionVO> listSupplierOptions(String keyword) {
        LambdaQueryWrapper<BaseSupplier> wrapper = new LambdaQueryWrapper<BaseSupplier>()
                .eq(BaseSupplier::getStatus, 1)
                .like(StringUtils.hasText(keyword), BaseSupplier::getSupplierName,
                        keyword == null ? null : keyword.trim())
                .orderByAsc(BaseSupplier::getId);
        List<BaseSupplier> list = baseSupplierMapper.selectList(wrapper);
        if (list == null) {
            return Collections.emptyList();
        }
        return list.stream().map(s -> {
            SupplierOptionVO vo = new SupplierOptionVO();
            vo.setId(s.getId());
            vo.setSupplierName(s.getSupplierName());
            return vo;
        }).collect(Collectors.toList());
    }

    // ==================== #19 详情 ====================

    @Override
    @RequirePermission("supplier:list")
    public SupplierVO getSupplier(Long id) {
        return toVO(requireSupplier(id));
    }

    // ==================== #20 新增 ====================

    @Override
    @Log(module = "供应商管理", operation = "新增供应商")
    @RequirePermission("supplier:edit")
    @Transactional(rollbackFor = Exception.class)
    public Long createSupplier(SupplierDTO dto) {
        String supplierCode = dto.getSupplierCode().trim();
        assertCodeAvailable(supplierCode, null);

        BaseSupplier entity = new BaseSupplier();
        fillEntity(entity, dto);
        baseSupplierMapper.insert(entity);
        return entity.getId();
    }

    // ==================== #21 修改 ====================

    @Override
    @Log(module = "供应商管理", operation = "修改供应商")
    @RequirePermission("supplier:edit")
    @Transactional(rollbackFor = Exception.class)
    public void updateSupplier(Long id, SupplierDTO dto) {
        BaseSupplier entity = requireSupplier(id);
        assertCodeAvailable(dto.getSupplierCode().trim(), id);
        fillEntity(entity, dto);
        baseSupplierMapper.updateById(entity);
    }

    // ==================== #22 删除 ====================

    @Override
    @Log(module = "供应商管理", operation = "删除供应商")
    @RequirePermission("supplier:edit")
    @Transactional(rollbackFor = Exception.class)
    public void deleteSupplier(Long id) {
        BaseSupplier entity = requireSupplier(id);
        long orders = baseSupplierMapper.countOrdersBySupplierId(id);
        if (orders > 0) {
            throw BizException.conflict("该供应商已被 " + orders + " 张单据引用，不能删除，可改为「停用」");
        }
        baseSupplierMapper.deleteById(id);
    }

    // ==================== 私有 ====================

    private BaseSupplier requireSupplier(Long id) {
        BaseSupplier entity = baseSupplierMapper.selectById(id);
        if (entity == null) {
            throw BizException.notFound("供应商不存在或已被删除");
        }
        return entity;
    }

    private void fillEntity(BaseSupplier entity, SupplierDTO dto) {
        entity.setSupplierCode(dto.getSupplierCode().trim());
        entity.setSupplierName(dto.getSupplierName().trim());
        entity.setContact(blankToNull(dto.getContact()));
        entity.setPhone(blankToNull(dto.getPhone()));
        entity.setAddress(blankToNull(dto.getAddress()));
        entity.setEmail(blankToNull(dto.getEmail()));
        entity.setBankAccount(blankToNull(dto.getBankAccount()));
        entity.setStatus(dto.getStatus() == null ? 1 : normalizeStatus(dto.getStatus()));
        entity.setRemark(blankToNull(dto.getRemark()));
    }

    private SupplierVO toVO(BaseSupplier entity) {
        SupplierVO vo = new SupplierVO();
        vo.setId(entity.getId());
        vo.setSupplierCode(entity.getSupplierCode());
        vo.setSupplierName(entity.getSupplierName());
        vo.setContact(entity.getContact());
        vo.setPhone(entity.getPhone());
        vo.setAddress(entity.getAddress());
        vo.setEmail(entity.getEmail());
        vo.setBankAccount(entity.getBankAccount());
        vo.setStatus(entity.getStatus());
        vo.setRemark(entity.getRemark());
        vo.setCreateTime(entity.getCreateTime());
        return vo;
    }

    /** 编码唯一（含已删除行 —— 唯一索引跨 del_flag 生效）。 */
    private void assertCodeAvailable(String supplierCode, Long excludeId) {
        long count = baseSupplierMapper.countByCodeIncludingDeleted(supplierCode);
        if (count == 0) {
            return;
        }
        if (excludeId != null) {
            BaseSupplier existing = baseSupplierMapper.selectOne(
                    new LambdaQueryWrapper<BaseSupplier>().eq(BaseSupplier::getSupplierCode, supplierCode));
            if (existing != null && excludeId.equals(existing.getId())) {
                return;
            }
        }
        throw BizException.conflict("供应商编码「" + supplierCode + "」已存在，请更换");
    }

    private int normalizeStatus(Integer status) {
        if (status == null || (status != 0 && status != 1)) {
            throw BizException.badRequest("状态值只能为 0（停用）或 1（启用）");
        }
        return status;
    }

    private String blankToNull(String value) {
        return StringUtils.hasText(value) ? value.trim() : null;
    }
}
