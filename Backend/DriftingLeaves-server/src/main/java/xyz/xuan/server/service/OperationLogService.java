package xyz.xuan.server.service;

import com.baomidou.mybatisplus.spring.service.IService;
import xyz.xuan.common.result.PageResult;
import xyz.xuan.pojo.dto.admin.OperationLogQueryDTO;
import xyz.xuan.pojo.entity.OperationLog;
import xyz.xuan.pojo.vo.admin.OperationLogVO;

import java.time.LocalDateTime;

/**
 * 操作日志服务
 */
public interface OperationLogService extends IService<OperationLog> {

    /**
     * 按事件时间分页筛选操作日志
     *
     * @param operationLogQueryDTO 分页和筛选条件
     * @return 操作日志分页结果
     */
    PageResult<OperationLogVO> getOperationLogPage(OperationLogQueryDTO operationLogQueryDTO);

    /**
     * 读取操作日志详情
     *
     * @param operationLogId 操作日志 ID
     * @return 操作日志详情
     */
    OperationLogVO getOperationLogDetail(Long operationLogId);

    /**
     * 清理一批超过保留期限的操作日志
     *
     * @param cutoff    截止时间，不包含
     * @param batchSize 单批清理上限
     * @return 实际删除条数
     */
    int deleteExpiredOperationLogs(LocalDateTime cutoff, int batchSize);

    /**
     * 保存后台操作日志
     *
     * @param operationLog 操作日志
     */
    void saveOperationLog(OperationLog operationLog);
}
