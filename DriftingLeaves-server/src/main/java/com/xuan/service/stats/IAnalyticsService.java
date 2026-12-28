package com.xuan.service.stats;

import com.xuan.dto.stats.PageViewCreateDTO;
import com.xuan.vo.stats.TrackingVO;
import jakarta.servlet.http.HttpServletRequest;

/**
 * 页面浏览采集服务接口。
 */
public interface IAnalyticsService {

    /**
     * 更新访客资料并保存一次页面浏览，不修改文章阅读量。
     *
     * @param pageViewCreateDTO 页面浏览参数
     * @param request 当前请求
     * @return 浏览采集结果
     */
    TrackingVO recordPageView(PageViewCreateDTO pageViewCreateDTO, HttpServletRequest request);
}
