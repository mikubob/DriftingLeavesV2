package xyz.xuan.server.service.impl;

import com.baomidou.mybatisplus.spring.service.impl.ServiceImpl;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;
import xyz.xuan.pojo.entity.OperationLog;
import xyz.xuan.server.mapper.OperationLogMapper;
import xyz.xuan.server.service.OperationLogService;

/**
 * 操作日志服务实现
 */
@Service("operationLogService")
public class OperationLogServiceImpl extends ServiceImpl<OperationLogMapper, OperationLog> implements OperationLogService {

    /**
     * 在独立事务中保存操作日志
     *
     * @param operationLog 操作日志
     */
    @Override
    @Transactional(propagation = Propagation.REQUIRES_NEW)
    public void saveOperationLog(OperationLog operationLog) {
        save(operationLog);
    }
}
