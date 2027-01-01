package xyz.xuan.pojo.vo;

import lombok.AllArgsConstructor;
import lombok.Data;
import xyz.xuan.pojo.enums.OauthAction;

/**
 * 第三方授权结果
 */
@Data
@AllArgsConstructor
public class UserOauthCallbackVO {

    // 授权用途，LOGIN 登录，BIND 绑定
    private OauthAction action;

    // 博客令牌，绑定时为空
    private String token;

    // 剩余有效秒数，绑定时为空
    private Long expiresIn;
}
