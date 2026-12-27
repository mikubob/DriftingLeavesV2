package com.xuan.service.stats;

import com.baomidou.mybatisplus.spring.service.IService;
import com.xuan.dto.stats.PageViewCreateDTO;
import com.xuan.entity.stats.BlogPageView;
import com.xuan.vo.stats.TrackingVO;
import jakarta.servlet.http.HttpServletRequest;

/**
 * 页面浏览采集服务接口。
 */
public interface IAnalyticsService extends IService<BlogPageView> {

    /**
     * 更新访客资料并保存一次页面浏览，不修改文章阅读量。
     *
     * @param dto 页面浏览参数
     * @param request 当前请求
     * @return 浏览采集结果
     */
    TrackingVO track(PageViewCreateDTO dto, HttpServletRequest request);
}
