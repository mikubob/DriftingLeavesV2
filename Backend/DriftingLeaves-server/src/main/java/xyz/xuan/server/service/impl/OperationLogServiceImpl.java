package xyz.xuan.server.service.impl;

import com.baomidou.mybatisplus.spring.service.impl.ServiceImpl;
import xyz.xuan.pojo.entity.OperationLog;
import xyz.xuan.server.mapper.OperationLogMapper;
import xyz.xuan.server.service.OperationLogService;
import org.springframework.stereotype.Service;

/**
 * 操作日志服务实现
 */
@Service("operationLogService")
public class OperationLogServiceImpl extends ServiceImpl<OperationLogMapper, OperationLog> implements OperationLogService {
}
