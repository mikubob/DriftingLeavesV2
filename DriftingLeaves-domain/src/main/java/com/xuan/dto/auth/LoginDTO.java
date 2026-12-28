package com.xuan.dto.auth;

import com.fasterxml.jackson.annotation.JsonSetter;
import com.fasterxml.jackson.annotation.Nulls;
import com.xuan.utils.EmailUtil;
import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import lombok.Data;
import lombok.ToString;

/**
 * 登录参数类，接收用户名与密码或邮箱与验证码，两组凭据只能提交一组。
 */
@Data
@ToString(onlyExplicitlyIncluded = true)
public class LoginDTO {

    /**
     * 登录名，忽略大小写
     */
    @JsonSetter(nulls = Nulls.FAIL)
    @Pattern(regexp = "[a-zA-Z0-9_]{3,64}")
    private String username;

    /**
     * 登录密码，保留首尾空白
     */
    @JsonSetter(nulls = Nulls.FAIL)
    private String password;

    /**
     * 登录邮箱
     */
    @Email
    @Size(min = 1, max = 254)
    private String email;

    /**
     * 六位数字邮件码，保留前导零
     */
    @Pattern(regexp = "[0-9]{6}")
    @JsonSetter(nulls = Nulls.FAIL)
    private String emailCode;

    /**
     * 按发码时的规则归一化邮箱。
     *
     * @param email 登录时提交的邮箱
     */
    @JsonSetter(nulls = Nulls.FAIL)
    public void setEmail(String email) {
        this.email = EmailUtil.normalize(email);
    }
}
