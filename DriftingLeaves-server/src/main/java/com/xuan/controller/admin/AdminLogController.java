package com.xuan.controller.admin;

import cn.dev33.satoken.annotation.SaCheckPermission;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.xuan.annotation.OperationLog;
import com.xuan.dto.system.LogQueryDTO;
import com.xuan.enumeration.OperationType;
import com.xuan.result.Result;
import com.xuan.service.system.IOperationLogService;
import com.xuan.vo.system.LogDetailVO;
import com.xuan.vo.system.LogTypeVO;
import com.xuan.vo.system.LogVO;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.hibernate.validator.constraints.UniqueElements;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.ModelAttribute;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

/**
 * 管理端操作日志查询和清理接口
 */
@Slf4j
@RestController
@RequestMapping("/admin/logs")
@RequiredArgsConstructor
public class AdminLogController {

    private final IOperationLogService operationLogService;

    /**
     * 查询操作类型筛选项
     *
     * @return 操作类型码和中文名称
     */
    @GetMapping("/types")
    @SaCheckPermission("sys:log:query")
    public Result<List<LogTypeVO>> listLogTypes() {
        log.debug("查询操作日志类型");
        return Result.ok(operationLogService.listLogTypes());
    }

    /**
     * 分页查询操作日志
     *
     * @param queryDTO 日志筛选和分页参数
     * @return 操作日志分页结果
     */
    @GetMapping
    @SaCheckPermission("sys:log:query")
    public Result<Page<LogVO>> pageLogs(@Valid @ModelAttribute LogQueryDTO queryDTO) {
        log.debug("分页查询操作日志，页码={}，每页条数={}", queryDTO.getPage(), queryDTO.getPageSize());
        return Result.ok(operationLogService.pageLogs(queryDTO));
    }

    /**
     * 查看日志详情及允许展示的参数
     *
     * @param logId 操作日志 ID
     * @return 操作日志详情
     */
    @GetMapping("/{logId}")
    @SaCheckPermission("sys:log:query")
    public Result<LogDetailVO> getLogById(
            @PathVariable @Pattern(regexp = "[1-9][0-9]{0,18}") @Max(Long.MAX_VALUE) String logId) {
        log.debug("查询操作日志详情，日志 ID={}", logId);
        return Result.ok(operationLogService.getLogById(Long.valueOf(logId)));
    }

    /**
     * 清理一条或多条指定的操作日志
     *
     * @param ids 以逗号分隔的日志 ID 列表
     * @return 操作结果
     */
    @DeleteMapping
    @SaCheckPermission("sys:log:delete")
    @OperationLog(value = OperationType.DELETE, target = "sys:log", targetId = "#ids")
    public Result<Void> batchDeleteLogs(
            @RequestParam @Size(min = 1, max = 100) @UniqueElements
            List<@Pattern(regexp = "[1-9][0-9]{0,18}") @Max(Long.MAX_VALUE) String> ids) {
        operationLogService.batchDeleteLogs(ids.stream().map(Long::valueOf).toList());
        log.info("清理操作日志成功，数量={}", ids.size());
        return Result.ok(null);
    }
}
