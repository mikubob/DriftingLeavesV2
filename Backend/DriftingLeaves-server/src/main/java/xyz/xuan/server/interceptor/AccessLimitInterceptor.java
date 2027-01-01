package xyz.xuan.server.interceptor;

import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import lombok.RequiredArgsConstructor;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.data.redis.core.script.DefaultRedisScript;
import org.springframework.stereotype.Component;
import org.springframework.web.method.HandlerMethod;
import org.springframework.web.servlet.HandlerInterceptor;
import org.springframework.web.servlet.HandlerMapping;
import xyz.xuan.common.constants.RedisConstants;
import xyz.xuan.common.exception.BusinessException;
import xyz.xuan.server.annotation.AccessLimit;
import xyz.xuan.server.utils.IpUtils;

import java.util.List;

/**
 * Redis 接口限流
 */
@Component
@RequiredArgsConstructor
public class AccessLimitInterceptor implements HandlerInterceptor {

    // 首次请求确定限流窗口，后续请求只增加计数
    private static final DefaultRedisScript<Long> COUNT_REQUESTS = new DefaultRedisScript<>("""
            local count = redis.call('INCR', KEYS[1])
            if count == 1 then redis.call('EXPIRE', KEYS[1], ARGV[1]) end
            return count
            """, Long.class);

    private final StringRedisTemplate stringRedisTemplate;

    /**
     * 按客户端 IP 和接口检查请求频率
     *
     * @param request  HTTP 请求
     * @param response HTTP 响应
     * @param handler  请求处理器
     * @return 未限流时返回 true
     * @throws BusinessException 请求次数超限或未取得计数
     */
    @Override
    public boolean preHandle(HttpServletRequest request, HttpServletResponse response, Object handler) {
        if (!(handler instanceof HandlerMethod handlerMethod)) {
            return true;
        }
        AccessLimit accessLimit = handlerMethod.getMethodAnnotation(AccessLimit.class);
        if (accessLimit == null) {
            return true;
        }

        // 同一接口的不同路径参数共用限额，按注解指定的用途分组
        String pathPattern = (String) request.getAttribute(HandlerMapping.BEST_MATCHING_PATTERN_ATTRIBUTE);
        if (!accessLimit.group().isEmpty()) {
            pathPattern += ":" + accessLimit.group();
        }
        String ip = IpUtils.getClientIp(request);
        String rateLimitKey = RedisConstants.RATE_LIMIT + request.getMethod() + ":" + pathPattern + ":" + ip;
        Long requestCount = stringRedisTemplate.execute(COUNT_REQUESTS, List.of(rateLimitKey),
                String.valueOf(accessLimit.seconds()));
        if (requestCount == null || requestCount > accessLimit.maxCount()) {
            throw new BusinessException(429, "请求过于频繁");
        }
        return true;
    }
}
