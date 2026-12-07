package com.easystock.common;

// ⚠ MyBatis-Plus 3.5.x 的 Page 在 extension.plugins.pagination 包下，
//   不在 core.metadata（那是 IPage / OrderItem 的家）。写错会包 COMPILATION ERROR: 找不到符号 Page。
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.baomidou.mybatisplus.core.metadata.OrderItem;
import lombok.Data;

import java.io.Serializable;
import java.util.regex.Pattern;

/**
 * 分页查询入参 {@code PageQuery} —— 所有分页接口的公共入参父类。
 *
 * <p>默认值 {@code pageNum = 1}、{@code pageSize = 10}
 * （{@code docs/architecture-design.md} §5.3：GET 走 query、POST 走 body 均可）。
 *
 * <p>约束说明：
 * <ul>
 *   <li>{@code pageSize} 上限 500，防止一次性拉全表把演示机内存打满。
 *       <b>超限是静默截断到 500（{@link Math#min}），不是返回 400</b> ——
 *       原注释写「超限返回 400」与实现不符，已按实现订正；截断对调用方更宽容，
 *       且前端永远只会传 10/20/50/100 这类值，真触发上限也不会看到报错。</li>
 *   <li>{@code pageNum} 小于 1 回落到 1（{@code getPageNumOrDefault}），同样是容错而非报错。</li>
 *   <li>排序字段 {@code orderBy} 为可选，<b>只允许字段名白名单</b>（字母/数字/下划线），
 *       校验在 {@link #toPage()} 内强制，见该方法注释。</li>
 * </ul>
 *
 * <p><b>{@code orderBy} 的现状（别被它误导）</b>：{@code docs/api/openapi.yaml} <b>没有</b>
 * 声明这个参数，前端也从未传过。而基础档案 4 个列表的 XML 里硬编码了 {@code ORDER BY p.id ASC}，
 * MyBatis-Plus 分页插件不会覆盖已存在的 ORDER BY，所以传了既不生效也不报错（哑参数）。
 * 因此：<b>新写列表接口不要指望它自动生效</b>，要么在 XML 里明确写死排序，
 * 要么在 Service 里显式使用它并在契约中声明。
 */
@Data
public class PageQuery implements Serializable {

    private static final long serialVersionUID = 1L;

    /** 默认页码。 */
    public static final int DEFAULT_PAGE_NUM = 1;

    /** 默认每页条数。 */
    public static final int DEFAULT_PAGE_SIZE = 10;

    /** 每页条数上限。 */
    public static final int MAX_PAGE_SIZE = 500;

    private Integer pageNum = DEFAULT_PAGE_NUM;

    private Integer pageSize = DEFAULT_PAGE_SIZE;

    /**
     * 可选排序字段，例如 {@code create_time}。
     *
     * <p>校验不在本字段、也不在 Service，而是由 {@link #toPage()} 里的
     * {@link #SAFE_COLUMN} 白名单强制——保证「任何拿到 PageQuery 的地方」都躲不开检查，
     * 不依赖每个 Service 自己记得校验（那种依赖迟早会漏一处）。
     */
    private String orderBy;

    /**
     * 排序字段白名单：只允许「字母或下划线开头 + 字母/数字/下划线」的纯标识符。
     *
     * <p>为什么要它：{@code OrderItem.asc/desc(orderBy)} 是<b>字符串直接拼进 ORDER BY</b>，
     * MyBatis-Plus 不做任何校验。若某个 Mapper 的 SQL 里没有硬编码 ORDER BY
     * （M2 的四个列表有，M3 起的新查询未必有），传 {@code orderBy=id,(select ...)} 就能注入。
     * 当前契约没声明该参数、前端也不传，属于「现在打不到、但留着就是坑」，
     * 因此在校验点上一次堵死，而不是等出事再补。
     */
    private static final Pattern SAFE_COLUMN = Pattern.compile("^[A-Za-z_][A-Za-z0-9_]{0,63}$");

    /** 是否升序，默认降序（业务列表惯例中「最近的单据在前」）。 */
    private Boolean asc = Boolean.FALSE;

    /** 归一化：空值回落默认，避免 null 传进 MyBatis 分页插件。 */
    public int getPageNumOrDefault() {
        return pageNum == null || pageNum < 1 ? DEFAULT_PAGE_NUM : pageNum;
    }

    public int getPageSizeOrDefault() {
        if (pageSize == null || pageSize < 1) {
            return DEFAULT_PAGE_SIZE;
        }
        return Math.min(pageSize, MAX_PAGE_SIZE);
    }

    /**
     * 转成 MyBatis-Plus 的 {@code Page} 对象，供 Mapper 方法使用。
     *
     * <p>{@code orderBy} 先过 {@link #SAFE_COLUMN} 白名单，<b>不匹配就当作没传</b>
     * （静默忽略而非抛 400：这个参数本就不在契约里，不该因为有人手工试一下就让接口失败；
     * 忽略也保证了拼进 SQL 的永远是纯标识符）。
     */
    public <T> Page<T> toPage() {
        Page<T> page = Page.of(getPageNumOrDefault(), getPageSizeOrDefault());
        if (orderBy != null && SAFE_COLUMN.matcher(orderBy).matches()) {
            OrderItem item = Boolean.TRUE.equals(asc)
                    ? OrderItem.asc(orderBy)
                    : OrderItem.desc(orderBy);
            page.addOrder(item);
        }
        return page;
    }
}
