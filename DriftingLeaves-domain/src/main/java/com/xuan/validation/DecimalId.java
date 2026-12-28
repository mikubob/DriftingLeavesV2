package com.xuan.validation;

import com.xuan.utils.IdUtil;
import jakarta.validation.Constraint;
import jakarta.validation.Payload;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Pattern;

import java.lang.annotation.Documented;
import java.lang.annotation.ElementType;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;

/**
 * 校验保留字符串类型的正整数 ID，是否必填由各接口单独约束。
 */
@Documented
@Target({ElementType.FIELD, ElementType.PARAMETER, ElementType.TYPE_USE})
@Retention(RetentionPolicy.RUNTIME)
@Constraint(validatedBy = {})
@Pattern(regexp = DecimalId.REGEXP)
@Max(Long.MAX_VALUE)
public @interface DecimalId {

    /**
     * 限定十进制写法，实际范围由 Long 解析或上限约束校验。
     */
    String REGEXP = IdUtil.REGEXP;

    /**
     * 提供默认错误说明。
     *
     * @return 校验失败时的提示
     */
    String message() default "请提交有效的正整数 ID 字符串";

    /**
     * 指定哪些分组执行此约束。
     *
     * @return 参与校验的分组
     */
    Class<?>[] groups() default {};

    /**
     * 按需传递校验元数据。
     *
     * @return 校验约束的附加信息
     */
    Class<? extends Payload>[] payload() default {};
}
