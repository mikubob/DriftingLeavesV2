package com.xuan.service.stats;

import cn.hutool.crypto.digest.DigestUtil;
import com.xuan.dto.stats.OnlineTicketDTO;
import com.xuan.properties.SiteProperties;
import com.xuan.security.session.SessionCredentials;
import com.xuan.service.RateLimitService;
import com.xuan.vo.stats.OnlineTicketVO;
import jakarta.servlet.http.HttpServletRequest;
import lombok.RequiredArgsConstructor;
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
import java.util.UUID;

/**
 * 三站在线服务。票据与在线连接共用 Redis，不写入浏览记录。
 */
@Service
@RequiredArgsConstructor
public class OnlineService {

    public static final long HEARTBEAT_TIMEOUT = 75_000L;
    private static final int TICKET_SECONDS = 30;
    private static final String TICKETS = "drifting-leaves:online:ticket:";
    private static final String CONNECTIONS = "drifting-leaves:online:connections";

    private final SiteProperties sites;
    private final SessionCredentials credentials;
    private final RateLimitService rateLimitService;
    private final StringRedisTemplate redis;
    private final JsonMapper jsonMapper;
    private final Clock clock;

    /** 票据仅保留身份摘要，不保存浏览器标识或登录令牌原文。 */
    private record Binding(String site, String origin, String browser, Long userId, String sessionHash) {}

    /** 每个标签页独立续期和下线，汇总时再按账号和浏览器去重。 */
    public record Connection(UUID id, String browser, Long userId) {}

    /** 已去重的登录人数和访客人数。 */
    public record Counts(int users, int guests) {}

    /**
     * 签发 30 秒内有效的一次性票据。
     *
     * @param dto 票据申请参数
     * @param request 当前请求
     * @return 票据和有效秒数
     */
    public OnlineTicketVO ticket(OnlineTicketDTO dto, HttpServletRequest request) {
        // 1. 票据绑定实际来源，浏览器未提供共享标识时按站点隔离。
        String site = dto.getSiteCode();
        sites.checkPath(request, site, dto.getPagePath());
        String origin = request.getHeader(HttpHeaders.ORIGIN);
        String browser = DigestUtil.sha256Hex(dto.getBrowserId() == null
                ? site + "\n" + origin + "\n" + dto.getFingerprint() : dto.getBrowserId());
        rateLimitService.consumePerMinute("online:browser:" + browser, 30);

        // 2. 绑定当前博客会话。主页和简历不关联账号。
        String token = credentials.blogToken(site, request);
        Binding binding = new Binding(site, origin, browser, credentials.userId(token), hash(token));
        String ticket = UUID.randomUUID().toString();
        redis.opsForValue().set(TICKETS + ticket, jsonMapper.writeValueAsString(binding),
                Duration.ofSeconds(TICKET_SECONDS));
        return new OnlineTicketVO(ticket, TICKET_SECONDS);
    }

    /**
     * 核对握手来源和会话，原子消费有效票据。
     *
     * @param ticket 客户端 join 消息中的票据
     * @param origin 握手来源
     * @param token 握手时的博客会话
     * @return 本次连接的在线身份
     */
    public Connection join(String ticket, String origin, String token) {
        if (ticket == null || !ticket.matches("[0-9a-f-]{36}")) {
            throw new IllegalArgumentException("票据格式错误");
        }
        String key = TICKETS + ticket;
        String value = redis.opsForValue().get(key);
        if (value == null) {
            throw new IllegalArgumentException("票据已过期或已使用");
        }
        Binding binding = jsonMapper.readValue(value, Binding.class);
        if (!binding.origin().equals(origin) || !binding.site().equals(sites.origins().get(origin))
                || !Objects.equals(binding.sessionHash(), hash(token))
                || !Objects.equals(binding.userId(), credentials.userId(token))) {
            throw new ResponseStatusException(HttpStatus.FORBIDDEN, "票据与当前连接不匹配");
        }
        // 读取后可能并发入场或恰好到期，只有取到原值的连接可以加入。
        if (!value.equals(redis.opsForValue().getAndDelete(key))) {
            throw new IllegalArgumentException("票据已过期或已使用");
        }
        Connection connection = new Connection(UUID.randomUUID(), binding.browser(), binding.userId());
        renew(connection);
        return connection;
    }

    /**
     * 复核原会话并延长在线时间。
     *
     * @param connection 已加入的连接
     * @param token 握手时的博客会话
     */
    public void ping(Connection connection, String token) {
        if (!Objects.equals(connection.userId(), credentials.userId(token))) {
            throw new ResponseStatusException(HttpStatus.UNAUTHORIZED, "会话已变更");
        }
        renew(connection);
    }

    /**
     * 移除断开的连接，同一浏览器的其他标签页继续在线。
     *
     * @param connection 已加入的连接
     */
    public void leave(Connection connection) {
        redis.opsForZSet().remove(CONNECTIONS, jsonMapper.writeValueAsString(connection));
    }

    /**
     * 清理失效连接并统计所有实例的在线人数。
     *
     * @return 登录与匿名人数
     */
    public Counts counts() {
        redis.opsForZSet().removeRangeByScore(CONNECTIONS, 0, clock.millis());
        var users = new HashSet<Long>();
        var guests = new HashSet<String>();
        var loggedBrowsers = new HashSet<String>();
        for (String value : redis.opsForZSet().range(CONNECTIONS, 0, -1)) {
            Connection connection = jsonMapper.readValue(value, Connection.class);
            if (connection.userId() == null) {
                guests.add(connection.browser());
            } else {
                users.add(connection.userId());
                loggedBrowsers.add(connection.browser());
            }
        }
        // 登录连接退出后，仍在线的匿名标签页自动恢复计数。
        guests.removeAll(loggedBrowsers);
        return new Counts(users.size(), guests.size());
    }

    /** 用到期毫秒数排序，实例异常退出后也能清理遗留连接。 */
    private void renew(Connection connection) {
        redis.opsForZSet().add(CONNECTIONS, jsonMapper.writeValueAsString(connection), clock.millis() + HEARTBEAT_TIMEOUT);
        redis.expire(CONNECTIONS, Duration.ofMillis(HEARTBEAT_TIMEOUT));
    }

    /** 匿名连接不保存会话摘要。 */
    private String hash(String token) {
        return token == null ? null : DigestUtil.sha256Hex(token);
    }
}
