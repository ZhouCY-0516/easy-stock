package com.easystock.common;

import com.baomidou.mybatisplus.core.metadata.IPage;
import lombok.Data;

import java.io.Serializable;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/**
 * 分页响应体 {@code PageResult<T>} —— 所有分页接口 {@code data} 的类型。
 *
 * <p><b>硬约定</b>（{@code docs/architecture-design.md} §5.3）：数组字段固定叫 {@code records}，
 * 对齐 MyBatis-Plus {@code IPage}，前端 {@code ProTable} 只认这一个名字，
 * <b>不得改成 list / rows / content</b>。
 *
 * <p>字段对齐 {@code docs/api/openapi.yaml} 的 {@code components.schemas.PageResult}：
 * {@code total} / {@code pageNum} / {@code pageSize} / {@code pages} 四者必填，
 * 外加 {@code records} 数组。
 *
 * <p><b>空集合约定</b>（§5.1）：集合为空返回 {@code []}，<b>禁止返回 null 数组</b>，
 * 因此 {@link #empty(int, int)} 返回 {@code Collections.emptyList()} 而非 null。
 */
@Data
public class PageResult<T> implements Serializable {

    private static final long serialVersionUID = 1L;

    /** 当前页数据。空集合下发 []，绝不为 null。 */
    private List<T> records = Collections.emptyList();

    /**
     * 符合条件的总记录数。
     *
     * <p><b>为什么是 {@code int} 而不是 {@code long}</b>（这里踩过坑，别改回去）：
     * {@code JacksonConfig} 为满足 D47，把 {@code Long} <b>以及 {@code long} 基本类型</b>
     * 全注册成了 {@code ToStringSerializer}。用 {@code long} 时本字段会下发 {@code "2"} 而不是 {@code 2}：
     * 一是与契约 {@code integer} 不符，二是 {@code "0"} 在 JS 里是 truthy，
     * 前端 {@code v-if="total"} 会在空列表时照样渲染分页条。
     *
     * <p>试过用 {@code @JsonSerialize(using = NumberSerializer.class)} 豁免，<b>不行</b> ——
     * 那个类是抽象的，{@code using} 拿到会抛异常，整个分页接口 500（实测过）。
     * 改 {@code int} 是从类型上就不可能命中那个序列化器，比注解更硬。
     * 记录数上限远达不到 {@code Integer.MAX_VALUE}，精度无虞；越界处用
     * {@link #of} 里的 {@code (int)} 强转，MyBatis-Plus 的 {@code getTotal()} 本身就是 {@code long}。
     *
     * <p><b>顺带立的规矩</b>：D47 只保护「ID 语义」字段（id / parentId / roleId / categoryId …）。
     * 计数、统计、金额、时长等非 ID 数值<b>一律保持 JSON 数字</b>，
     * 新加这类字段时不要用 {@code long} / {@code Long}，用 {@code int} / {@code Integer}
     * （同批修的 {@code LoginVO.expiresIn} 就是这么处理的）。
     */
    private int total;

    /** 当前页码。 */
    private int pageNum;

    /** 每页条数。 */
    private int pageSize;

    /** 总页数。 */
    private int pages;

    public PageResult() {
    }

    public PageResult(List<T> records, int total, int pageNum, int pageSize, int pages) {
        this.records = records == null ? Collections.emptyList() : records;
        this.total = total;
        this.pageNum = pageNum;
        this.pageSize = pageSize;
        this.pages = pages;
    }

    /**
     * 由 MyBatis-Plus 的 {@code IPage} 直接装配，Controller 与 Service 统一走这个入口，
     * 避免各模块手写分页元信息的加减除。
     */
    public static <T> PageResult<T> of(IPage<T> page) {
        if (page == null) {
            return empty(1, 10);
        }
        List<T> records = page.getRecords() == null ? new ArrayList<>() : page.getRecords();
        return new PageResult<>(
                records,
                (int) page.getTotal(),
                (int) page.getCurrent(),
                (int) page.getSize(),
                (int) page.getPages()
        );
    }

    /** 空分页（查询无结果时使用），records 为 []。 */
    public static <T> PageResult<T> empty(int pageNum, int pageSize) {
        return new PageResult<>(Collections.emptyList(), 0, pageNum, pageSize, 0);
    }
}
