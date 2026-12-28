package com.xuan.service.stats.impl;

import cn.hutool.core.bean.BeanUtil;
import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.core.metadata.IPage;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.xuan.dto.stats.PageViewQueryDTO;
import com.xuan.entity.stats.BlogPageView;
import com.xuan.mapper.stats.PageViewMapper;
import com.xuan.security.authorization.SaTokenAuthorization;
import com.xuan.service.stats.IPageViewService;
import com.xuan.utils.LikeUtil;
import com.xuan.vo.stats.ViewVO;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Isolation;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

import java.time.LocalDateTime;
import java.util.List;

/**
 * 管理端浏览明细服务，历史记录不依赖关联对象仍然存在。
 */
@Service
@RequiredArgsConstructor
public class PageViewServiceImpl implements IPageViewService {

    private final SaTokenAuthorization saTokenAuthorization;
    private final PageViewMapper pageViewMapper;

    /**
     * 按本地时刻查询明细，未指定关联时也返回匿名和已解绑记录。
     *
     * @param pageViewQueryDTO 关联、站点、路径、来源和时间条件
     * @return 按访问时间和明细 ID 倒序的分页
     */
    @Override
    public IPage<ViewVO> pageViews(PageViewQueryDTO pageViewQueryDTO) {
        // 1. 结束时刻不计入本次查询，路径和来源中的通配符按字面匹配。
        saTokenAuthorization.requireAdminAll("blog:view:query");
        LocalDateTime begin = pageViewQueryDTO.getBegin();
        LocalDateTime end = pageViewQueryDTO.getEnd();
        if (begin != null && end != null && !begin.isBefore(end)) {
            throw new IllegalArgumentException("结束时刻须晚于起始时刻");
        }
        String pagePath = LikeUtil.escape(pageViewQueryDTO.getPagePath());
        String referer = LikeUtil.escape(pageViewQueryDTO.getReferer());

        // 2. 直接查明细表，按响应字段返回访问时的快照。
        Long visitorId = pageViewQueryDTO.getVisitorId();
        Long userId = pageViewQueryDTO.getUserId();
        Long articleId = pageViewQueryDTO.getArticleId();
        Page<BlogPageView> page = new Page<>(pageViewQueryDTO.getPage(), pageViewQueryDTO.getPageSize());
        pageViewMapper.selectPage(page, new LambdaQueryWrapper<BlogPageView>()
                .eq(visitorId != null, BlogPageView::getVisitorId, visitorId)
                .eq(userId != null, BlogPageView::getUserId, userId)
                .eq(articleId != null, BlogPageView::getArticleId, articleId)
                .eq(pageViewQueryDTO.getSiteCode() != null, BlogPageView::getSiteCode, pageViewQueryDTO.getSiteCode())
                .like(pagePath != null, BlogPageView::getPagePath, pagePath)
                .like(referer != null, BlogPageView::getReferer, referer)
                .ge(begin != null, BlogPageView::getViewTime, begin)
                .lt(end != null, BlogPageView::getViewTime, end)
                .orderByDesc(BlogPageView::getViewTime, BlogPageView::getViewId));
        return page.convert(pageView -> BeanUtil.copyProperties(pageView, ViewVO.class));
    }

    /**
     * 按实际删除数核齐目标，保留访客资料和文章累计阅读量。
     *
     * @param pageViewIds 要清理的明细 ID 列表
     */
    @Override
    @Transactional(isolation = Isolation.READ_COMMITTED)
    public void batchDeletePageViews(List<Long> pageViewIds) {
        saTokenAuthorization.requireAdminAll("blog:view:delete");
        if (pageViewIds.isEmpty()) {
            throw new IllegalArgumentException("请选择浏览记录");
        }
        if (pageViewMapper.deleteByIds(pageViewIds) != pageViewIds.size()) {
            throw new ResponseStatusException(HttpStatus.NOT_FOUND, "浏览记录不存在");
        }
    }
}
