package com.easystock.service;

import com.easystock.common.PageQuery;
import com.easystock.common.PageResult;
import com.easystock.domain.dto.SupplierDTO;
import com.easystock.domain.vo.SupplierOptionVO;
import com.easystock.domain.vo.SupplierVO;

import java.util.List;

/**
 * 供应商服务（模块 M2）—— 对应 {@code /api/suppliers} 的 6 个接口（#17–#22）。
 *
 * <p>权限：查询 {@code supplier:list}，写操作 {@code supplier:edit}
 * （权限表里供应商只有一个按钮码）。注解标在实现类方法上（M1 口径）。
 */
public interface SupplierService {

    /**
     * {@code #17} 供应商分页列表。
     *
     * @param keyword   关键字（名称或编码模糊）
     * @param statusCsv 状态多值，逗号分隔
     */
    PageResult<SupplierVO> listSuppliers(PageQuery pageQuery, String keyword, String statusCsv);

    /** {@code #18} 供应商下拉选项，仅启用项。 */
    List<SupplierOptionVO> listSupplierOptions(String keyword);

    /** {@code #19} 供应商详情。 */
    SupplierVO getSupplier(Long id);

    /** {@code #20} 新增供应商；编码重复 409。返回新建 id。 */
    Long createSupplier(SupplierDTO dto);

    /** {@code #21} 修改供应商；编码重复 409。 */
    void updateSupplier(Long id, SupplierDTO dto);

    /** {@code #22} 删除供应商（逻辑删除）；存在入库单引用 → 409。 */
    void deleteSupplier(Long id);
}
