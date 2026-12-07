package com.easystock.common;

import com.easystock.security.PermissionDeniedException;
import io.jsonwebtoken.JwtException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.ConstraintViolation;
import jakarta.validation.ConstraintViolationException;
import lombok.extern.slf4j.Slf4j;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.http.converter.HttpMessageNotReadableException;
import org.springframework.validation.BindException;
import org.springframework.validation.FieldError;
import org.springframework.web.HttpRequestMethodNotSupportedException;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.bind.MissingServletRequestParameterException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;
import org.springframework.web.method.annotation.MethodArgumentTypeMismatchException;
import org.springframework.web.servlet.NoHandlerFoundException;
import org.springframework.web.servlet.resource.NoResourceFoundException;

import java.util.List;

/**
 * 全局异常处理器 —— {@code docs/architecture-design.md} §8.2 的落地实现。
 *
 * <p><b>决策 D46（错误码传输，本项目冻结口径）</b>：
 * <b>HTTP 状态码恒为 200</b>，业务码一律放响应体 {@code body.code}。
 * 因此本类每一个 {@code @ExceptionHandler} 都显式返回
 * {@code ResponseEntity.status(HttpStatus.OK)}，<b>绝不让异常冒泡到 Servlet 容器产生真实 4xx / 5xx</b>；
 * 前后端只按 {@code body.code} 分支。
 *
 * <p>捕获顺序按「从具体到宽泛」排列：
 * <ol>
 *   <li>{@code BizException} → 自带 code（通常 409），warn 级别留痕</li>
 *   <li>{@code PermissionDeniedException} → 403</li>
 *   <li>{@code JwtException / ExpiredJwtException} → 401</li>
 *   <li>{@code MethodArgumentNotValidException / BindException / ConstraintViolationException} → 400，取首个字段错误</li>
 *   <li>{@code HttpRequestMethodNotSupportedException} → 400；{@code NoHandlerFoundException / NoResourceFoundException} → 404</li>
 *   <li>{@code DataIntegrityViolationException} → 500（日志里记真实约束名，很可能是唯一索引冲突）</li>
 *   <li>{@code Exception} 兜底 → 500，message 固定「系统繁忙，请稍后再试」，堆栈只进日志</li>
 * </ol>
 *
 * <p>系统异常对外隐藏细节（§8.1 原则 2）：完整堆栈只写日志与
 * {@code sys_operation_log.error_msg}，绝不回传前端。
 */
@Slf4j
@RestControllerAdvice
public class GlobalExceptionHandler {

    // ==================== 1. 业务异常 ====================

    /**
     * 业务异常：取自带的 code 与 message 原样下发。
     * 业务冲突不算系统故障，用 warn 留痕即可。
     */
    @ExceptionHandler(BizException.class)
    public ResponseEntity<Result<Void>> handleBizException(BizException e, HttpServletRequest request) {
        log.warn("[业务异常] {} {} -> code={}, message={}",
                request.getMethod(), request.getRequestURI(), e.getCode(), e.getMessage());
        return ResponseEntity.status(HttpStatus.OK)
                .body(Result.fail(e.getCode(), e.getMessage()));
    }

    // ==================== 2. 授权异常 ====================

    /** 无权限：@RequirePermission 校验不通过，403。 */
    @ExceptionHandler(PermissionDeniedException.class)
    public ResponseEntity<Result<Void>> handlePermissionDenied(PermissionDeniedException e, HttpServletRequest request) {
        log.warn("[无权限] {} {} -> {}", request.getMethod(), request.getRequestURI(), e.getMessage());
        return ResponseEntity.status(HttpStatus.OK)
                .body(Result.fail(ErrorCode.FORBIDDEN));
    }

    // ==================== 3. 认证异常 ====================

    /**
     * JWT 相关异常一律 401。
     * io.jsonwebtoken 的 ExpiredJwtException / MalformedJwtException / SignatureException
     * 均继承自 JwtException，此处统一收口，前端收到 401 后清 token 跳登录。
     */
    @ExceptionHandler(JwtException.class)
    public ResponseEntity<Result<Void>> handleJwtException(JwtException e, HttpServletRequest request) {
        log.info("[Token 无效] {} {} -> {}", request.getMethod(), request.getRequestURI(), e.getMessage());
        return ResponseEntity.status(HttpStatus.OK)
                .body(Result.fail(ErrorCode.UNAUTHORIZED));
    }

