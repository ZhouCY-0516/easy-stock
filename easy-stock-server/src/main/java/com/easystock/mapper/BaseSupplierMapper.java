package com.easystock.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.easystock.domain.entity.BaseSupplier;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Select;

/**
 * {@code base_supplier} 数据访问。单表 CRUD 走 MyBatis-Plus，两条校验 SQL 手写。
 */
public interface BaseSupplierMapper extends BaseMapper<BaseSupplier> {

    /**
     * 统计同编码行数，<b>含已逻辑删除的行</b>。
     *
     * <p>理由同 {@code BaseCategoryMapper#countByCodeIncludingDeleted}：
     * {@code uk_supplier_code} 唯一索引跨 {@code del_flag} 生效，
     * 只看未删除行会让「软删后同名重建」先过校验、再撞索引被兜成 500 —— 它其实应该是 409。
     */
    @Select("SELECT COUNT(1) FROM base_supplier WHERE supplier_code = #{supplierCode}")
    long countByCodeIncludingDeleted(@Param("supplierCode") String supplierCode);

    /**
     * 统计引用了该供应商的<b>未删除</b>单据数量 —— 删除供应商的 409 闸门。
     *
     * <p>统一单据模型下往来对象落在 {@code biz_order.partner_type / partner_id}，
     * 因此按 {@code partner_type = 'SUPPLIER'} 过滤；只数未删除单据，
     * 被删掉的草稿不算「已发生业务」。
     */
    @Select("SELECT COUNT(1) FROM biz_order " +
            " WHERE del_flag = 0 AND partner_type = 'SUPPLIER' AND partner_id = #{supplierId}")
    long countOrdersBySupplierId(@Param("supplierId") Long supplierId);
}
