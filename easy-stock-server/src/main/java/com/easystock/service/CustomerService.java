package com.easystock.service;

import com.easystock.common.PageQuery;
import com.easystock.common.PageResult;
import com.easystock.domain.dto.CustomerDTO;
import com.easystock.domain.vo.CustomerOptionVO;
import com.easystock.domain.vo.CustomerVO;

import java.util.List;

/**
 * 客户服务（模块 M2）—— 对应 {@code /api/customers} 的 6 个接口（#23–#28）。
 *
 * <p>权限：查询 {@code customer:list}，写操作 {@code customer:edit}
 * （权限表里客户只有一个按钮码）。注解标在实现类方法上（M1 口径）。
 *
 * <p><b>注意</b>：WAREHOUSE 角色<b>没有</b> {@code customer:list}
 * （site-spec §2.2 权限矩阵：客户对仓管不可见），因此仓管调本模块任何接口都应拿到 403。
 */
public interface CustomerService {

    /**
     * {@code #23} 客户分页列表。
     *
     * @param keyword   关键字（名称或编码模糊）
     * @param statusCsv 状态多值，逗号分隔
     */
    PageResult<CustomerVO> listCustomers(PageQuery pageQuery, String keyword, String statusCsv);

    /** {@code #24} 客户下拉选项，仅启用项。 */
    List<CustomerOptionVO> listCustomerOptions(String keyword);

    /** {@code #25} 客户详情。 */
    CustomerVO getCustomer(Long id);

    /** {@code #26} 新增客户；编码重复 409。返回新建 id。 */
    Long createCustomer(CustomerDTO dto);

    /** {@code #27} 修改客户；编码重复 409。 */
    void updateCustomer(Long id, CustomerDTO dto);

    /** {@code #28} 删除客户（逻辑删除）；存在出库单引用 → 409。 */
    void deleteCustomer(Long id);
}
