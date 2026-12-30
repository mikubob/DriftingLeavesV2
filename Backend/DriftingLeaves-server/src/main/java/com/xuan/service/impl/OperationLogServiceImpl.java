package com.xuan.service.impl;

import com.baomidou.mybatisplus.spring.service.impl.ServiceImpl;
import com.xuan.entity.OperationLog;
import com.xuan.mapper.OperationLogMapper;
import com.xuan.service.OperationLogService;
import org.springframework.stereotype.Service;

/**
 * 操作日志服务实现
 */
@Service("operationLogService")
public class OperationLogServiceImpl extends ServiceImpl<OperationLogMapper, OperationLog> implements OperationLogService {
}
