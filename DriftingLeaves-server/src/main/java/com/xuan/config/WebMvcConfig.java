package com.xuan.config;

import com.xuan.properties.SiteProperties;
import com.xuan.result.Result;
import com.xuan.service.stats.BlockService;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import lombok.RequiredArgsConstructor;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.boot.web.servlet.FilterRegistrationBean;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.server.ServerHttpResponse;
import org.springframework.web.cors.CorsConfiguration;
import org.springframework.web.cors.DefaultCorsProcessor;
import org.springframework.web.cors.UrlBasedCorsConfigurationSource;
import org.springframework.web.filter.CorsFilter;
import org.springframework.web.servlet.HandlerInterceptor;
import org.springframework.web.servlet.config.annotation.InterceptorRegistry;
import org.springframework.web.servlet.config.annotation.WebMvcConfigurer;
import org.springframework.web.servlet.resource.ResourceHttpRequestHandler;
import tools.jackson.databind.json.JsonMapper;

import java.io.IOException;
import java.util.List;

/**
 * 三站公共接口的跨域和访问限制配置。
 */
@Configuration(proxyBeanMethods = false)
@EnableConfigurationProperties(SiteProperties.class)
@RequiredArgsConstructor
public class WebMvcConfig implements WebMvcConfigurer {

    private static final String[] PUBLIC_PATHS = {
            "/site", "/analytics/page-views", "/analytics/online-tickets", "/cv/experiences", "/cv/skills"
    };

    private final SiteProperties sites;
    private final BlockService blockService;

    /**
     * 仅对三站公共接口允许跨域，拒绝跨域时仍返回统一的 JSON 错误。
     *
     * @param mapper 应用 JSON 序列化器
     * @return 公开接口跨域过滤器
     */
    @Bean
    FilterRegistrationBean<CorsFilter> publicCorsFilter(JsonMapper mapper) {
        CorsConfiguration cors = new CorsConfiguration();
        cors.setAllowedOrigins(List.copyOf(sites.origins().keySet()));
        cors.setAllowedMethods(List.of("GET", "POST"));
        cors.setAllowedHeaders(List.of("Content-Type"));
        cors.setExposedHeaders(List.of("Retry-After"));
        cors.setAllowCredentials(true);
        UrlBasedCorsConfigurationSource source = new UrlBasedCorsConfigurationSource();
        // 简历展示接口只接受简历站的跨域读取，三站共用接口仍允许全部公开来源。
        CorsConfiguration cv = new CorsConfiguration(cors);
        cv.setAllowedOrigins(List.of(SiteProperties.origin(sites.cvBaseUrl())));
        cv.setAllowedMethods(List.of("GET"));
        source.registerCorsConfiguration("/cv/**", cv);
        source.registerCorsConfiguration("/**", cors);
        CorsFilter filter = new CorsFilter(source);
        filter.setCorsProcessor(new DefaultCorsProcessor() {
            @Override
            protected void rejectRequest(ServerHttpResponse response) throws IOException {
                response.setStatusCode(HttpStatus.FORBIDDEN);
                response.getHeaders().setContentType(MediaType.APPLICATION_JSON);
                mapper.writeValue(response.getBody(), Result.error("FORBIDDEN", "跨域请求被拒绝"));
            }
        });
        FilterRegistrationBean<CorsFilter> registration = new FilterRegistrationBean<>(filter);
        registration.addUrlPatterns(PUBLIC_PATHS);
        return registration;
    }

    /** 公开页面按 IP 检查封禁，未知路由单独计数。 */
    @Override
    public void addInterceptors(InterceptorRegistry registry) {
        registry.addInterceptor(blockService).addPathPatterns(PUBLIC_PATHS);
        registry.addInterceptor(new HandlerInterceptor() {
            @Override
            public void afterCompletion(HttpServletRequest request, HttpServletResponse response,
                                        Object handler, Exception ex) {
                if (handler instanceof ResourceHttpRequestHandler && response.getStatus() == 404) {
                    blockService.notFound(request);
                }
            }
        });
    }
}
