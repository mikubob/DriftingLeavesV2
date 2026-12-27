package com.xuan.exception;

/**
 * 请求限流异常，区分访问额度不足和限流服务不可用。
 */
public class RateLimitException extends RuntimeException {

    /**
     * 距离下次重试的秒数，限流服务不可用时为空。
     */
    private final Long retryAfterSeconds;

    /**
     * 创建限流异常。
     *
     * @param message 可向客户端展示的失败原因
     * @param retryAfterSeconds 建议重试间隔，无法估算时为空
     */
    public RateLimitException(String message, Long retryAfterSeconds) {
        super(message);
        this.retryAfterSeconds = retryAfterSeconds;
    }

    /**
     * 读取响应头 Retry-After 所需的等待时间。
     *
     * @return 建议等待的秒数，限流服务不可用时为空
     */
    public Long getRetryAfterSeconds() {
        return retryAfterSeconds;
    }

    /**
     * 限流服务异常时不提供重试时间。
     *
     * @return 限流服务不可用异常
     */
    public static RateLimitException unavailable() {
        return new RateLimitException("限流服务暂不可用，请稍后再试", null);
    }
}
