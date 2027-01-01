package xyz.xuan.pojo.dto.blog;

import cn.hutool.core.util.StrUtil;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import lombok.Data;
import lombok.EqualsAndHashCode;
import xyz.xuan.pojo.entity.User;

/**
 * 博客邮箱注册参数
 */
@Data
@EqualsAndHashCode(callSuper = true)
public class UserRegisterDTO extends EmailVerificationDTO {

    // 登录用户名
    @NotBlank
    @Pattern(regexp = User.USERNAME_PATTERN)
    private String username;

    // 显示昵称
    @NotBlank
    @Size(max = 64)
    private String nickname;

    // 本站密码，保留首尾空白
    @NotBlank
    @Size(min = 8, max = 20)
    private String password;

    /**
     * 去除用户名首尾空白
     *
     * @param username 登录用户名
     */
    public void setUsername(String username) {
        this.username = StrUtil.trim(username, 0, Character::isWhitespace);
    }
}
