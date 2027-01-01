package xyz.xuan.pojo.enums;

import lombok.AllArgsConstructor;
import lombok.Getter;

/**
 * 邮箱验证码用途，枚举名用于隔离各业务的验证码
 */
@Getter
@AllArgsConstructor
public enum EmailCodePurpose {

    REGISTER("注册账号"),
    RESET_PASSWORD("找回密码"),
    BIND_EMAIL("验证邮箱");

    // 邮件标题和正文中的操作名称
    private final String action;
}
