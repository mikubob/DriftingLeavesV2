package com.xuan.config;

import cn.dev33.satoken.annotation.SaCheckLogin;
import cn.dev33.satoken.interceptor.SaInterceptor;
import cn.dev33.satoken.stp.StpUtil;
import com.xuan.constants.SecurityConst;
import com.xuan.security.authorization.SaTokenAuthorization;
import lombok.RequiredArgsConstructor;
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

    private final SaTokenAuthorization satokenAuthorization;

    /**
     * 注册路径和注解鉴权。前三项只校验路径，最后一项统一处理注解，避免重复执行。
     */
    @Override
    public void addInterceptors(InterceptorRegistry registry) {
        // 1. 前台受保护接口要求登录，且账号处于启用状态。
        registry.addInterceptor(new SaInterceptor(this::checkLogin).isAnnotation(false))
                .addPathPatterns(SecurityConst.LOGIN_PATHS);

        // 2. 后台管理接口额外校验入口权限，排除登录、验证码和退出接口。
        registry.addInterceptor(new SaInterceptor(this::checkAdmin).isAnnotation(false))
                .addPathPatterns(SecurityConst.ADMIN_PATHS)
                .excludePathPatterns(SecurityConst.PUBLIC_ADMIN_PATHS)
                .excludePathPatterns(SecurityConst.LOGOUT_PATHS);

        // 3. 退出只验证会话，账号被停用后仍可以主动退出。
        registry.addInterceptor(new SaInterceptor(handler -> StpUtil.checkLogin()).isAnnotation(false))
                .addPathPatterns(SecurityConst.LOGOUT_PATHS);

        // 4. 所有控制器都支持登录、角色和权限注解，包含默认公开的接口。
        registry.addInterceptor(new SaInterceptor(this::checkLoginAnnotation));
    }

    /** 跳过静态资源等非控制器请求。 */
    private void checkLogin(Object handler) {
        if (handler instanceof HandlerMethod) {
            satokenAuthorization.checkActiveLogin();
        }
    }

    /** 后台入口权限与文章编辑等具体操作权限相互独立。 */
    private void checkAdmin(Object handler) {
        if (handler instanceof HandlerMethod) {
            satokenAuthorization.checkActiveLogin();
            StpUtil.checkPermission(SecurityConst.ADMIN_ACCESS);
        }
    }

    /** Sa-Token 已校验登录凭据，使用登录注解的接口还需检查数据库中的账号状态。 */
    private void checkLoginAnnotation(Object handler) {
        if (!(handler instanceof HandlerMethod method)) {
            return;
        }

        boolean methodRequiresLogin = method.hasMethodAnnotation(SaCheckLogin.class);
        boolean classRequiresLogin = AnnotatedElementUtils.hasAnnotation(method.getBeanType(), SaCheckLogin.class);
        if (methodRequiresLogin || classRequiresLogin) {
            satokenAuthorization.checkActiveLogin();
        }
    }
}
