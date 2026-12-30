package xyz.xuan.server.properties;

import jakarta.validation.constraints.NotNull;
import lombok.Getter;
import lombok.Setter;
import org.hibernate.validator.constraints.time.DurationMin;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.validation.annotation.Validated;

import java.time.Duration;

/**
 * 验证码和第三方授权状态的有效期
 */
@Getter
@Setter
@Validated
@ConfigurationProperties(prefix = "app.verification")
public class VerificationProperties {

    // 图形验证码有效期
    @NotNull
    @DurationMin(seconds = 1)
    private Duration captchaTtl;

    // 邮箱验证码有效期
    @NotNull
    @DurationMin(seconds = 1)
    private Duration emailCodeTtl;

    // 第三方授权状态有效期
    @NotNull
    @DurationMin(seconds = 1)
    private Duration oauthStateTtl;
}
