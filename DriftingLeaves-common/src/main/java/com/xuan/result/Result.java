package com.xuan.result;

import java.util.List;

/**
 * 统一响应类 - 封装接口的业务状态、提示信息、返回数据和字段错误。
 *
 * @param <T> 业务数据类型
 * @param code 业务状态码，成功时为 {@code OK}
 * @param msg 面向调用方的提示信息
 * @param data 请求成功时返回的业务数据
 * @param errors 字段错误列表，无错误时为空列表
 */
public record Result<T>(String code, String msg, T data, List<FieldError> errors) {

    /**
     * 创建成功响应。
     *
     * @param <T> 业务数据类型
     * @param data 返回给调用方的数据
     * @return 包含业务数据的成功响应
     */
    public static <T> Result<T> ok(T data) {
        return new Result<>("OK", "操作成功", data, List.of());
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
     *
     * @param field 请求字段名
     * @param message 该字段的校验提示
     */
    public record FieldError(String field, String message) {}
}
