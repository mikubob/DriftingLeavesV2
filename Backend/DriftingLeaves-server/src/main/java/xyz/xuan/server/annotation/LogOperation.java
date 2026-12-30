package xyz.xuan.server.annotation;

import java.lang.annotation.ElementType;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;

/**
 * 记录后台写操作
 */
@Target(ElementType.METHOD)
@Retention(RetentionPolicy.RUNTIME)
public @interface LogOperation {

    /**
     * @return 操作名称
     */
    String action();

    /**
     * @return 操作对象类型
     */
    String targetType();

    /**
     * @return 目标标识的路径变量名
     */
    String targetVariable() default "id";
}
