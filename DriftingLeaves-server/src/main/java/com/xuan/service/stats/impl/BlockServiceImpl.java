package com.xuan.service.stats.impl;

import com.baomidou.mybatisplus.spring.service.impl.ServiceImpl;
import com.xuan.entity.stats.BlogVisitor;
import com.xuan.integration.geo.IpRegionResolver;
import com.xuan.mapper.stats.VisitorMapper;
import com.xuan.service.stats.IBlockService;
import jakarta.servlet.http.HttpServletRequest;
import lombok.RequiredArgsConstructor;
import org.springframework.core.io.ClassPathResource;
import org.springframework.dao.DataAccessException;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.data.redis.core.script.RedisScript;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.web.server.ResponseStatusException;

import java.time.Clock;
import java.time.LocalDateTime;
import java.util.List;

/**
 * 站点访问限制服务实现类。
 */
@Service
@RequiredArgsConstructor
public class BlockServiceImpl extends ServiceImpl<VisitorMapper, BlogVisitor> implements IBlockService {

    private static final String PREFIX = "drifting-leaves:security:";
    private static final RedisScript<Long> NOT_FOUND =
            RedisScript.of(new ClassPathResource("lua/not-found.lua"), Long.class);

    private final StringRedisTemplate stringRedisTemplate;
    private final IpRegionResolver ipRegionResolver;
    private final Clock databaseClock;

    /**
     * 核实客户端 IP 是否允许发起请求或握手。
     *
     * @param request 当前请求
     */
    @Override
    public void check(HttpServletRequest request) {
        String ip = ipRegionResolver.getClientIp(request);
        try {
            if (stringRedisTemplate.hasKey(PREFIX + "blocked:" + ip) || isBlocked(ip)) {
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
        return lambdaQuery()
                .eq(BlogVisitor::getBlockedIpAddress, ip)
                .eq(BlogVisitor::getIsBlocked, 1)
                .and(query -> query.isNull(BlogVisitor::getBlockedUntil)
                        .or().gt(BlogVisitor::getBlockedUntil, LocalDateTime.now(databaseClock)))
                .exists();
    }

    /**
     * 记录未匹配业务接口的请求，文章不可见等业务结果不计入。
     *
     * @param request 当前请求
     */
    @Override
    public void notFound(HttpServletRequest request) {
        String ip = ipRegionResolver.getClientIp(request);
        stringRedisTemplate.execute(NOT_FOUND, List.of(PREFIX + "missing:" + ip, PREFIX + "blocked:" + ip));
    }
}
