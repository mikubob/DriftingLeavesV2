package xyz.xuan.common.result;

import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

/**
 * 统一响应结果
 *
 * @param <T> 响应数据类型
 */
@Data
@NoArgsConstructor
@AllArgsConstructor
public class ResponseResult<T> {

    // 响应状态码，与 HTTP 状态码一致
    private int code;

    // 响应提示信息
    private String msg;

    // 业务数据，无返回内容时为空
    private T data;

    /**
     * 构建包含业务数据的成功响应
     *
     * @param <T>  数据类型
     * @param data 响应数据
     * @return 成功响应
     */
    public static <T> ResponseResult<T> ok(T data) {
        return new ResponseResult<>(200, "success", data);
    }

    /**
     * 构建不含业务数据的成功响应
     *
     * @return 成功响应
     */
    public static ResponseResult<Void> ok() {
        return ok(null);
    }
}
