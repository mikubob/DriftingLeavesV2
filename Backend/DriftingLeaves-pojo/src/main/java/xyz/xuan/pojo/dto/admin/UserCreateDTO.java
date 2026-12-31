package xyz.xuan.pojo.dto.admin;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import lombok.Data;
import lombok.EqualsAndHashCode;

/**
 * 后台新增用户的资料和初始密码
 */
@Data
@EqualsAndHashCode(callSuper = true)
public class UserCreateDTO extends UserDTO {

    // 初始密码，保留首尾空白
    @NotBlank
    @Size(min = 8, max = 20)
    private String password;
}
