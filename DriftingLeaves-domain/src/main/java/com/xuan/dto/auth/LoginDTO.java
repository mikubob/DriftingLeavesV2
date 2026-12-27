package com.xuan.dto.auth;

import com.fasterxml.jackson.annotation.JsonAnySetter;
import com.fasterxml.jackson.annotation.JsonSetter;
import com.fasterxml.jackson.annotation.Nulls;
import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import lombok.Data;
import lombok.ToString;

/**
 * <p>
 * 登录参数类 - 接收用户名与密码或邮箱与验证码，两组凭据只能提交一组。
 * </p>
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
    private String emailCode;

    /**
     * 密码必须以字符串提交，避免数字或布尔值被自动转成密码。
     *
     * @param password 保留首尾空白的原始密码
     * @throws IllegalArgumentException 密码未按字符串提交
     */
    public void setPassword(Object password) {
        if (!(password instanceof String value)) {
            throw new IllegalArgumentException("密码应为字符串");
        }
        this.password = value;
    }

    /**
     * 邮件码必须以字符串提交，保留前导零。
     *
     * @param emailCode 登录时提交的邮件验证码
     * @throws IllegalArgumentException 邮件验证码未按字符串提交
     */
    public void setEmailCode(Object emailCode) {
        if (!(emailCode instanceof String value)) {
            throw new IllegalArgumentException("邮件码应为字符串");
        }
        this.emailCode = value;
    }

    /**
     * 按发码时的规则归一化邮箱。
     *
     * @param email 登录时提交的邮箱
     */
    @JsonSetter(nulls = Nulls.FAIL)
    public void setEmail(String email) {
        this.email = EmailCodeDTO.normalize(email);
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
