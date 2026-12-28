package com.xuan.service.stats.impl;

import cn.hutool.crypto.digest.DigestUtil;
import com.xuan.constant.OnlineConstants;
import com.xuan.dto.stats.OnlineTicketDTO;
import com.xuan.model.stats.OnlineConnection;
import com.xuan.model.stats.OnlineCounts;
import com.xuan.properties.SiteProperties;
import com.xuan.resolver.SiteOriginResolver;
import com.xuan.security.session.SessionCredentials;
import com.xuan.service.stats.IOnlineService;
import com.xuan.service.system.IRateLimitService;
import com.xuan.vo.stats.OnlineTicketVO;
import jakarta.servlet.http.HttpServletRequest;
import lombok.AllArgsConstructor;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.RequiredArgsConstructor;
import lombok.Setter;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.web.server.ResponseStatusException;
import tools.jackson.databind.json.JsonMapper;

import java.time.Clock;
import java.time.Duration;
import java.util.HashSet;
import java.util.Objects;
import java.util.Set;
import java.util.UUID;

/**
 * 三站在线统计服务实现类。
 */
@Service
@RequiredArgsConstructor
public class OnlineServiceImpl implements IOnlineService {

    private static final int TICKET_SECONDS = 30;
    private static final String TICKETS = "drifting-leaves:online:ticket:";
    private static final String CONNECTIONS = "drifting-leaves:online:connections";

    private final SiteProperties siteProperties;
    private final SiteOriginResolver siteOriginResolver;
    private final SessionCredentials sessionCredentials;
    private final IRateLimitService rateLimitService;
    private final StringRedisTemplate stringRedisTemplate;
    private final JsonMapper jsonMapper;
    private final Clock databaseClock;

    /**
     * 票据仅保留身份摘要，不保存浏览器标识或登录令牌原文。
     */
    @Getter
    @Setter
    @NoArgsConstructor
    @AllArgsConstructor
    private static class Binding {

        /**
         * 申请票据的站点编码
         */
        private String site;

        /**
         * 签发票据时核验的请求来源
         */
        private String origin;

        /**
         * 浏览器标识摘要，未提供共享标识时按站点隔离
         */
        private String browser;

        /**
         * 博客账号 ID，匿名票据为空
         */
        private Long userId;

        /**
         * 博客会话令牌摘要，匿名票据为空
         */
        private String sessionHash;
    }

    /**
     * 签发 30 秒内有效的一次性票据。
     *
     * @param onlineTicketDTO 票据申请参数
     * @param request 当前请求
     * @return 票据和有效秒数
     */
    @Override
    public OnlineTicketVO issueOnlineTicket(OnlineTicketDTO onlineTicketDTO, HttpServletRequest request) {
        // 1. 票据绑定实际来源，浏览器未提供共享标识时按站点隔离。
        String site = onlineTicketDTO.getSiteCode();
        siteOriginResolver.checkPath(request, site, onlineTicketDTO.getPagePath());
        String origin = request.getHeader(HttpHeaders.ORIGIN);
        String browser = DigestUtil.sha256Hex(onlineTicketDTO.getBrowserId() == null
                ? site + "\n" + origin + "\n" + onlineTicketDTO.getFingerprint() : onlineTicketDTO.getBrowserId());
        rateLimitService.consumeTokensPerMinute("online:browser:" + browser, 30);

        // 2. 绑定当前博客会话。主页和简历不关联账号。
        Long userId = sessionCredentials.trackingUserId(site, request);
        String token = userId == null ? null : sessionCredentials.blogToken(site, request);
        Binding binding = new Binding(site, origin, browser, userId, hashSessionToken(token));
        String ticket = UUID.randomUUID().toString();
        stringRedisTemplate.opsForValue().set(TICKETS + ticket, jsonMapper.writeValueAsString(binding),
                Duration.ofSeconds(TICKET_SECONDS));
        return new OnlineTicketVO(ticket, TICKET_SECONDS);
    }

