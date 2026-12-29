package com.xuan.service.system.impl;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.core.metadata.IPage;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.xuan.assembler.OperationLogFormatter;
import com.xuan.dto.LogQueryDTO;
import com.xuan.entity.system.SysOperationLog;
import com.xuan.enumeration.OperationType;
import com.xuan.mapper.system.OperationLogMapper;
import com.xuan.mapper.system.UserMapper;
import com.xuan.security.SaTokenAuthorization;
import com.xuan.service.system.IOperationLogService;
import com.xuan.vo.system.LogDetailVO;
import com.xuan.vo.system.LogTypeVO;
import com.xuan.vo.system.LogVO;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.http.HttpStatus;
import org.springframework.scheduling.annotation.Async;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionTemplate;
import org.springframework.web.server.ResponseStatusException;

import java.time.LocalDateTime;
import java.util.Arrays;
import java.util.List;

/**
 * 后台操作日志服务实现类。
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class OperationLogServiceImpl implements IOperationLogService {

    private final OperationLogMapper operationLogMapper;
    private final UserMapper userMapper;
    private final TransactionTemplate transactionTemplate;
    private final SaTokenAuthorization saTokenAuthorization;
    private final OperationLogFormatter formatter;

    @Override
    public List<LogTypeVO> listLogTypes() {
        saTokenAuthorization.requireAdminAll("sys:log:query");
        return Arrays.stream(OperationType.values())
                .map(type -> new LogTypeVO(type.getCode(), type.getLabel()))
                .toList();
    }

    @Override
    @Transactional(readOnly = true)
    public IPage<LogVO> pageLogs(LogQueryDTO logQueryDTO) {
        // 1. 先检查权限范围。查询时间由 MVC 按全局格式绑定，与审计表使用同一时区。
        saTokenAuthorization.requireAdminAll("sys:log:query");
        LocalDateTime begin = logQueryDTO.getBegin();
        LocalDateTime end = logQueryDTO.getEnd();
        if (begin != null && end != null && !begin.isBefore(end)) {
            throw new IllegalArgumentException("开始时间须早于结束时间");
        }

        // 2. 只查审计表。操作人已被删除或权限码已停用时，仍能查到原来的操作。
        Long userId = logQueryDTO.getUserId();
        Long targetId = logQueryDTO.getTargetId();
        String type = logQueryDTO.getOperationType();
        String target = logQueryDTO.getOperationTarget();
        Integer result = logQueryDTO.getResult() == null ? null : Integer.valueOf(logQueryDTO.getResult());
        Page<SysOperationLog> logs = operationLogMapper.selectPage(
                new Page<>(logQueryDTO.getPage(), logQueryDTO.getPageSize()),
                new LambdaQueryWrapper<SysOperationLog>()
                    .eq(userId != null, SysOperationLog::getUserId, userId)
                    .eq(targetId != null, SysOperationLog::getTargetId, targetId)
                    .eq(type != null, SysOperationLog::getOperationType, type)
                    .eq(target != null, SysOperationLog::getOperationTarget, target)
                    .eq(result != null, SysOperationLog::getResult, result)
                    .ge(begin != null, SysOperationLog::getOperationTime, begin)
                    .lt(end != null, SysOperationLog::getOperationTime, end)
                    .orderByDesc(SysOperationLog::getOperationTime, SysOperationLog::getLogId));

        // 3. 只从当前页的快照中取数量，列表不带操作参数。
        return logs.convert(formatter::summary);
    }

    @Override
    public LogDetailVO getLogById(Long logId) {
        // 1. 先核对全站日志查询权限，再读取目标快照。
        saTokenAuthorization.requireAdminAll("sys:log:query");
        SysOperationLog record = operationLogMapper.selectById(logId);
        if (record == null) {
            throw new ResponseStatusException(HttpStatus.NOT_FOUND, "操作日志不存在");
        }

        // 2. 按操作目标提取白名单字段，详情不直接返回原始快照。
        return formatter.detail(record);
    }

    @Override
    @Transactional
    public void batchDeleteLogs(List<Long> logIds) {
        saTokenAuthorization.requireAdminAll("sys:log:delete");

        if (logIds.isEmpty() || operationLogMapper.deleteByIds(logIds) != logIds.size()) {
            throw new ResponseStatusException(HttpStatus.NOT_FOUND, "操作日志不存在");
        }
    }

    @Override
    @Async
    public void saveLogAsync(SysOperationLog operationLog) {
        try {
            // 1. 日志在单独的事务里保存。写入前再查一次，操作人可能已经删掉了自己的账号。
            transactionTemplate.executeWithoutResult(status -> {
                if (operationLog.getUserId() != null) {
                    operationLog.setUserId(userMapper.findHistoryUserId(operationLog.getUserId()));
                }

                // 2. 账号已删除时把用户 ID 留空，操作内容和结果仍然保留。
                operationLogMapper.insert(operationLog);
            });
        } catch (RuntimeException ex) {
            log.warn("操作日志保存失败，目标={}，类型={}，异常={}", operationLog.getOperationTarget(),
                    operationLog.getOperationType(), ex.getClass().getSimpleName());
        }
    }
}
