package com.xuan.aspect;

import cn.dev33.satoken.stp.StpUtil;
import com.xuan.annotation.RateLimit;
import com.xuan.exception.RateLimitException;
import com.xuan.service.RateLimitService;
import com.xuan.utils.IpUtil;
import jakarta.servlet.http.HttpServletRequest;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.aspectj.lang.JoinPoint;
import org.aspectj.lang.annotation.Aspect;
import org.aspectj.lang.annotation.Before;
import org.aspectj.lang.reflect.MethodSignature;
import org.springframework.dao.DataAccessException;
import org.springframework.stereotype.Component;

/** MVC 完成鉴权和参数解析后，在调用带有 {@link RateLimit} 的方法前扣减令牌。 */
@Aspect
@Component
@Slf4j
@RequiredArgsConstructor
public class RateLimitAspect {
    private final RateLimitService rateLimitService;
    private final IpUtil ipUtil;
    private final HttpServletRequest request;

    /** 超限或 Redis 不可用时抛出异常，阻止业务方法执行。 */
    @Before("@annotation(rateLimit)")
    public void checkRateLimit(JoinPoint joinPoint, RateLimit rateLimit) {
        MethodSignature signature = (MethodSignature) joinPoint.getSignature();
        // 以完整方法签名区分重载方法，同一方法的不同路径参数共享额度。
        String endpoint = signature.getMethod().toGenericString();
        try {
            String bucket = switch (rateLimit.type()) {
                case IP -> ipBucket(endpoint);
                case USER -> userBucket(endpoint);
                case ENDPOINT -> "endpoint:" + endpoint;
                case GLOBAL -> "global";
            };
            rateLimitService.consume(bucket, rateLimit);
        } catch (DataAccessException ex) {
            log.error("Redis 限流执行失败，接口为 {}", endpoint, ex);
            throw RateLimitException.unavailable();
        }
    }

    /** 同一账号的多个登录终端共享额度。公开接口上的匿名请求按 IP 隔离。 */
    private String userBucket(String endpoint) {
        Object loginId = StpUtil.getLoginIdDefaultNull();
        return loginId == null ? ipBucket(endpoint) : "user:" + endpoint + ":" + loginId;
    }

    private String ipBucket(String endpoint) {
        return "ip:" + endpoint + ":" + ipUtil.getClientIp(request);
    }
}
