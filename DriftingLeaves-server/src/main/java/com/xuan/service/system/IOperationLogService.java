package com.xuan.service.system;

import com.xuan.entity.SysOperationLog;

/**
 * 后台操作日志服务接口。
 */
public interface IOperationLogService {

    /**
     * 异步保存操作日志，日志写入失败时不影响业务结果。
     *
     * @param operationLog 请求线程采集的操作日志
     */
    void saveLogAsync(SysOperationLog operationLog);
}
