package com.xuan.config.properties;

import com.xuan.utils.UrlUtil;
import lombok.Getter;
import org.springframework.boot.context.properties.ConfigurationProperties;

import java.net.URI;
import java.util.Map;

/**
 * 各站基址。管理站与三个公开站点分别校验来源。
 */
@Getter
@ConfigurationProperties("app.sites")
public class SiteProperties {

    /** 主页基址。 */
    private final URI homeBaseUrl;
    /** 博客基址。 */
    private final URI blogBaseUrl;
    /** 简历基址。 */
    private final URI cvBaseUrl;
    /** 管理站基址。 */
    private final URI adminBaseUrl;

    /** 公开来源对应的站点编码。 */
    private final Map<String, String> origins;
    /** 博客和管理网页允许的会话来源。 */
    private final Map<String, String> sessionOrigins;

    /**
     * 启动时校验四个站点的基址和来源唯一性。
     *
     * @param homeBaseUrl 主页基址
     * @param blogBaseUrl 博客基址
     * @param cvBaseUrl 简历基址
     * @param adminBaseUrl 管理站基址
     * @throws IllegalArgumentException 站点基址不合法或存在重复来源
     */
    public SiteProperties(URI homeBaseUrl, URI blogBaseUrl, URI cvBaseUrl, URI adminBaseUrl) {
        for (URI base : new URI[]{homeBaseUrl, blogBaseUrl, cvBaseUrl, adminBaseUrl}) {
            if (!UrlUtil.isWebUrl(base) || base.getQuery() != null || base.getFragment() != null
                    || !base.normalize().equals(base) || base.getRawPath().contains("%")) {
                throw new IllegalArgumentException("请配置有效的公开站点基址");
            }
        }
        this.homeBaseUrl = homeBaseUrl;
        this.cvBaseUrl = cvBaseUrl;
        this.blogBaseUrl = blogBaseUrl;
        this.adminBaseUrl = adminBaseUrl;
        String blog = UrlUtil.origin(blogBaseUrl);
        String admin = UrlUtil.origin(adminBaseUrl);
        // Map.of 拒绝重复的公开来源，管理站也必须独立。
        origins = Map.of(UrlUtil.origin(homeBaseUrl), "home", blog, "blog", UrlUtil.origin(cvBaseUrl), "cv");
        if (origins.containsKey(admin)) {
            throw new IllegalArgumentException("管理站需使用独立来源");
        }
        sessionOrigins = Map.of(blog, "blog", admin, "admin");
    }

    /**
     * 取得站点部署路径。
     *
     * @param siteCode 站点编码
     * @return 不含末尾斜杠的路径前缀
     */
    public String prefix(String siteCode) {
        URI base = switch (siteCode) {
            case "home" -> homeBaseUrl;
            case "blog" -> blogBaseUrl;
            case "cv" -> cvBaseUrl;
            default -> throw new IllegalArgumentException("站点编码不合法");
        };
        return base.getPath().replaceFirst("/$", "");
    }
}
