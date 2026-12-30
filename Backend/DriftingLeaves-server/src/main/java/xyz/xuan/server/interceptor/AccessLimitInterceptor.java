package xyz.xuan.server.interceptor;

import xyz.xuan.server.annotation.AccessLimit;
import xyz.xuan.common.exception.BusinessException;
import xyz.xuan.server.utils.IpUtils;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import lombok.RequiredArgsConstructor;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.data.redis.core.script.DefaultRedisScript;
import org.springframework.stereotype.Component;
import org.springframework.web.method.HandlerMethod;
import org.springframework.web.servlet.HandlerInterceptor;
import org.springframework.web.servlet.HandlerMapping;

import java.util.List;

/**
 * Redis 接口限流
 */
@Component
@RequiredArgsConstructor
public class AccessLimitInterceptor implements HandlerInterceptor {

    // 原子执行计数和首次过期设置
    private static final DefaultRedisScript<Long> COUNT_REQUESTS = new DefaultRedisScript<>("""
            local count = redis.call('INCR', KEYS[1])
            if count == 1 then redis.call('EXPIRE', KEYS[1], ARGV[1]) end
            return count
            """, Long.class);

    private final StringRedisTemplate stringRedisTemplate;

    @Value("${app.environment}")
    private String environment;

    /**
     * 校验接口访问次数
     *
     * @param request  HTTP 请求
     * @param response HTTP 响应
     * @param handler  请求处理器
     * @return 是否放行
     */
    @Override
    public boolean preHandle(HttpServletRequest request, HttpServletResponse response, Object handler) {
        if (!(handler instanceof HandlerMethod method)) {
            return true;
        }
        AccessLimit limit = method.getMethodAnnotation(AccessLimit.class);
        if (limit == null) {
            return true;
        }

        // 同一接口的不同路径参数共用限额
        Object path = request.getAttribute(HandlerMapping.BEST_MATCHING_PATTERN_ATTRIBUTE);
        String key = "dl:" + environment + ":limit:" + request.getMethod() + ":" + path + ":" + IpUtils.getClientIp(request);
        Long count = stringRedisTemplate.execute(COUNT_REQUESTS, List.of(key), String.valueOf(limit.seconds()));
        if (count == null || count > limit.maxCount()) {
            throw new BusinessException(429, "请求过于频繁");
        }
        return true;
    }
}
