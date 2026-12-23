package com.xuan.service;

import com.xuan.annotation.RateLimit;
import com.xuan.exception.RateLimitException;
import lombok.RequiredArgsConstructor;
import org.springframework.core.io.ClassPathResource;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.data.redis.core.script.RedisScript;
import org.springframework.stereotype.Service;

import java.util.List;

/** 通过 Redis Lua 脚本原子地补充和扣减令牌，多个应用实例共享同一份额度。 */
@Service
@RequiredArgsConstructor
public class RateLimitService {
    private static final String KEY_PREFIX = "drifting-leaves:rate-limit:";
    private static final RedisScript<Long> TOKEN_BUCKET_SCRIPT =
            RedisScript.of(new ClassPathResource("lua/token-bucket.lua"), Long.class);

    private final StringRedisTemplate stringRedisTemplate;

    /** 脚本返回 0 表示放行，正数表示下一枚令牌可用前的等待毫秒数。 */
    public void consume(String bucket, RateLimit rateLimit) {
        long windowMs = rateLimit.timeUnit().toMillis(rateLimit.timeWindow());
        int capacity = rateLimit.burstCapacity();
        double tokens = rateLimit.tokens();
        if (windowMs < 1 || capacity < 1 || !Double.isFinite(tokens) || tokens <= 0
                || windowMs * (double) capacity / tokens >= Long.MAX_VALUE) {
            throw new IllegalStateException("无效的令牌桶配置：" + rateLimit);
        }

        Long waitMs = stringRedisTemplate.execute(TOKEN_BUCKET_SCRIPT, List.of(KEY_PREFIX + bucket),
                Integer.toString(capacity), Double.toString(tokens), Long.toString(windowMs));
        if (waitMs == null || waitMs < 0) {
            throw RateLimitException.unavailable();
        }
        if (waitMs > 0) {
            throw new RateLimitException(rateLimit.message(), Math.ceilDiv(waitMs, 1000L));
        }
    }
}