    /**
     * 说明：jjwt 对「空串 / 乱码 token」抛的是 {@code IllegalArgumentException}，
     * <b>但这里故意不全局捕获它</b> —— {@code NumberFormatException} 等大量业务侧的
     * 非法入参异常也继承自它，若在此统一映射成 401，会把「参数格式错误」误报成「未登录」。
     * 该场景已由 {@code JwtInterceptor} 就地转成 {@code BizException(401)}，无需在此兜。
     */

    // ==================== 4. 参数校验异常（400） ====================

    /** @RequestBody + @Valid 校验失败。取 BindingResult 中首个字段错误描述。 */
    @ExceptionHandler(MethodArgumentNotValidException.class)
    public ResponseEntity<Result<Void>> handleNotValid(MethodArgumentNotValidException e, HttpServletRequest request) {
        String message = firstFieldError(e.getBindingResult().getFieldErrors());
        log.info("[参数校验失败] {} {} -> {}", request.getMethod(), request.getRequestURI(), message);
        return ResponseEntity.status(HttpStatus.OK)
                .body(Result.fail(ErrorCode.BAD_REQUEST.getCode(), message));
    }

    /** 表单绑定 / @Validated 对象校验失败。 */
    @ExceptionHandler(BindException.class)
    public ResponseEntity<Result<Void>> handleBind(BindException e, HttpServletRequest request) {
        String message = firstFieldError(e.getBindingResult().getFieldErrors());
        log.info("[参数绑定失败] {} {} -> {}", request.getMethod(), request.getRequestURI(), message);
        return ResponseEntity.status(HttpStatus.OK)
                .body(Result.fail(ErrorCode.BAD_REQUEST.getCode(), message));
    }

    /** @Validated 修饰的方法参数（非 @RequestBody）校验失败。 */
    @ExceptionHandler(ConstraintViolationException.class)
    public ResponseEntity<Result<Void>> handleConstraintViolation(ConstraintViolationException e, HttpServletRequest request) {
        String message = e.getConstraintViolations().stream()
                .findFirst()
                .map(ConstraintViolation::getMessage)
                .orElse(ErrorCode.BAD_REQUEST.getMessage());
        log.info("[约束违反] {} {} -> {}", request.getMethod(), request.getRequestURI(), message);
        return ResponseEntity.status(HttpStatus.OK)
                .body(Result.fail(ErrorCode.BAD_REQUEST.getCode(), message));
    }

    /** 缺少必填的 query 参数。 */
    @ExceptionHandler(MissingServletRequestParameterException.class)
    public ResponseEntity<Result<Void>> handleMissingParam(MissingServletRequestParameterException e, HttpServletRequest request) {
        String message = "缺少必填参数：" + e.getParameterName();
        log.info("[缺少参数] {} {} -> {}", request.getMethod(), request.getRequestURI(), message);
        return ResponseEntity.status(HttpStatus.OK)
                .body(Result.fail(ErrorCode.BAD_REQUEST.getCode(), message));
    }

    /** 路径/参数类型不匹配，例如 /api/products/abc。 */
    @ExceptionHandler(MethodArgumentTypeMismatchException.class)
    public ResponseEntity<Result<Void>> handleTypeMismatch(MethodArgumentTypeMismatchException e, HttpServletRequest request) {
        String message = "参数类型不正确：" + e.getName();
        log.info("[类型不匹配] {} {} -> {}", request.getMethod(), request.getRequestURI(), message);
        return ResponseEntity.status(HttpStatus.OK)
                .body(Result.fail(ErrorCode.BAD_REQUEST.getCode(), message));
    }

