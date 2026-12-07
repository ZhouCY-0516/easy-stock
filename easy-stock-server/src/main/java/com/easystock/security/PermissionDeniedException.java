package com.easystock.security;

import com.easystock.common.ErrorCode;

/**
 * 授权失败异常 —— 由 {@code PermissionAspect} 在 {@code @RequirePermission} 校验不通过时抛出。
 *
 * <p>与 {@code BizException} 分开的原因（{@code docs/architecture-design.md} §8.1）：
 * 认证（401）与授权（403）是两件事，异常类型分开后，
 * {@code GlobalExceptionHandler} 能分别给日志级别与文案，答辩时也能指着两个类分别讲。
 *
 * <p><b>决策 D46</b>：本异常最终以 HTTP 200 + {@code body.code = 403} 下发。
 */
public class PermissionDeniedException extends RuntimeException {

    private static final long serialVersionUID = 1L;

    /** 固定 403。 */
    private final int code = ErrorCode.FORBIDDEN.getCode();

    public PermissionDeniedException() {
        super(ErrorCode.FORBIDDEN.getMessage());
    }

    public PermissionDeniedException(String message) {
        super(message);
    }

    public int getCode() {
        return code;
    }
}
