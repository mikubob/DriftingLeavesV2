package xyz.xuan.pojo.dto;

import cn.hutool.core.util.StrUtil;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import lombok.Data;
import xyz.xuan.pojo.entity.User;

/**
 * 博客和后台共用的密码登录参数
 */
@Data
public class PasswordLoginDTO {

    // 用户名或已验证的邮箱
    @NotBlank
    @Size(max = 254)
    @Pattern(regexp = User.USERNAME_PATTERN + "|[^@\\s]+@[^@\\s]+")
    private String account;

    // 本站密码，保留首尾空白
    @NotBlank
    @Size(min = 8, max = 20)
    private String password;

    /**
     * 去除登录账号首尾的空白字符
     *
     * @param account 用户名或邮箱
     */
    public void setAccount(String account) {
        this.account = StrUtil.trim(account, 0, Character::isWhitespace);
    }
}
