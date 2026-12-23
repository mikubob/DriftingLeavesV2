package com.xuan.exception;

/** 限流拒绝原因。限流服务不可用时无法预估重试时间。 */
public class RateLimitException extends RuntimeException {
    private final Long retryAfterSeconds;

    public RateLimitException(String message, Long retryAfterSeconds) {
        super(message);
        this.retryAfterSeconds = retryAfterSeconds;
    }

    public Long getRetryAfterSeconds() {
        return retryAfterSeconds;
    }

    public static RateLimitException unavailable() {
        return new RateLimitException("限流服务暂不可用，请稍后再试", null);
    }
}
