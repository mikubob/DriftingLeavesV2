package xyz.xuan.server.service;

import com.baomidou.mybatisplus.spring.service.IService;
import xyz.xuan.pojo.dto.PageViewDTO;
import xyz.xuan.pojo.entity.PageView;

/**
 * 页面访问记录服务
 */
public interface PageViewService extends IService<PageView> {

    /**
     * 记录一次普通页面访问或文章阅读
     *
     * @param pageViewDTO 页面访问参数
     * @param articleId   服务端确认的文章 ID，普通页面为空
     */
    void recordPageView(PageViewDTO pageViewDTO, Long articleId);
}
