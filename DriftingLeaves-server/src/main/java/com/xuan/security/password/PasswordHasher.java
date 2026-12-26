package com.xuan.security.password;

import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.stereotype.Component;

/**
 * 使用 BCrypt 校验本站登录密码。
 */
@Component
public class PasswordHasher {

    private final BCryptPasswordEncoder encoder = new BCryptPasswordEncoder();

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
