package com.easystock.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.easystock.domain.entity.BaseCustomer;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Select;

/**
 * {@code base_customer} 数据访问。结构与 {@link BaseSupplierMapper} 一一对应，
 * 只是 partner_type 换成 'CUSTOMER'。
 */
public interface BaseCustomerMapper extends BaseMapper<BaseCustomer> {

    /**
     * 统计同编码行数，<b>含已逻辑删除的行</b>。
     *
     * <p>理由同 {@code BaseCategoryMapper#countByCodeIncludingDeleted}：
     * {@code uk_customer_code} 唯一索引跨 {@code del_flag} 生效，
     * 只看未删除行会让「软删后同名重建」先过校验、再撞索引被兜成 500 —— 它其实应该是 409。
     */
    @Select("SELECT COUNT(1) FROM base_customer WHERE customer_code = #{customerCode}")
    long countByCodeIncludingDeleted(@Param("customerCode") String customerCode);

    /**
     * 统计引用了该客户的<b>未删除</b>单据数量 —— 删除客户的 409 闸门。
     *
     * <p>与 {@code countOrdersBySupplierId} 同构，只是 {@code partner_type = 'CUSTOMER'}；
     * 只数未删除单据，被删掉的草稿不算「已发生业务」。
     */
    @Select("SELECT COUNT(1) FROM biz_order " +
            " WHERE del_flag = 0 AND partner_type = 'CUSTOMER' AND partner_id = #{customerId}")
    long countOrdersByCustomerId(@Param("customerId") Long customerId);
}
