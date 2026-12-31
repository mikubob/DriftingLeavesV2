package xyz.xuan.pojo.vo;

import lombok.AllArgsConstructor;
import lombok.Data;

/**
 * 第三方平台授权入口
 */
@Data
@AllArgsConstructor
public class UserOauthAuthorizeVO {

    // 含一次性状态值的授权地址
    private String authorizeUrl;
}
