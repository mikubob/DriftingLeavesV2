package xyz.xuan.pojo.enums;

import lombok.AllArgsConstructor;
import lombok.Getter;

/**
 * 登录方式
 */
@Getter
@AllArgsConstructor
public enum LoginMethodEnum {

    USERNAME("用户名"),
    EMAIL("邮箱"),
    GITHUB("GitHub"),
    GITEE("Gitee");

    // 登录方式说明
    private final String description;
}
