package xyz.xuan.server.properties;

import lombok.Getter;
import lombok.Setter;
import org.springframework.boot.context.properties.ConfigurationProperties;
import xyz.xuan.pojo.enums.OauthSource;

/**
 * 博客第三方登录平台配置
 */
@Getter
@Setter
@ConfigurationProperties(prefix = "app.justauth")
public class UserOauthProperties {

    // GitHub 应用
    private Provider github = new Provider();

    // Gitee 应用
    private Provider gitee = new Provider();

    /**
     * 按平台标识读取配置
     *
     * @param source 平台标识
     * @return 平台应用配置
     */
    public Provider getProvider(OauthSource source) {
        return switch (source) {
            case GITHUB -> github;
            case GITEE -> gitee;
        };
    }

    /**
     * 第三方应用凭据和回跳地址
     */
    @Getter
    @Setter
    public static class Provider {

        // 应用标识
        private String clientId;

        // 应用密钥
        private String clientSecret;

        // 平台登记的博客授权完成页
        private String redirectUri;
    }
}
