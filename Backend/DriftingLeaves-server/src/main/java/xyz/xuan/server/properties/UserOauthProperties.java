package xyz.xuan.server.properties;

import cn.hutool.core.util.StrUtil;
import lombok.Getter;
import lombok.Setter;
import org.springframework.boot.context.properties.ConfigurationProperties;
import xyz.xuan.common.exception.BusinessException;

import java.net.URI;
import java.util.List;
import java.util.Locale;

/**
 * 博客第三方登录平台配置
 */
@Getter
@Setter
@ConfigurationProperties(prefix = "app.justauth")
public class UserOauthProperties {

    // 支持的平台及展示顺序
    public static final List<String> SOURCES = List.of("GITHUB", "GITEE");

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
    public Provider getProvider(String source) {
        return switch (source) {
            case "GITHUB" -> github;
            case "GITEE" -> gitee;
            default -> throw new BusinessException(400, "平台标识无效");
        };
    }

    /**
     * 仅启用凭据齐全且回跳到博客对应授权完成页的平台
     *
     * @param blog 博客基址
     * @return 可登录的平台
     */
    public List<String> getEnabledSources(URI blog) {
        if (blog == null) {
            return List.of();
        }
        String prefix = StrUtil.removeSuffix(blog.toString(), "/") + "/oauth/callback/";
        return SOURCES.stream()
                .filter(source -> {
                    String callback = prefix + source.toLowerCase(Locale.ROOT);
                    Provider provider = getProvider(source);
                    return provider.isEnabled(callback);
                })
                .toList();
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

        /**
         * 检查应用凭据及固定回跳地址
         *
         * @param callback 博客授权完成页
         * @return 是否可用
         */
        private boolean isEnabled(String callback) {
            boolean incomplete = StrUtil.hasBlank(clientId, clientSecret);
            if (incomplete) {
                return false;
            }
            return callback.equals(redirectUri);
        }
    }
}
