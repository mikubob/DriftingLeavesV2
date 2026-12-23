package com.xuan.exception;

/** 可向客户端直接展示提示信息的业务异常。 */
public class BaseException extends RuntimeException {
    public BaseException(String message) {
        super(message);
    }
}
