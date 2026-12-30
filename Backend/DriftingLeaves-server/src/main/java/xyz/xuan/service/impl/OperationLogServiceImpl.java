package xyz.xuan.service.impl;

import com.baomidou.mybatisplus.spring.service.impl.ServiceImpl;
import xyz.xuan.entity.OperationLog;
import xyz.xuan.mapper.OperationLogMapper;
import xyz.xuan.service.OperationLogService;
import org.springframework.stereotype.Service;

/**
 * 操作日志服务实现
 */
@Service("operationLogService")
public class OperationLogServiceImpl extends ServiceImpl<OperationLogMapper, OperationLog> implements OperationLogService {
}
