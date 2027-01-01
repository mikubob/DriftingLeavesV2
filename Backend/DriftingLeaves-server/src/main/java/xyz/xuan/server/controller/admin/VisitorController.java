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
import xyz.xuan.pojo.dto.admin.VisitorQueryDTO;
import xyz.xuan.pojo.vo.admin.VisitorDetailVO;
import xyz.xuan.pojo.vo.admin.VisitorVO;
import xyz.xuan.server.service.VisitorService;

/**
 * 访客管理接口
 */
@RestController
@RequestMapping("/admin/visitors")
@RequiredArgsConstructor
public class VisitorController {

    private final VisitorService visitorService;

    /**
     * 分页查询访客
     *
     * @param visitorQueryDTO 分页和筛选条件
     * @return 访客分页结果
     */
    @GetMapping
    @SaCheckPermission(type = AuthConstants.ADMIN_LOGIN_TYPE, value = "traffic:visitor:list")
    public ResponseResult<PageResult<VisitorVO>> getVisitorPage(@Valid VisitorQueryDTO visitorQueryDTO) {
        return ResponseResult.ok(visitorService.getVisitorPage(visitorQueryDTO));
    }

    /**
     * 查询访客标识和最近访问 IP
     *
     * @param id 访客 ID
     * @return 访客详情
     */
    @GetMapping("/{id}")
    @SaCheckPermission(type = AuthConstants.ADMIN_LOGIN_TYPE, value = "traffic:visitor:details")
    public ResponseResult<VisitorDetailVO> getVisitorDetail(@PathVariable @Positive Long id) {
        return ResponseResult.ok(visitorService.getVisitorDetail(id));
    }
}
