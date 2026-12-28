package com.xuan.interceptor;

import com.xuan.exception.RateLimitException;
import com.xuan.integration.geo.IpRegionResolver;
import com.xuan.resolver.SiteOriginResolver;
import com.xuan.security.session.SessionCredentials;
import com.xuan.service.stats.IBlockService;
import com.xuan.service.system.IRateLimitService;
import jakarta.servlet.http.HttpServletRequest;
import lombok.RequiredArgsConstructor;
import org.jspecify.annotations.NullMarked;
import org.jspecify.annotations.Nullable;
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
 * 在线连接握手拦截器，入场票据仅通过连接建立后的 join 消息提交。
 */
@Component
@RequiredArgsConstructor
public class OnlineHandshakeInterceptor implements HandshakeInterceptor {

    private final SiteOriginResolver siteOriginResolver;
    private final IBlockService blockService;
    private final IRateLimitService rateLimitService;
    private final SessionCredentials sessionCredentials;
    private final IpRegionResolver ipRegionResolver;

    /**
     * 拒绝携带查询串、来源不合法、已封禁或超限的握手。
     *
     * @param request 握手请求
     * @param response 握手响应
     * @param handler 在线消息处理器
     * @param attributes 供入场时核验的连接属性
     * @return 校验通过时返回 true，拒绝握手时设置响应状态并返回 false
     */
    @Override
    @NullMarked
    public boolean beforeHandshake(ServerHttpRequest request, ServerHttpResponse response,
                                   WebSocketHandler handler, Map<String, Object> attributes) {
        // 1. 禁止在握手地址中传递票据，且必须显式提供来源。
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
            // 2. 校验站点来源和封禁状态，再按客户端 IP 限制握手频率。
            String site = siteOriginResolver.resolve(servlet);
            blockService.checkAutomaticBlock(servlet);
            blockService.checkBlockedAddress(servlet);
            rateLimitService.consumeTokensPerMinute("online:handshake:" + ipRegionResolver.getClientIp(servlet), 120);

            // 3. 保留博客会话供入场时核验，握手成功时尚未计入在线人数。
            String token = sessionCredentials.blogToken(site, servlet);
            if (token != null) {
                attributes.put("blogToken", token);
            }
            return true;
        } catch (ResponseStatusException ex) {
            response.setStatusCode(ex.getStatusCode());
        } catch (RateLimitException ex) {
            // 限流服务不可用时无法估算重试时间，只有超过额度时才返回 Retry-After。
            if (ex.getRetryAfterSeconds() == null) {
                response.setStatusCode(HttpStatus.SERVICE_UNAVAILABLE);
            } else {
                response.setStatusCode(HttpStatus.TOO_MANY_REQUESTS);
                response.getHeaders().set(HttpHeaders.RETRY_AFTER, ex.getRetryAfterSeconds().toString());
            }
        }
        return false;
    }

    /**
     * 握手结束后无需释放在线记录，入场和离场由消息处理器负责。
     *
     * @param request 握手请求
     * @param response 握手响应
     * @param handler 在线消息处理器
     * @param exception 握手过程中发生的异常，成功时为空
     */
    @Override
    @NullMarked
    public void afterHandshake(ServerHttpRequest request, ServerHttpResponse response,
                               WebSocketHandler handler, @Nullable Exception exception) {
    }
}
