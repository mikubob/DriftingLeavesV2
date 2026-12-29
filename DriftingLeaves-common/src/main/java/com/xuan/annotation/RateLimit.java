package com.xuan.annotation;

import java.lang.annotation.Documented;
import java.lang.annotation.ElementType;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;
import java.util.concurrent.TimeUnit;

/**
 * 在可被 Spring AOP 代理的控制器方法上配置 Redis 令牌桶，每次放行消耗一个令牌。
 */
@Documented
@Target(ElementType.METHOD)
@Retention(RetentionPolicy.RUNTIME)
public @interface RateLimit {

    /**
     * 按指定范围划分共享访问额度的请求。
     *
     * @return 令牌桶划分方式
     */
    Type type() default Type.IP;

    /**
     * 令牌在时间窗口内均匀补充，允许按小数配置补充速率。
     *
     * @return 一个时间窗口内补充的令牌数
     */
    double tokens() default 10;

    /**
     * 桶容量，也是首次访问时的可用令牌数。
     *
     * @return 最多可积累的令牌数
     */
    int burstCapacity() default 20;

    /**
     * 补充令牌的时间窗口，结合 {@link #timeUnit()} 换算后至少为一毫秒。
     *
     * @return 补充令牌的时间窗口长度
     */
    int timeWindow() default 1;

    /**
     * 指定 {@link #timeWindow()} 使用的单位，默认为秒。
     *
     * @return 时间窗口单位
     */
    TimeUnit timeUnit() default TimeUnit.SECONDS;

    /**
     * 令牌不足时随 HTTP 429 返回给客户端的提示。
     *
     * @return 请求超限时的提示信息
     */
    String message() default "请求过于频繁，请稍后再试";

    /**
     * 令牌桶的共享范围。
     */
    enum Type {
        IP,       // 每个接口按客户端 IP 分桶
        USER,     // 每个接口按 Sa-Token 账号分桶，未登录时按 IP 分桶
        ENDPOINT, // 同一接口的所有客户端共享
        GLOBAL    // 所有标注 GLOBAL 的接口共享
    }
}
