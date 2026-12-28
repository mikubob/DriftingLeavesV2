package com.xuan.config;

import cn.dev33.satoken.annotation.SaCheckLogin;
import cn.dev33.satoken.exception.NotPermissionException;
import cn.dev33.satoken.interceptor.SaInterceptor;
import cn.dev33.satoken.stp.StpUtil;
import com.xuan.interceptor.SessionInterceptor;
import com.xuan.security.SecurityConst;
import com.xuan.security.authorization.SaTokenAuthorization;
import lombok.RequiredArgsConstructor;
import org.jspecify.annotations.NullMarked;
import org.springframework.context.annotation.Configuration;
import org.springframework.core.annotation.AnnotatedElementUtils;
import org.springframework.web.method.HandlerMethod;
import org.springframework.web.servlet.config.annotation.InterceptorRegistry;
import org.springframework.web.servlet.config.annotation.WebMvcConfigurer;

/**
 * Sa-Token 鉴权配置。路径决定访问接口的最低要求，注解指定具体操作权限。
 */
@Configuration(proxyBeanMethods = false)
@RequiredArgsConstructor
public class SaTokenConfig implements WebMvcConfigurer {

    private final SaTokenAuthorization saTokenAuthorization;
    private final SessionInterceptor sessionInterceptor;

    /**
     * 先解析凭据，再校验路径和控制器注解。
     *
     * @param registry Spring MVC 拦截器注册表
     */
    @Override
    @NullMarked
    public void addInterceptors(InterceptorRegistry registry) {
        // 1. 公开页面和登录前的请求不自动读取会话。
        registry.addInterceptor(sessionInterceptor)
                .excludePathPatterns("/health", "/site", "/blog/display-images/*", "/cv/**", "/analytics/**",
                        "/security/not-found", "/ws/**");

        // 2. 后台接口校验终端和入口权限，退出时只要求会话仍然有效。
        registry.addInterceptor(new SaInterceptor(this::checkAdmin).isAnnotation(false))
                .addPathPatterns(SecurityConst.ADMIN_PATH);

        registry.addInterceptor(new SaInterceptor(handler -> StpUtil.checkLogin()).isAnnotation(false))
                .addPathPatterns(SecurityConst.LOGOUT_PATH);

        // 3. 所有控制器都支持登录、角色和权限注解，包含默认公开的接口。
        registry.addInterceptor(new SaInterceptor(this::checkLoginAnnotation));
    }

    /**
     * 校验后台登录状态、终端和入口权限，具体操作权限由控制器注解检查。
     *
     * @param handler 本次请求匹配的处理器
     */
    private void checkAdmin(Object handler) {
        if (handler instanceof HandlerMethod) {
            saTokenAuthorization.checkActiveLogin();
            if ("blog".equals(StpUtil.getLoginDeviceType())) {
                throw new NotPermissionException(SecurityConst.ADMIN_ACCESS);
            }
            StpUtil.checkPermission(SecurityConst.ADMIN_ACCESS);
        }
    }

    /**
     * 核对登录账号是否启用，管理网页和手机还要保留后台入口权限。
     *
     * @param handler 本次请求匹配的处理器
     */
    private void checkLoginAnnotation(Object handler) {
        if (!(handler instanceof HandlerMethod method)) {
            return;
        }

        boolean methodRequiresLogin = method.hasMethodAnnotation(SaCheckLogin.class);
        boolean classRequiresLogin = AnnotatedElementUtils.hasAnnotation(method.getBeanType(), SaCheckLogin.class);
        if (methodRequiresLogin || classRequiresLogin) {
            saTokenAuthorization.checkActiveLogin();
            if (!"blog".equals(StpUtil.getLoginDeviceType())) {
                StpUtil.checkPermission(SecurityConst.ADMIN_ACCESS);
            }
        }
    }
}
