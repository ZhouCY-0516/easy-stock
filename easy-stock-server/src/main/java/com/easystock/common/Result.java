package com.easystock.common;

import lombok.Data;

import java.io.Serializable;

/**
 * 统一响应包装 {@code Result<T>} —— 全站 69 个接口（含登录）的唯一出口结构。
 *
 * <p>字段契约严格对齐 {@code docs/api/openapi.yaml} 的 {@code components.schemas.Result}：
 * {@code code} / {@code message} / {@code data} 三者<b>必填</b>，
 * 无数据时 {@code data} 固定下发 {@code null}（不允许省略该字段）。
 *
 * <p><b>决策 D46（错误码传输）</b>：HTTP 状态码恒为 200，业务成功与否一律由 {@code body.code} 表达。
 * 因此本类<b>不携带</b>任何 HTTP 状态语义，{@code GlobalExceptionHandler} 也一律以
 * {@code ResponseEntity.status(HttpStatus.OK)} 回写，绝不产生真实 4xx / 5xx。
 *
 * <p><b>决策 D45（成本裁剪）</b>：本类不配置 {@code @JsonInclude(NON_NULL)}，
 * 因此 {@code data} 为 null 时仍会序列化成 {@code "data": null}；
 * 后续 VO 里的成本/金额字段无权限时返回 {@code null}，也<b>必须原样下发 null</b>，
 * 禁止在序列化层兜底成 {@code 0} 或 {@code ""}。
 *
 * <p><b>决策 D47（ID 序列化）</b>：{@code data} 中的 {@code Long} 型 ID 由
 * {@code config/JacksonConfig} 全局转 String 下发；金额与数量是 {@code BigDecimal}，保持数字。
 */
@Data
public class Result<T> implements Serializable {

    private static final long serialVersionUID = 1L;

    /** 成功码。非 0 一律为错误码，见 {@link ErrorCode}。 */
    public static final int CODE_SUCCESS = 0;

    /** 成功提示文案，与 openapi.yaml 的 example 一致。 */
    public static final String MESSAGE_SUCCESS = "操作成功";

    /** 业务状态码：0 成功；400 参数校验失败 / 401 未登录 / 403 无权限 / 404 不存在 / 409 业务冲突 / 500 系统异常。 */
    private int code;

    /** 提示信息。409 时必须是一句可直接展示给用户的人话（见 architecture-design §8.1）。 */
    private String message;

    /** 业务数据：对象 / 数组 / 分页对象 / null。 */
    private T data;

    public Result() {
    }

    public Result(int code, String message, T data) {
        this.code = code;
        this.message = message;
        this.data = data;
    }

    // ---------------- 成功 ----------------

    public static <T> Result<T> ok() {
        return new Result<>(CODE_SUCCESS, MESSAGE_SUCCESS, null);
    }

    public static <T> Result<T> ok(T data) {
        return new Result<>(CODE_SUCCESS, MESSAGE_SUCCESS, data);
    }

    public static <T> Result<T> ok(String message, T data) {
        return new Result<>(CODE_SUCCESS, message, data);
    }

    // ---------------- 失败 ----------------

    public static <T> Result<T> fail(ErrorCode errorCode) {
        return new Result<>(errorCode.getCode(), errorCode.getMessage(), null);
    }

    public static <T> Result<T> fail(ErrorCode errorCode, String message) {
        return new Result<>(errorCode.getCode(), message, null);
    }

    public static <T> Result<T> fail(int code, String message) {
        return new Result<>(code, message, null);
    }

    /** 便捷方法：判断当前结果是否为成功。 */
    public boolean isSuccess() {
        return this.code == CODE_SUCCESS;
    }
}
