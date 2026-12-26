package com.xuan.exception;

/**
 * 可向客户端直接展示提示信息的业务异常。
 */
public class BaseException extends RuntimeException {

    /**
     * 创建包含业务提示的异常。
     *
     * @param message 可向客户端展示的失败原因
     */
    public BaseException(String message) {
        super(message);
    }
}
