package xyz.xuan.server.config;

import lombok.RequiredArgsConstructor;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Configuration;
import org.springframework.core.Ordered;
import org.springframework.http.CacheControl;
import org.springframework.web.servlet.config.annotation.CorsRegistry;
import org.springframework.web.servlet.config.annotation.InterceptorRegistry;
import org.springframework.web.servlet.config.annotation.WebMvcConfigurer;
import org.springframework.web.servlet.mvc.WebContentInterceptor;
import xyz.xuan.server.interceptor.AccessLimitInterceptor;
import xyz.xuan.server.interceptor.IpBlockInterceptor;

/**
 * 接口拦截器与跨域配置
 */
@Configuration
@RequiredArgsConstructor
public class WebConfig implements WebMvcConfigurer {

    private final AccessLimitInterceptor accessLimitInterceptor;
    private final IpBlockInterceptor ipBlockInterceptor;

    @Value("${app.origins}")
    private String[] allowedOrigins;

    /**
     * 禁止缓存接口响应，按访问范围检查 IP 封禁和请求频率
     *
     * @param registry 拦截器注册器
     */
    @Override
    public void addInterceptors(InterceptorRegistry registry) {
        WebContentInterceptor cacheInterceptor = new WebContentInterceptor();
        cacheInterceptor.setCacheControl(CacheControl.noStore());
        registry.addInterceptor(cacheInterceptor).order(Ordered.HIGHEST_PRECEDENCE);
        registry.addInterceptor(ipBlockInterceptor)
                .addPathPatterns("/auth/**", "/me/**", "/blog/**", "/cv/**",
                        "/site", "/social-links", "/page-views", "/heartbeat")
                .order(Ordered.HIGHEST_PRECEDENCE + 1);
        registry.addInterceptor(accessLimitInterceptor);
    }

    /**
     * 配置跨域白名单
     *
     * @param registry 跨域注册器
     */
    @Override
    public void addCorsMappings(CorsRegistry registry) {
        if (allowedOrigins.length == 0) {
            return;
        }
        registry.addMapping("/**")
                .allowedOrigins(allowedOrigins)
                .allowedMethods("GET", "POST", "PUT", "DELETE", "OPTIONS")
                .allowedHeaders("Authorization", "Content-Type", "Accept", "X-Visitor-Key", "X-Referrer-Host");
    }
}
