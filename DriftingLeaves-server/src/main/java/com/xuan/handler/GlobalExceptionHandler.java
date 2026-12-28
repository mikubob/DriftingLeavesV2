package com.xuan.handler;

import cn.dev33.satoken.exception.DisableServiceException;
import cn.dev33.satoken.exception.NotLoginException;
import cn.dev33.satoken.exception.NotPermissionException;
import cn.dev33.satoken.exception.NotRoleException;
import com.xuan.exception.AuthException;
import com.xuan.exception.BaseException;
import com.xuan.exception.RateLimitException;
import com.xuan.result.Result;
import jakarta.validation.ConstraintViolationException;
import org.jspecify.annotations.NullMarked;
import org.jspecify.annotations.Nullable;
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
import org.springframework.web.multipart.MultipartException;
import org.springframework.web.servlet.mvc.method.annotation.ResponseEntityExceptionHandler;

import java.sql.SQLIntegrityConstraintViolationException;
import java.util.List;

/**
 * 全局异常处理器，统一 MVC 错误响应，保留框架确定的状态码和协议头。
 */
@RestControllerAdvice
public class GlobalExceptionHandler extends ResponseEntityExceptionHandler {

    private static final String SERVER_ERROR = "服务器内部错误，请稍后再试";

    /**
     * 返回认证业务的状态和提示，不回显任何凭据。
     *
     * @param ex 认证、会话或管理员保护异常
     * @return 包含认证错误码的响应
     */
    @ExceptionHandler(AuthException.class)
    public ResponseEntity<Object> auth(AuthException ex) {
        HttpStatus status = switch (ex.getCode()) {
            case AUTH_FAILED -> HttpStatus.UNAUTHORIZED;
            case EMAIL_CODE_INVALID -> HttpStatus.BAD_REQUEST;
            case SESSION_ACCOUNT_CHANGED, LAST_ADMIN -> HttpStatus.CONFLICT;
            case SERVICE_UNAVAILABLE -> HttpStatus.SERVICE_UNAVAILABLE;
        };
        return json(status, HttpHeaders.EMPTY, Result.error(ex.getCode().name(), ex.getMessage()));
    }

    /**
     * 沿用 HTTP 200 的业务错误约定，客户端通过 BUSINESS_ERROR 判断失败。
     *
     * @param ex 包含可公开提示的业务异常
     * @return 业务失败响应
     */
    @ExceptionHandler(BaseException.class)
    public ResponseEntity<Object> business(BaseException ex) {
        return json(HttpStatus.OK, HttpHeaders.EMPTY, Result.error("BUSINESS_ERROR", ex.getMessage()));
    }

    /**
     * 仅在令牌不足时提示重试秒数，限流服务故障单独返回 503。
     *
     * @param ex 请求超限或限流服务异常
     * @return 包含重试时间的限流响应或服务不可用响应
     */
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

    /**
     * 将缺失、过期和无效的令牌统一处理，避免在响应中暴露令牌内容。
     *
     * @return 要求重新登录的响应
     */
    @ExceptionHandler(NotLoginException.class)
    public ResponseEntity<Object> unauthorized() {
        return error(HttpStatus.UNAUTHORIZED, "请先登录或重新登录");
    }

    /**
     * 角色、权限不足或服务被禁用时统一返回 HTTP 403。
     *
     * @return 拒绝访问的响应
     */
    @ExceptionHandler({NotPermissionException.class, NotRoleException.class, DisableServiceException.class})
    public ResponseEntity<Object> forbidden() {
        return error(HttpStatus.FORBIDDEN, "无权执行该操作");
    }

    /**
     * 参数异常可能包含内部实现信息，只返回通用提示。
     *
     * @return 请求参数错误响应
     */
    @ExceptionHandler(IllegalArgumentException.class)
    public ResponseEntity<Object> invalidArgument() {
        return error(HttpStatus.BAD_REQUEST, "请求参数不合法");
    }

    /**
     * 将 Bean Validation 的属性路径和约束提示写入 errors 列表。
     *
     * @param ex 参数约束校验异常
     * @return 包含各项校验失败原因的响应
     */
    @ExceptionHandler(ConstraintViolationException.class)
    public ResponseEntity<Object> constraintViolation(ConstraintViolationException ex) {
        return validation(ex.getConstraintViolations().stream()
                .map(v -> new Result.FieldError(v.getPropertyPath().toString(), v.getMessage())).toList());
    }