    /** Body 不是合法 JSON / 无法反序列化。 */
    @ExceptionHandler(HttpMessageNotReadableException.class)
    public ResponseEntity<Result<Void>> handleNotReadable(HttpMessageNotReadableException e, HttpServletRequest request) {
        String message = "请求体格式不正确，无法解析";
        log.info("[请求体不可读] {} {} -> {}", request.getMethod(), request.getRequestURI(), e.getMessage());
        return ResponseEntity.status(HttpStatus.OK)
                .body(Result.fail(ErrorCode.BAD_REQUEST.getCode(), message));
    }

    // ==================== 5. 请求方式与路径（400 / 404） ====================

    /** 请求方式不支持，例如用 DELETE 打只读接口。 */
    @ExceptionHandler(HttpRequestMethodNotSupportedException.class)
    public ResponseEntity<Result<Void>> handleMethodNotSupported(HttpRequestMethodNotSupportedException e, HttpServletRequest request) {
        log.info("[请求方式不支持] {} {} -> {}", request.getMethod(), request.getRequestURI(), e.getMessage());
        return ResponseEntity.status(HttpStatus.OK)
                .body(Result.fail(ErrorCode.BAD_REQUEST.getCode(), "请求方式不支持"));
    }

    /**
     * 路径未匹配到任何 Handler。
     * 需要 {@code spring.mvc.throw-exception-if-no-handler-found=true} 且
     * {@code spring.web.resources.add-mappings=false} 才会抛出；本项目为保留 Knife4j 静态资源，
     * {@code add-mappings} 保持默认 true，因此实际命中的是下面的 {@code NoResourceFoundException}。
     * 两个都保留，避免改配置后 404 变成容器默认错误页。
     */
    @ExceptionHandler(NoHandlerFoundException.class)
    public ResponseEntity<Result<Void>> handleNoHandlerFound(NoHandlerFoundException e, HttpServletRequest request) {
        log.info("[接口不存在] {} {}", request.getMethod(), request.getRequestURI());
        return ResponseEntity.status(HttpStatus.OK)
                .body(Result.fail(ErrorCode.API_NOT_FOUND));
    }

    /**
     * Spring 6.1+ 在静态资源未命中时抛出（本项目 /api/** 之外的未知路径走这里）。
     * 兜成 404 的 JSON 包，避免出现 HTML 错误页破坏 D46。
     */
    @ExceptionHandler(NoResourceFoundException.class)
    public ResponseEntity<Result<Void>> handleNoResourceFound(NoResourceFoundException e, HttpServletRequest request) {
        log.info("[资源不存在] {} {}", request.getMethod(), request.getRequestURI());
        return ResponseEntity.status(HttpStatus.OK)
                .body(Result.fail(ErrorCode.API_NOT_FOUND));
    }

    // ==================== 6. 数据层异常（500） ====================

    /**
     * 数据完整性违反（很可能是唯一索引冲突，如编码重复）。
     * 对外隐藏约束名，日志里保留真实原因便于排查。
     */
    @ExceptionHandler(DataIntegrityViolationException.class)
    public ResponseEntity<Result<Void>> handleDataIntegrity(DataIntegrityViolationException e, HttpServletRequest request) {
        log.error("[数据完整性违反] {} {}", request.getMethod(), request.getRequestURI(), e);
        return ResponseEntity.status(HttpStatus.OK)
                .body(Result.fail(ErrorCode.INTERNAL_ERROR));
    }

    // ==================== 7. 兜底（500） ====================

    /** 兜底：一律 500 + 固定文案，堆栈只进日志。 */
    @ExceptionHandler(Exception.class)
    public ResponseEntity<Result<Void>> handleException(Exception e, HttpServletRequest request) {
        log.error("[系统异常] {} {}", request.getMethod(), request.getRequestURI(), e);
        return ResponseEntity.status(HttpStatus.OK)
                .body(Result.fail(ErrorCode.INTERNAL_ERROR));
    }

    // ==================== 私有工具 ====================

    /** 取首个字段错误，拼成「字段名 + 错误描述」的人话。 */
    private String firstFieldError(List<FieldError> fieldErrors) {
        if (fieldErrors == null || fieldErrors.isEmpty()) {
            return ErrorCode.BAD_REQUEST.getMessage();
        }
        FieldError first = fieldErrors.get(0);
        return first.getField() + " " + first.getDefaultMessage();
    }
}
