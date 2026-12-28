package com.xuan.controller.admin;

import lombok.Data;
import lombok.ToString;

/**
 * 后台接口测试使用的终端会话，凭据不进入断言输出。
 */
@Data
final class AdminTestSession {

    /**
     * 站点来源或移动端标记
     */
    private final String client;

    /**
     * 登录凭据
     */
    @ToString.Exclude
    private final String token;

    /**
     * 登录账号 ID
     */
    private final String accountId;
}
