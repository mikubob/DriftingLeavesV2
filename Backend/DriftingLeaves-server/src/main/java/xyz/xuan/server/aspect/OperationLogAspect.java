package xyz.xuan.server.aspect;

import cn.dev33.satoken.SaManager;
import jakarta.servlet.http.HttpServletRequest;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.aspectj.lang.ProceedingJoinPoint;
import org.aspectj.lang.annotation.Around;
import org.aspectj.lang.annotation.Aspect;
import org.aspectj.lang.reflect.MethodSignature;
import org.springframework.core.annotation.Order;
import org.springframework.expression.spel.standard.SpelExpressionParser;
import org.springframework.expression.spel.support.SimpleEvaluationContext;
import org.springframework.stereotype.Component;
import xyz.xuan.common.constants.AuthConstants;
import xyz.xuan.common.exception.BusinessException;
import xyz.xuan.pojo.dto.admin.ArticlePublicationDTO;
import xyz.xuan.pojo.dto.admin.ArticleTrashDTO;
import xyz.xuan.pojo.entity.OperationLog;
import xyz.xuan.pojo.enums.OperationType;
import xyz.xuan.pojo.enums.ResultEnum;
import xyz.xuan.server.annotation.LogOperation;
import xyz.xuan.server.service.OperationLogService;
import xyz.xuan.server.utils.IpUtils;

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
    private static final SpelExpressionParser EXPRESSION_PARSER = new SpelExpressionParser();

    private final HttpServletRequest request;
    private final OperationLogService operationLogService;

    /**
     * 记录后台写操作的执行结果
     *
     * @param joinPoint 切入点
     * @param operation 操作注解
     * @return 接口返回值
     * @throws Throwable 后台接口抛出的原始异常
     */
    @Around("within(xyz.xuan.server.controller.admin..*) && @annotation(operation)")
    public Object recordOperation(ProceedingJoinPoint joinPoint, LogOperation operation) throws Throwable {
        if (!WRITE_HTTP_METHODS.contains(request.getMethod())) {
            return joinPoint.proceed();
        }

        OperationLog operationLog = OperationLog.builder()
                .userId(SaManager.getStpLogic(AuthConstants.ADMIN_LOGIN_TYPE).getLoginIdAsLong())
                .action(resolveAction(joinPoint.getArgs(), operation.action()).getDescription())
                .targetType(operation.targetType())
                .targetId(resolveTargetId(joinPoint, operation.targetId()))
                .ipAddress(IpUtils.getClientIp(request))
                .success(ResultEnum.FAILURE.getCode())
                .build();

        try {
            Object result = joinPoint.proceed();
            operationLog.setSuccess(ResultEnum.SUCCESS.getCode());
            return result;
        } catch (BusinessException exception) {
            operationLog.setFailureReason(exception.getMessage());
            throw exception;
        } finally {
            try {
                operationLogService.saveOperationLog(operationLog);
            } catch (RuntimeException exception) {
                // 日志异常不影响业务结果
                log.error("操作日志写入失败 {}", exception.getClass().getSimpleName());
            }
        }
    }

    /**
     * 从方法参数中提取操作目标标识
     *
     * @param joinPoint  控制器切入点
     * @param expression 目标标识表达式
     * @return 十进制业务 ID 或规范化 IP，无法提取时为空
     */
    private String resolveTargetId(ProceedingJoinPoint joinPoint, String expression) {
        try {
            MethodSignature signature = (MethodSignature) joinPoint.getSignature();
            String[] parameterNames = signature.getParameterNames();
            Object[] arguments = joinPoint.getArgs();
            SimpleEvaluationContext context = SimpleEvaluationContext.forReadOnlyDataBinding().build();
            for (int index = 0; index < parameterNames.length; index++) {
                context.setVariable(parameterNames[index], arguments[index]);
            }

            Object target = EXPRESSION_PARSER.parseExpression(expression).getValue(context);
            if (target instanceof Long id) {
                return id.toString();
            }
            if (target instanceof String ip) {
                return IpUtils.normalize(ip);
            }
        } catch (RuntimeException exception) {
            log.warn("操作日志目标解析失败 {} {}", expression, exception.getClass().getSimpleName());
        }
        return null;
    }

    /**
     * 同一接口支持相反操作时按本次请求记录动作
     *
     * @param arguments 控制器参数
     * @param action    注解声明的动作
     * @return 本次操作类型
     */
    private OperationType resolveAction(Object[] arguments, OperationType action) {
        for (Object argument : arguments) {
            if (argument instanceof ArticlePublicationDTO publication && publication.getPublished() == 0) {
                return OperationType.OFFLINE;
            }
            if (argument instanceof ArticleTrashDTO trash && trash.getInTrash() == 0) {
                return OperationType.RESTORE;
            }
        }
        return action;
    }
}
