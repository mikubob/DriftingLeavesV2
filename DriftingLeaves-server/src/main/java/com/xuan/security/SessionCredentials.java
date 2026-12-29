package com.xuan.security;

import cn.dev33.satoken.stp.StpUtil;
import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.xuan.entity.system.SysUser;
import com.xuan.enumeration.SessionClient;
import com.xuan.exception.AuthException;
import com.xuan.mapper.system.UserMapper;
import com.xuan.utils.IdUtil;
import jakarta.servlet.http.Cookie;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseCookie;
import org.springframework.stereotype.Component;
import org.springframework.web.server.ResponseStatusException;
import org.springframework.web.util.WebUtils;

import java.util.Collections;

/**
 * 按来源读取网页 Cookie 或移动端 Bearer，校验终端及页面预期账号。
 */
@Component
@RequiredArgsConstructor
public class SessionCredentials {

    private static final String EXPECTED_USER = "X-Expected-User-Id";

    private final UserMapper userMapper;
    private final SiteOriginResolver siteOriginResolver;

    /**
     * 取图、发码和登录共用入口选择规则。移动端标记不参与授权。
     *
     * @param request 当前请求
     * @return 本次认证使用的终端
     */
    public SessionClient loginClient(HttpServletRequest request) {
        String client = request.getHeader("X-Client");
        if (request.getHeader(HttpHeaders.AUTHORIZATION) != null) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "登录前无需提交令牌");
        }
        if (client == null) {
            return webClient(request);
        }
        if (!"android".equals(client) || Collections.list(request.getHeaders("X-Client")).size() != 1) {
            throw new IllegalArgumentException("客户端类型不合法");
        }
        checkMobile(request);
        return SessionClient.ANDROID;
    }

    /**
     * 解析会话凭据并核验令牌的签发终端。
     *
     * @param request 当前请求
     * @return 当前终端的有效令牌，未携带该终端凭据时为空
     */
    public String resolveToken(HttpServletRequest request) {
        String header = request.getHeader(HttpHeaders.AUTHORIZATION);
        SessionClient client;
        String token;
        if (header != null) {
            // 1. 只接受移动端 Bearer，禁止网页 Cookie 与移动令牌混用。
            if (!header.startsWith("Bearer ")
                    || Collections.list(request.getHeaders(HttpHeaders.AUTHORIZATION)).size() != 1) {
                throw new ResponseStatusException(HttpStatus.UNAUTHORIZED, "请使用移动端令牌");
            }
            checkMobile(request);
            client = SessionClient.ANDROID;
            token = header.substring(7);
        } else {
            // 2. 同一主机可能同时存在两个 Cookie，只读取与来源匹配的一项。
            if (!hasWebCookie(request)) {
                return null;
            }
            client = webClient(request);
            Cookie cookie = WebUtils.getCookie(request, client.getCookieName());
            if (cookie == null) {
                return null;
            }
            token = cookie.getValue();
        }

        // 3. 令牌即使有效也不能换端使用。
        if (token == null || token.isBlank() || !client.getDevice().equals(StpUtil.getLoginDeviceTypeByToken(token))) {
            throw new ResponseStatusException(HttpStatus.UNAUTHORIZED, "会话无效");
        }
        return token;
    }

    /**
     * 移动客户端不携带浏览器来源或网页会话。
     *
     * @param request 待校验的移动端请求
     * @throws ResponseStatusException 请求同时携带网页会话或浏览器来源信息
     */
    private void checkMobile(HttpServletRequest request) {
        if (hasWebCookie(request) || request.getHeader(HttpHeaders.ORIGIN) != null
                || request.getHeader(HttpHeaders.REFERER) != null) {
            throw new ResponseStatusException(HttpStatus.FORBIDDEN, "不能混用网页和移动端凭据");
        }
    }

    /**
     * 两站共用同一主机时浏览器可能同时带上两个 Cookie。
     *
     * @param request 当前请求
     * @return 是否携带博客或管理站的会话 Cookie
     */
    private boolean hasWebCookie(HttpServletRequest request) {
        return WebUtils.getCookie(request, SessionClient.BLOG.getCookieName()) != null
                || WebUtils.getCookie(request, SessionClient.ADMIN.getCookieName()) != null;
    }

    /**
     * 根据已核验的来源选择网页终端。
     *
     * @param request 当前网页请求
     * @return 博客或管理站登录终端
     */
    private SessionClient webClient(HttpServletRequest request) {
        return SessionClient.fromDevice(siteOriginResolver.resolveSession(request));
    }

    /**
     * 写入或清除当前站点的会话 Cookie，移动端不写 Cookie。
     *
     * @param response 当前响应
     * @param client 登录终端
     * @param token 会话令牌，退出时传空值
     */
    public void writeCookie(HttpServletResponse response, SessionClient client, String token) {
        if (client != SessionClient.ANDROID) {
            ResponseCookie cookie = ResponseCookie.from(client.getCookieName(), token == null ? "" : token)
                    .secure(true).httpOnly(true).sameSite("Strict").path("/")
                    .maxAge(token == null ? 0 : client.getExpiresIn()).build();
            response.addHeader(HttpHeaders.SET_COOKIE, cookie.toString());
        }
    }

    /**
     * 核对写请求声明的预期账号，防止切换账号后误提交旧表单。
     *
     * @param request 当前写请求
     * @param userId 当前会话的账号 ID
     * @throws IllegalArgumentException 预期账号 ID 缺失、重复或格式错误
     * @throws AuthException 预期账号与当前登录账号不一致
     */
    public void checkExpected(HttpServletRequest request, long userId) {
        if (Collections.list(request.getHeaders(EXPECTED_USER)).size() != 1) {
            throw new IllegalArgumentException("请提供预期账号 ID");
        }
        if (IdUtil.parseId(request.getHeader(EXPECTED_USER)) != userId) {
            throw AuthException.accountChanged();
        }
    }

    /**
     * 统计请求未明确指定博客身份时按匿名处理。
     *
     * @param siteCode 已核验的站点编码
     * @param request 当前请求
     * @return 已核对的博客用户 ID，匿名时为空
     */
    public Long trackingUserId(String siteCode, HttpServletRequest request) {
        // 1. 只有博客明确指定预期账号时才关联用户，其他访问按匿名统计。
        if (!"blog".equals(siteCode) || request.getHeader(EXPECTED_USER) == null) {
            return null;
        }

        // 2. 只接受博客会话，拒绝混用其他终端的凭据。
        String token = blogToken(siteCode, request);
        if (token == null || request.getHeader(HttpHeaders.AUTHORIZATION) != null) {
            throw new ResponseStatusException(HttpStatus.UNAUTHORIZED, "请使用博客会话");
        }

        // 3. 核对当前会话与页面预期的账号，避免换号后把浏览记录记给另一人。
        Long userId = userId(token);
        checkExpected(request, userId);
        return userId;
    }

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
        Cookie cookie = WebUtils.getCookie(request, SessionClient.BLOG.getCookieName());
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

        // 1. 已提交的凭据必须对应有效的博客会话，失效时不能改按匿名处理。
        Object loginId = StpUtil.getLoginIdByToken(token);
        if (loginId == null || !"blog".equals(StpUtil.getLoginDeviceTypeByToken(token))) {
            throw new ResponseStatusException(HttpStatus.UNAUTHORIZED, "博客会话无效");
        }

        // 2. 统计和心跳只需确认账号仍启用，无需加载角色和操作权限。
        long userId = Long.parseLong(loginId.toString());
        if (!userMapper.exists(new LambdaQueryWrapper<SysUser>()
                .eq(SysUser::getUserId, userId)
                .eq(SysUser::getStatus, 1))) {
            throw new ResponseStatusException(HttpStatus.FORBIDDEN, "账号已停用");
        }
        return userId;
    }
}
