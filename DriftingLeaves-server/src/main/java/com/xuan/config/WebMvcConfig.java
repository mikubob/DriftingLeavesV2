package com.xuan.config;

import com.xuan.interceptor.AccessBlockInterceptor;
import com.xuan.interceptor.NotFoundInterceptor;
import com.xuan.properties.SiteProperties;
import com.xuan.result.Result;
import com.xuan.security.SecurityConst;
import com.xuan.time.ApiTimeFormats;
import com.xuan.utils.UrlUtil;
import lombok.RequiredArgsConstructor;
import org.jspecify.annotations.NullMarked;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.boot.web.servlet.FilterRegistrationBean;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.format.FormatterRegistry;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.server.ServerHttpResponse;
import org.springframework.web.cors.CorsConfiguration;
import org.springframework.web.cors.DefaultCorsProcessor;
import org.springframework.web.cors.UrlBasedCorsConfigurationSource;
import org.springframework.web.filter.CorsFilter;
import org.springframework.web.servlet.config.annotation.InterceptorRegistry;
import org.springframework.web.servlet.config.annotation.WebMvcConfigurer;
import tools.jackson.databind.json.JsonMapper;

import java.io.IOException;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.util.List;

/**
 * 公开站点和账号接口的跨域及访问限制配置。
 */
@Configuration(proxyBeanMethods = false)
@EnableConfigurationProperties(SiteProperties.class)
@RequiredArgsConstructor
public class WebMvcConfig implements WebMvcConfigurer {

    private static final String[] PUBLIC_PATHS = {
            "/blog/display-images/*", "/site", "/analytics/page-views", "/analytics/online-tickets",
            "/cv/experiences", "/cv/skills"
    };

    private final SiteProperties siteProperties;
    private final AccessBlockInterceptor accessBlockInterceptor;
    private final NotFoundInterceptor notFoundInterceptor;
    private final ApiTimeFormats apiTimeFormats;

    /**
     * 查询参数和 JSON 共用严格的日历校验。
     *
     * @param registry MVC 参数转换器注册表
     */
    @Override
    @NullMarked
    public void addFormatters(FormatterRegistry registry) {
        registry.addConverter(String.class, LocalDate.class, apiTimeFormats::parseDate);
        registry.addConverter(String.class, LocalTime.class, apiTimeFormats::parseTime);
        registry.addConverter(String.class, LocalDateTime.class, apiTimeFormats::parseDateTime);
    }

