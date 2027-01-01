package xyz.xuan.pojo.enums;

import lombok.AllArgsConstructor;
import lombok.Getter;

/**
 * 邮箱验证码用途，枚举名用于隔离各业务的验证码
 */
@Getter
@AllArgsConstructor
public enum EmailCodePurpose {

    REGISTER("注册账号", EmailTemplate.REGISTER),
    RESET_PASSWORD("找回密码", EmailTemplate.RESET_PASSWORD),
    BIND_EMAIL("绑定邮箱", EmailTemplate.BIND_EMAIL);

    // 单个验证码允许的错误次数
    public static final int MAX_ATTEMPTS = 5;

    // 验证码卡片中的操作名称
    private final String action;

    // 该用途对应的邮件主题和正文
    private final EmailTemplate template;
}
