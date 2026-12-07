package com.easystock.common;

/**
 * 错误码枚举 —— 前后端共用一份业务码的唯一来源。
 *
 * <p>取值直接搬运 {@code docs/site-spec.md} §5.1 与
 * {@code docs/architecture-design.md} §5.4 的错误码表。<b>新增错误码必须同步前端
 * {@code easy-stock-web/src/utils/request.ts} 的分支映射。</b>
 *
 * <p><b>决策 D46</b>：这里的 code 全部是「业务码」，只出现在响应体 {@code body.code} 里，
 * 与 HTTP 状态码无关（HTTP 恒 200）。数值沿用 HTTP 语义码只是为了让前后端一眼看懂，
 * 不要据此推断响应的 HTTP 状态。
 */
public enum ErrorCode {

    /** 成功。 */
    SUCCESS(0, "操作成功"),

    /** 参数校验失败：@Valid 不通过、必填缺失、数值越界、类型不匹配。 */
    BAD_REQUEST(400, "参数校验失败"),

    /** 未登录 / Token 过期：无 token、签名错误、超过 8 小时有效期。 */
    UNAUTHORIZED(401, "登录已过期，请重新登录"),

    /** 无权限：权限码不在当前用户 permissions[] 内。 */
    FORBIDDEN(403, "你没有该操作权限"),

    /** 资源不存在：路径参数 ID 查无记录、路由未匹配。 */
    NOT_FOUND(404, "资源不存在"),

    /** 接口不存在（404 的细分场景，见 GlobalExceptionHandler）。 */
    API_NOT_FOUND(404, "接口不存在"),

    /**
     * 业务冲突：库存不足、单据状态不允许当前操作、编码重复、存在关联数据不可删、
     * 重复处理预警、禁删自己/唯一管理员等。
     * <b>message 必须写成一句人话，前端直接 ElMessage.warning 展示</b>（§8.1）。
     */
    CONFLICT(409, "业务冲突"),

    /**
     * 系统异常：未捕获的运行时异常、SQL 异常。
     * 对外固定文案「系统繁忙，请稍后再试」，完整堆栈只进日志与 sys_operation_log.error_msg。
     */
    INTERNAL_ERROR(500, "系统繁忙，请稍后再试");

    private final int code;

    private final String message;

    ErrorCode(int code, String message) {
        this.code = code;
        this.message = message;
    }

    public int getCode() {
        return code;
    }

    public String getMessage() {
        return message;
    }

    /** 按数值反查枚举；查不到一律按系统异常兜底，避免把未知码直接透给前端。 */
    public static ErrorCode of(int code) {
        for (ErrorCode item : values()) {
            if (item.code == code) {
                return item;
            }
        }
        return INTERNAL_ERROR;
    }

    /** 抛出一个携带本错误码的业务异常。 */
    public BizException exception() {
        return new BizException(this);
    }

    /** 抛出一个携带本错误码、但自定义文案的业务异常（409 场景常用）。 */
    public BizException exception(String message) {
        return new BizException(this.code, message);
    }
}
