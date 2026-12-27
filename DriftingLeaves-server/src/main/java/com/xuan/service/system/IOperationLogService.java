package com.xuan.service.system;

import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.baomidou.mybatisplus.spring.service.IService;
import com.xuan.dto.system.LogQueryDTO;
import com.xuan.entity.system.SysOperationLog;
import com.xuan.vo.system.LogDetailVO;
import com.xuan.vo.system.LogTypeVO;
import com.xuan.vo.system.LogVO;

import java.util.List;

/**
 * 后台操作日志服务接口。
 */
public interface IOperationLogService extends IService<SysOperationLog> {

    /**
     * 查询操作类型，后台入口和日志查询均须有全部数据权限。
     *
     * @return 含批量操作的类型筛选项
     */
    List<LogTypeVO> listLogTypes();

    /**
     * 按全部已传条件分页查询日志，时间范围含起点、不含终点。
     *
     * @param queryDTO 日志筛选和分页参数
     * @return 不含操作参数的日志分页结果
     */
    Page<LogVO> pageLogs(LogQueryDTO queryDTO);

    /**
     * 查看一条操作日志，账号已删除时仍保留目标及操作结果。
     *
     * @param logId 操作日志 ID
     * @return 仅含允许展示参数的日志详情
     */
    LogDetailVO getLogById(Long logId);

    /**
     * 按日志 ID 清理指定记录，任一目标不存在则整批拒绝。
     *
     * @param ids 要清理的日志 ID 列表
     */
    void batchDeleteLogs(List<Long> ids);

    /**
     * 异步保存操作日志，日志写入失败时不影响业务结果。
     *
     * @param operationLog 请求线程采集的操作日志
     */
    void saveLogAsync(SysOperationLog operationLog);
}
