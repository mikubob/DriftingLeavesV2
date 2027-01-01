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
import xyz.xuan.pojo.dto.admin.LoginLogQueryDTO;
import xyz.xuan.pojo.vo.admin.LoginLogVO;
import xyz.xuan.server.service.LoginLogService;

/**
 * 登录日志接口
 */
@RestController
@RequestMapping("/admin/login-logs")
@RequiredArgsConstructor
public class LoginLogController {

    private final LoginLogService loginLogService;

    /**
     * 按时间范围和筛选条件分页查询登录日志
     *
     * @param loginLogQueryDTO 分页和筛选条件
     * @return 登录日志分页结果
     */
    @GetMapping
    @SaCheckPermission(type = AuthConstants.ADMIN_LOGIN_TYPE, value = "log:login:list")
    public ResponseResult<PageResult<LoginLogVO>> getLoginLogPage(@Valid LoginLogQueryDTO loginLogQueryDTO) {
        return ResponseResult.ok(loginLogService.getLoginLogPage(loginLogQueryDTO));
    }

    /**
     * 查询登录日志详情
     *
     * @param id 登录日志 ID
     * @return 登录日志详情
     */
    @GetMapping("/{id}")
    @SaCheckPermission(type = AuthConstants.ADMIN_LOGIN_TYPE, value = "log:login:details")
    public ResponseResult<LoginLogVO> getLoginLogDetail(@PathVariable @Positive Long id) {
        return ResponseResult.ok(loginLogService.getLoginLogDetail(id));
    }
}
