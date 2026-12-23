package com.xuan.handle;

import cn.dev33.satoken.exception.DisableServiceException;
import cn.dev33.satoken.exception.NotLoginException;
import cn.dev33.satoken.exception.NotPermissionException;
import cn.dev33.satoken.exception.NotRoleException;
import com.xuan.exception.BaseException;
import com.xuan.exception.RateLimitException;
import com.xuan.result.Result;
import jakarta.validation.ConstraintViolationException;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.HttpStatusCode;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.http.converter.HttpMessageNotReadableException;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.bind.MissingServletRequestParameterException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;
import org.springframework.web.context.request.WebRequest;
import org.springframework.web.method.annotation.HandlerMethodValidationException;
import org.springframework.web.method.annotation.MethodArgumentTypeMismatchException;
import org.springframework.web.multipart.MaxUploadSizeExceededException;
import org.springframework.web.servlet.mvc.method.annotation.ResponseEntityExceptionHandler;

import java.sql.SQLIntegrityConstraintViolationException;
import java.util.List;

/** 统一 MVC 异常响应，保留框架确定的状态码和 Allow 等协议头。 */
@RestControllerAdvice
public class GlobalExceptionHandler extends ResponseEntityExceptionHandler {
    private static final String SERVER_ERROR = "服务器内部错误，请稍后再试";

    /** 沿用 HTTP 200 的业务错误约定，客户端通过 BUSINESS_ERROR 判断失败。 */
    @ExceptionHandler(BaseException.class)
    public ResponseEntity<Object> business(BaseException ex) {
        return json(HttpStatus.OK, HttpHeaders.EMPTY, Result.error("BUSINESS_ERROR", ex.getMessage()));
    }

    /** 仅在令牌不足时提示重试秒数，限流服务故障单独返回 503。 */
    @ExceptionHandler(RateLimitException.class)
    public ResponseEntity<Object> rateLimited(RateLimitException ex) {
        if (ex.getRetryAfterSeconds() == null) {
            return error(HttpStatus.SERVICE_UNAVAILABLE, ex.getMessage());
        }
        HttpHeaders headers = new HttpHeaders();
        headers.set(HttpHeaders.RETRY_AFTER, ex.getRetryAfterSeconds().toString());
        HttpStatus status = HttpStatus.TOO_MANY_REQUESTS;
        return json(status, headers, Result.error(status.name(), ex.getMessage()));
    }

    /** 将缺失、过期和无效的令牌统一处理，避免在响应中暴露令牌内容。 */
    @ExceptionHandler(NotLoginException.class)
    public ResponseEntity<Object> unauthorized() {
        return error(HttpStatus.UNAUTHORIZED, "请先登录或重新登录");
    }

    /** 角色、权限不足或服务被禁用时统一返回 HTTP 403。 */
    @ExceptionHandler({NotPermissionException.class, NotRoleException.class, DisableServiceException.class})
    public ResponseEntity<Object> forbidden() {
        return error(HttpStatus.FORBIDDEN, "无权执行该操作");
    }

    /** 参数异常可能包含内部实现信息，只返回通用提示。 */
    @ExceptionHandler(IllegalArgumentException.class)
    public ResponseEntity<Object> invalidArgument() {
        return error(HttpStatus.BAD_REQUEST, "请求参数不合法");
    }

    /** 将 Bean Validation 的属性路径和约束提示写入 errors 列表。 */
    @ExceptionHandler(ConstraintViolationException.class)
    public ResponseEntity<Object> constraintViolation(ConstraintViolationException ex) {
        return validation(ex.getConstraintViolations().stream()
                .map(v -> new Result.FieldError(v.getPropertyPath().toString(), v.getMessage())).toList());
    }

