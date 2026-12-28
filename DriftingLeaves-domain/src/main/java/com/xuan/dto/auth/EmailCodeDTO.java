package com.xuan.dto.auth;

import com.xuan.utils.EmailUtil;
import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import lombok.Data;

/**
 * 邮箱验证码参数类，指定接收邮箱和注册或登录用途。
 */
@Data
public class EmailCodeDTO {

    /**
     * 接收验证码的邮箱
     */
    @NotBlank
    @Email
    @Size(max = 254)
    private String email;

    /**
     * REGISTER 用于博客注册，LOGIN 用于当前入口登录
     */
    @NotBlank
    @Pattern(regexp = "REGISTER|LOGIN")
    private String purpose;

    /**
     * 发码和登录使用相同的邮箱格式。
     *
     * @param email 接收验证码的原始邮箱
     */
    public void setEmail(String email) {
        this.email = EmailUtil.normalize(email);
    }
}
