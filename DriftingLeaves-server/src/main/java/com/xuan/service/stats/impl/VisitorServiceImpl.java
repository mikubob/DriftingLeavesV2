package com.xuan.service.stats.impl;

import cn.hutool.core.bean.BeanUtil;
import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.core.conditions.update.LambdaUpdateWrapper;
import com.baomidou.mybatisplus.core.metadata.IPage;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.xuan.dto.PageViewQueryDTO;
import com.xuan.dto.VisitorBlockDTO;
import com.xuan.dto.VisitorQueryDTO;
import com.xuan.entity.stats.BlogPageView;
import com.xuan.entity.stats.BlogVisitor;
import com.xuan.mapper.stats.PageViewMapper;
import com.xuan.mapper.stats.VisitorMapper;
import com.xuan.security.SaTokenAuthorization;
import com.xuan.security.SiteOriginResolver;
import com.xuan.service.stats.IVisitorService;
import com.xuan.utils.IdUtil;
import com.xuan.utils.LikeUtil;
import com.xuan.vo.stats.ViewVO;
import com.xuan.vo.stats.VisitorVO;
import jakarta.servlet.http.HttpServletRequest;
import lombok.RequiredArgsConstructor;
import org.springframework.core.io.ClassPathResource;
import org.springframework.dao.DataAccessException;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.data.redis.core.script.RedisScript;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Isolation;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

import java.time.Clock;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Objects;

/**
 * 访客与浏览记录管理、封禁和未匹配路径统计。
 */
@Service
@RequiredArgsConstructor
public class VisitorServiceImpl implements IVisitorService {

    private static final String PREFIX = "drifting-leaves:security:";
    private static final RedisScript<Long> NOT_FOUND =
            RedisScript.of(new ClassPathResource("lua/not-found.lua"), Long.class);

    private final StringRedisTemplate stringRedisTemplate;
    private final SiteOriginResolver siteOriginResolver;
    private final SaTokenAuthorization saTokenAuthorization;
    private final VisitorMapper visitorMapper;
    private final PageViewMapper pageViewMapper;
    private final Clock databaseClock;

    @Override
    public Page<VisitorVO> pageVisitors(VisitorQueryDTO visitorQueryDTO) {
        saTokenAuthorization.requireAdminAll("blog:visitor:query");
        Page<VisitorVO> page = new Page<>(visitorQueryDTO.getPage(), visitorQueryDTO.getPageSize());
        return page.setRecords(visitorMapper.selectVisitors(page, visitorQueryDTO, LocalDateTime.now(databaseClock)));
    }

    @Override
    @Transactional(isolation = Isolation.READ_COMMITTED)
    public void batchDeleteVisitors(List<Long> visitorIds) {
        // 1. 直接按当前封禁状态删除，避免核对后又被封禁的访客遭到清理。
        saTokenAuthorization.requireAdminAll("blog:visitor:delete");
        IdUtil.requireIds(visitorIds);
        int deleted = visitorMapper.delete(new LambdaQueryWrapper<BlogVisitor>()
                .in(BlogVisitor::getVisitorId, visitorIds)
                .and(query -> query
                        .eq(BlogVisitor::getIsBlocked, 0)
                        .or()
                        .le(BlogVisitor::getBlockedUntil, LocalDateTime.now(databaseClock))));
        if (deleted != visitorIds.size()) {
            Long remaining = visitorMapper.selectCount(new LambdaQueryWrapper<BlogVisitor>()
                    .in(BlogVisitor::getVisitorId, visitorIds));
            if (deleted + remaining != visitorIds.size()) {
                throw new ResponseStatusException(HttpStatus.NOT_FOUND, "访客不存在");
            }
            throw new ResponseStatusException(HttpStatus.CONFLICT, "请先解除访客封禁");
        }

        // 2. 采集先合并访客再写明细。删除成功后再解绑，才能覆盖刚提交的访问。
        pageViewMapper.update(new LambdaUpdateWrapper<BlogPageView>()
                .in(BlogPageView::getVisitorId, visitorIds)
                .set(BlogPageView::getVisitorId, null));
    }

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

