package xyz.xuan.pojo.dto;

import jakarta.validation.constraints.AssertTrue;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import lombok.Data;
import lombok.ToString;

import java.nio.charset.StandardCharsets;

/**
 * 博客和后台共用的密码登录参数
 */
@Data
public class PasswordLoginDTO {

    // 用户名或已验证的邮箱
    @NotBlank
    @Size(max = 254)
    @Pattern(regexp = "[\\p{IsHan}a-zA-Z0-9_-]{1,64}|[^@\\s]+@[^@\\s]+")
    private String account;

    // 本站密码，保留首尾空白
    @NotBlank
    @Size(min = 8, max = 64)
    @ToString.Exclude
    private String password;

    /**
     * 去除登录账号首尾的空白字符
     *
     * @param account 用户名或邮箱
     */
    public void setAccount(String account) {
        if (account != null) {
            account = account.strip();
        }
        this.account = account;
    }

    /**
     * 校验密码编码后的字节数，避免超过 BCrypt 的长度限制
     *
     * @return 密码的 UTF-8 编码是否在 72 字节以内，空值由必填校验处理
     */
    @AssertTrue
    public boolean isPasswordWithinLimit() {
        if (password == null) {
            return true;
        }
        int byteLength = password.getBytes(StandardCharsets.UTF_8).length;
        return byteLength <= 72;
    }
}
