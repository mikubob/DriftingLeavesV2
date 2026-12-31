package xyz.xuan.pojo.dto.blog;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import lombok.Data;
import lombok.EqualsAndHashCode;

/**
 * 通过已验证邮箱找回密码的参数
 */
@Data
@EqualsAndHashCode(callSuper = true)
public class ResetPasswordDTO extends EmailVerificationDTO {

    // 新密码，保留首尾空白
    @NotBlank
    @Size(min = 8, max = 20)
    private String newPassword;
}
