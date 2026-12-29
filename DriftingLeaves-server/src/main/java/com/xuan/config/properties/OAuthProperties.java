package com.xuan.config.properties;

import com.xuan.utils.UrlUtil;
import jakarta.annotation.PostConstruct;
import lombok.Getter;
import lombok.Setter;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.stereotype.Component;

import java.net.URI;
import java.util.List;

/**
 * 网页授权配置，每个平台只允许一个应用，共用可信的 API 基址。
 */
@Getter
@Setter
@Component
@ConfigurationProperties("app.oauth")
public class OAuthProperties {

    public static final List<String> SOURCES = List.of("GITHUB", "GITEE", "QQ");

    /**
     * 生成授权回调地址的可信 API 基址
     */
    private String callbackBaseUrl;

    /**
     * GitHub 网页授权配置
     */
    private Platform github = new Platform();

    /**
     * Gitee 网页授权配置
     */
    private Platform gitee = new Platform();

    /**
     * QQ 网页授权配置
     */
    private Platform qq = new Platform();

    /**
     * 单个平台的服务端配置，禁止输出应用密钥。
     */
    @Getter
    @Setter
    public static class Platform {

        /**
         * 是否开放此平台的登录和绑定入口
         */
        private boolean enabled;

        /**
         * 平台分配的应用标识，启用时必填
         */
        private String clientId;

        /**
         * 仅供服务端向平台换取凭据的应用密钥，启用时必填
         */
        private String clientSecret;
    }

    /**
     * 仅在显式启用时要求配置完整，避免将缺少凭据的平台计作登录方式。
     */
    @PostConstruct
    public void validatePlatforms() {
        for (String source : enabledSources()) {
            Platform platform = platform(source);
            URI base = URI.create(callbackBaseUrl == null ? "" : callbackBaseUrl);
            if (!UrlUtil.isWebUrl(base) || !"https".equals(base.getScheme())
                    || base.getQuery() != null || base.getFragment() != null || !base.normalize().equals(base)
                    || platform.clientId == null || platform.clientId.isBlank()
                    || platform.clientSecret == null || platform.clientSecret.isBlank()) {
                throw new IllegalStateException("请检查第三方授权配置 " + source);
            }
        }
    }

    /**
     * 按固定顺序读取可用平台，关闭的平台仍可解除旧绑定。
     *
     * @return 当前支持登录的平台编码
     */
    public List<String> enabledSources() {
        return SOURCES.stream().filter(source -> platform(source).isEnabled()).toList();
    }

    /**
     * 只识别约定的大写平台编码。
     *
     * @param source 平台编码
     * @return 对应的应用配置
     */
    public Platform platform(String source) {
        return switch (source) {
            case "GITHUB" -> github;
            case "GITEE" -> gitee;
            case "QQ" -> qq;
            default -> throw new IllegalArgumentException("未知平台");
        };
    }
}
