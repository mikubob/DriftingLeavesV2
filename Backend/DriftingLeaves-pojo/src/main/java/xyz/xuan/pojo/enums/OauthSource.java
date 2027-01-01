package xyz.xuan.pojo.enums;

import lombok.AllArgsConstructor;
import lombok.Getter;

/**
 * 第三方登录平台，声明顺序为前端展示顺序
 */
@Getter
@AllArgsConstructor
public enum OauthSource {

    GITHUB(LoginMethodEnum.GITHUB),
    GITEE(LoginMethodEnum.GITEE);

    // 登录日志记录的平台登录方式
    private final LoginMethodEnum loginMethod;
}
