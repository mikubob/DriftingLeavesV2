package com.xuan.service.system;

import com.xuan.annotation.RateLimit;

/**
 * 请求限流服务接口。
 */
public interface IRateLimitService {

    /**
     * 按控制器方法上的限流配置扣减令牌。
     *
     * @param bucket 限流键
     * @param rateLimit 接口限流配置
     */
    void consumeTokens(String bucket, RateLimit rateLimit);

    /**
     * 按指定的限流键设置每分钟的请求额度。
     *
     * @param bucket 限流键
     * @param limit 每分钟补充的令牌数及桶容量
     */
    void consumeTokensPerMinute(String bucket, int limit);
}
