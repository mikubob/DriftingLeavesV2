package com.xuan.result;

import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;
import lombok.experimental.SuperBuilder;

import java.util.List;

/**
 * 统一响应类 - 封装接口的业务状态、提示信息、返回数据和字段错误。
 *
 * @param <T> 业务数据类型
 */
@Data
@SuperBuilder
@NoArgsConstructor
@AllArgsConstructor
public class Result<T> {

    /**
     * 业务状态码，成功时为 {@code OK}
     */
    private String code;
    /**
     * 面向调用方的提示信息
     */
    private String msg;
    /**
     * 返回给调用方的数据
     */
    private T data;
    /**
     * 字段错误列表，无错误时为空列表
     */
    private List<FieldError> errors;

    /**
     * 创建成功响应。
     *
     * @param <T> 业务数据类型
     * @param data 返回给调用方的数据
     * @return 包含业务数据的成功响应
     */
    public static <T> Result<T> ok(T data) {
        return new Result<>("OK", "成功", data, List.of());
    }

    /**
     * 创建不含业务数据的失败响应。
     *
     * @param code 业务错误码
     * @param message 失败原因
     * @return 业务数据为空的失败响应
     */
    public static Result<Void> error(String code, String message) {
        return new Result<>(code, message, null, List.of());
    }

    /**
     * 字段错误信息 - 标明校验失败的字段及原因。
     */
    @Data
    @SuperBuilder
    @NoArgsConstructor
    @AllArgsConstructor
    public static class FieldError {

        /**
         * 请求字段名
         */
        private String field;
        /**
         * 该字段的校验提示
         */
        private String message;
    }
}