    /**
     * 核对握手来源和会话，原子消费有效票据。
     *
     * @param ticket 客户端 join 消息中的票据
     * @param origin 握手时核验的站点来源
     * @param token 握手时的博客会话令牌，匿名票据忽略该值
     * @return 本次连接的在线身份
     */
    @Override
    public OnlineConnection join(String ticket, String origin, String token) {
        // 1. 先读取票据，核对连接身份前不消耗入场机会。
        if (ticket == null || !ticket.matches("[0-9a-f-]{36}")) {
            throw new IllegalArgumentException("票据格式错误");
        }
        String key = TICKETS + ticket;
        String value = stringRedisTemplate.opsForValue().get(key);
        if (value == null) {
            throw new IllegalArgumentException("票据已过期或已使用");
        }
        Binding binding = jsonMapper.readValue(value, Binding.class);

        // 2. 匿名票据不因握手时浏览器自动携带 Cookie 而变成登录身份。
        if (binding.getUserId() == null) {
            token = null;
        }
        if (!binding.getOrigin().equals(origin) || !binding.getSite().equals(siteProperties.origins().get(origin))
                || !Objects.equals(binding.getSessionHash(), hashSessionToken(token))
                || !Objects.equals(binding.getUserId(), sessionCredentials.userId(token))) {
            throw new ResponseStatusException(HttpStatus.FORBIDDEN, "票据与当前连接不匹配");
        }

        // 3. 读取后可能并发入场或恰好到期，只有取到原值的连接可以加入。
        if (!value.equals(stringRedisTemplate.opsForValue().getAndDelete(key))) {
            throw new IllegalArgumentException("票据已过期或已使用");
        }
        OnlineConnection connection = new OnlineConnection(UUID.randomUUID(), binding.getBrowser(), binding.getUserId());
        renewConnection(connection);
        return connection;
    }

    /**
     * 复核原会话并延长在线时间。
     *
     * @param connection 已加入的连接
     * @param token 握手时的博客会话令牌，匿名连接无需校验
     */
    @Override
    public void ping(OnlineConnection connection, String token) {
        if (connection.getUserId() != null && !connection.getUserId().equals(sessionCredentials.userId(token))) {
            throw new ResponseStatusException(HttpStatus.UNAUTHORIZED, "会话已变更");
        }
        renewConnection(connection);
    }

    /**
     * 移除断开的连接，同一浏览器的其他标签页继续在线。
     *
     * @param connection 已加入的连接
     */
    @Override
    public void leave(OnlineConnection connection) {
        stringRedisTemplate.opsForZSet().remove(CONNECTIONS, jsonMapper.writeValueAsString(connection));
    }

    /**
     * 清理失效连接并统计所有实例的在线人数。
     *
     * @return 登录与匿名人数
     */
    @Override
    public OnlineCounts counts() {
        // 1. 先清理过期连接，避免异常断开的客户端继续计入人数。
        stringRedisTemplate.opsForZSet().removeRangeByScore(CONNECTIONS, 0, databaseClock.millis());

        // 2. 登录用户按账号去重，匿名访客按浏览器去重。
        Set<Long> onlineUserIds = new HashSet<>();
        Set<String> guestBrowsers = new HashSet<>();
        Set<String> loggedInBrowsers = new HashSet<>();
        for (String value : stringRedisTemplate.opsForZSet().range(CONNECTIONS, 0, -1)) {
            OnlineConnection connection = jsonMapper.readValue(value, OnlineConnection.class);
            if (connection.getUserId() == null) {
                guestBrowsers.add(connection.getBrowser());
            } else {
                onlineUserIds.add(connection.getUserId());
                loggedInBrowsers.add(connection.getBrowser());
            }
        }

        // 3. 登录连接退出后，仍在线的匿名标签页自动恢复计数。
        guestBrowsers.removeAll(loggedInBrowsers);
        return new OnlineCounts(onlineUserIds.size(), guestBrowsers.size());
    }

    /**
     * 用到期毫秒数排序，实例异常退出后也能清理遗留连接。
     *
     * @param connection 刚入场或通过心跳校验的连接
     */
    private void renewConnection(OnlineConnection connection) {
        stringRedisTemplate.opsForZSet().add(CONNECTIONS, jsonMapper.writeValueAsString(connection),
                databaseClock.millis() + OnlineConstants.HEARTBEAT_TIMEOUT);
        stringRedisTemplate.expire(CONNECTIONS, Duration.ofMillis(OnlineConstants.HEARTBEAT_TIMEOUT));
    }

    /**
     * 匿名连接不保存会话摘要。
     *
     * @param token 博客会话令牌，匿名连接时为空
     * @return 用于核对票据归属的会话摘要，无令牌时为空
     */
    private String hashSessionToken(String token) {
        return token == null ? null : DigestUtil.sha256Hex(token);
    }
}
