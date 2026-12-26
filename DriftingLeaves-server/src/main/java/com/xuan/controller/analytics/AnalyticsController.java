package com.xuan.controller.analytics;

import com.xuan.annotation.RateLimit;
import com.xuan.dto.stats.PageViewCreateDTO;
import com.xuan.result.Result;
import com.xuan.service.stats.IAnalyticsService;
import com.xuan.vo.stats.TrackingVO;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.concurrent.TimeUnit;

/**
 * 三站访问采集接口。
 */
@Slf4j
@RestController
@RequestMapping("/analytics")
@RequiredArgsConstructor
public class AnalyticsController {

    private final IAnalyticsService analyticsService;

    /**
     * 记录页面浏览。
     *
     * @param dto 浏览采集参数
     * @param request 当前请求
     * @return 采集结果
     */
    @PostMapping("/page-views")
    @RateLimit(tokens = 60, burstCapacity = 60, timeUnit = TimeUnit.MINUTES)
    public Result<TrackingVO> track(@Valid @RequestBody PageViewCreateDTO dto, HttpServletRequest request) {
        log.debug("记录页面浏览，站点={}", dto.getSiteCode());
        return Result.ok(analyticsService.track(dto, request));
    }
}
