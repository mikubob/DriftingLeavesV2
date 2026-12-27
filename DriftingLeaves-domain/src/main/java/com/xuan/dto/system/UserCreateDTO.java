package com.xuan.dto.system;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import lombok.Getter;

/**
 * <p>
 * 新增账号参数类 - 在账号资料中补充登录名和初始密码。
 * </p>
 */
@Getter
public class UserCreateDTO extends UserFormDTO {

    /**
     * 登录名，保留原始大小写
     */
    @NotBlank
    @Pattern(regexp = "[a-zA-Z0-9_]{3,64}")
    private String username;

    /**
     * 初始密码，保留首尾空白
     */
    @NotNull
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

    /**
     * 登录名仅接受字符串。
     *
     * @param username 原始登录名
     */
    public void setUsername(Object username) {
        if (!(username instanceof String value)) {
            throw new IllegalArgumentException("用户名必须为文本");
        }
        this.username = value;
    }

    /**
     * 密码保留首尾空白，不接受数字自动转换。
     *
     * @param password 原始密码
     */
    public void setPassword(Object password) {
        if (!(password instanceof String value)) {
            throw new IllegalArgumentException("密码必须为文本");
        }
        this.password = value;
    }
}
