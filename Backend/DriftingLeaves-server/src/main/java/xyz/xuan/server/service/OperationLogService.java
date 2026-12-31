package xyz.xuan.server.service;

import com.baomidou.mybatisplus.spring.service.IService;
import xyz.xuan.pojo.entity.OperationLog;

/**
 * 操作日志服务
 */
public interface OperationLogService extends IService<OperationLog> {

    /**
     * 保存后台操作日志
     *
     * @param operationLog 操作日志
     */
    void saveOperationLog(OperationLog operationLog);
}
