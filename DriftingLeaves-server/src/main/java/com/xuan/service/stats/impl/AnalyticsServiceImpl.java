package com.xuan.service.stats.impl;

import cn.hutool.crypto.digest.DigestUtil;
import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.xuan.dto.stats.PageViewCreateDTO;
import com.xuan.entity.article.BlogArticle;
import com.xuan.entity.stats.BlogPageView;
import com.xuan.entity.stats.BlogVisitor;
import com.xuan.integration.geo.IpRegionResolver;
import com.xuan.mapper.article.ArticleMapper;
import com.xuan.mapper.stats.PageViewMapper;
import com.xuan.mapper.stats.VisitorMapper;
import com.xuan.mapper.system.UserMapper;
import com.xuan.properties.SiteProperties;
import com.xuan.resolver.SiteOriginResolver;
import com.xuan.security.session.SessionCredentials;
import com.xuan.service.stats.IAnalyticsService;
import com.xuan.service.system.IRateLimitService;
import com.xuan.utils.UrlUtil;
import com.xuan.vo.stats.TrackingVO;
import jakarta.servlet.http.HttpServletRequest;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Isolation;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

import java.net.URI;
import java.time.Clock;
import java.time.LocalDateTime;
import java.time.temporal.ChronoUnit;
import java.util.Map;

/**
 * 页面浏览采集服务实现类。
 */
@Service
@RequiredArgsConstructor
public class AnalyticsServiceImpl implements IAnalyticsService {

    private final PageViewMapper pageViewMapper;
    private final SiteProperties siteProperties;
    private final SiteOriginResolver siteOriginResolver;
    private final SessionCredentials sessionCredentials;
    private final IRateLimitService rateLimitService;
    private final ArticleMapper articleMapper;
    private final VisitorMapper visitorMapper;
    private final UserMapper userMapper;
    private final IpRegionResolver ipRegionResolver;
    private final Clock databaseClock;

    /**
     * 更新访客资料并保存一次页面浏览，不修改文章阅读量。
     *
     * @param pageViewCreateDTO 页面浏览参数
     * @param request 当前请求
     * @return 浏览采集结果
     */
    @Override
    @Transactional(isolation = Isolation.READ_COMMITTED)
    public TrackingVO recordPageView(PageViewCreateDTO pageViewCreateDTO, HttpServletRequest request) {
        // 1. 核对站点和路径，账号只从博客会话读取。
        String siteCode = pageViewCreateDTO.getSiteCode();
        String path = siteOriginResolver.checkPath(request, siteCode, pageViewCreateDTO.getPagePath());
        String referer = cleanReferer(pageViewCreateDTO.getReferer());
        Long userId = sessionCredentials.trackingUserId(siteCode, request);
        String fingerprint = pageViewCreateDTO.getFingerprint();
        rateLimitService.consumeTokensPerMinute("analytics:fingerprint:" + DigestUtil.sha256Hex(fingerprint), 30);
        if (userId != null) {
            rateLimitService.consumeTokensPerMinute("analytics:user:" + userId, 60);
        }
        LocalDateTime now = LocalDateTime.now(databaseClock).truncatedTo(ChronoUnit.MILLIS);
        Long articleId = resolveArticleId(pageViewCreateDTO, path, now);

        // 2. 由容器取得访问地址，按数据库字段长度限制设备信息。
        String ip = ipRegionResolver.getClientIp(request);
        Map<String, String> geo = ipRegionResolver.getGeoInfo(ip);
        String agent = request.getHeader(HttpHeaders.USER_AGENT);
        if (agent != null) {
            agent = agent.codePoints().filter(c -> !Character.isISOControl(c)).limit(1024)
                    .collect(StringBuilder::new, StringBuilder::appendCodePoint, StringBuilder::append).toString();
        }

        // 3. 写入前确认账号仍在。如果已经查不到账号，这次浏览按匿名访问记录。
        if (userId != null) {
            userId = userMapper.findHistoryUserId(userId);
        }

        // 4. 依靠唯一指纹合并并发访问，明细写入失败时一并回滚。
        visitorMapper.saveVisit(BlogVisitor.builder()
                .fingerprint(fingerprint)
                .ipAddress(ip)
                .userAgent(agent)
                .country(geo.get("country"))
                .province(geo.get("province"))
                .city(geo.get("city"))
                .firstVisitTime(now)
                .lastVisitTime(now)
                .build());

        // 5. 合并可能没有改动字段。按读已提交回读，才能看到查账号或文章后才入库的同一访客。
        BlogVisitor visitor = visitorMapper.selectOne(new LambdaQueryWrapper<BlogVisitor>()
                .select(BlogVisitor::getVisitorId)
                .eq(BlogVisitor::getFingerprint, fingerprint));
        if (visitor == null) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "访客记录已变化，请重试");
        }
        pageViewMapper.insert(BlogPageView.builder()
                .visitorId(visitor.getVisitorId())
                .userId(userId)
                .articleId(articleId)
                .siteCode(siteCode)
                .pagePath(path)
                .pageTitle(pageViewCreateDTO.getPageTitle())
                .referer(referer)
                .ipAddress(ip)
                .userAgent(agent)
                .viewTime(now)
                .build());
        return new TrackingVO(true);
    }

    /**
     * 按博客详情页路径核对公开文章，其他页面禁止指定文章 ID。
     *
     * @param pageViewCreateDTO 浏览采集参数
     * @param path 已校验的页面路径
     * @param now 本次访问时间
     * @return 文章 ID，非文章页面为空
     */
    private Long resolveArticleId(PageViewCreateDTO pageViewCreateDTO, String path, LocalDateTime now) {
        // 1. 从博客文章路径解析别名，其他页面不关联文章。
        String prefix = siteProperties.prefix("blog") + "/articles/";
        Long articleId = null;
        if ("blog".equals(pageViewCreateDTO.getSiteCode()) && path.startsWith(prefix)) {
            String slug = path.substring(prefix.length());
            if (slug.length() > 200 || !slug.matches("[A-Za-z0-9]+(?:-[A-Za-z0-9]+)*")) {
                throw new IllegalArgumentException("文章路径不合法");
            }

            // 2. 未发布、非公开、已删除和定时待发布的文章都不能关联浏览记录。
            BlogArticle article = articleMapper.selectOne(new LambdaQueryWrapper<BlogArticle>()
                    .select(BlogArticle::getArticleId)
                    .eq(BlogArticle::getSlug, slug)
                    .eq(BlogArticle::getStatus, 1)
                    .eq(BlogArticle::getVisibility, 1)
                    .isNull(BlogArticle::getDeletedAt)
                    .le(BlogArticle::getPublishTime, now));
            if (article == null) {
                throw new ResponseStatusException(HttpStatus.NOT_FOUND, "文章不存在");
            }
            articleId = article.getArticleId();
        }

        // 3. 客户端提供的文章 ID 只能用于核对，不能覆盖按路径查到的结果。
        if (pageViewCreateDTO.getArticleId() != null
                && !pageViewCreateDTO.getArticleId().equals(String.valueOf(articleId))) {
            throw new IllegalArgumentException("文章 ID 与页面路径不一致");
        }
        return articleId;
    }

    /**
     * 清除来源页中的查询参数和片段，避免保存凭据。
     *
     * @param referer 原始来源地址
     * @return 可写入浏览明细的地址
     */
    private String cleanReferer(String referer) {
        if (referer == null) {
            return null;
        }
        if (!UrlUtil.isWebUrl(URI.create(referer))) {
            throw new IllegalArgumentException("来源地址不合法");
        }
        return referer.split("[?#]", 2)[0];
    }
}
