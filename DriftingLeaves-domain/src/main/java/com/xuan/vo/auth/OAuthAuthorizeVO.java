package com.xuan.vo.auth;

import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.ToString;

/**
 * 浏览器打开的授权地址及有效秒数。
 */
@Data
@AllArgsConstructor
public class OAuthAuthorizeVO {

    /**
     * 当前浏览器应打开的第三方授权地址
     */
    @ToString.Exclude
    private String authorizationUrl;

    /**
     * 授权状态的有效秒数
     */
    private int expiresIn;
}
