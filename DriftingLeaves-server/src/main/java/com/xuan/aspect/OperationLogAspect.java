package com.xuan.aspect;

import cn.dev33.satoken.annotation.SaCheckPermission;
import cn.dev33.satoken.stp.StpUtil;
import com.xuan.annotation.OperationLog;
import com.xuan.entity.SysOperationLog;
import com.xuan.enumeration.OperationType;
import com.xuan.exception.AuthException;
import com.xuan.service.system.IOperationLogService;
import com.xuan.utils.IpUtil;
import jakarta.servlet.http.HttpServletRequest;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.aspectj.lang.ProceedingJoinPoint;
import org.aspectj.lang.annotation.Around;
import org.aspectj.lang.annotation.Aspect;
import org.aspectj.lang.reflect.MethodSignature;
import org.springframework.beans.BeanWrapper;
import org.springframework.beans.PropertyAccessorFactory;
import org.springframework.context.expression.MethodBasedEvaluationContext;
import org.springframework.core.DefaultParameterNameDiscoverer;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.expression.spel.standard.SpelExpressionParser;
import org.springframework.stereotype.Component;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.server.ResponseStatusException;
import tools.jackson.databind.json.JsonMapper;

import java.lang.reflect.Method;
import java.lang.reflect.Parameter;
import java.time.Clock;
import java.time.LocalDateTime;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * 后台操作日志切面。
 */
@Slf4j
@Aspect
@Component
@RequiredArgsConstructor
public class OperationLogAspect {

    private final IOperationLogService operationLogService;
    private final HttpServletRequest request;
    private final IpUtil ipUtil;
    private final JsonMapper jsonMapper;
    private final Clock databaseClock;
    private final SpelExpressionParser parser = new SpelExpressionParser();
    private final DefaultParameterNameDiscoverer parameterNames = new DefaultParameterNameDiscoverer();

    /**
     * 执行后台操作，保留原始返回值和异常。
     *
     * @param joinPoint 当前调用
     * @param operationLog 方法上的操作日志注解
     * @return 业务方法返回值
     * @throws Throwable 业务方法抛出的异常
     */
    @Around("@annotation(operationLog)")
    public Object around(ProceedingJoinPoint joinPoint, OperationLog operationLog) throws Throwable {
        // 授权变更提交后可能注销操作者本人的会话，须提前记录账号。
        long userId = StpUtil.getLoginIdAsLong();
        Object result = null;
        Throwable error = null;
        try {
            result = joinPoint.proceed();
            return result;
        } catch (Throwable ex) {
            error = ex;
            throw ex;
        } finally {
            // 请求结束前读取 IP，异步线程只接收日志实体。
            try {
                operationLogService.saveLogAsync(buildLog(joinPoint, operationLog, userId, result, error));
            } catch (RuntimeException ex) {
                log.warn("操作日志采集失败，目标={}，类型={}，异常={}", operationLog.target(),
                        operationLog.value(), ex.getClass().getSimpleName());
            }
        }
    }

    /**
     * 组装当前操作的身份、权限、目标和执行结果。
     *
     * @param point 当前调用
     * @param config 方法上的日志注解
     * @param userId 操作前的登录账号 ID
     * @param result 业务返回值，调用失败时为 null
     * @param error 业务异常，调用成功时为 null
     * @return 待异步保存的日志
     */
    private SysOperationLog buildLog(ProceedingJoinPoint point, OperationLog config, long userId,
                                     Object result, Throwable error) {
        // 1. 从控制器方法读取本次检查的权限和允许记录的业务参数。
        Method method = ((MethodSignature) point.getSignature()).getMethod();
        SaCheckPermission permission = method.getAnnotation(SaCheckPermission.class);
        Map<String, Object> data = readFields(method, point.getArgs(), config.fields());
        SysOperationLog record = SysOperationLog.builder()
                .userId(userId)
                .ipAddress(ipUtil.getClientIp(request))
                .permissionCode(permission == null ? null : permission.value()[0])
                .operationTarget(config.target())
                .operationType(config.value().getCode())
                .operationTime(LocalDateTime.now(databaseClock))
                .result(error == null ? 1 : 0)
                .errorMessage(errorCode(error))
                .build();

        // 2. 新增成功后从响应读取主键，其他操作从请求参数读取目标。
        if (config.value() != OperationType.CREATE || error == null) {
            var context = new MethodBasedEvaluationContext(point.getTarget(), method, point.getArgs(), parameterNames);
            context.setVariable("result", result);
            Object target = parser.parseExpression(config.targetId()).getValue(context);
            if (target instanceof List<?> ids) {
                data.put("ids", ids.stream().map(Object::toString).toList());
                data.put("count", ids.size());
                if (ids.size() == 1) {
                    record.setTargetId(Long.valueOf(ids.getFirst().toString()));
                } else {
                    record.setOperationType("batch-" + config.value().getCode());
                }
            } else if (target != null) {
                record.setTargetId(Long.valueOf(target.toString()));
            }
        }

        // 3. 只保存业务快照，不将请求对象或异常原文传给异步线程。
        record.setOperationData(jsonMapper.writeValueAsString(data));
        return record;
    }

    /**
     * 仅提取注解指定的请求体字段，按方法参数名保存。
     *
     * @param method 控制器方法
     * @param args 实际调用参数
     * @param fields 允许记录的请求体字段
     * @return 按参数名组织的业务数据
     */
    private Map<String, Object> readFields(Method method, Object[] args, String[] fields) {
        Map<String, Object> data = new LinkedHashMap<>();
        Parameter[] parameters = method.getParameters();
        for (int i = 0; i < parameters.length && fields.length > 0; i++) {
            if (parameters[i].isAnnotationPresent(RequestBody.class)) {
                BeanWrapper bean = PropertyAccessorFactory.forBeanPropertyAccess(args[i]);
                Map<String, Object> values = new LinkedHashMap<>();
                for (String field : fields) {
                    values.put(field, bean.getPropertyValue(field));
                }
                data.put(parameters[i].getName(), values);
            }
        }
        return data;
    }

    /**
     * 只记录可公开的错误码，避免保存 SQL 和异常堆栈。
     *
     * @param error 业务异常，成功时为 null
     * @return 可记录的错误码，成功时为 null
     */
    private String errorCode(Throwable error) {
        return switch (error) {
            case null -> null;
            case AuthException ex -> ex.getCode().name();
            case DuplicateKeyException ignored -> "UNIQUE_CONFLICT";
            case IllegalArgumentException ignored -> "VALIDATION_ERROR";
            case ResponseStatusException ex -> "HTTP_" + ex.getStatusCode().value();
            default -> "INTERNAL_SERVER_ERROR";
        };
    }
}
