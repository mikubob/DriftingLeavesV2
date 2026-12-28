package com.xuan.aspect;

import cn.dev33.satoken.annotation.SaCheckPermission;
import cn.dev33.satoken.exception.NotPermissionException;
import cn.dev33.satoken.stp.StpUtil;
import com.xuan.annotation.OperationLog;
import com.xuan.dto.site.AdminLinkDTO;
import com.xuan.dto.stats.VisitorBlockDTO;
import com.xuan.dto.system.RolePatchDTO;
import com.xuan.dto.system.UserCreateDTO;
import com.xuan.dto.system.UserFormDTO;
import com.xuan.dto.system.UserPatchDTO;
import com.xuan.entity.system.SysOperationLog;
import com.xuan.enumeration.OperationType;
import com.xuan.exception.AuthException;
import com.xuan.integration.geo.IpRegionResolver;
import com.xuan.result.Result;
import com.xuan.service.system.IOperationLogService;
import com.xuan.vo.media.BatchFileResultsVO;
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
    private final HttpServletRequest httpServletRequest;
    private final IpRegionResolver ipRegionResolver;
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
        // 1. 先记住操作人。要是这次撤掉了自己的权限，操作结束时可能已经退出登录。
        long userId = StpUtil.getLoginIdAsLong();
        Object result = null;
        Throwable error = null;

        // 2. 保留接口原来的返回值或异常，日志只记录执行结果。
        try {
            result = joinPoint.proceed();
            return result;
        } catch (Throwable ex) {
            error = ex;
            throw ex;
        } finally {
            // 3. 在请求结束前取到 IP 和允许记录的字段，再交给后台线程保存。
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
        // 1. 先记录接口声明的操作和权限，后面再按实际提交的字段补充。
        Method method = ((MethodSignature) point.getSignature()).getMethod();
        SaCheckPermission permission = method.getAnnotation(SaCheckPermission.class);
        SysOperationLog record = SysOperationLog.builder()
                .userId(userId)
                .ipAddress(ipRegionResolver.getClientIp(httpServletRequest))
                .permissionCode(permission == null ? null : permission.value()[0])
                .operationTarget(config.target())
                .operationType(config.value().getCode())
                .operationTime(LocalDateTime.now(databaseClock))
                .result(error == null ? 1 : 0)
                .errorMessage(errorCode(error))
                .build();

        Map<String, Object> data = readFields(method, point.getArgs(), config, record);

        // 2. 新增成功后才有新 ID，其他操作从请求里取目标 ID。
        if (config.value() != OperationType.CREATE || error == null) {
            MethodBasedEvaluationContext context = new MethodBasedEvaluationContext(
                    point.getTarget(), method, point.getArgs(), parameterNames);
            context.setVariable("result", result);
            context.setVariable("operatorId", userId);
            Object target = parser.parseExpression(config.targetId()).getValue(context);
            if (target instanceof List<?> ids) {
                data.put("ids", snapshotIds(ids));
                data.put("count", ids.size());
                // 如果操作者把自己也删了，仍要能从这批 ID 中认出是谁发起的。
                if (config.value() == OperationType.DELETE && "sys:user".equals(config.target())
                        && ids.contains(userId)) {
                    data.put("operatorId", Long.toString(userId));
                }
                if (ids.size() == 1) {
                    record.setTargetId((Long) ids.getFirst());
                } else {
                    record.setOperationType("batch-" + config.value().getCode());
                }
            } else if ("blog:config".equals(config.target())) {
                // 配置的主键是固定字符串，只记键名，不记录配置内容。
                data.put("configKey", target);
            } else if (target instanceof Number targetId) {
                record.setTargetId(targetId.longValue());
            }
        }

        // 3. 文件批次返回 200 也可能有失败项，只记状态，不采集文件内容或存储错误原文。
        if (result instanceof Result<?> response && response.getData() instanceof BatchFileResultsVO batch) {
            data.put("statuses", batch.getResults().stream().map(BatchFileResultsVO.Item::getHttpStatus).toList());
            batch.getResults().stream().filter(item -> item.getHttpStatus() != 200).findFirst().ifPresent(item -> {
                record.setResult(0);
                record.setErrorMessage("HTTP_" + item.getHttpStatus());
            });
        }

        // 4. 只保存需要的业务字段，不把整份请求或异常原文写进日志。
        record.setOperationData(jsonMapper.writeValueAsString(data));
        return record;
    }

    /**
     * 只提取注解指定的请求体字段，按固定审计分组保存。
     *
     * @param method 控制器方法
     * @param args 实际调用参数
     * @param config 操作日志注解，指定可记录的字段和分组名
     * @param record 本次操作的日志，按实际提交字段确定授权操作
     * @return 按审计键组织的业务数据
     */
    private Map<String, Object> readFields(Method method, Object[] args, OperationLog config,
                                           SysOperationLog record) {
        Map<String, Object> data = new LinkedHashMap<>();
        if (config.fields().length == 0) {
            return data;
        }
        if (config.fieldsKey().isBlank()) {
            // 漏配分组时仍记录操作结果和目标，避免把 Java 参数名写成新的审计键。
            log.warn("审计表单缺少固定分组，目标={}，方法={}", config.target(), method.getName());
            return data;
        }
        Parameter[] parameters = method.getParameters();
        for (int i = 0; i < parameters.length; i++) {
            if (parameters[i].isAnnotationPresent(RequestBody.class)) {
                // 1. 修改角色时，只要提交了授权就记为 grant。一起改了资料就记下两项权限。
                if (args[i] instanceof RolePatchDTO rolePatchDTO && rolePatchDTO.hasGrants()) {
                    record.setOperationType(OperationType.GRANT.getCode());
                    record.setPermissionCode("sys:role:grant");
                    if (rolePatchDTO.hasProfile()) {
                        data.put("permissionCodes", List.of("sys:role:update", "sys:role:grant"));
                    }
                }

                // 2. 新建账号时顺便分配角色，仍记为 create，并补上分配角色的权限。
                if (args[i] instanceof UserCreateDTO userCreateDTO && userCreateDTO.getRoleIds() != null) {
                    data.put("permissionCodes", List.of("sys:user:create", "sys:user:assignRole"));
                }

                // 3. 编辑已有账号时分配角色，记为 grant。若还改了资料，也记录修改权限。
                if (args[i] instanceof UserPatchDTO userPatchDTO && userPatchDTO.getRoleIds() != null) {
                    record.setOperationType(OperationType.GRANT.getCode());
                    record.setPermissionCode("sys:user:assignRole");
                    if (userPatchDTO.hasProfile()) {
                        data.put("permissionCodes", List.of("sys:user:update", "sys:user:assignRole"));
                    }
                }

                // 4. 封禁和解封共用入口，按实际操作记录权限码。
                if (args[i] instanceof VisitorBlockDTO visitorBlockDTO) {
                    record.setPermissionCode(visitorBlockDTO.getIsBlocked() == 1
                            ? "blog:visitor:block" : "blog:visitor:unblock");
                }

                // 5. 只读取注解中列出的字段，避免把密码、验证码等写进日志。
                BeanWrapper bean = PropertyAccessorFactory.forBeanPropertyAccess(args[i]);
                Map<String, Object> values = new LinkedHashMap<>();
                for (String field : config.fields()) {
                    Object value = bean.getPropertyValue(field);
                    if (args[i] instanceof AdminLinkDTO link && "applicantId".equals(field) && !link.hasApplicantId()) {
                        continue;
                    }
                    if (args[i] instanceof RolePatchDTO || args[i] instanceof UserFormDTO) {
                        // 没提交的字段不用记。角色说明传 null 表示主动清空，要保留这个区别。
                        boolean clear = args[i] instanceof RolePatchDTO rolePatchDTO
                                && "description".equals(field) && rolePatchDTO.hasDescription();
                        if (value == null && !clear) {
                            continue;
                        }
                        if (value instanceof List<?> ids) {
                            value = snapshotIds(ids);
                        }
                    }
                    values.put(field, value);
                }
                data.put(config.fieldsKey(), values);
            }
        }
        return data;
    }

    /**
     * 批量目标和角色授权列表在审计快照中都保存为十进制文本，保留原有顺序和空列表。
     *
     * @param ids 本次提交的主键列表
     * @return 审计详情可直接读取的 ID 文本列表
     */
    private List<String> snapshotIds(List<?> ids) {
        return ids.stream().map(Object::toString).toList();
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
            case NotPermissionException ignored -> "FORBIDDEN";
            case AuthException ex -> ex.getCode().name();
            case DuplicateKeyException ignored -> "UNIQUE_CONFLICT";
            case IllegalArgumentException ignored -> "VALIDATION_ERROR";
            case ResponseStatusException ex -> "HTTP_" + ex.getStatusCode().value();
            default -> "INTERNAL_SERVER_ERROR";
        };
    }
}
