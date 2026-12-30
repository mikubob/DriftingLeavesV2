package xyz.xuan.server.annotation;

import java.lang.annotation.ElementType;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;

/**
 * 按 IP 限制接口访问频率
 */
@Target(ElementType.METHOD)
@Retention(RetentionPolicy.RUNTIME)
public @interface AccessLimit {

    /**
     * @return 限流周期（秒）
     */
    int seconds();

    /**
     * @return 周期内最大访问次数
     */
    int maxCount();
}
