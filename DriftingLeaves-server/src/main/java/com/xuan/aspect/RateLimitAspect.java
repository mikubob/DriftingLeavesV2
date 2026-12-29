package com.xuan.aspect;

import cn.dev33.satoken.stp.StpUtil;
import com.xuan.annotation.RateLimit;
import com.xuan.exception.RateLimitException;
import com.xuan.service.system.IRateLimitService;
import jakarta.servlet.http.HttpServletRequest;
import lombok.RequiredArgsConstructor;
import org.aspectj.lang.JoinPoint;
import org.aspectj.lang.annotation.Aspect;
import org.aspectj.lang.annotation.Before;
import org.aspectj.lang.reflect.MethodSignature;
import org.springframework.stereotype.Component;

/**
 * 接口限流切面，在 MVC 完成鉴权和参数解析后按 {@link RateLimit} 配置扣减令牌。
 */
@Aspect
@Component
@RequiredArgsConstructor
public class RateLimitAspect {

    private final IRateLimitService rateLimitService;
    private final HttpServletRequest httpServletRequest;

    /**
     * 超限或 Redis 不可用时抛出异常，阻止业务方法执行。
     *
     * @param joinPoint 当前控制器方法的连接点
     * @param rateLimit 接口声明的限流规则
     * @throws RateLimitException 请求超过额度或限流服务不可用
     */
    @Before("@annotation(rateLimit)")
    public void checkRateLimit(JoinPoint joinPoint, RateLimit rateLimit) {
        // 1. 按完整方法签名区分重载方法，同一方法的不同路径参数共享额度。
        MethodSignature signature = (MethodSignature) joinPoint.getSignature();
        String endpoint = signature.getMethod().toGenericString();

        // 2. 按注解配置选择令牌桶，限流服务不可用时阻止本次调用。
        String bucket = switch (rateLimit.type()) {
            case IP -> ipBucket(endpoint);
            case USER -> userBucket(endpoint);
            case ENDPOINT -> "endpoint:" + endpoint;
            case GLOBAL -> "global";
        };
        rateLimitService.consumeTokens(bucket, rateLimit);
    }

    /**
     * 同一账号的多个登录终端共享额度。公开接口上的匿名请求按 IP 隔离。
     *
     * @param endpoint 接口方法签名
     * @return 当前账号或匿名客户端的限流桶键
     */
    private String userBucket(String endpoint) {
        Object loginId = StpUtil.getLoginIdDefaultNull();
        return loginId == null ? ipBucket(endpoint) : "user:" + endpoint + ":" + loginId;
    }

    /**
     * 按接口和客户端 IP 区分访问额度。
     *
     * @param endpoint 接口方法签名
     * @return 当前客户端的限流桶键
     */
    private String ipBucket(String endpoint) {
        return "ip:" + endpoint + ":" + httpServletRequest.getRemoteAddr();
    }
}
