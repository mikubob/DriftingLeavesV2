package xyz.xuan.server.aspect;

import cn.dev33.satoken.SaManager;
import xyz.xuan.server.annotation.LogOperation;
import xyz.xuan.pojo.entity.OperationLog;
import xyz.xuan.common.exception.BusinessException;
import xyz.xuan.common.result.ResponseResult;
import xyz.xuan.server.service.OperationLogService;
import xyz.xuan.server.utils.IpUtils;
import jakarta.servlet.http.HttpServletRequest;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.aspectj.lang.ProceedingJoinPoint;
import org.aspectj.lang.annotation.Around;
import org.aspectj.lang.annotation.Aspect;
import org.springframework.core.annotation.Order;
import org.springframework.http.ResponseEntity;
import org.springframework.stereotype.Component;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.TransactionDefinition;
import org.springframework.transaction.support.TransactionTemplate;
import org.springframework.web.servlet.HandlerMapping;

import java.util.Map;
import java.util.Set;

/**
 * 后台操作日志切面
 */
@Slf4j
@Aspect
@Order(0)
@Component
@RequiredArgsConstructor
public class OperationLogAspect {

    private static final Set<String> WRITE_HTTP_METHODS = Set.of("POST", "PUT", "PATCH", "DELETE");

    private final HttpServletRequest request;
    private final OperationLogService operationLogService;
    private final PlatformTransactionManager transactionManager;

    /**
     * 记录后台写操作结果
     *
     * @param joinPoint 切入点
     * @param operation 操作注解
     * @return 接口返回值
     * @throws Throwable 接口异常
     */
    @Around("@annotation(operation)")
    public Object recordOperation(ProceedingJoinPoint joinPoint, LogOperation operation) throws Throwable {
        String servletPath = request.getServletPath();
        if (!servletPath.startsWith("/admin/")) {
            return joinPoint.proceed();
        }
        if (!WRITE_HTTP_METHODS.contains(request.getMethod())) {
            return joinPoint.proceed();
        }

        OperationLog operationLog = OperationLog.builder()
                .userId(SaManager.getStpLogic("admin").getLoginIdAsLong())
                .action(operation.action())
                .targetType(operation.targetType())
                .targetId(getTargetId(operation.targetVariable()))
                .ipAddress(IpUtils.getClientIp(request))
                .success(0)
                .build();

        try {
            Object controllerResult = joinPoint.proceed();
            Object responseBody = controllerResult;
            boolean hasHttpError = false;
            if (controllerResult instanceof ResponseEntity<?> response) {
                responseBody = response.getBody();
                hasHttpError = response.getStatusCode().isError();
            }
            if (responseBody instanceof ResponseResult<?> responseResult && responseResult.getCode() >= 400) {
                operationLog.setFailureReason(responseResult.getMsg());
            } else if (!hasHttpError) {
                operationLog.setSuccess(1);
            }
            return controllerResult;
        } catch (BusinessException exception) {
            operationLog.setFailureReason(exception.getMessage());
            throw exception;
        } finally {
            // 日志写入失败不影响业务结果
            try {
                // 业务回滚时仍保留操作记录
                TransactionTemplate logTransaction = new TransactionTemplate(transactionManager);
                logTransaction.setPropagationBehavior(TransactionDefinition.PROPAGATION_REQUIRES_NEW);
                logTransaction.executeWithoutResult(status -> operationLogService.save(operationLog));
            } catch (RuntimeException exception) {
                log.error("操作日志写入失败 {}", exception.getClass().getSimpleName());
            }
        }
    }

    /**
     * 从路径变量读取目标标识
     *
     * @param variableName 路径变量名
     * @return 目标标识
     */
    private String getTargetId(String variableName) {
        Object pathVariablesAttribute = request.getAttribute(HandlerMapping.URI_TEMPLATE_VARIABLES_ATTRIBUTE);
        if (pathVariablesAttribute instanceof Map<?, ?> pathVariables) {
            return (String) pathVariables.get(variableName);
        }
        return null;
    }
}
