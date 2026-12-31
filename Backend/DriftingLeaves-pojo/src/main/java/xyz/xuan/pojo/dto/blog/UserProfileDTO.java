package xyz.xuan.pojo.dto.blog;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import lombok.Data;

/**
 * 当前用户的公开资料
 */
@Data
public class UserProfileDTO {

    // 显示昵称
    @NotBlank
    @Size(max = 64)
    private String nickname;

    // 个人简介，传 null 清空
    @Size(max = 500)
    private String intro;
}
