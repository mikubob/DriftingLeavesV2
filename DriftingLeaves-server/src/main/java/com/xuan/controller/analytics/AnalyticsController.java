package com.xuan.controller.analytics;

import com.xuan.annotation.RateLimit;
import com.xuan.dto.OnlineTicketDTO;
import com.xuan.dto.PageViewCreateDTO;
import com.xuan.result.Result;
import com.xuan.service.stats.IAnalyticsService;
import com.xuan.service.stats.IOnlineService;
import com.xuan.service.stats.IVisitorService;
import com.xuan.vo.stats.OnlineTicketVO;
import com.xuan.vo.stats.TrackingVO;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RestController;

import java.util.concurrent.TimeUnit;

/**
 * 三站访问采集接口。
 */
@Slf4j
@RestController
@RequiredArgsConstructor
public class AnalyticsController {

    private final IOnlineService onlineService;
    private final IAnalyticsService analyticsService;
    private final IVisitorService visitorService;

    /**
     * 上报博客或管理网页遇到的未知路由。
     *
     * @param request 用于核对来源和客户端地址的请求
     * @return 操作结果
     */
    @PostMapping("/security/not-found")
    public Result<Void> reportMissingPath(HttpServletRequest request) {
        visitorService.reportMissingPath(request);
        log.info("已记录网页未知路由");
        return Result.ok(null);
    }

    /**
     * 记录页面浏览。
     *
     * @param pageViewCreateDTO 浏览采集参数
     * @param request 当前请求
     * @return 采集结果
     */
    @PostMapping("/analytics/page-views")
    @RateLimit(tokens = 60, burstCapacity = 60, timeUnit = TimeUnit.MINUTES)
    public Result<TrackingVO> recordPageView(
            @Valid @RequestBody PageViewCreateDTO pageViewCreateDTO,
            HttpServletRequest request) {
        log.debug("记录页面浏览，站点={}", pageViewCreateDTO.getSiteCode());
        return Result.ok(analyticsService.recordPageView(pageViewCreateDTO, request));
    }

    /**
     * 签发一次性在线票据。
     *
     * @param onlineTicketDTO 在线票据申请参数
     * @param request 当前请求
     * @return 票据和有效秒数
     */
    @PostMapping("/analytics/online-tickets")
    @RateLimit(tokens = 120, burstCapacity = 120, timeUnit = TimeUnit.MINUTES)
    public Result<OnlineTicketVO> issueOnlineTicket(
            @Valid @RequestBody OnlineTicketDTO onlineTicketDTO,
            HttpServletRequest request) {
        log.debug("签发一次性在线票据，站点={}", onlineTicketDTO.getSiteCode());
        return Result.ok(onlineService.issueOnlineTicket(onlineTicketDTO, request));
    }
}
