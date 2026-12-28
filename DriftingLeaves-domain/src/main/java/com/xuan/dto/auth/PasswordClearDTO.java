package com.xuan.dto.auth;

import jakarta.validation.constraints.NotNull;
import lombok.Getter;
import lombok.Setter;

/**
 * 清除本站密码时提交的原密码。
 */
@Getter
@Setter
public class PasswordClearDTO {

    /**
     * 用于核验本人身份的现有密码
     */
    @NotNull
    private String currentPassword;
}
