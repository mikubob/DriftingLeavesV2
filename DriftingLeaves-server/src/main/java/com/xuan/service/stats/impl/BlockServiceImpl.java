package com.xuan.service.stats.impl;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.core.conditions.update.LambdaUpdateWrapper;
import com.xuan.dto.stats.VisitorBlockDTO;
import com.xuan.entity.stats.BlogVisitor;
import com.xuan.integration.geo.IpRegionResolver;
import com.xuan.mapper.stats.VisitorMapper;
import com.xuan.resolver.SiteOriginResolver;
import com.xuan.security.authorization.SaTokenAuthorization;
import com.xuan.service.stats.IBlockService;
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
 * 站点访问限制服务实现类。
 */
@Service
@RequiredArgsConstructor
public class BlockServiceImpl implements IBlockService {

    private static final String PREFIX = "drifting-leaves:security:";
    private static final RedisScript<Long> NOT_FOUND =
            RedisScript.of(new ClassPathResource("lua/not-found.lua"), Long.class);

    private final VisitorMapper visitorMapper;
    private final StringRedisTemplate stringRedisTemplate;
    private final IpRegionResolver ipRegionResolver;
    private final Clock databaseClock;
    private final SaTokenAuthorization saTokenAuthorization;
    private final SiteOriginResolver siteOriginResolver;

    /**
     * 先核对整批目标，再按封禁前的状态分别写入，不改其他访客和自动封禁。
     *
     * @param visitorBlockDTO 所选访客、目标状态和截止时刻
     */
    @Override
    @Transactional(isolation = Isolation.READ_COMMITTED)
    public void batchBlockVisitors(VisitorBlockDTO visitorBlockDTO) {
        // 1. 操作权限随目标状态决定，查询访客资料前先检查全站范围。
        boolean block = visitorBlockDTO.getIsBlocked() == 1;
        saTokenAuthorization.requireAdminAll(block ? "blog:visitor:block" : "blog:visitor:unblock");
        LocalDateTime now = LocalDateTime.now(databaseClock);
        LocalDateTime blockedUntil = resolveBlockedUntil(visitorBlockDTO, now);
        List<Long> visitorIds = visitorBlockDTO.getIds();
        if (visitorIds.isEmpty()) {
            throw new IllegalArgumentException("请选择访客");
        }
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

    /**
     * 仅接受两个网页的上报，不从 Cookie 取账号，也不接受移动凭据。
     *
     * @param request 网页上报请求
     */
    @Override
    public void reportMissingPath(HttpServletRequest request) {
        // 1. 后台网页不受访客手动封禁影响，博客网页仍要检查。
        String site = siteOriginResolver.resolveSession(request);
        if (request.getHeader(HttpHeaders.AUTHORIZATION) != null || request.getHeader("X-Client") != null) {
            throw new ResponseStatusException(HttpStatus.FORBIDDEN, "只接受网页上报");
        }
        if ("blog".equals(site)) {
            checkBlockedAddress(request);
        }

        // 2. 不接收客户端指定的 IP 或路径，与服务端未匹配路由共用计数。
        recordMissingPath(request);
    }

    /**
     * 检查所有入口共用的自动封禁，到期由 Redis 清理。
     *
     * @param request 当前请求
     */
    @Override
    public void checkAutomaticBlock(HttpServletRequest request) {
        String ip = ipRegionResolver.getClientIp(request);
        try {
            if (stringRedisTemplate.hasKey(PREFIX + "blocked:" + ip)) {
                throw new ResponseStatusException(HttpStatus.FORBIDDEN, "当前地址已被封禁");
            }
        } catch (DataAccessException ex) {
            throw new ResponseStatusException(HttpStatus.SERVICE_UNAVAILABLE, "暂时无法检查访问限制", ex);
        }
    }

    /**
     * 公开站点按封禁时的地址检查，任一访客仍在有效期内就拒绝访问。
     *
     * @param request 当前请求或握手
     */
    @Override
    public void checkBlockedAddress(HttpServletRequest request) {
        try {
            if (isBlocked(ipRegionResolver.getClientIp(request))) {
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

    /**
     * 记录未匹配业务接口的请求，文章不可见等业务结果不计入。
     *
     * @param request 当前请求
     */
    @Override
    public void recordMissingPath(HttpServletRequest request) {
        String ip = ipRegionResolver.getClientIp(request);
        stringRedisTemplate.execute(NOT_FOUND, List.of(PREFIX + "missing:" + ip, PREFIX + "blocked:" + ip));
    }
}
