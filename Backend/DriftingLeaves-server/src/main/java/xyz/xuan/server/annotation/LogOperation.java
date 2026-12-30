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
     * 指定本次后台操作的名称
     *
     * @return 操作名称，如新增、编辑或删除
     */
    String action();

    /**
     * 指定本次操作涉及的业务对象
     *
     * @return 对象类型，如文章或评论
     */
    String targetType();

    /**
     * 指定从请求路径中读取操作对象标识的变量
     *
     * @return 路径变量名，默认为 id
     */
    String targetVariable() default "id";
}
