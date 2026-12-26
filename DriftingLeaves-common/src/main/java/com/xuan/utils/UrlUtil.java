package com.xuan.utils;

import java.net.URI;
import java.util.Locale;

/**
 * HTTP(S) 地址校验和来源提取。
 */
public final class UrlUtil {

    private UrlUtil() {
    }

    /**
     * 校验 HTTP(S) 地址，拒绝携带账号密码的链接。
     *
     * @param uri 待校验的地址
     * @return 是否为具有合法主机和端口的 HTTP 或 HTTPS 地址
     */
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
            throw new IllegalArgumentException("来源地址不合法");
        }
        int port = uri.getPort();
        int defaultPort = "https".equals(uri.getScheme()) ? 443 : 80;
        return uri.getScheme() + "://" + uri.getHost().toLowerCase(Locale.ROOT)
                + (port < 0 || port == defaultPort ? "" : ":" + port);
    }
}
