package com.xuan.service.system.impl;

import com.baomidou.mybatisplus.spring.service.impl.ServiceImpl;
import com.xuan.entity.SysOperationLog;
import com.xuan.mapper.OperationLogMapper;
import com.xuan.mapper.UserMapper;
import com.xuan.service.system.IOperationLogService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.scheduling.annotation.Async;
import org.springframework.stereotype.Service;
import org.springframework.transaction.support.TransactionTemplate;

/**
 * 后台操作日志服务实现类。
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class OperationLogServiceImpl extends ServiceImpl<OperationLogMapper, SysOperationLog>
        implements IOperationLogService {

    private final UserMapper userMapper;
    private final TransactionTemplate transaction;

    /**
     * 异步保存操作日志，日志写入失败时不影响业务结果。
     *
     * @param operationLog 请求线程采集的操作日志
     */
    @Override
    @Async
    public void saveLogAsync(SysOperationLog operationLog) {
        try {
            // 1. 日志在单独的事务里保存。写入前再查一次，操作人可能已经删掉了自己的账号。
            transaction.executeWithoutResult(status -> {
                if (operationLog.getUserId() != null) {
                    operationLog.setUserId(userMapper.lockHistoryUser(operationLog.getUserId()));
                }

                // 2. 账号已删除时把用户 ID 留空，操作内容和结果仍然保留。
                save(operationLog);
            });
        } catch (RuntimeException ex) {
            log.warn("操作日志保存失败，目标={}，类型={}，异常={}", operationLog.getOperationTarget(),
                    operationLog.getOperationType(), ex.getClass().getSimpleName());
        }
    }
}
