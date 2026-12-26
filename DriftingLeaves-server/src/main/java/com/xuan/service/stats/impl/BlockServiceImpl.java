package com.xuan.service.stats.impl;

import com.xuan.mapper.VisitorMapper;
import com.xuan.service.stats.IBlockService;
import com.xuan.utils.IpUtil;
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
public class BlockServiceImpl implements IBlockService {

    private static final String PREFIX = "drifting-leaves:security:";
    private static final RedisScript<Long> NOT_FOUND =
            RedisScript.of(new ClassPathResource("lua/not-found.lua"), Long.class);

    private final VisitorMapper visitorMapper;
    private final StringRedisTemplate redis;
    private final IpUtil ipUtil;
    private final Clock clock;

    /**
     * 核实客户端 IP 是否允许发起请求或握手。
     *
     * @param request 当前请求
     */
    @Override
    public void check(HttpServletRequest request) {
        String ip = ipUtil.getClientIp(request);
        try {
            if (redis.hasKey(PREFIX + "blocked:" + ip) || visitorMapper.isBlocked(ip, LocalDateTime.now(clock))) {
                throw new ResponseStatusException(HttpStatus.FORBIDDEN, "当前地址已被封禁");
            }
        } catch (DataAccessException ex) {
            throw new ResponseStatusException(HttpStatus.SERVICE_UNAVAILABLE, "暂时无法检查访问限制", ex);
        }
    }

    /**
     * 记录未匹配业务接口的请求，文章不可见等业务结果不计入。
     *
     * @param request 当前请求
     */
    @Override
    public void notFound(HttpServletRequest request) {
        String ip = ipUtil.getClientIp(request);
        redis.execute(NOT_FOUND, List.of(PREFIX + "missing:" + ip, PREFIX + "blocked:" + ip));
    }
}
