package com.xuan.dto.auth;

import com.fasterxml.jackson.annotation.JsonAnySetter;
import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import lombok.Data;

import java.util.Locale;

/**
 * <p>
 * 邮箱验证码参数类 - 指定接收邮箱和注册或登录用途。
 * </p>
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
        this.email = normalize(email);
    }

    /**
     * 去掉邮箱首尾空白，忽略大小写。
     *
     * @param email 原始邮箱
     * @return 归一化后的邮箱
     */
    public static String normalize(String email) {
        return email == null ? null : email.strip().toLowerCase(Locale.ROOT);
    }

    /**
     * 拒绝未声明的请求字段。
     *
     * @param field 未声明的字段名
     * @param value 客户端提交的字段值
     */
    @JsonAnySetter
    public void rejectUnknownField(String field, Object value) {
        throw new IllegalArgumentException("不支持该字段");
    }
}
