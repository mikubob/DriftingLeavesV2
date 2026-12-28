package com.xuan.dto.auth;

import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import lombok.Getter;
import lombok.Setter;

/**
 * 网页授权只接受登录或绑定。
 */
@Getter
@Setter
public class OAuthAuthorizeDTO {

    /**
     * 授权用途，LOGIN 登录，BIND 绑定当前账号
     */
    @NotNull
    @Pattern(regexp = "LOGIN|BIND")
    private String operation;
}
