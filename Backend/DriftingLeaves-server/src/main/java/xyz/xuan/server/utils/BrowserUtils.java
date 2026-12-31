package xyz.xuan.server.utils;

import cn.hutool.core.util.StrUtil;
import cn.hutool.http.useragent.Browser;
import cn.hutool.http.useragent.OS;
import cn.hutool.http.useragent.Platform;
import cn.hutool.http.useragent.UserAgent;
import cn.hutool.http.useragent.UserAgentUtil;
import jakarta.servlet.http.HttpServletRequest;
import lombok.Data;
import lombok.experimental.UtilityClass;

import java.util.Locale;

/**
 * 浏览器和设备识别
 */
@UtilityClass
public class BrowserUtils {

    /**
     * 登录和访问统计使用的客户端信息
     */
    @Data
    public static class ClientInfo {

        // 浏览器名称
        private final String browser;

        // 操作系统名称
        private final String os;

        // 设备类型，分为电脑、手机和平板
        private final String deviceType;
    }

    /**
     * 根据 User-Agent 识别浏览器、操作系统和设备类型
     *
     * @param request 当前请求
     * @return 客户端信息，无法识别的字段为空
     */
    public ClientInfo parseClientInfo(HttpServletRequest request) {
        String userAgentHeader = request.getHeader("User-Agent");
        if (StrUtil.isBlank(userAgentHeader)) {
            return new ClientInfo(null, null, null);
        }
        UserAgent userAgent = UserAgentUtil.parse(userAgentHeader);
        Browser detectedBrowser = userAgent.getBrowser();
        String browser = null;
        if (!detectedBrowser.isUnknown()) {
            browser = detectedBrowser.getName();
        }
        if ("MSEdge".equals(browser)) {
            browser = "Edge";
        }
        OS detectedOs = userAgent.getOs();
        String os = null;
        if (!detectedOs.isUnknown()) {
            os = detectedOs.getName();
        }
        return new ClientInfo(browser, os, getDeviceType(userAgent, userAgentHeader));
    }

    /**
     * 区分电脑、手机和平板
     *
     * @param userAgent       解析结果
     * @param userAgentHeader 原始 User-Agent
     * @return 设备类型，无法识别时为空
     */
    private String getDeviceType(UserAgent userAgent, String userAgentHeader) {
        String lowercaseUserAgent = userAgentHeader.toLowerCase(Locale.ROOT);
        Platform platform = userAgent.getPlatform();
        if (platform.isIPad() || lowercaseUserAgent.contains("tablet")) {
            return "平板";
        }
        boolean androidTablet = lowercaseUserAgent.contains("android") && !lowercaseUserAgent.contains("mobile");
        if (androidTablet) {
            return "平板";
        }
        if (userAgent.isMobile()) {
            return "手机";
        }
        if (platform.isUnknown()) {
            return null;
        }
        return "电脑";
    }
}
