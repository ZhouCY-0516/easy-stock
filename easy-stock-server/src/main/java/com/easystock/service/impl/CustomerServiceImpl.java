package com.easystock.service.impl;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.core.metadata.IPage;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.easystock.aspect.Log;
import com.easystock.common.BizException;
import com.easystock.common.PageQuery;
import com.easystock.common.PageResult;
import com.easystock.common.ParamUtil;
import com.easystock.domain.dto.CustomerDTO;
import com.easystock.domain.entity.BaseCustomer;
import com.easystock.domain.vo.CustomerOptionVO;
import com.easystock.domain.vo.CustomerVO;
import com.easystock.mapper.BaseCustomerMapper;
import com.easystock.security.RequirePermission;
import com.easystock.service.CustomerService;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.StringUtils;

import java.util.Collections;
import java.util.List;
import java.util.stream.Collectors;

/**
 * 客户服务实现 —— {@code #23}–{@code #28}。
 *
 * <p>权限注解标在实现类方法上（M1 口径）：查 {@code customer:list}、写 {@code customer:edit}。
 * WAREHOUSE 角色没有 {@code customer:list}，因此仓管调本模块任何接口都会被
 * {@code PermissionAspect} 挡成 403 —— 这是契约要的行为（客户对仓管不可见），不是缺陷。
 *
 * <p>与 {@link SupplierServiceImpl} 的差异只有三处：
 * <ul>
 *   <li>多了 {@code level}（1-5，<b>可为 null</b>，null 就存 null，不兜底成 0）；</li>
 *   <li>少了 {@code bankAccount}；</li>
 *   <li>删除闸门查 {@code partner_type='CUSTOMER'} 的出库单。</li>
 * </ul>
 */
@Service
@RequiredArgsConstructor
public class CustomerServiceImpl implements CustomerService {

    private final BaseCustomerMapper baseCustomerMapper;

    // ==================== #23 分页列表 ====================

    @Override
    @RequirePermission("customer:list")
    public PageResult<CustomerVO> listCustomers(PageQuery pageQuery, String keyword, String statusCsv) {
        List<Integer> statuses = ParamUtil.parseCsvInts(statusCsv, "状态", 0, 1);

        LambdaQueryWrapper<BaseCustomer> wrapper = new LambdaQueryWrapper<BaseCustomer>()
                .and(StringUtils.hasText(keyword), w -> w
                        .like(BaseCustomer::getCustomerName, keyword.trim())
                        .or()
                        .like(BaseCustomer::getCustomerCode, keyword.trim()))
                .in(statuses != null && !statuses.isEmpty(), BaseCustomer::getStatus, statuses)
                .orderByAsc(BaseCustomer::getId);

        Page<BaseCustomer> page = pageQuery.toPage();
        IPage<BaseCustomer> paged = baseCustomerMapper.selectPage(page, wrapper);

        PageResult<CustomerVO> result = new PageResult<>();
        result.setRecords(paged.getRecords().stream().map(this::toVO).collect(Collectors.toList()));
        result.setTotal((int) paged.getTotal());  // PageResult.total 是 int，见该字段注释（D47 只保护 ID）
        result.setPageNum((int) paged.getCurrent());
        result.setPageSize((int) paged.getSize());
        result.setPages((int) paged.getPages());
        return result;
    }

    // ==================== #24 下拉选项（仅启用） ====================

    @Override
    @RequirePermission("customer:list")
    public List<CustomerOptionVO> listCustomerOptions(String keyword) {
        LambdaQueryWrapper<BaseCustomer> wrapper = new LambdaQueryWrapper<BaseCustomer>()
                .eq(BaseCustomer::getStatus, 1)
                .like(StringUtils.hasText(keyword), BaseCustomer::getCustomerName,
                        keyword == null ? null : keyword.trim())
                .orderByAsc(BaseCustomer::getId);
        List<BaseCustomer> list = baseCustomerMapper.selectList(wrapper);
        if (list == null) {
            return Collections.emptyList();
        }
        return list.stream().map(c -> {
            CustomerOptionVO vo = new CustomerOptionVO();
            vo.setId(c.getId());
            vo.setCustomerName(c.getCustomerName());
            return vo;
        }).collect(Collectors.toList());
    }

