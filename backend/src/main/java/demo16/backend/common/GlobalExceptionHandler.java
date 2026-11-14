package demo16.backend.common;

import lombok.extern.slf4j.Slf4j;
import org.springframework.http.HttpStatus;
import org.springframework.http.converter.HttpMessageNotReadableException;
import org.springframework.validation.BindException;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.bind.MissingServletRequestParameterException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestControllerAdvice;
import org.springframework.web.multipart.MaxUploadSizeExceededException;
import org.springframework.web.servlet.resource.NoResourceFoundException;

import java.util.stream.Collectors;

/**
 * 全局异常兜底。
 *
 * <p>在此之前，任何未捕获异常都会直接以 500 + 堆栈返回给前端，
 * 既泄露实现细节，也无法给用户任何可操作的提示。
 *
 * <p>本类做三件事：
 * <ol>
 *   <li>把技术异常转换为统一的 {@link Result} 结构，保持前端解析逻辑一致</li>
 *   <li>不向客户端暴露异常堆栈与内部路径，避免信息泄露</li>
 *   <li>把完整堆栈写入服务端日志，便于排查</li>
 * </ol>
 */
@Slf4j
@RestControllerAdvice
public class GlobalExceptionHandler {

    @ExceptionHandler(PracticeGenerationException.class)
    public org.springframework.http.ResponseEntity<Result<Void>> handlePracticeGeneration(PracticeGenerationException e) {
        log.warn("练习生成暂不可用：{}", e.getMessage());
        return org.springframework.http.ResponseEntity.status(HttpStatus.SERVICE_UNAVAILABLE)
                .contentType(org.springframework.http.MediaType.APPLICATION_JSON)
                .body(Result.error(503, e.getMessage()));
    }

    @ExceptionHandler(RequestConflictException.class)
    @ResponseStatus(HttpStatus.CONFLICT)
    public org.springframework.http.ResponseEntity<Result<Void>> handleConflict(RequestConflictException e) {
        return org.springframework.http.ResponseEntity.status(HttpStatus.CONFLICT)
                .contentType(org.springframework.http.MediaType.APPLICATION_JSON).body(Result.error(409, e.getMessage()));
    }

    @ExceptionHandler(UnauthorizedException.class)
    @ResponseStatus(HttpStatus.UNAUTHORIZED)
    public Result<Void> handleUnauthorized(UnauthorizedException e) {
        return Result.unauthorized(e.getMessage());
    }

    @ExceptionHandler(ForbiddenException.class)
    @ResponseStatus(HttpStatus.FORBIDDEN)
    public Result<Void> handleForbidden(ForbiddenException e) {
        return Result.forbidden(e.getMessage());
    }

    @ExceptionHandler(ResourceNotFoundException.class)
    @ResponseStatus(HttpStatus.NOT_FOUND)
    public Result<Void> handleNotFound(ResourceNotFoundException e) {
        return Result.notFound(e.getMessage());
    }

    /** 静态音频等文件缺失时返回 404，不能被兜底处理误报为服务故障。 */
    @ExceptionHandler(NoResourceFoundException.class)
    public org.springframework.http.ResponseEntity<Result<Void>> handleMissingResource(NoResourceFoundException e) {
        return org.springframework.http.ResponseEntity.status(HttpStatus.NOT_FOUND)
                .contentType(org.springframework.http.MediaType.APPLICATION_JSON)
                .body(Result.notFound("资源不存在或已移除"));
    }

    @ExceptionHandler(TooManyRequestsException.class)
    @ResponseStatus(HttpStatus.TOO_MANY_REQUESTS)
    public Result<Void> handleTooManyRequests(TooManyRequestsException e) {
        return Result.error(429, e.getMessage());
    }

    /** 参数校验失败（@Validated @RequestBody） */
    @ExceptionHandler(MethodArgumentNotValidException.class)
    @ResponseStatus(HttpStatus.OK)
    public Result<Void> handleValidation(MethodArgumentNotValidException e) {
        String detail = e.getBindingResult().getFieldErrors().stream()
                .map(f -> f.getField() + ": " + f.getDefaultMessage())
                .collect(Collectors.joining("; "));
        log.warn("参数校验失败：{}", detail);
        return Result.error("参数不合法：" + detail);
    }

    /** 表单绑定失败 */
    @ExceptionHandler(BindException.class)
    @ResponseStatus(HttpStatus.OK)
    public Result<Void> handleBind(BindException e) {
        String detail = e.getFieldErrors().stream()
                .map(f -> f.getField() + ": " + f.getDefaultMessage())
                .collect(Collectors.joining("; "));
        log.warn("参数绑定失败：{}", detail);
        return Result.error("参数不合法：" + detail);
    }

    /** 缺少必填请求参数 */
    @ExceptionHandler(MissingServletRequestParameterException.class)
    @ResponseStatus(HttpStatus.OK)
    public Result<Void> handleMissingParam(MissingServletRequestParameterException e) {
        log.warn("缺少请求参数：{}", e.getParameterName());
        return Result.error("缺少必要参数：" + e.getParameterName());
    }

    /** 请求体不是合法 JSON */
    @ExceptionHandler(HttpMessageNotReadableException.class)
    @ResponseStatus(HttpStatus.OK)
    public Result<Void> handleUnreadable(HttpMessageNotReadableException e) {
        log.warn("请求体解析失败：{}", e.getMessage());
        return Result.error("请求体格式不正确");
    }

    /** 上传文件超过大小限制 */
    @ExceptionHandler(MaxUploadSizeExceededException.class)
    @ResponseStatus(HttpStatus.OK)
    public Result<Void> handleUploadTooLarge(MaxUploadSizeExceededException e) {
        log.warn("上传文件超过大小限制：{}", e.getMessage());
        return Result.error("文件过大，请压缩后重试");
    }

    /** 业务异常：保留业务方给出的提示信息 */
    @ExceptionHandler(IllegalArgumentException.class)
    @ResponseStatus(HttpStatus.OK)
    public org.springframework.http.ResponseEntity<Result<Void>> handleIllegalArgument(IllegalArgumentException e) {
        log.warn("非法参数：{}", e.getMessage());
        return org.springframework.http.ResponseEntity.ok().contentType(org.springframework.http.MediaType.APPLICATION_JSON)
                .body(Result.error(e.getMessage() == null ? "请求参数不合法" : e.getMessage()));
    }

    /**
     * 兜底：其余所有未捕获异常。
     *
     * <p>返回 HTTP 500 让客户端能区分"服务故障"与"业务失败"；
     * 同时**不把 {@code e.getMessage()} 直接返回给客户端** ——
     * 数据库/第三方 SDK 的异常信息可能包含表名、SQL、内部地址等敏感内容。
     */
    @ExceptionHandler(Exception.class)
    @ResponseStatus(HttpStatus.INTERNAL_SERVER_ERROR)
    public Result<Void> handleAll(Exception e) {
        log.error("未捕获异常：{}", e.getMessage(), e);
        return Result.serverError("服务暂时不可用，请稍后重试");
    }
}