    @Override
    @Transactional(isolation = Isolation.READ_COMMITTED)
    public void batchDeletePageViews(List<Long> pageViewIds) {
        saTokenAuthorization.requireAdminAll("blog:view:delete");
        IdUtil.requireIds(pageViewIds);
        if (pageViewMapper.deleteByIds(pageViewIds) != pageViewIds.size()) {
            throw new ResponseStatusException(HttpStatus.NOT_FOUND, "浏览记录不存在");
        }
    }

    @Override
    @Transactional(isolation = Isolation.READ_COMMITTED)
    public void batchBlockVisitors(VisitorBlockDTO visitorBlockDTO) {
        // 1. 操作权限随目标状态决定，查询访客资料前先检查全站范围。
        boolean block = visitorBlockDTO.getIsBlocked() == 1;
        saTokenAuthorization.requireAdminAll(block ? "blog:visitor:block" : "blog:visitor:unblock");
        LocalDateTime now = LocalDateTime.now(databaseClock);
        LocalDateTime blockedUntil = resolveBlockedUntil(visitorBlockDTO, now);
        List<Long> visitorIds = visitorBlockDTO.getIds();
        IdUtil.requireIds(visitorIds);
        List<BlogVisitor> visitors = visitorMapper.selectList(new LambdaQueryWrapper<BlogVisitor>()
                .select(BlogVisitor::getVisitorId, BlogVisitor::getIpAddress, BlogVisitor::getIsBlocked,
                        BlogVisitor::getBlockedIpAddress, BlogVisitor::getBlockedUntil)
                .in(BlogVisitor::getVisitorId, visitorIds)
                .orderByAsc(BlogVisitor::getVisitorId));
        if (visitors.size() != visitorIds.size()) {
            throw new ResponseStatusException(HttpStatus.NOT_FOUND, "访客不存在");
        }

        // 2. 有效期内续封仍限制原地址，过期后再次封禁才使用最近访问地址。
        for (BlogVisitor visitor : visitors) {
            updateVisitorBlock(visitor, visitorBlockDTO.getIsBlocked(), blockedUntil, now);
        }
    }

    /**
     * 永久封禁必须显式传 null，空串、无效日期和已到期时间都不能生效。
     *
     * @param visitorBlockDTO 封禁表单
     * @param now 本次操作时间
     * @return 永久封禁或解封时为空
     */
    private LocalDateTime resolveBlockedUntil(VisitorBlockDTO visitorBlockDTO, LocalDateTime now) {
        // 1. 解封时不设置期限，传入非空时间会产生歧义。
        if (visitorBlockDTO.getIsBlocked() == 0) {
            if (visitorBlockDTO.getBlockedUntil() != null) {
                throw new IllegalArgumentException("解封不能指定截止时刻");
            }
            return null;
        }

        // 2. 封禁必须明确选择期限，只有显式传 null 才表示永久封禁。
        if (!visitorBlockDTO.hasBlockedUntil()) {
            throw new IllegalArgumentException("请选择封禁期限");
        }

        // 3. 有期限的封禁统一和本批开始时的时间比较。
        LocalDateTime blockedUntil = visitorBlockDTO.getBlockedUntil();
        if (blockedUntil != null && !blockedUntil.isAfter(now)) {
            throw new IllegalArgumentException("封禁截止时刻须晚于当前时间");
        }
        return blockedUntil;
    }

