package com.easystock.domain.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableField;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableLogic;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;

import java.io.Serializable;
import java.time.LocalDateTime;

/**
 * 商品分类表 {@code base_category} 实体（自关联两级树）。
 *
 * <p>字段逐个对齐 {@code docs/sql/schema.sql} 的 base_category DDL。
 *
 * <p><b>主键策略</b>：本表是 {@code AUTO_INCREMENT}，必须显式 {@code IdType.AUTO}
 * 覆盖 {@code application.yml} 的全局 {@code mybatis-plus.global-config.db-config.id-type: assign_id}。
 * 不覆盖会导致 MP 仍去生成雪花 ID、自增列拿不到值 —— 这是 M1 已踩过的坑（4 张 sys_ 表同源）。
 *
 * <p><b>两级树约定</b>：{@code parentId = 0} 为一级分类，二级分类的 {@code parentId}
 * 指向一级分类 id。契约只要求两级，因此建树时不再递归第三层。
 */
@Data
@TableName("base_category")
public class BaseCategory implements Serializable {

    private static final long serialVersionUID = 1L;

    /** 顶级分类的 parent_id。 */
    public static final Long ROOT_PARENT_ID = 0L;

    @TableId(value = "id", type = IdType.AUTO)
    private Long id;

    /** 父分类 id，0 表示一级分类。 */
    private Long parentId;

    /** 分类编码，唯一（uk_category_code）。 */
    private String categoryCode;

    private String categoryName;

    /** 同级排序号，数字越小越靠前。 */
    private Integer sort;

    /** 1 启用 / 0 停用。 */
    private Integer status;

    private String remark;

    private LocalDateTime createTime;

    private LocalDateTime updateTime;

    @TableLogic
    @TableField("del_flag")
    private Integer delFlag;
}
