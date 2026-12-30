package xyz.xuan.server.utils;

import cn.hutool.http.useragent.UserAgent;
import cn.hutool.http.useragent.UserAgentUtil;
import jakarta.servlet.http.HttpServletRequest;
import lombok.experimental.UtilityClass;

import java.util.Locale;

/**
 * 浏览器和设备识别
 */
@UtilityClass
public class BrowserUtils {

    /**
     * 登录和访问统计使用的客户端信息
     *
     * @param browser    浏览器名称
     * @param os         操作系统名称
     * @param deviceType 设备类型
     */
    public record ClientInfo(String browser, String os, String deviceType) {
    }

    /**
     * 从请求中一次解析浏览器、操作系统和设备
     *
     * @param request 当前请求
     * @return 客户端信息，无法识别的字段为空
     */
    public ClientInfo parse(HttpServletRequest request) {
        String header = request.getHeader("User-Agent");
        if (header == null || header.isBlank()) {
            return new ClientInfo(null, null, null);
        }
        UserAgent agent = UserAgentUtil.parse(header);
        String browser = null;
        if (!agent.getBrowser().isUnknown()) {
            browser = agent.getBrowser().getName();
        }
        if ("MSEdge".equals(browser)) {
            browser = "Edge";
        }
        String os = null;
        if (!agent.getOs().isUnknown()) {
            os = agent.getOs().getName();
        }
        return new ClientInfo(browser, os, getDeviceType(agent, header));
    }

    /**
     * 区分电脑、手机和平板
     *
     * @param agent  解析结果
     * @param header 原始 User-Agent
     * @return 设备类型
     */
    private String getDeviceType(UserAgent agent, String header) {
        String value = header.toLowerCase(Locale.ROOT);
        if (agent.getPlatform().isIPad() || value.contains("tablet")
                || (value.contains("android") && !value.contains("mobile"))) {
            return "平板";
        }
        if (agent.isMobile()) {
            return "手机";
        }
        if (agent.getPlatform().isUnknown()) {
            return null;
        }
        return "电脑";
    }
}
