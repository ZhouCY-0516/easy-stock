package com.easystock.common;

import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashSet;
import java.util.List;

/**
 * 入参解析小工具 —— 把「字符串形态的 ID / 多值枚举」安全地转成强类型。
 *
 * <p><b>为什么不用 {@code Long.parseLong} 直接转</b>：
 * <ul>
 *   <li><b>D47</b>：前端 TS 侧所有 ID 都是 {@code string}，后端必须按字符串接收再转 Long，
 *       否则超 2^53 的雪花 ID 在 Jackson 反序列化成 Number 时就已经被截断了。</li>
 *   <li>非法输入（{@code "abc"}、{@code "1; DROP TABLE"}）必须转成 <b>400</b> 的人话提示，
 *       不能让 {@code NumberFormatException} 冒到全局处理器变成 500。</li>
 * </ul>
 *
 * <p>本类只做「解析 + 抛 400」，<b>不做任何静默纠正</b>：
 * 空串不会回落成 0，越界值不会被夹取，一律明确报错（README §七 的静默修正禁令）。
 */
public final class ParamUtil {

    private ParamUtil() {
    }

    /**
     * 解析单个 ID。空 / 非法一律 400。
     *
     * @param value     原始字符串（来自 path / query / body）
     * @param fieldName 字段名，用于拼人话提示
     */
    public static Long parseId(String value, String fieldName) {
        if (value == null || value.isBlank()) {
            throw BizException.badRequest(fieldName + "不能为空");
        }
        String trimmed = value.trim();
        try {
            long id = Long.parseLong(trimmed);
            if (id <= 0) {
                throw BizException.badRequest(fieldName + "不合法");
            }
            return id;
        } catch (NumberFormatException e) {
            throw BizException.badRequest(fieldName + "不合法");
        }
    }

    /**
     * 解析「允许为 0」的 ID —— 专供 {@code parentId} 这类「0 表示顶级」的字段。
     *
     * <p>{@link #parseId} 会把 0 判成不合法（业务主键从 1 开始），
     * 但分类/菜单的 {@code parentId = 0} 是契约明写的合法值（「顶级传 0」），
     * 必须单独开一个入口，不能靠放宽 parseId 的判据 —— 那会让真正的 {code id=0} 也混进来。
     */
    public static Long parseIdAllowZero(String value, String fieldName) {
        if (value == null || value.isBlank()) {
            throw BizException.badRequest(fieldName + "不能为空");
        }
        String trimmed = value.trim();
        try {
            long id = Long.parseLong(trimmed);
            if (id < 0) {
                throw BizException.badRequest(fieldName + "不合法");
            }
            return id;
        } catch (NumberFormatException e) {
            throw BizException.badRequest(fieldName + "不合法");
        }
    }

    /**
     * 解析逗号分隔的多值枚举，如 {@code status=1,0}（§5.1 / D18③）。
     *
     * @return 去重后的整数列表（保持原顺序）；入参为空返回 {@code null}，
     *         调用方据此判断「不加该过滤条件」。
     */
    public static List<Integer> parseCsvInts(String value, String fieldName, int min, int max) {
        if (value == null || value.isBlank()) {
            return null;
        }
        LinkedHashSet<Integer> result = new LinkedHashSet<>();
        for (String part : value.split(",")) {
            String trimmed = part.trim();
            if (trimmed.isEmpty()) {
                continue;
            }
            int parsed;
            try {
                parsed = Integer.parseInt(trimmed);
            } catch (NumberFormatException e) {
                throw BizException.badRequest(fieldName + "不合法");
            }
            if (parsed < min || parsed > max) {
                throw BizException.badRequest(fieldName + "不合法");
            }
            result.add(parsed);
        }
        return result.isEmpty() ? null : new ArrayList<>(result);
    }

    /** 不可变空列表，供「无过滤条件」场景使用。 */
    public static List<Integer> emptyInts() {
        return Collections.emptyList();
    }
}