    /**
     * 分别处理请求体和方法参数校验。返回值校验失败属于服务端错误。
     *
     * @param ex MVC 处理请求时抛出的异常
     * @param body 框架提供的原始响应体，可为空，错误响应由本方法统一组装
     * @param headers 框架指定的响应头
     * @param status 框架确定的 HTTP 状态码
     * @param request 当前请求
     * @return 按接口约定封装的错误响应
     */
    @Override
    @NullMarked
    protected ResponseEntity<Object> handleExceptionInternal(Exception ex, @Nullable Object body,
                                                              HttpHeaders headers, HttpStatusCode status,
                                                              WebRequest request) {
        // 1. 解析请求体和方法参数的校验结果，保留可定位到输入项的字段名。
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

        // 2. 单独处理上传大小限制，其他框架异常按状态码返回可公开的提示。
        if (ex instanceof MaxUploadSizeExceededException) {
            return error(HttpStatus.CONTENT_TOO_LARGE, "上传文件大小超过限制");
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

    /**
     * 表单边界缺失等解析失败时不输出底层临时文件信息。
     *
     * @return 上传表单格式错误
     */
    @ExceptionHandler(MultipartException.class)
    public ResponseEntity<Object> invalidMultipart() {
        return error(HttpStatus.BAD_REQUEST, "上传表单格式错误");
    }

    /**
     * 兼容被持久层包装的约束异常，其余异常记录完整堆栈并返回通用提示。
     *
     * @param ex 未被其他处理方法接管的异常
     * @return 数据冲突、参数错误或服务器内部错误响应
     */
    @ExceptionHandler(Exception.class)
    public ResponseEntity<Object> unexpected(Exception ex) {
        // 1. JDBC 约束异常可能经过多层包装，沿异常链查找并限制检查深度。
        boolean constraint = false;
        Throwable cause = ex;
        for (int depth = 0; cause != null && depth < 10; depth++, cause = cause.getCause()) {
            if (cause instanceof DuplicateKeyException duplicate) {
                String detail = String.valueOf(duplicate.getMostSpecificCause().getMessage())
                        .toLowerCase(java.util.Locale.ROOT);
                String field = null;
                if (detail.contains("uk_user_username")) {
                    field = "username";
                } else if (detail.contains("uk_user_email")) {
                    field = "email";
                } else if (detail.contains("uk_friend_link_applicant")) {
                    field = "applicantId";
                } else if (detail.contains("uk_role_code")) {
                    field = "roleCode";
                } else if (detail.contains("uk_permission_code")) {
                    field = "permissionCode";
                } else if (detail.contains("uk_menu_code")) {
                    field = "menuCode";
                } else if (detail.contains("uk_menu_route_name")) {
                    field = "routeName";
                } else if (detail.contains("uk_menu_path")) {
                    field = "path";
                } else if (detail.contains("uk_category_name")) {
                    field = "categoryName";
                } else if (detail.contains("uk_tag_name")) {
                    field = "tagName";
                } else if (detail.contains("uk_category_slug") || detail.contains("uk_tag_slug")) {
                    field = "slug";
                }
                if (field != null) {
                    String message = switch (field) {
                        case "username" -> "用户名已被使用";
                        case "email" -> "邮箱已被使用";
                        case "roleCode" -> "角色码已被使用";
                        case "applicantId" -> "该账号已绑定友链";
                        case "permissionCode" -> "权限码已被使用";
                        case "menuCode" -> "菜单编码已被使用";
                        case "routeName" -> "路由名已被使用";
                        case "path" -> "路由路径已被使用";
                        case "slug" -> "URL 别名已被使用";
                        default -> "名称已被使用";
                    };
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

        // 2. 约束冲突只返回通用提示，避免将 SQL 和冲突值带入响应。
        if (constraint) {
            return error(HttpStatus.BAD_REQUEST, "数据校验失败，请检查提交的内容");
        }
        logger.error("未处理的服务器异常", ex);
        return error(HttpStatus.INTERNAL_SERVER_ERROR, SERVER_ERROR);
    }

    /**
     * 将字段校验结果写入统一响应的 errors 列表。
     *
     * @param errors 校验失败的字段及提示
     * @return 参数校验失败响应
     */
    private ResponseEntity<Object> validation(List<Result.FieldError> errors) {
        return json(HttpStatus.BAD_REQUEST, HttpHeaders.EMPTY,
                new Result<Void>("VALIDATION_ERROR", "请求参数校验失败", null, errors));
    }

    /**
     * 使用 HTTP 状态名称作为通用错误码。
     *
     * @param status HTTP 状态码
     * @param message 可向客户端展示的提示
     * @return 通用错误响应
     */
    private ResponseEntity<Object> error(HttpStatus status, String message) {
        return json(status, HttpHeaders.EMPTY, Result.error(status.name(), message));
    }

    /**
     * 显式指定 JSON，避免客户端只接受 HTML 时，写出错误响应再次触发内容协商异常。
     *
     * @param status HTTP 状态码
     * @param headers 需要保留的响应头
     * @param result 统一错误结果
     * @return 指定 JSON 媒体类型的响应
     */
    private ResponseEntity<Object> json(HttpStatusCode status, HttpHeaders headers, Result<Void> result) {
        return ResponseEntity.status(status).headers(headers).contentType(MediaType.APPLICATION_JSON).body(result);
    }
}
