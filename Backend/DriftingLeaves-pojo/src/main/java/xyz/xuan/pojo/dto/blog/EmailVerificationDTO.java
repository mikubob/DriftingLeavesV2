package xyz.xuan.pojo.dto.blog;

import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import lombok.Data;

/**
 * 邮箱及一次性验证码
 */
@Data
public class EmailVerificationDTO {

    // 目标邮箱
    @NotBlank
    @Email
    @Size(max = 254)
    private String email;

    // 六位数字验证码，保留前导零
    @NotBlank
    @Pattern(regexp = "[0-9]{6}")
    private String emailCode;
}
