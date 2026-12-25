package com.xuan.security.session;

import cn.dev33.satoken.stp.StpUtil;
import com.xuan.security.cache.SaTokenGrantCache;
import jakarta.servlet.http.Cookie;
import jakarta.servlet.http.HttpServletRequest;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Component;
import org.springframework.web.server.ResponseStatusException;
import org.springframework.web.util.WebUtils;

/**
 * 公开统计只识别博客 Web 会话，不读取管理端或移动端令牌。
 */
@Component
@RequiredArgsConstructor
public class SessionCredentials {

    private final SaTokenGrantCache grantCache;

    /**
     * 获取博客会话，主页和简历始终匿名。
     *
     * @param siteCode 已核验的站点编码
     * @param request 当前请求
     * @return 博客会话令牌，匿名时为空
     */
    public String blogToken(String siteCode, HttpServletRequest request) {
        if (!"blog".equals(siteCode)) {
            return null;
        }
        Cookie cookie = WebUtils.getCookie(request, "__Host-dl-blog-session");
        return cookie == null ? null : cookie.getValue();
    }

    /**
     * 检查会话、登录终端及账号状态。
     *
     * @param token 博客会话令牌
     * @return 当前账号 ID，匿名时为空
     */
    public Long userId(String token) {
        if (token == null) {
            return null;
        }
        Object loginId = StpUtil.getLoginIdByToken(token);
        if (loginId == null || !"blog".equals(StpUtil.getLoginDeviceTypeByToken(token))) {
            throw new ResponseStatusException(HttpStatus.UNAUTHORIZED, "博客会话无效");
        }
        long userId = Long.parseLong(loginId.toString());
        if (!grantCache.get(userId).isEnabled()) {
            throw new ResponseStatusException(HttpStatus.FORBIDDEN, "账号已停用");
        }
        return userId;
    }
}
