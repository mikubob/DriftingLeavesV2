package com.xuan.interceptor;

import com.xuan.annotation.RateLimit;
import com.xuan.result.Result;
import com.xuan.utils.IpUtil;
import jakarta.servlet.DispatcherType;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.core.io.ClassPathResource;
import org.springframework.dao.DataAccessException;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.data.redis.core.script.RedisScript;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.stereotype.Component;
import org.springframework.web.method.HandlerMethod;
import org.springframework.web.servlet.HandlerInterceptor;
import tools.jackson.databind.ObjectMapper;

import java.io.IOException;
import java.util.List;

/** 仅对标注 @RateLimit 的控制器方法执行限流。 */
@Component
public class RateLimitInterceptor implements HandlerInterceptor {
    private static final Logger log = LoggerFactory.getLogger(RateLimitInterceptor.class);
    private static final RedisScript<Long> SCRIPT =
            RedisScript.of(new ClassPathResource("lua/token-bucket.lua"), Long.class);

    private final StringRedisTemplate redis;
    private final IpUtil ips;
    private final ObjectMapper json;

    public RateLimitInterceptor(StringRedisTemplate redis, IpUtil ips, ObjectMapper json) {
        this.redis = redis;
        this.ips = ips;
        this.json = json;
    }

    /** 首次调度时尝试扣减一个令牌，异步请求恢复执行时跳过，避免重复扣减。 */
    @Override
    public boolean preHandle(HttpServletRequest request, HttpServletResponse response, Object handler)
            throws IOException {
        if (!(handler instanceof HandlerMethod method) || request.getDispatcherType() == DispatcherType.ASYNC) {
            return true;
        }
        RateLimit limit = method.getMethodAnnotation(RateLimit.class);
        if (limit == null) {
            return true;
        }
        long windowMs = limit.timeUnit().toMillis(limit.timeWindow());
        if (windowMs < 1 || limit.burstCapacity() < 1 || !Double.isFinite(limit.tokens())
                || limit.tokens() <= 0 || windowMs * (double) limit.burstCapacity() / limit.tokens() >= Long.MAX_VALUE) {
            throw new IllegalArgumentException("无效的令牌桶配置: " + method);
        }

        // 用完整方法签名区分同名方法，避免路径参数使同一接口产生多个桶。
        String endpoint = method.getMethod().toGenericString();
        String key = "drifting-leaves:rate-limit:" + switch (limit.type()) {
            case IP -> "ip:" + endpoint + ":" + ips.getClientIp(request);
            case ENDPOINT -> "endpoint:" + endpoint;
            case GLOBAL -> "global";
        };
        try {
            // Lua 返回 0 表示放行，正数表示等待毫秒数。Retry-After 按整秒向上取整。
            Long waitMs = redis.execute(SCRIPT, List.of(key), Integer.toString(limit.burstCapacity()),
                    Double.toString(limit.tokens()), Long.toString(windowMs));
            if (waitMs != null) {
                if (waitMs == 0) {
                    return true;
                }
                response.setHeader(HttpHeaders.RETRY_AFTER, Long.toString(Math.ceilDiv(waitMs, 1000L)));
                return reject(response, HttpStatus.TOO_MANY_REQUESTS, limit.message());
            }
        } catch (DataAccessException ex) {
            log.error("Redis 限流执行失败", ex);
        }
        // Redis 无法给出有效结果时拒绝受限请求，避免故障期间绕过限流。
        return reject(response, HttpStatus.SERVICE_UNAVAILABLE, "限流服务暂不可用，请稍后再试");
    }

    /** 写入统一的 JSON 错误响应，返回 false 终止后续控制器调用。 */
    private boolean reject(HttpServletResponse response, HttpStatus status, String message) throws IOException {
        response.setStatus(status.value());
        response.setContentType(MediaType.APPLICATION_JSON_VALUE);
        json.writeValue(response.getOutputStream(), Result.error(status.name(), message));
        return false;
    }
}
