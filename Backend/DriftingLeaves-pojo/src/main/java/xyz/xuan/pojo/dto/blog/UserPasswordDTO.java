package xyz.xuan.pojo.dto.blog;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import lombok.Data;

/**
 * 个人中心设置或修改密码的参数
 */
@Data
public class UserPasswordDTO {

    // 新密码，保留首尾空白
    @NotBlank
    @Size(min = 8, max = 20)
    private String newPassword;
}
