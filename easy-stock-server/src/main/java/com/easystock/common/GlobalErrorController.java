package com.easystock.common;

import jakarta.servlet.RequestDispatcher;
import jakarta.servlet.http.HttpServletRequest;
import lombok.extern.slf4j.Slf4j;
import org.springframework.boot.web.servlet.error.ErrorController;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * 容器级错误的最终兜底 —— <b>决策 D46</b> 的最后一道防线。
 *
 * <p>为什么需要它：{@code GlobalExceptionHandler} 只能处理「已进入 HandlerMethod」的异常。
 * 还有三类错误不会走到它：① 路径未匹配任何 Controller（静态资源处理器接管后抛
 * {@code NoResourceFoundException}）；② 过滤器链阶段就失败；③ 容器直接转发到 {@code /error}。
 * 这些情况默认会返回 HTML 错误页 + 真实 HTTP 状态码（404 / 500），<b>破坏「HTTP 恒 200」的契约</b>。
 *
 * <p>本类接管 {@code /error}，把一切容器级错误改写成
 * {@code HTTP 200 + {code, message, data}}，与业务异常的下发形态完全一致。
 * 提供本 bean 后 Spring Boot 自带的 {@code BasicErrorController} 会自动退让（ConditionalOnMissingBean）。
 *
 * <p><b>注意：本类不暴露任何 {@code /api/**} 业务接口，不计入 69 个接口契约。</b>
 */
@Slf4j
@RestController
public class GlobalErrorController implements ErrorController {

    /** 转发到 /error 时容器写入的状态码属性名（Jakarta EE）。 */
    private static final String STATUS_CODE_ATTR = RequestDispatcher.ERROR_STATUS_CODE;

    /**
     * 统一出口：404 → code 404「接口不存在」；其余一律 500「系统繁忙，请稍后再试」。
     * HTTP 状态恒为 200（D46）。
     */
    @RequestMapping("${server.error.path:${error.path:/error}}")
    public ResponseEntity<Result<Void>> error(HttpServletRequest request) {
        Object status = request.getAttribute(STATUS_CODE_ATTR);
        int statusCode = status instanceof Integer value ? value : HttpStatus.INTERNAL_SERVER_ERROR.value();

        ErrorCode errorCode = statusCode == HttpStatus.NOT_FOUND.value()
                ? ErrorCode.API_NOT_FOUND
                : ErrorCode.INTERNAL_ERROR;

        log.warn("[容器级错误] {} -> HTTP {}，按 D46 以 200 + body.code={} 下发",
                request.getRequestURI(), statusCode, errorCode.getCode());

        return ResponseEntity.status(HttpStatus.OK).body(Result.fail(errorCode));
    }
}
