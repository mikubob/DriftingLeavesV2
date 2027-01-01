package xyz.xuan.server.controller.admin;

import cn.dev33.satoken.annotation.SaCheckPermission;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import xyz.xuan.common.constants.AuthConstants;
import xyz.xuan.common.result.PageResult;
import xyz.xuan.common.result.ResponseResult;
import xyz.xuan.pojo.dto.PageQuery;
import xyz.xuan.pojo.dto.admin.PageViewQueryDTO;
import xyz.xuan.pojo.enums.OperationType;
import xyz.xuan.pojo.enums.SiteEnum;
import xyz.xuan.pojo.vo.admin.PageViewVO;
import xyz.xuan.server.annotation.LogOperation;
import xyz.xuan.server.service.PageViewService;

import java.time.LocalDateTime;

/**
 * 访问记录管理接口
 */
@RestController("adminPageViewController")
@RequestMapping("/admin/page-views")
@RequiredArgsConstructor
public class PageViewController {

    private final PageViewService pageViewService;

    /**
     * 按站点、时间、访客和文章分页查询访问明细
     *
     * @param pageQuery        分页参数
     * @param pageViewQueryDTO 筛选条件
     * @return 访问记录分页结果
     */
    @GetMapping
    @SaCheckPermission(type = AuthConstants.ADMIN_LOGIN_TYPE, value = "traffic:page-view:list")
    public ResponseResult<PageResult<PageViewVO>> getPageViewPage(@Valid PageQuery pageQuery,
                                                                  @Valid PageViewQueryDTO pageViewQueryDTO) {
        return ResponseResult.ok(pageViewService.getPageViewPage(pageQuery, pageViewQueryDTO));
    }

    /**
     * 清理单个站点指定时间前的访问记录
     *
     * @param site   访问站点
     * @param cutoff 截止时间，不包含
     * @return 清理结果
     */
    @DeleteMapping
    @SaCheckPermission(type = AuthConstants.ADMIN_LOGIN_TYPE, value = "traffic:page-view:clear")
    @LogOperation(action = OperationType.CLEAN, targetType = "页面访问记录")
    public ResponseResult<Void> clearPageViews(@RequestParam SiteEnum site, @RequestParam LocalDateTime cutoff) {
        pageViewService.clearPageViews(site, cutoff);
        return ResponseResult.ok();
    }
}
