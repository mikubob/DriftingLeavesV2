package com.xuan.aspect;

import cn.dev33.satoken.stp.StpUtil;
import com.xuan.annotation.OperationLog;
import com.xuan.audit.OperationLogCollector;
import com.xuan.service.system.IOperationLogService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.aspectj.lang.ProceedingJoinPoint;
import org.aspectj.lang.annotation.Around;
import org.aspectj.lang.annotation.Aspect;
import org.springframework.stereotype.Component;

/**
 * 后台操作日志切面。
 */
@Slf4j
@Aspect
@Component
@RequiredArgsConstructor
public class OperationLogAspect {

    private final IOperationLogService operationLogService;
    private final OperationLogCollector collector;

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
                operationLogService.saveLogAsync(collector.collect(joinPoint, operationLog, userId, result, error));
            } catch (RuntimeException ex) {
                log.warn("操作日志采集失败，目标={}，类型={}，异常={}", operationLog.target(),
                        operationLog.value(), ex.getClass().getSimpleName());
            }
        }
    }
}
