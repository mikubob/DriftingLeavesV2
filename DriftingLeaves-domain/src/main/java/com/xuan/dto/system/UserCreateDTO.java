package com.xuan.dto.system;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import lombok.Getter;
import lombok.Setter;

/**
 * 新增账号参数类，在账号资料中补充登录名和初始密码。
 */
@Getter
public class UserCreateDTO extends UserFormDTO {

    /**
     * 登录名，保留原始大小写
     */
    @NotBlank
    @Pattern(regexp = "[a-zA-Z0-9_]{3,64}")
    @Setter
    private String username;

    /**
     * 初始密码，保留首尾空白
     */
    @NotNull
    @Setter
    private String password;

    /**
     * 新增时必须填写昵称。
     *
     * @return 账号昵称
     */
    @Override
    @NotBlank
    public String getNickname() {
        return super.getNickname();
    }
}
