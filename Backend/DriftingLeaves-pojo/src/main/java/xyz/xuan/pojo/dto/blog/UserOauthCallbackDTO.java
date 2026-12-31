package xyz.xuan.pojo.dto.blog;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import lombok.Data;

/**
 * 博客第三方授权回调参数
 */
@Data
public class UserOauthCallbackDTO {

    // 平台返回的一次性授权码
    @NotBlank
    @Pattern(regexp = "[\\x21-\\x7E]{1,512}")
    private String code;

    // 获取授权地址时生成的状态值
    @NotBlank
    @Pattern(regexp = "[0-9a-f]{32}")
    private String state;
}
