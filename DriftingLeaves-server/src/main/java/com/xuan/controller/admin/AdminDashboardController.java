package com.xuan.controller.admin;

import com.xuan.dto.stats.ReviewQueueQueryDTO;
import com.xuan.result.Result;
import com.xuan.service.stats.IDashboardService;
import com.xuan.vo.stats.DashboardVO;
import com.xuan.vo.stats.ReviewQueueVO;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.ModelAttribute;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * 管理网页和 Android 共用的工作台与待审预览。
 */
@Slf4j
@RestController
@RequestMapping("/admin")
@RequiredArgsConstructor
public class AdminDashboardController {

    private final IDashboardService dashboardService;

    /**
     * 查询工作台摘要和提醒窗口。
     *
     * @return 当前账号有权查看的指标
     */
    @GetMapping("/dashboard")
    public Result<DashboardVO> getDashboard() {
        log.debug("查询工作台摘要");
        return Result.ok(dashboardService.getDashboard());
    }

    /**
     * 分页查询待审队列。
     *
     * @param reviewQueueQueryDTO 队列类型和分页参数
     * @return 有效范围、审核权限和预览分页
     */
    @GetMapping("/review-queue")
    public Result<ReviewQueueVO> pageReviewQueue(@Valid @ModelAttribute ReviewQueueQueryDTO reviewQueueQueryDTO) {
        log.debug("查询待审队列，页码={}，每页条数={}", reviewQueueQueryDTO.getPage(), reviewQueueQueryDTO.getPageSize());
        return Result.ok(dashboardService.pageReviewQueue(reviewQueueQueryDTO));
    }
}
