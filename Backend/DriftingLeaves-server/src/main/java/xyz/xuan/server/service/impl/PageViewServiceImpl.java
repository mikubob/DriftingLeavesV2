package xyz.xuan.server.service.impl;

import cn.dev33.satoken.SaManager;
import cn.dev33.satoken.stp.StpLogic;
import cn.dev33.satoken.stp.StpUtil;
import cn.hutool.core.bean.BeanUtil;
import cn.hutool.core.convert.Convert;
import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.baomidou.mybatisplus.spring.service.impl.ServiceImpl;
import jakarta.servlet.http.HttpServletRequest;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import xyz.xuan.common.constants.AuthConstants;
import xyz.xuan.common.exception.BusinessException;
import xyz.xuan.common.result.PageResult;
import xyz.xuan.common.utils.AddressUtils;
import xyz.xuan.common.utils.OriginUtils;
import xyz.xuan.pojo.dto.PageQuery;
import xyz.xuan.pojo.dto.PageViewDTO;
import xyz.xuan.pojo.dto.admin.PageViewQueryDTO;
import xyz.xuan.pojo.dto.admin.StatisticsQueryDTO;
import xyz.xuan.pojo.dto.blog.ArticleReader;
import xyz.xuan.pojo.entity.PageView;
import xyz.xuan.pojo.enums.SiteEnum;
import xyz.xuan.pojo.vo.admin.PageViewVO;
import xyz.xuan.pojo.vo.admin.StatisticsVO;
import xyz.xuan.server.mapper.PageViewMapper;
import xyz.xuan.server.properties.WebsiteProperties;
import xyz.xuan.server.service.PageViewService;
import xyz.xuan.server.service.VisitorService;
import xyz.xuan.server.utils.BrowserUtils;
import xyz.xuan.server.utils.IpUtils;

import java.time.Clock;
import java.time.LocalDateTime;

/**
 * 页面访问记录服务实现
 */
@Service("pageViewService")
@RequiredArgsConstructor
public class PageViewServiceImpl extends ServiceImpl<PageViewMapper, PageView> implements PageViewService {

    private static final int CLEAR_BATCH_SIZE = 500;

    private final PageViewMapper pageViewMapper;
    private final VisitorService visitorService;
    private final WebsiteProperties websiteProperties;
    private final HttpServletRequest request;
    private final Clock clock;

    /**
     * 更新访客并新增访问明细，只关联本次请求的博客登录身份
     *
     * @param pageViewDTO 页面访问参数
     * @param articleId   服务端确认的文章 ID，普通页面为空
     */
    @Override
    @Transactional
    public void recordPageView(PageViewDTO pageViewDTO, Long articleId) {
        // 同源文章详情 GET 可不带 Origin，普通页面上报始终校验来源。
        String origin = request.getHeader("Origin");
        if (articleId == null || origin != null) {
            boolean originMatched = OriginUtils.matches(websiteProperties.getSiteUrl(pageViewDTO.getSite()), origin);
            if (!originMatched) {
                throw new BusinessException(403, "访问来源与站点不符");
            }
        }

        String clientIp = IpUtils.getClientIp(request);
        LocalDateTime viewTime = LocalDateTime.now(clock);
        Long visitorId = visitorService.recordVisit(pageViewDTO, clientIp, viewTime);

        AddressUtils.Region region = AddressUtils.getRegion(IpUtils.toBytes(clientIp));
        BrowserUtils.ClientInfo clientInfo = BrowserUtils.parseClientInfo(request);
        PageView pageView = BeanUtil.copyProperties(pageViewDTO, PageView.class);
        pageView.setVisitorId(visitorId);
        pageView.setArticleId(articleId);
        pageView.setViewTime(viewTime);
        pageView.setUserId(Convert.toLong(StpUtil.getLoginIdDefaultNull()));
        pageView.setCountry(region.getCountry());
        pageView.setProvince(region.getProvince());
        pageView.setCity(region.getCity());
        pageView.setBrowser(clientInfo.getBrowser());
        pageView.setDeviceType(clientInfo.getDeviceType());

        boolean saved = save(pageView);
        if (!saved) {
            throw new BusinessException(500, "访问记录保存失败");
        }
    }

    /**
     * 后台入口已鉴权，查看他人的私密文章另需全站详情权限
     *
     * @return 当前后台账号的文章阅读范围
     */
    private ArticleReader getAdminReader() {
        StpLogic admin = SaManager.getStpLogic(AuthConstants.ADMIN_LOGIN_TYPE);
        boolean canReadPrivate = admin.hasPermission(AuthConstants.ARTICLE_DETAILS);
        return new ArticleReader(admin.getLoginIdAsLong(), canReadPrivate);
    }

    /**
     * 在同一事务内按区间和各分组分别统计独立访客，仅博客查询文章排行
     *
     * @param statisticsQueryDTO 站点和时间范围
     * @return 分站访问统计
     */
    @Override
    @Transactional(readOnly = true)
    public StatisticsVO getStatistics(StatisticsQueryDTO statisticsQueryDTO) {
        StatisticsVO statistics = pageViewMapper.selectTotals(statisticsQueryDTO);
        statistics.setSite(statisticsQueryDTO.getSite());
        statistics.setTrend(pageViewMapper.selectTrend(statisticsQueryDTO));
        statistics.setRegions(pageViewMapper.selectRegions(statisticsQueryDTO));
        statistics.setReferrers(pageViewMapper.selectReferrers(statisticsQueryDTO));
        if (statisticsQueryDTO.getSite() == SiteEnum.BLOG) {
            ArticleReader reader = getAdminReader();
            statistics.setArticles(pageViewMapper.selectArticleRanking(statisticsQueryDTO, reader));
        }
        return statistics;
    }

    /**
     * 按时间倒序查询访问明细，私密文章按后台阅读范围展示
     *
     * @param pageQuery        分页参数
     * @param pageViewQueryDTO 访问筛选条件
     * @return 访问明细分页结果
     */
    @Override
    public PageResult<PageViewVO> getPageViewPage(PageQuery pageQuery, PageViewQueryDTO pageViewQueryDTO) {
        ArticleReader reader = getAdminReader();
        Page<PageViewVO> page = new Page<>(pageQuery.getPageNum(), pageQuery.getPageSize());
        Page<PageViewVO> views = pageViewMapper.selectPageViewPage(page, pageViewQueryDTO, reader);
        return PageResult.from(views);
    }

    /**
     * 按站点逐批删除截止时间前的访问记录，保留文章累计阅读量
     *
     * @param site   访问站点
     * @param cutoff 截止时间，不包含
     */
    @Override
    @Transactional
    public void clearPageViews(SiteEnum site, LocalDateTime cutoff) {
        LambdaQueryWrapper<PageView> expiredViews = Wrappers.<PageView>lambdaQuery()
                .eq(PageView::getSite, site)
                .lt(PageView::getViewTime, cutoff)
                .last("LIMIT " + CLEAR_BATCH_SIZE);

        int deleted;
        do {
            deleted = pageViewMapper.delete(expiredViews);
        } while (deleted == CLEAR_BATCH_SIZE);
    }
}
