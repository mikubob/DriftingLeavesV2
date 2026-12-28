package com.xuan.annotation;

import com.xuan.enumeration.OperationType;

import java.lang.annotation.Documented;
import java.lang.annotation.ElementType;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;

/**
 * 标记需要审计的后台和本人写操作。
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
     * 从方法参数、返回值或操作前的 #operatorId 提取目标的 SpEL 表达式。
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

    /**
     * 采集表单字段时必须指定固定分组名，避免 Java 参数改名影响日志读取。
     *
     * @return 快照中的表单键，不采集表单时可省略
     */
    String fieldsKey() default "";
}
