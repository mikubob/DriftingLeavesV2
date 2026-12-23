package com.xuan.config;

import cn.dev33.satoken.interceptor.SaInterceptor;
import cn.dev33.satoken.stp.StpUtil;
import org.springframework.context.annotation.Configuration;
import org.springframework.web.method.HandlerMethod;
import org.springframework.web.servlet.config.annotation.InterceptorRegistry;
import org.springframework.web.servlet.config.annotation.WebMvcConfigurer;

/** 管理后台按路径校验入口权限，同时为所有控制器启用 Sa-Token 注解。 */
@Configuration(proxyBeanMethods = false)
public class SaTokenConfiguration implements WebMvcConfigurer {
    /** 路径规则只负责入口校验，方法上的权限注解由最后一个拦截器统一处理。 */
    @Override
    public void addInterceptors(InterceptorRegistry registry) {
        // 路径相对于 /api/v1。退出只要求持有本人有效会话，不要求后台权限。
        registry.addInterceptor(new SaInterceptor(handler -> {
            if (handler instanceof HandlerMethod) {
                StpUtil.checkLogin();
                StpUtil.checkPermission("admin:access");
            }
        }).isAnnotation(false)).addPathPatterns("/admin/**")
                .excludePathPatterns("/admin/admin/login", "/admin/admin/sendCode", "/admin/admin/logout");

        registry.addInterceptor(new SaInterceptor(handler -> StpUtil.checkLogin()).isAnnotation(false))
                .addPathPatterns("/admin/admin/logout");

        // 启用控制器上的 Sa-Token 登录、角色及权限注解。
        registry.addInterceptor(new SaInterceptor());
    }
}
