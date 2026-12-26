package com.xuan.security.password;

import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.stereotype.Component;

import java.nio.charset.StandardCharsets;

/**
 * 使用 BCrypt 校验本站登录密码。
 */
@Component
public class PasswordHasher {

    private final BCryptPasswordEncoder encoder = new BCryptPasswordEncoder();

    /**
     * 创建账号和登录都保留密码首尾的空格。
     *
     * @param password 未裁剪的原始密码
     */
    public void validate(String password) {
        // 中文等字符在 UTF-8 下会占多个字节，所以还要检查 BCrypt 的 72 字节上限。
        int length = password.codePointCount(0, password.length());
        if (length < 8 || length > 64 || password.getBytes(StandardCharsets.UTF_8).length > 72) {
            throw new IllegalArgumentException("密码长度不合法");
        }
    }

    /**
     * 校验并生成带随机盐的本站密码哈希。
     *
     * @param password 未裁剪的原始密码
     * @return 可保存到账号表的 BCrypt 哈希
     */
    public String hash(String password) {
        validate(password);
        return encoder.encode(password);
    }

    /**
     * 校验原始密码，未设置本站密码的账号不能通过密码登录。
     *
     * @param password 未裁剪的密码
     * @param hash 数据库中的密码哈希，未设密码时为空
     * @return 是否匹配
     */
    public boolean matches(String password, String hash) {
        return hash != null && encoder.matches(password, hash);
    }
}
