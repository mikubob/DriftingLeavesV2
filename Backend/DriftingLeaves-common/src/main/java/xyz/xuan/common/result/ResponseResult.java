package xyz.xuan.common.result;

/**
 * 统一响应结果
 *
 * @param <T>  数据类型
 * @param code 状态码
 * @param msg  提示信息
 * @param data 响应数据
 */
public record ResponseResult<T>(int code, String msg, T data) {

    /**
     * 返回成功结果
     *
     * @param <T>  数据类型
     * @param data 响应数据
     * @return 成功响应
     */
    public static <T> ResponseResult<T> ok(T data) {
        return new ResponseResult<>(200, "success", data);
    }

    /**
     * 返回无数据的成功结果
     *
     * @return 成功响应
     */
    public static ResponseResult<Void> ok() {
        return ok(null);
    }
}
