package com.xuan.vo.auth;

import com.fasterxml.jackson.annotation.JsonInclude;
import lombok.Builder;
import lombok.Data;
import lombok.ToString;

/**
 * 登录结果，网页会话仅通过 Cookie 传递。
 */
@Data
@Builder
public class SessionVO {

    /** 会话有效秒数。 */
    private int expiresIn;

    /** 当前账号和授权。 */
    private AccountVO account;

    /** 仅 Android 返回移动端令牌。 */
    @JsonInclude(JsonInclude.Include.NON_NULL)
    @ToString.Exclude
    private String token;
}
