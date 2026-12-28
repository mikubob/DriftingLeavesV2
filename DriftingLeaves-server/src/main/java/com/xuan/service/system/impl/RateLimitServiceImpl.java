package com.xuan.service.system.impl;

import com.xuan.annotation.RateLimit;
import com.xuan.exception.RateLimitException;
import com.xuan.service.system.IRateLimitService;
import lombok.RequiredArgsConstructor;
import org.springframework.core.io.ClassPathResource;
import org.springframework.dao.DataAccessException;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.data.redis.core.script.RedisScript;
import org.springframework.stereotype.Service;

import java.util.List;

/**
 * 请求限流服务实现类。
 */
@Service
@RequiredArgsConstructor
public class RateLimitServiceImpl implements IRateLimitService {

    private static final String KEY_PREFIX = "drifting-leaves:rate-limit:";
    private static final RedisScript<Long> TOKEN_BUCKET_SCRIPT =
            RedisScript.of(new ClassPathResource("lua/token-bucket.lua"), Long.class);

    private final StringRedisTemplate stringRedisTemplate;

    /**
     * 按控制器方法上的限流配置扣减令牌。
     *
     * @param bucket 限流键
     * @param rateLimit 接口限流配置
     */
    @Override
    public void consumeTokens(String bucket, RateLimit rateLimit) {
        consumeTokens(bucket, rateLimit.timeUnit().toMillis(rateLimit.timeWindow()), rateLimit.burstCapacity(),
                rateLimit.tokens(), rateLimit.message());
    }

    /**
     * 按指定的限流键设置每分钟的请求额度。
     *
     * @param bucket 限流键
     * @param limit 每分钟补充的令牌数及桶容量
     */
    @Override
    public void consumeTokensPerMinute(String bucket, int limit) {
        try {
            consumeTokens(bucket, 60_000L, limit, limit, "请求过于频繁，请稍后再试");
        } catch (DataAccessException ex) {
            throw RateLimitException.unavailable();
        }
    }

    /**
     * 多个实例共用 Redis 令牌桶，脚本返回下一枚令牌的等待毫秒数，0 表示放行。
     *
     * @param bucket 同一组请求共用的限流键
     * @param windowMs 补充令牌的时间窗口，单位为毫秒
     * @param capacity 桶内最多可积累的令牌数
     * @param tokens 每个时间窗口补充的令牌数
     * @param message 请求超过额度时返回的提示
     * @throws IllegalStateException 令牌桶配置不合法
     * @throws RateLimitException 脚本未返回有效等待时间或当前额度不足
     */
    private void consumeTokens(String bucket, long windowMs, int capacity, double tokens, String message) {
        // 1. 执行脚本前排除非法容量和可能溢出的等待时间。
        if (windowMs < 1 || capacity < 1 || !Double.isFinite(tokens) || tokens <= 0
                || windowMs * (double) capacity / tokens >= Long.MAX_VALUE) {
            throw new IllegalStateException("无效的令牌桶配置");
        }

        // 2. 只有脚本明确返回 0 才放行，等待时间向上取整为秒。
        Long waitMs = stringRedisTemplate.execute(TOKEN_BUCKET_SCRIPT, List.of(KEY_PREFIX + bucket),
                Integer.toString(capacity), Double.toString(tokens), Long.toString(windowMs));
        if (waitMs == null || waitMs < 0) {
            throw RateLimitException.unavailable();
        }
        if (waitMs > 0) {
            throw new RateLimitException(message, Math.ceilDiv(waitMs, 1000L));
        }
    }
}