    /**
     * 核对原状态和地址，避免在途采集换址或并发解封后套用旧判断。
     *
     * @param visitor 修改前的访客
     * @param isBlocked 目标状态
     * @param blockedUntil 封禁截止时刻，永久封禁或解封时为空
     * @param now 本批判断到期的统一时刻
     */
    private void updateVisitorBlock(BlogVisitor visitor, Integer isBlocked,
                                    LocalDateTime blockedUntil, LocalDateTime now) {
        // 1. 只有新封禁依赖最近访问地址，续封和解封不跟随访客换址。
        LocalDateTime previousBlockedUntil = visitor.getBlockedUntil();
        String originalBlockedIpAddress = visitor.getBlockedIpAddress();
        boolean active = visitor.getIsBlocked() == 1
                && (previousBlockedUntil == null || previousBlockedUntil.isAfter(now));
        String blockedIpAddress = null;
        if (isBlocked == 1) {
            blockedIpAddress = active ? originalBlockedIpAddress : visitor.getIpAddress();
            if (blockedIpAddress == null || blockedIpAddress.isBlank()) {
                throw new ResponseStatusException(HttpStatus.CONFLICT, "访客没有可封禁的地址");
            }
        }

        // 2. 限定原封禁状态，新封禁还要核对最近访问地址没有变化。
        int changed = visitorMapper.update(new LambdaUpdateWrapper<BlogVisitor>()
                .eq(BlogVisitor::getVisitorId, visitor.getVisitorId())
                .eq(BlogVisitor::getIsBlocked, visitor.getIsBlocked())
                .eq(previousBlockedUntil != null, BlogVisitor::getBlockedUntil, previousBlockedUntil)
                .isNull(previousBlockedUntil == null, BlogVisitor::getBlockedUntil)
                .eq(originalBlockedIpAddress != null, BlogVisitor::getBlockedIpAddress, originalBlockedIpAddress)
                .eq(isBlocked == 1 && !active, BlogVisitor::getIpAddress, blockedIpAddress)
                .set(BlogVisitor::getIsBlocked, isBlocked)
                .set(BlogVisitor::getBlockedIpAddress, blockedIpAddress)
                .set(BlogVisitor::getBlockedUntil, blockedUntil));
        if (changed > 0) {
            return;
        }

        // 3. 原值保存可能返回零行，复查目标仍在且已经达到要求的状态。
        BlogVisitor current = visitorMapper.selectById(visitor.getVisitorId());
        if (current == null) {
            throw new ResponseStatusException(HttpStatus.NOT_FOUND, "访客不存在");
        }
        if (!isBlocked.equals(current.getIsBlocked())
                || !Objects.equals(blockedIpAddress, current.getBlockedIpAddress())
                || !Objects.equals(blockedUntil, current.getBlockedUntil())) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "访客状态已变化");
        }
    }

    @Override
    public void reportMissingPath(HttpServletRequest request) {
        // 1. 后台网页不受访客手动封禁影响，博客网页仍要检查。
        String site = siteOriginResolver.resolveSession(request);
        if (request.getHeader(HttpHeaders.AUTHORIZATION) != null || request.getHeader("X-Client") != null) {
            throw new ResponseStatusException(HttpStatus.FORBIDDEN, "只接受网页上报");
        }
        if ("blog".equals(site)) {
            checkBlockedAddress(request.getRemoteAddr());
        }

        // 2. 不接收客户端指定的 IP 或路径，与服务端未匹配路由共用计数。
        recordMissingPath(request.getRemoteAddr());
    }

    @Override
    public void checkAutomaticBlock(String ip) {
        try {
            if (stringRedisTemplate.hasKey(PREFIX + "blocked:" + ip)) {
                throw new ResponseStatusException(HttpStatus.FORBIDDEN, "当前地址已被封禁");
            }
        } catch (DataAccessException ex) {
            throw new ResponseStatusException(HttpStatus.SERVICE_UNAVAILABLE, "暂时无法检查访问限制", ex);
        }
    }

    @Override
    public void checkBlockedAddress(String ip) {
        try {
            if (isBlocked(ip)) {
                throw new ResponseStatusException(HttpStatus.FORBIDDEN, "当前地址已被封禁");
            }
        } catch (DataAccessException ex) {
            throw new ResponseStatusException(HttpStatus.SERVICE_UNAVAILABLE, "暂时无法检查访问限制", ex);
        }
    }

    /**
     * 检查手动封禁。按封禁时记录的 IP 查询，不跟随访客后续使用的地址变化。
     *
     * @param ip 本次访问的 IP
     * @return 长期封禁或仍在封禁期内时返回 true
     */
    private boolean isBlocked(String ip) {
        return visitorMapper.exists(new LambdaQueryWrapper<BlogVisitor>()
                .eq(BlogVisitor::getBlockedIpAddress, ip)
                .eq(BlogVisitor::getIsBlocked, 1)
                .and(query -> query
                        .isNull(BlogVisitor::getBlockedUntil)
                        .or()
                        .gt(BlogVisitor::getBlockedUntil, LocalDateTime.now(databaseClock))));
    }

    @Override
    public void recordMissingPath(String ip) {
        stringRedisTemplate.execute(NOT_FOUND, List.of(PREFIX + "missing:" + ip, PREFIX + "blocked:" + ip));
    }
}
