package xyz.xuan.pojo.dto.blog;

import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import lombok.Data;

/**
 * 发送邮箱验证码的参数
 */
@Data
public class EmailCodeDTO {

    // 目标邮箱
    @NotBlank
    @Email
    @Size(max = 254)
    private String email;

    // 注册、找回密码或验证邮箱
    @NotBlank
    @Pattern(regexp = "REGISTER|RESET_PASSWORD|BIND_EMAIL")
    private String purpose;

    // 图形验证码标识
    @NotBlank
    @Size(max = 64)
    private String captchaId;

    // 图片中的字符
    @NotBlank
    @Size(max = 16)
    private String captcha;
}
