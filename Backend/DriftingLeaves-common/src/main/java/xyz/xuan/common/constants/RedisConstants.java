package xyz.xuan.common.constants;

import lombok.AccessLevel;
import lombok.NoArgsConstructor;

/**
 * Redis 业务键前缀
 */
@NoArgsConstructor(access = AccessLevel.PRIVATE)
public final class RedisConstants {

    // Sa-Token 会话
    public static final String SESSION = "dl:session:";

    // 接口限流
    public static final String RATE_LIMIT = "dl:limit:";

    // 图形验证码
    public static final String CAPTCHA = "dl:captcha:";

    // 邮箱验证码
    public static final String EMAIL_CODE = "dl:email-code:";

    // 第三方授权状态
    public static final String OAUTH_STATE = "dl:oauth:state:";

    // 第三方授权码去重
    public static final String OAUTH_CODE = "dl:oauth:code:";
}