    // ==================== #25 详情 ====================

    @Override
    @RequirePermission("customer:list")
    public CustomerVO getCustomer(Long id) {
        return toVO(requireCustomer(id));
    }

    // ==================== #26 新增 ====================

    @Override
    @Log(module = "客户管理", operation = "新增客户")
    @RequirePermission("customer:edit")
    @Transactional(rollbackFor = Exception.class)
    public Long createCustomer(CustomerDTO dto) {
        String customerCode = dto.getCustomerCode().trim();
        assertCodeAvailable(customerCode, null);

        BaseCustomer entity = new BaseCustomer();
        fillEntity(entity, dto);
        baseCustomerMapper.insert(entity);
        return entity.getId();
    }

    // ==================== #27 修改 ====================

    @Override
    @Log(module = "客户管理", operation = "修改客户")
    @RequirePermission("customer:edit")
    @Transactional(rollbackFor = Exception.class)
    public void updateCustomer(Long id, CustomerDTO dto) {
        BaseCustomer entity = requireCustomer(id);
        assertCodeAvailable(dto.getCustomerCode().trim(), id);
        fillEntity(entity, dto);
        baseCustomerMapper.updateById(entity);
    }

    // ==================== #28 删除 ====================

    @Override
    @Log(module = "客户管理", operation = "删除客户")
    @RequirePermission("customer:edit")
    @Transactional(rollbackFor = Exception.class)
    public void deleteCustomer(Long id) {
        requireCustomer(id);
        long orders = baseCustomerMapper.countOrdersByCustomerId(id);
        if (orders > 0) {
            throw BizException.conflict("该客户已被 " + orders + " 张单据引用，不能删除，可改为「停用」");
        }
        baseCustomerMapper.deleteById(id);
    }

    // ==================== 私有 ====================

    private BaseCustomer requireCustomer(Long id) {
        BaseCustomer entity = baseCustomerMapper.selectById(id);
        if (entity == null) {
            throw BizException.notFound("客户不存在或已被删除");
        }
        return entity;
    }

    private void fillEntity(BaseCustomer entity, CustomerDTO dto) {
        entity.setCustomerCode(dto.getCustomerCode().trim());
        entity.setCustomerName(dto.getCustomerName().trim());
        entity.setContact(blankToNull(dto.getContact()));
        entity.setPhone(blankToNull(dto.getPhone()));
        entity.setAddress(blankToNull(dto.getAddress()));
        entity.setEmail(blankToNull(dto.getEmail()));
        // level 未填就是 null —— 不写 0，否则前端「未评级」会被显示成「0 级」。
        entity.setLevel(dto.getLevel());
        entity.setStatus(dto.getStatus() == null ? 1 : normalizeStatus(dto.getStatus()));
        entity.setRemark(blankToNull(dto.getRemark()));
    }

    private CustomerVO toVO(BaseCustomer entity) {
        CustomerVO vo = new CustomerVO();
        vo.setId(entity.getId());
        vo.setCustomerCode(entity.getCustomerCode());
        vo.setCustomerName(entity.getCustomerName());
        vo.setContact(entity.getContact());
        vo.setPhone(entity.getPhone());
        vo.setAddress(entity.getAddress());
        vo.setEmail(entity.getEmail());
        vo.setLevel(entity.getLevel());
        vo.setStatus(entity.getStatus());
        vo.setRemark(entity.getRemark());
        vo.setCreateTime(entity.getCreateTime());
        return vo;
    }

    /** 编码唯一（含已删除行 —— uk_customer_code 跨 del_flag 生效）。 */
    private void assertCodeAvailable(String customerCode, Long excludeId) {
        long count = baseCustomerMapper.countByCodeIncludingDeleted(customerCode);
        if (count == 0) {
            return;
        }
        if (excludeId != null) {
            BaseCustomer existing = baseCustomerMapper.selectOne(
                    new LambdaQueryWrapper<BaseCustomer>().eq(BaseCustomer::getCustomerCode, customerCode));
            if (existing != null && excludeId.equals(existing.getId())) {
                return;
            }
        }
        throw BizException.conflict("客户编码「" + customerCode + "」已存在，请更换");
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
