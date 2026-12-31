package xyz.xuan.pojo.dto.admin;

import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import lombok.Data;

/**
 * 后台新增和编辑用户的基本资料
 */
@Data
public class UserDTO {

    // 登录用户名
    @NotBlank
    @Pattern(regexp = "[\\p{IsHan}a-zA-Z0-9_-]{1,64}")
    private String username;

    // 显示昵称
    @NotBlank
    @Size(max = 64)
    private String nickname;

    // 绑定邮箱，空白表示解除绑定
    @Email
    @Size(max = 254)
    private String email;

    // 头像对象键，传 null 清空
    @Size(max = 512)
    private String avatar;

    // 个人简介，传 null 清空
    @Size(max = 500)
    private String intro;

    /**
     * 去除用户名首尾空白
     *
     * @param username 登录用户名
     */
    public void setUsername(String username) {
        if (username != null) {
            username = username.strip();
        }
        this.username = username;
    }

    /**
     * 将未填写的邮箱统一保存为空值
     *
     * @param email 绑定邮箱
     */
    public void setEmail(String email) {
        if (email == null || email.isBlank()) {
            this.email = null;
            return;
        }
        this.email = email.strip();
    }
}
