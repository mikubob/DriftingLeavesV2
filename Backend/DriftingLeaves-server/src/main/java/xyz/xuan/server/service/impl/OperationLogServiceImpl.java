package xyz.xuan.server.service.impl;

import cn.hutool.core.bean.BeanUtil;
import cn.hutool.core.convert.Convert;
import cn.hutool.core.util.StrUtil;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.baomidou.mybatisplus.spring.service.impl.ServiceImpl;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;
import xyz.xuan.common.exception.BusinessException;
import xyz.xuan.common.result.PageResult;
import xyz.xuan.pojo.dto.admin.OperationLogQueryDTO;
import xyz.xuan.pojo.entity.OperationLog;
import xyz.xuan.pojo.vo.admin.OperationLogVO;
import xyz.xuan.server.mapper.OperationLogMapper;
import xyz.xuan.server.service.OperationLogService;
import xyz.xuan.server.utils.IpUtils;

import java.time.LocalDateTime;
import java.util.List;

/**
 * 操作日志服务实现
 */
@Service("operationLogService")
@RequiredArgsConstructor
public class OperationLogServiceImpl extends ServiceImpl<OperationLogMapper, OperationLog> implements OperationLogService {

    private final OperationLogMapper operationLogMapper;

    /**
     * 按操作时间和 ID 倒序分页，保留事件发生时的审计字段
     *
     * @param operationLogQueryDTO 分页和筛选条件
     * @return 操作日志分页结果
     */
    @Override
    public PageResult<OperationLogVO> getOperationLogPage(OperationLogQueryDTO operationLogQueryDTO) {
        Long userId = operationLogQueryDTO.getUserId();
        Integer success = operationLogQueryDTO.getSuccess();
        String action = operationLogQueryDTO.getAction();
        String targetType = operationLogQueryDTO.getTargetType();
        String targetId = normalizeTargetId(operationLogQueryDTO.getTargetId());
        Page<OperationLog> page = new Page<>(operationLogQueryDTO.getPageNum(), operationLogQueryDTO.getPageSize());
        lambdaQuery()
                .ge(OperationLog::getOperationTime, operationLogQueryDTO.getStartTime())
                .lt(OperationLog::getOperationTime, operationLogQueryDTO.getEndTime())
                .eq(userId != null, OperationLog::getUserId, userId)
                .eq(success != null, OperationLog::getSuccess, success)
                .eq(StrUtil.isNotBlank(action), OperationLog::getAction, action)
                .eq(StrUtil.isNotBlank(targetType), OperationLog::getTargetType, targetType)
                .eq(StrUtil.isNotBlank(targetId), OperationLog::getTargetId, targetId)
                .orderByDesc(OperationLog::getOperationTime, OperationLog::getId)
                .page(page);
        List<OperationLogVO> rows = BeanUtil.copyToList(page.getRecords(), OperationLogVO.class);
        return new PageResult<>(page.getTotal(), rows);
    }

    /**
     * 目标按正数业务 ID 或规范化 IP 精确匹配
     *
     * @param targetId 操作目标标识
     * @return 日志中保存的目标文本，空白表示不限
     * @throws BusinessException 目标标识格式错误
     */
    private String normalizeTargetId(String targetId) {
        if (StrUtil.isBlank(targetId)) {
            return null;
        }
        String target = targetId.strip();
        if (target.contains(".") || target.contains(":")) {
            return IpUtils.normalize(target);
        }
        Long businessId = Convert.toLong(target);
        if (businessId == null || businessId <= 0 || !businessId.toString().equals(target)) {
            throw new BusinessException(400, "操作目标标识无效");
        }
        return target;
    }

    /**
     * 按 ID 查询单条操作日志
     *
     * @param operationLogId 操作日志 ID
     * @return 操作日志详情
     * @throws BusinessException 操作日志不存在
     */
    @Override
    public OperationLogVO getOperationLogDetail(Long operationLogId) {
        OperationLog operationLog = getById(operationLogId);
        if (operationLog == null) {
            throw new BusinessException(404, "操作日志不存在");
        }
        return BeanUtil.copyProperties(operationLog, OperationLogVO.class);
    }

    /**
     * 按事件时间从早到晚清理一批操作日志
     *
     * @param cutoff    截止时间，不包含
     * @param batchSize 单批清理上限
     * @return 实际删除条数
     */
    @Override
    public int deleteExpiredOperationLogs(LocalDateTime cutoff, int batchSize) {
        List<Long> operationLogIds = lambdaQuery()
                .select(OperationLog::getId)
                .lt(OperationLog::getOperationTime, cutoff)
                .orderByAsc(OperationLog::getOperationTime, OperationLog::getId)
                .last("LIMIT " + batchSize)
                .list()
                .stream()
                .map(OperationLog::getId)
                .toList();
        if (operationLogIds.isEmpty()) {
            return 0;
        }
        return operationLogMapper.deleteByIds(operationLogIds);
    }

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
