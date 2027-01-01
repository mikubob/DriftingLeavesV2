package xyz.xuan.server.handler;

import cn.dev33.satoken.exception.NotLoginException;
import cn.dev33.satoken.exception.NotPermissionException;
import cn.dev33.satoken.exception.NotRoleException;
import xyz.xuan.common.constants.MessageConstants;
import xyz.xuan.common.exception.BusinessException;
import xyz.xuan.common.result.ResponseResult;
import jakarta.validation.ConstraintViolationException;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.TypeMismatchException;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.http.CacheControl;
import org.springframework.http.HttpStatusCode;
import org.springframework.http.ResponseEntity;
import org.springframework.http.converter.HttpMessageNotReadableException;
import org.springframework.web.ErrorResponse;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;
import org.springframework.web.multipart.MultipartException;

/**
 * 全局异常处理
 */
@Slf4j
@RestControllerAdvice
public class GlobalExceptionHandler {

    /**
     * 处理业务异常
     *
     * @param exception 业务异常
     * @return 业务错误响应
     */
    @ExceptionHandler(BusinessException.class)
    public ResponseEntity<ResponseResult<Void>> handleBusinessException(BusinessException exception) {
        return buildErrorResponse(exception.getCode(), exception.getMessage());
    }

    /**
     * 处理未登录异常
     *
     * @return 未登录响应
     */
    @ExceptionHandler(NotLoginException.class)
    public ResponseEntity<ResponseResult<Void>> handleNotLoggedIn() {
        return buildErrorResponse(401, "请先登录");
    }

    /**
     * 处理权限不足异常
     *
     * @return 无权访问响应
     */
    @ExceptionHandler({NotPermissionException.class, NotRoleException.class})
    public ResponseEntity<ResponseResult<Void>> handleAccessDenied() {
        return buildErrorResponse(403, "无操作权限");
    }

    /**
     * 处理数据约束冲突
     *
     * @return 数据冲突响应
     */
    @ExceptionHandler(DataIntegrityViolationException.class)
    public ResponseEntity<ResponseResult<Void>> handleDataConflict() {
        return buildErrorResponse(409, MessageConstants.DATA_CONFLICT);
    }

    /**
     * 处理参数校验异常
     *
     * @return 参数错误响应
     */
    @ExceptionHandler({ConstraintViolationException.class, MethodArgumentNotValidException.class,
            TypeMismatchException.class, HttpMessageNotReadableException.class})
    public ResponseEntity<ResponseResult<Void>> handleValidationFailure() {
        return buildErrorResponse(400, "请求参数错误");
    }

    /**
     * 处理文件上传异常
     *
     * @return 上传错误响应
     */
    @ExceptionHandler(MultipartException.class)
    public ResponseEntity<ResponseResult<Void>> handleUploadFailure() {
        return buildErrorResponse(400, "上传文件无效或超限");
    }

    /**
     * 处理未单独映射的异常，保留 Spring MVC 的 4xx 状态码
     *
     * @param exception 请求异常
     * @return 错误响应
     */
    @ExceptionHandler(Exception.class)
    public ResponseEntity<ResponseResult<Void>> handleException(Exception exception) {
        if (exception instanceof ErrorResponse response) {
            HttpStatusCode status = response.getStatusCode();
            int statusCode = status.value();
            if (statusCode == 404) {
                return buildErrorResponse(statusCode, "请求地址不存在");
            }
            if (status.is4xxClientError()) {
                return buildErrorResponse(statusCode, "请求参数或方法错误");
            }
        }
        log.error("请求处理失败 {}", exception.getClass().getSimpleName());
        return buildErrorResponse(500, "服务异常");
    }

    /**
     * 构建错误响应
     *
     * @param statusCode HTTP 状态码
     * @param message    错误信息
     * @return 错误响应
     */
    private ResponseEntity<ResponseResult<Void>> buildErrorResponse(int statusCode, String message) {
        // 请求映射阶段的参数错误不会经过缓存拦截器
        return ResponseEntity.status(statusCode)
                .cacheControl(CacheControl.noStore())
                .body(new ResponseResult<>(statusCode, message, null));
    }
}
