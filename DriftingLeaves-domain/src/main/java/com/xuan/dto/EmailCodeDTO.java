package com.xuan.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import lombok.Getter;
import lombok.Setter;

/**
 * 邮箱验证码参数类，指定接收邮箱和注册或登录用途。
 */
@Getter
@Setter
public class EmailCodeDTO extends EmailDTO {

    /**
     * REGISTER 用于博客注册，LOGIN 用于当前入口登录
     */
    @NotBlank
    @Pattern(regexp = "REGISTER|LOGIN")
    private String purpose;
}