    /**
     * 各组接口独立限制来源，拒绝跨域时仍返回统一的 JSON 错误。
     *
     * @param jsonMapper 应用 JSON 序列化器
     * @return 接口跨域过滤器
     */
    @Bean
    FilterRegistrationBean<CorsFilter> publicCorsFilter(JsonMapper jsonMapper) {
        // 1. 三个公开站点共用基础规则，允许前端读取限流后的重试时间。
        CorsConfiguration cors = new CorsConfiguration();
        cors.setAllowedOrigins(List.copyOf(siteProperties.origins().keySet()));
        cors.setAllowedMethods(List.of("GET", "POST"));
        cors.setAllowedHeaders(List.of("Content-Type", "X-Expected-User-Id"));
        cors.setExposedHeaders(List.of("Retry-After"));
        cors.setAllowCredentials(true);
        UrlBasedCorsConfigurationSource source = new UrlBasedCorsConfigurationSource();

        // 2. 简历展示接口只接受简历站的跨域读取。
        CorsConfiguration cv = new CorsConfiguration(cors);
        cv.setAllowedOrigins(List.of(UrlUtil.origin(siteProperties.getCvBaseUrl())));
        cv.setAllowedMethods(List.of("GET"));
        source.registerCorsConfiguration("/cv/**", cv);

        // 3. 网页只传 Cookie，移动端专用请求头不向浏览器开放。
        String adminOrigin = UrlUtil.origin(siteProperties.getAdminBaseUrl());
        CorsConfiguration auth = new CorsConfiguration(cors);
        auth.setAllowedOrigins(List.of(UrlUtil.origin(siteProperties.getBlogBaseUrl()), adminOrigin));
        auth.setAllowedHeaders(List.of("Content-Type", "X-Expected-User-Id", "X-Captcha-Id", "X-Captcha-Code"));
        source.registerCorsConfiguration("/auth/**", auth);
        CorsConfiguration account = new CorsConfiguration(auth);
        account.setAllowedMethods(List.of("GET", "POST", "PATCH", "PUT", "DELETE"));
        source.registerCorsConfiguration("/me/**", account);

        // 未知路由上报只接受博客和管理网页，不开放移动端请求头。
        CorsConfiguration report = new CorsConfiguration(cors);
        report.setAllowedOrigins(auth.getAllowedOrigins());
        report.setAllowedMethods(List.of("POST"));
        source.registerCorsConfiguration("/security/not-found", report);

        // 4. 后台管理接口仅允许管理站跨域访问，通用规则最后注册。
        CorsConfiguration admin = new CorsConfiguration(cors);
        admin.setAllowedOrigins(List.of(adminOrigin));
        admin.setAllowedMethods(List.of("GET", "POST", "PUT", "PATCH", "DELETE"));
        CorsConfiguration preview = new CorsConfiguration(admin);
        preview.setAllowedMethods(List.of("GET", "HEAD"));
        preview.setAllowedHeaders(List.of("Range"));
        preview.setExposedHeaders(List.of("Accept-Ranges", "Content-Range", "Content-Disposition"));
        source.registerCorsConfiguration("/admin/files/*/content", preview);
        source.registerCorsConfiguration("/admin/**", admin);

        // 展示图也用于简历和站点资料，沿用三个公开站点的来源限制。
        CorsConfiguration image = new CorsConfiguration(preview);
        image.setAllowedOrigins(cors.getAllowedOrigins());
        source.registerCorsConfiguration("/blog/display-images/*", image);

        // Servlet 的路径前缀也覆盖更深的子路径，只有三个公开读取映射允许博客站预检。
        CorsConfiguration article = new CorsConfiguration(cors);
        article.setAllowedOrigins(List.of(UrlUtil.origin(siteProperties.getBlogBaseUrl())));
        article.setAllowedMethods(List.of("GET"));
        article.setAllowedHeaders(List.of("Content-Type"));
        for (String path : SecurityConst.PUBLIC_ARTICLE_PATHS) {
            source.registerCorsConfiguration(path, article);
        }
        source.registerCorsConfiguration("/blog/articles/**", new CorsConfiguration());
        source.registerCorsConfiguration("/**", cors);

        // 5. 在请求进入控制器前统一处理跨域拒绝响应。
        CorsFilter filter = new CorsFilter(source);
        filter.setCorsProcessor(new DefaultCorsProcessor() {

            /**
             * 以统一的 JSON 格式返回跨域拒绝原因。
             *
             * @param response 当前跨域请求的响应
             * @throws IOException 写入响应体失败
             */
            @Override
            @NullMarked
            protected void rejectRequest(ServerHttpResponse response) throws IOException {
                response.setStatusCode(HttpStatus.FORBIDDEN);
                response.getHeaders().setContentType(MediaType.APPLICATION_JSON);
                jsonMapper.writeValue(response.getBody(), Result.error("FORBIDDEN", "跨域请求被拒绝"));
            }
        });

        FilterRegistrationBean<CorsFilter> registration = new FilterRegistrationBean<>(filter);
        registration.addUrlPatterns(PUBLIC_PATHS);
        registration.addUrlPatterns(SecurityConst.PUBLIC_ARTICLE_PATHS.toArray(String[]::new));
        registration.addUrlPatterns("/auth/*", "/me/*", "/admin/*", "/security/not-found");
        return registration;
    }

    /**
     * 公开页面按 IP 检查封禁，未知路由单独计数。
     *
     * @param registry Spring MVC 拦截器注册表
     */
    @Override
    @NullMarked
    public void addInterceptors(InterceptorRegistry registry) {
        registry.addInterceptor(accessBlockInterceptor)
                .addPathPatterns(PUBLIC_PATHS)
                .addPathPatterns(SecurityConst.PUBLIC_ARTICLE_PATHS);
        // 应用存活检查不依赖 Redis，在线握手由握手拦截器独立检查。
        registry.addInterceptor(notFoundInterceptor)
                .excludePathPatterns("/health", "/ws/online")
                .order(-1);
    }
}
