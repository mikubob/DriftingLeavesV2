package com.xuan.dto.auth;

import com.fasterxml.jackson.annotation.JsonSetter;
import com.fasterxml.jackson.annotation.Nulls;
import jakarta.validation.constraints.NotNull;
import lombok.Getter;
import lombok.Setter;

/**
 * 设置或修改密码，首次设密必须省略原密码。
 */
@Getter
@Setter
public class PasswordSetDTO {

    /**
     * 原密码，首次设置时省略，修改已有密码时必填
     */
    @JsonSetter(nulls = Nulls.FAIL)
    private String currentPassword;

    /**
     * 本次设置的新密码
     */
    @NotNull
    private String newPassword;
}
