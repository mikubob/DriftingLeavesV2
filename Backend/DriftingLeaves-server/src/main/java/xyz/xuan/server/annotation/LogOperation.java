package xyz.xuan.server.annotation;

import xyz.xuan.pojo.enums.OperationType;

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
     * 操作名称
     *
     * @return 操作名称，如新增、编辑或删除
     */
    OperationType action();

    /**
     * 操作对象类型
     *
     * @return 对象类型，如文章或评论
     */
    String targetType();

    /**
     * 操作目标标识的提取规则
     *
     * @return 只读 SpEL 表达式，默认取方法参数 id
     */
    String targetId() default "#id";
}
