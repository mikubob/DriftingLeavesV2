package com.xuan.dto;

import com.fasterxml.jackson.annotation.JsonAnySetter;
import com.xuan.dto.auth.EmailCodeDTO;
import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import lombok.Getter;

/**
 * <p>
 * 邮箱换绑参数类 - 接收待验证的新邮箱，验证码用途由服务端确定。
 * </p>
 */
@Getter
public class EmailDTO {

    /**
     * 待验证的新邮箱
     */
    @NotBlank
    @Email
    @Size(max = 254)
    private String email;

    /**
     * 沿用登录时的邮箱归一化规则。
     *
     * @param email 原始邮箱
     */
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
