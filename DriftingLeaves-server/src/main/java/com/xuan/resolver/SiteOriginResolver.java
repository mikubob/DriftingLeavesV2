package com.xuan.resolver;

import com.xuan.properties.SiteProperties;
import com.xuan.utils.UrlUtil;
import jakarta.servlet.http.HttpServletRequest;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Component;
import org.springframework.web.server.ResponseStatusException;

import java.net.URI;
import java.util.Collections;
import java.util.Map;

/**
 * 根据请求来源识别公开站点和网页终端，校验页面所属的部署路径。
 */
@Component
@RequiredArgsConstructor
public class SiteOriginResolver {

    private final SiteProperties siteProperties;

    /**
     * 识别请求站点，同源 GET 未附带 Origin 时使用浏览器的 Referer。
     *
     * @param request 当前请求
     * @return 已核验的站点编码
     */
    public String resolve(HttpServletRequest request) {
        return resolve(request, siteProperties.origins());
    }

    /**
     * 只允许博客和管理站使用网页会话。
     *
     * @param request 当前请求
     * @return 博客或管理站编码
     */
    public String resolveSession(HttpServletRequest request) {
        return resolve(request, Map.of(UrlUtil.origin(siteProperties.getBlogBaseUrl()), "blog",
                UrlUtil.origin(siteProperties.getAdminBaseUrl()), "admin"));
    }

    /**
     * 写请求必须携带唯一的 Origin，只有 GET 可以使用来源页。
     *
     * @param request 当前请求
     * @param allowed 允许访问的来源及对应站点编码
     * @return 通过来源校验的站点编码
     * @throws ResponseStatusException 来源缺失、重复或未获允许
     */
    private String resolve(HttpServletRequest request, Map<String, String> allowed) {
        // 1. 优先使用 Origin。只有 GET 请求缺少该头时，才从唯一的 Referer 提取来源。
        String source = request.getHeader(HttpHeaders.ORIGIN);
        if (source == null && "GET".equals(request.getMethod())) {
            String referer = request.getHeader(HttpHeaders.REFERER);
            if (referer != null && Collections.list(request.getHeaders(HttpHeaders.REFERER)).size() == 1) {
                try {
                    source = UrlUtil.origin(URI.create(referer));
                } catch (IllegalArgumentException ex) {
                    throw new ResponseStatusException(HttpStatus.FORBIDDEN, "来源地址不合法");
                }
            }
        }

        // 2. 来源必须唯一且在当前入口的允许列表中。
        String site = source == null ? null : allowed.get(source);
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
        String prefix = siteProperties.prefix(siteCode);
        if (!path.equals(prefix) && !path.startsWith(prefix + "/")) {
            throw new ResponseStatusException(HttpStatus.FORBIDDEN, "页面不属于当前站点");
        }
        return path;
    }
}
