package com.xuan.controller.admin;

import lombok.Data;
import lombok.ToString;

/**
 * 后台权限测试逐项核对的请求和所需权限。
 */
@Data
final class AdminTestOperation {

    /**
     * HTTP 方法
     */
    private final String method;

    /**
     * 接口路径
     */
    private final String path;

    /**
     * 请求体，可能包含测试密码或验证码
     */
    @ToString.Exclude
    private final String body;

    /**
     * 操作所需的权限码
     */
    private final String permission;
}
