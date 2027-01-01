package xyz.xuan.server.controller.admin;

import cn.dev33.satoken.annotation.SaCheckPermission;
import cn.dev33.satoken.annotation.SaMode;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import xyz.xuan.common.constants.AuthConstants;
import xyz.xuan.common.result.ResponseResult;
import xyz.xuan.pojo.dto.admin.StatisticsQueryDTO;
import xyz.xuan.pojo.vo.admin.PendingReviewVO;
import xyz.xuan.pojo.vo.admin.StatisticsVO;
import xyz.xuan.server.service.PageViewService;
import xyz.xuan.server.service.PendingReviewService;

/**
 * 分站统计和后台首页待审数接口
 */
@RestController
@RequestMapping("/admin/statistics")
@RequiredArgsConstructor
public class StatisticsController {

    private final PageViewService pageViewService;
    private final PendingReviewService pendingReviewService;

    /**
     * 查询指定站点的访问概览、趋势、分布和文章排行
     *
     * @param statisticsQueryDTO 站点和时间范围
     * @return 分站访问统计
     */
    @GetMapping
    @SaCheckPermission(type = AuthConstants.ADMIN_LOGIN_TYPE, value = "traffic:statistics:view")
    public ResponseResult<StatisticsVO> getStatistics(@Valid StatisticsQueryDTO statisticsQueryDTO) {
        return ResponseResult.ok(pageViewService.getStatistics(statisticsQueryDTO));
    }

    /**
     * 查询当前账号有权审核的项目
     *
     * @return 各项目待审数
     */
    @GetMapping("/pending")
    @SaCheckPermission(type = AuthConstants.ADMIN_LOGIN_TYPE, mode = SaMode.OR,
            value = {AuthConstants.ARTICLE_REVIEW, AuthConstants.COMMENT_REVIEW,
                    AuthConstants.GUESTBOOK_REVIEW, AuthConstants.FRIEND_LINK_REVIEW})
    public ResponseResult<PendingReviewVO> getPendingReviews() {
        return ResponseResult.ok(pendingReviewService.getPendingReviews());
    }
}
