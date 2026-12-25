package com.xuan.websocket;

import com.xuan.exception.RateLimitException;
import com.xuan.properties.SiteProperties;
import com.xuan.security.session.SessionCredentials;
import com.xuan.service.RateLimitService;
import com.xuan.service.stats.BlockService;
import com.xuan.utils.IpUtil;
import jakarta.servlet.http.HttpServletRequest;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.server.ServerHttpRequest;
import org.springframework.http.server.ServerHttpResponse;
import org.springframework.http.server.ServletServerHttpRequest;
import org.springframework.stereotype.Component;
import org.springframework.web.server.ResponseStatusException;
import org.springframework.web.socket.WebSocketHandler;
import org.springframework.web.socket.server.HandshakeInterceptor;

import java.util.Map;

/**
 * 在线握手校验。票据只允许在连接建立后的 join 消息中提交。
 */
@Component
@RequiredArgsConstructor
public class OnlineHandshakeInterceptor implements HandshakeInterceptor {

    private final SiteProperties sites;
    private final BlockService blockService;
    private final RateLimitService rateLimitService;
    private final SessionCredentials credentials;
    private final IpUtil ipUtil;

    /**
     * 拒绝携带查询串、来源不合法、已封禁或超限的握手。
     *
     * @param request 握手请求
     * @param response 握手响应
     * @param handler 在线消息处理器
     * @param attributes 供入场时核验的连接属性
     * @return 是否允许升级连接
     */
    @Override
    public boolean beforeHandshake(ServerHttpRequest request, ServerHttpResponse response,
                                   WebSocketHandler handler, Map<String, Object> attributes) {
        HttpServletRequest servlet = ((ServletServerHttpRequest) request).getServletRequest();
        if (servlet.getQueryString() != null) {
            response.setStatusCode(HttpStatus.BAD_REQUEST);
            return false;
        }
        if (servlet.getHeader(HttpHeaders.ORIGIN) == null) {
            response.setStatusCode(HttpStatus.FORBIDDEN);
            return false;
        }
        try {
            String site = sites.resolve(servlet);
            blockService.check(servlet);
            rateLimitService.consumePerMinute("online:handshake:" + ipUtil.getClientIp(servlet), 120);
            String token = credentials.blogToken(site, servlet);
            if (token != null) {
                attributes.put("blogToken", token);
            }
            return true;
        } catch (ResponseStatusException ex) {
            response.setStatusCode(ex.getStatusCode());
        } catch (RateLimitException ex) {
            if (ex.getRetryAfterSeconds() == null) {
                response.setStatusCode(HttpStatus.SERVICE_UNAVAILABLE);
            } else {
                response.setStatusCode(HttpStatus.TOO_MANY_REQUESTS);
                response.getHeaders().set(HttpHeaders.RETRY_AFTER, ex.getRetryAfterSeconds().toString());
            }
        }
        return false;
    }

    /** 握手阶段不计人数，无需释放在线记录。 */
    @Override
    public void afterHandshake(ServerHttpRequest request, ServerHttpResponse response,
                               WebSocketHandler handler, Exception exception) {
    }
}
