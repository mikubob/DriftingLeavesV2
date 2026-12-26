package com.xuan.properties;

import jakarta.servlet.http.HttpServletRequest;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.web.server.ResponseStatusException;

import java.net.URI;
import java.util.Collections;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

/**
 * 三站公开基址。公共资料和握手没有站点参数，须能按来源唯一确定站点。
 *
 * @param homeBaseUrl 主页基址
 * @param blogBaseUrl 博客基址
 * @param cvBaseUrl 简历基址
 */
@ConfigurationProperties("app.sites")
public record SiteProperties(URI homeBaseUrl, URI blogBaseUrl, URI cvBaseUrl) {

    public SiteProperties {
        for (URI base : new URI[]{homeBaseUrl, blogBaseUrl, cvBaseUrl}) {
            if (!isWebUrl(base) || base.getQuery() != null || base.getFragment() != null
                    || !base.normalize().equals(base) || base.getRawPath().contains("%")) {
                throw new IllegalArgumentException("请配置有效的公开站点基址");
            }
        }
        // 重复来源无法区分简历和主页，启动时直接拒绝。
        Set.of(origin(homeBaseUrl), origin(blogBaseUrl), origin(cvBaseUrl));
    }

    /**
     * 取得允许访问的公开来源及站点编码。
     *
     * @return 来源和站点编码的对应关系
     */
    public Map<String, String> origins() {
        return Map.of(origin(homeBaseUrl), "home", origin(blogBaseUrl), "blog", origin(cvBaseUrl), "cv");
    }

    /**
     * 识别请求站点，同源 GET 未附带 Origin 时使用浏览器的 Referer。
     *
     * @param request 当前请求
     * @return 已核验的站点编码
     */
    public String resolve(HttpServletRequest request) {
        String source = request.getHeader(HttpHeaders.ORIGIN);
        if (source == null && "GET".equals(request.getMethod())) {
            String referer = request.getHeader(HttpHeaders.REFERER);
            if (referer != null) {
                source = origin(URI.create(referer));
            }
        }
        String site = source == null ? null : origins().get(source);
        if (site == null || Collections.list(request.getHeaders(HttpHeaders.ORIGIN)).size() > 1) {
            throw new ResponseStatusException(HttpStatus.FORBIDDEN, "站点来源不合法");
        }
        return site;
    }

    /**
     * 核对请求是否来自指定站点。
     *
     * @param request 当前请求
     * @param siteCode 目标站点编码
     */
    public void checkSource(HttpServletRequest request, String siteCode) {
        if (!resolve(request).equals(siteCode)) {
            throw new ResponseStatusException(HttpStatus.FORBIDDEN, "来源与站点不匹配");
        }
    }

    /**
     * 校验站点和部署路径，移除查询串与片段。
     *
     * @param request 当前请求
     * @param siteCode 上报站点
     * @param pagePath 当前页面路径
     * @return 不含敏感参数的站内路径
     */
    public String checkPath(HttpServletRequest request, String siteCode, String pagePath) {
        checkSource(request, siteCode);
        String path = pagePath.split("[?#]", 2)[0];
        if (!path.startsWith("/") || path.contains("//") || path.contains("%") || path.contains(";")
                || !URI.create(path).normalize().getPath().equals(path)
                || path.contains("/../") || path.endsWith("/..")) {
            throw new IllegalArgumentException("页面路径不合法");
        }
        String prefix = prefix(siteCode);
        if (!path.equals(prefix) && !path.startsWith(prefix + "/")) {
            throw new ResponseStatusException(HttpStatus.FORBIDDEN, "页面不属于当前站点");
        }
        return path;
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

    /** 校验 HTTP(S) 地址，拒绝携带账号密码的链接。 */
    public static boolean isWebUrl(URI uri) {
        return uri != null && uri.getHost() != null && uri.getUserInfo() == null
                && uri.getPort() != 0 && uri.getPort() <= 65535
                && ("https".equals(uri.getScheme()) || "http".equals(uri.getScheme()));
    }

    /**
     * 校验展示图片地址，避免一条失效地址影响整页简历。
     *
     * @param url 数据库中的图片地址
     * @return 合法的 HTTP(S) 地址，未配置或格式不合法时为空
     */
    public static String publicImageUrl(String url) {
        if (url == null || url.isBlank()) {
            return null;
        }
        try {
            return isWebUrl(URI.create(url)) ? url : null;
        } catch (IllegalArgumentException ex) {
            return null;
        }
    }

    /**
     * 提取来源，不采信请求中的代理转发头。
     *
     * @param uri 站点基址或来源页地址
     * @return 只包含协议、主机和非默认端口的来源
     */
    public static String origin(URI uri) {
        if (!isWebUrl(uri)) {
            throw new ResponseStatusException(HttpStatus.FORBIDDEN, "来源地址不合法");
        }
        int port = uri.getPort();
        int defaultPort = "https".equals(uri.getScheme()) ? 443 : 80;
        return uri.getScheme() + "://" + uri.getHost().toLowerCase(Locale.ROOT)
                + (port < 0 || port == defaultPort ? "" : ":" + port);
    }
}
