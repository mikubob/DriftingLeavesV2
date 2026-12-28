package com.xuan.annotation;

import com.xuan.enumeration.OperationType;

import java.lang.annotation.Documented;
import java.lang.annotation.ElementType;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;

/**
 * 标记需要记录操作日志的后台写接口。
 */
@Documented
@Target(ElementType.METHOD)
@Retention(RetentionPolicy.RUNTIME)
public @interface OperationLog {

    /**
     * 操作类型。
     *
     * @return 操作类型
     */
    OperationType value();

    /**
     * 操作目标，如 blog:category。
     *
     * @return 操作目标编码
     */
    String target();

    /**
     * 从方法参数或返回值提取单个 ID、ID 列表或配置键的 SpEL 表达式。
     *
     * @return 目标 ID 表达式
     */
    String targetId();

    /**
     * 允许记录的请求体字段，默认不记录业务字段。
     *
     * @return 允许记录的字段名列表
     */
    String[] fields() default {};
}
