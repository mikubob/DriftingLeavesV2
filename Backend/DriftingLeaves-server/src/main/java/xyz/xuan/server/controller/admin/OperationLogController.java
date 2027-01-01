package xyz.xuan.server.controller.admin;

import cn.dev33.satoken.annotation.SaCheckPermission;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Positive;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import xyz.xuan.common.constants.AuthConstants;
import xyz.xuan.common.result.PageResult;
import xyz.xuan.common.result.ResponseResult;
import xyz.xuan.pojo.dto.admin.OperationLogQueryDTO;
import xyz.xuan.pojo.vo.admin.OperationLogVO;
import xyz.xuan.server.service.OperationLogService;

/**
 * 操作日志接口
 */
@RestController
@RequestMapping("/admin/operation-logs")
@RequiredArgsConstructor
public class OperationLogController {

    private final OperationLogService operationLogService;

    /**
     * 按时间范围和筛选条件分页查询操作日志
     *
     * @param operationLogQueryDTO 分页和筛选条件
     * @return 操作日志分页结果
     */
    @GetMapping
    @SaCheckPermission(type = AuthConstants.ADMIN_LOGIN_TYPE, value = "log:operation:list")
    public ResponseResult<PageResult<OperationLogVO>> getOperationLogPage(@Valid OperationLogQueryDTO operationLogQueryDTO) {
        return ResponseResult.ok(operationLogService.getOperationLogPage(operationLogQueryDTO));
    }

    /**
     * 查询操作日志详情
     *
     * @param id 操作日志 ID
     * @return 操作日志详情
     */
    @GetMapping("/{id}")
    @SaCheckPermission(type = AuthConstants.ADMIN_LOGIN_TYPE, value = "log:operation:details")
    public ResponseResult<OperationLogVO> getOperationLogDetail(@PathVariable @Positive Long id) {
        return ResponseResult.ok(operationLogService.getOperationLogDetail(id));
    }
}
