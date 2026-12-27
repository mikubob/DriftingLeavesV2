package com.xuan.interceptor;

import cn.dev33.satoken.stp.StpUtil;
import com.xuan.security.SecurityConst;
import com.xuan.security.session.SessionCredentials;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import lombok.RequiredArgsConstructor;
import org.jspecify.annotations.NullMarked;
import org.springframework.http.HttpHeaders;
import org.springframework.stereotype.Component;
import org.springframework.web.method.HandlerMethod;
import org.springframework.web.servlet.HandlerInterceptor;
import org.springframework.web.servlet.HandlerMapping;

/**
 * 会话拦截器，在路径和注解鉴权前绑定当前请求的会话。
 */
@Component
@RequiredArgsConstructor
public class SessionInterceptor implements HandlerInterceptor {

    private final SessionCredentials sessionCredentials;

    /**
     * 按终端解析会话凭据，写请求还需核对页面预期账号。
     *
     * @param request 当前请求
     * @param response 当前响应
     * @param handler 本次请求匹配的处理器
     * @return 允许继续执行后续鉴权时返回 true
     * @throws IllegalArgumentException 写请求缺少有效的预期账号 ID
     * @throws com.xuan.exception.AuthException 预期账号与当前登录账号不一致
     */
    @Override
    @NullMarked
    public boolean preHandle(HttpServletRequest request, HttpServletResponse response, Object handler) {
        // 1. 只处理控制器请求，取图、发码和登录无需读取旧会话。
        if (!(handler instanceof HandlerMethod)) {
            return true;
        }
        response.setHeader(HttpHeaders.CACHE_CONTROL, "no-store");
        Object path = request.getAttribute(HandlerMapping.BEST_MATCHING_PATTERN_ATTRIBUTE);
        if (path != null && SecurityConst.PUBLIC_AUTH_PATHS.contains(path)) {
            return true;
        }

        // 2. 未携带会话凭据时，由后续鉴权判断接口是否要求登录。
        String token = sessionCredentials.resolveToken(request);
        if (token == null) {
            return true;
        }

        // 3. 令牌只绑定到当前请求，正常返回和异常退出均由上下文过滤器清理。
        StpUtil.setTokenValueToStorage(token);
        if (!"GET".equals(request.getMethod()) && !"HEAD".equals(request.getMethod())) {
            sessionCredentials.checkExpected(request, StpUtil.getLoginIdAsLong());
        }
        return true;
    }
}
