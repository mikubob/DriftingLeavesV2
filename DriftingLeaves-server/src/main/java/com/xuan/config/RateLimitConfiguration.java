package com.xuan.config;

import com.xuan.interceptor.RateLimitInterceptor;
import org.springframework.context.annotation.Configuration;
import org.springframework.web.servlet.config.annotation.InterceptorRegistry;
import org.springframework.web.servlet.config.annotation.WebMvcConfigurer;

/** 注册全局限流拦截器，具体限流策略由控制器方法上的 {@code @RateLimit} 决定。 */
@Configuration(proxyBeanMethods = false)
public class RateLimitConfiguration implements WebMvcConfigurer {
    private final RateLimitInterceptor interceptor;

    public RateLimitConfiguration(RateLimitInterceptor interceptor) {
        this.interceptor = interceptor;
    }

    @Override
    public void addInterceptors(InterceptorRegistry registry) {
        registry.addInterceptor(interceptor);
    }
}