    /** 分别处理请求体和方法参数校验。返回值校验失败属于服务端错误。 */
    @Override
    protected ResponseEntity<Object> handleExceptionInternal(Exception ex, Object body, HttpHeaders headers,
                                                              HttpStatusCode status, WebRequest request) {
        if (ex instanceof MethodArgumentNotValidException invalid) {
            return validation(invalid.getBindingResult().getFieldErrors().stream()
                    .map(e -> new Result.FieldError(e.getField(), e.getDefaultMessage())).toList());
        }
        if (ex instanceof HandlerMethodValidationException invalid && !invalid.isForReturnValue()) {
            return validation(invalid.getParameterValidationResults().stream()
                    .flatMap(p -> p.getResolvableErrors().stream().map(e ->
                            new Result.FieldError(p.getMethodParameter().getParameterName(), e.getDefaultMessage())))
                    .toList());
        }
        if (ex instanceof MaxUploadSizeExceededException) {
            return error(HttpStatus.BAD_REQUEST, "上传文件大小超过限制");
        }
        if (status.is5xxServerError()) {
            logger.error("MVC 请求处理失败", ex);
        }
        String message = switch (ex) {
            case HttpMessageNotReadableException ignored -> "请求体格式错误";
            case MissingServletRequestParameterException missing -> "缺少必要参数：" + missing.getParameterName();
            case MethodArgumentTypeMismatchException mismatch -> "参数类型错误：" + mismatch.getName();
            default -> switch (status.value()) {
                case 400 -> "请求参数不合法";
                case 401 -> "请先登录或重新登录";
                case 403 -> "无权执行该操作";
                case 404 -> "请求地址不存在";
                case 405 -> "不支持的请求方法";
                case 406 -> "客户端不接受应答类型";
                case 415 -> "不支持的请求内容类型";
                default -> status.is5xxServerError() ? SERVER_ERROR : "请求处理失败";
            };
        };
        if (ex instanceof HttpMessageNotReadableException) {
            return json(status, headers, Result.error("VALIDATION_ERROR", message));
        }
        HttpStatus code = HttpStatus.resolve(status.value());
        return json(status, headers, Result.error(code == null ? "HTTP_" + status.value() : code.name(), message));
    }

    /** 兼容被持久层包装的约束异常，其余异常记录完整堆栈并返回通用提示。 */
    @ExceptionHandler(Exception.class)
    public ResponseEntity<Object> unexpected(Exception ex) {
        // JDBC 约束异常可能由 MyBatis 或 Spring 再次包装，不将 SQL 或冲突值返回客户端。
        boolean constraint = false;
        Throwable cause = ex;
        for (int depth = 0; cause != null && depth < 10; depth++, cause = cause.getCause()) {
            if (cause instanceof DuplicateKeyException duplicate) {
                String detail = String.valueOf(duplicate.getMostSpecificCause().getMessage()).toLowerCase(java.util.Locale.ROOT);
                String field = null;
                if (detail.contains("uk_category_name")) {
                    field = "categoryName";
                } else if (detail.contains("uk_tag_name")) {
                    field = "tagName";
                } else if (detail.contains("uk_category_slug") || detail.contains("uk_tag_slug")) {
                    field = "slug";
                }
                if (field != null) {
                    String message = "slug".equals(field) ? "URL 别名已被使用" : "名称已被使用";
                    return json(HttpStatus.CONFLICT, HttpHeaders.EMPTY, new Result<Void>("UNIQUE_CONFLICT",
                            message, null, List.of(new Result.FieldError(field, message))));
                }
                return error(HttpStatus.BAD_REQUEST, "数据已存在");
            }
            if (cause instanceof SQLIntegrityConstraintViolationException sql) {
                return error(HttpStatus.BAD_REQUEST, switch (sql.getErrorCode()) {
                    case 1062 -> "数据已存在";
                    case 1451, 1452 -> "操作失败，请检查关联数据";
                    case 1048 -> "必填字段不能为空";
                    default -> "数据校验失败，请检查提交的内容";
                });
            }
            constraint |= cause instanceof DataIntegrityViolationException;
        }
        if (constraint) {
            return error(HttpStatus.BAD_REQUEST, "数据校验失败，请检查提交的内容");
        }
        logger.error("未处理的服务器异常", ex);
        return error(HttpStatus.INTERNAL_SERVER_ERROR, SERVER_ERROR);
    }

    private ResponseEntity<Object> validation(List<Result.FieldError> errors) {
        return json(HttpStatus.BAD_REQUEST, HttpHeaders.EMPTY,
                new Result<Void>("VALIDATION_ERROR", "请求参数校验失败", null, errors));
    }

    private ResponseEntity<Object> error(HttpStatus status, String message) {
        return json(status, HttpHeaders.EMPTY, Result.error(status.name(), message));
    }

    /** 显式指定 JSON，避免客户端只接受 HTML 时，写出错误响应再次触发内容协商异常。 */
    private ResponseEntity<Object> json(HttpStatusCode status, HttpHeaders headers, Result<Void> result) {
        return ResponseEntity.status(status).headers(headers).contentType(MediaType.APPLICATION_JSON).body(result);
    }
}
