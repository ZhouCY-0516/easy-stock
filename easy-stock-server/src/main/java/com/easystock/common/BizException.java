package com.easystock.common;

/**
 * 业务异常 —— Service 层主动抛出的唯一异常类型。
 *
 * <p>与系统异常的区别：它<b>属于正常业务流程的一部分</b>
 * （{@code docs/architecture-design.md} §8.1），主码 409，也承载 404 / 403 / 400 等业务可预期分支。
 *
 * <p>使用约定：
 * <ul>
 *   <li>必须带一句<b>人话 message</b>：409 的 message 会被前端直接 {@code ElMessage.warning} 展示，
 *       例如「单据当前状态为「已完成」，不允许编辑」「商品【可口可乐】库存不足，当前可用 13，本次需出库 85」。</li>
 *   <li>禁止吞异常：Service 里要么处理并抛出业务异常，要么不捕获（§8.1 设计原则 3）。</li>
 * </ul>
 *
 * <p><b>决策 D46</b>：本异常被 {@code GlobalExceptionHandler} 捕获后，
 * 仍以 HTTP 200 + {@code body.code} 下发，不会变成真实 4xx / 5xx。
 */
public class BizException extends RuntimeException {

    private static final long serialVersionUID = 1L;

    /** 业务码，见 {@link ErrorCode}。 */
    private final int code;

    public BizException(ErrorCode errorCode) {
        super(errorCode.getMessage());
        this.code = errorCode.getCode();
    }

    public BizException(ErrorCode errorCode, String message) {
        super(message);
        this.code = errorCode.getCode();
    }

    public BizException(int code, String message) {
        super(message);
        this.code = code;
    }

    public BizException(int code, String message, Throwable cause) {
        super(message, cause);
        this.code = code;
    }

    public int getCode() {
        return code;
    }

    // ---------------- 常用快捷构造，避免各模块硬编码数字 ----------------

    public static BizException badRequest(String message) {
        return new BizException(ErrorCode.BAD_REQUEST.getCode(), message);
    }

    public static BizException unauthorized(String message) {
        return new BizException(ErrorCode.UNAUTHORIZED.getCode(), message);
    }

    public static BizException forbidden(String message) {
        return new BizException(ErrorCode.FORBIDDEN.getCode(), message);
    }

    public static BizException notFound(String message) {
        return new BizException(ErrorCode.NOT_FOUND.getCode(), message);
    }

    /** 409 业务冲突 —— 最高频，message 必须是可直接展示给用户的人话。 */
    public static BizException conflict(String message) {
        return new BizException(ErrorCode.CONFLICT.getCode(), message);
    }
}
