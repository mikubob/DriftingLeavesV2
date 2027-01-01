package xyz.xuan.common.utils;

import lombok.experimental.UtilityClass;

import java.net.URI;

/**
 * 浏览器请求来源校验
 */
@UtilityClass
public class OriginUtils {

    /**
     * 按浏览器 Origin 格式匹配站点基址，忽略基址路径和默认端口
     *
     * @param address 已校验的 HTTP 或 HTTPS 站点基址
     * @param origin  浏览器发送的 Origin 请求头
     * @return 基址与来源均存在且同源时返回 true
     */
    public boolean matches(URI address, String origin) {
        if (address == null || origin == null) {
            return false;
        }
        String expectedOrigin = address.getScheme() + "://" + address.getHost();
        int defaultPort = 80;
        if ("https".equalsIgnoreCase(address.getScheme())) {
            defaultPort = 443;
        }
        int port = address.getPort();
        if (port != -1 && port != defaultPort) {
            expectedOrigin += ":" + port;
        }
        return expectedOrigin.equalsIgnoreCase(origin);
    }
}
