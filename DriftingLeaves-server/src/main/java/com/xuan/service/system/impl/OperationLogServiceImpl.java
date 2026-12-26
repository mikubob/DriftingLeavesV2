package com.xuan.service.system.impl;

import com.xuan.entity.SysOperationLog;
import com.xuan.mapper.OperationLogMapper;
import com.xuan.service.system.IOperationLogService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.scheduling.annotation.Async;
import org.springframework.stereotype.Service;

/**
 * 后台操作日志服务实现类。
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class OperationLogServiceImpl implements IOperationLogService {

    private final OperationLogMapper operationLogMapper;

    /**
     * 异步保存操作日志，日志写入失败时不影响业务结果。
     *
     * @param operationLog 请求线程采集的操作日志
     */
    @Override
    @Async
    public void saveLogAsync(SysOperationLog operationLog) {
        try {
            operationLogMapper.insert(operationLog);
        } catch (RuntimeException ex) {
            log.warn("操作日志保存失败，目标={}，类型={}，异常={}", operationLog.getOperationTarget(),
                    operationLog.getOperationType(), ex.getClass().getSimpleName());
        }
    }
}
