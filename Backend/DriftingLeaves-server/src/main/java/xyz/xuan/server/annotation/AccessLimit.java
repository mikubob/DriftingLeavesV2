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
     * 设置同一 IP 访问当前接口的计数周期
     *
     * @return 限流周期，单位为秒
     */
    int seconds();

    /**
     * 限制一个计数周期内的请求次数
     *
     * @return 同一 IP 允许的最大请求次数
     */
    int maxCount();

    /**
     * 区分同一路径下独立计数的业务用途
     *
     * @return 固定分组名，默认按接口计数
     */
    String group() default "";
}
