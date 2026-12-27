package com.xuan.vo.auth;

import com.fasterxml.jackson.annotation.JsonInclude;
import lombok.Builder;
import lombok.Data;
import lombok.ToString;

/**
 * <p>
 * 登录结果视图类 - 返回当前账号和会话有效期，网页端通过 Cookie 接收凭据。
 * </p>
 */
@Data
@Builder
public class SessionVO {

    /**
     * 会话有效秒数
     */
    private int expiresIn;

    /**
     * 当前账号和授权
     */
    private AccountVO account;

    /**
     * 仅 Android 返回移动端令牌
     */
    @JsonInclude(JsonInclude.Include.NON_NULL)
    @ToString.Exclude
    private String token;
}
