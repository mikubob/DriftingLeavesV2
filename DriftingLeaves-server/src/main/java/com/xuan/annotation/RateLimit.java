package com.xuan.annotation;

import java.lang.annotation.Documented;
import java.lang.annotation.ElementType;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;
import java.util.concurrent.TimeUnit;

/** 在可被 Spring AOP 代理的控制器方法上配置 Redis 令牌桶，每次放行消耗一个令牌。 */
@Documented
@Target(ElementType.METHOD)
@Retention(RetentionPolicy.RUNTIME)
public @interface RateLimit {
    /** 指定哪些请求共享同一个令牌桶。 */
    Type type() default Type.IP;

    /** 每个时间窗口内均匀补充的令牌数。 */
    double tokens() default 10;

    /** 桶容量，也是首次访问时的可用令牌数。 */
    int burstCapacity() default 20;

    /** 补充令牌的时间窗口，结合 {@link #timeUnit()} 换算后至少为一毫秒。 */
    int timeWindow() default 1;

    /** 时间窗口的单位，默认为秒。 */
    TimeUnit timeUnit() default TimeUnit.SECONDS;

    /** 令牌不足时随 HTTP 429 返回给客户端的提示。 */
    String message() default "请求过于频繁，请稍后再试";

    enum Type {
        IP,       // 每个接口按客户端 IP 分桶
        USER,     // 每个接口按 Sa-Token 账号分桶，未登录时按 IP 分桶
        ENDPOINT, // 同一接口的所有客户端共享
        GLOBAL    // 所有标注 GLOBAL 的接口共享
    }
}
