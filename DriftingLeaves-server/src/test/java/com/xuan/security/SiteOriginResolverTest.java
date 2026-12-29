package com.xuan.security;

import com.xuan.config.properties.SiteProperties;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.web.server.ResponseStatusException;

import java.net.URI;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatExceptionOfType;

/**
 * 站点来源解析测试，核对公开站点与网页会话的来源限制。
 */
class SiteOriginResolverTest {

    private final SiteOriginResolver origins = new SiteOriginResolver(new SiteProperties(
            URI.create("https://home.test"), URI.create("https://blog.test"),
            URI.create("https://cv.test"), URI.create("https://admin.test")));

    /**
     * 管理站可以使用网页会话，不能作为公开站点上报访问记录。
     */
    @Test
    void separatesSessionOriginsFromPublicSites() {
        MockHttpServletRequest request = new MockHttpServletRequest("POST", "/auth/login");
        request.addHeader(HttpHeaders.ORIGIN, "https://admin.test");
        assertThat(origins.resolveSession(request)).isEqualTo("admin");
        assertThatExceptionOfType(ResponseStatusException.class)
                .isThrownBy(() -> origins.resolve(request))
                .extracting(ResponseStatusException::getStatusCode).isEqualTo(HttpStatus.FORBIDDEN);
    }

    /**
     * 即使两个来源都在允许列表内，也不能任选一个作为会话来源。
     */
    @Test
    void rejectsMultipleOrigins() {
        MockHttpServletRequest request = new MockHttpServletRequest("GET", "/me");
        request.addHeader(HttpHeaders.ORIGIN, "https://blog.test");
        request.addHeader(HttpHeaders.ORIGIN, "https://admin.test");
        assertThatExceptionOfType(ResponseStatusException.class)
                .isThrownBy(() -> origins.resolveSession(request))
                .extracting(ResponseStatusException::getStatusCode).isEqualTo(HttpStatus.FORBIDDEN);
    }

    /**
     * 缺少 Origin 时，仅 GET 请求可以根据来源页识别站点。
     */
    @Test
    void acceptsRefererOnlyForGet() {
        MockHttpServletRequest request = new MockHttpServletRequest("GET", "/me");
        request.addHeader(HttpHeaders.REFERER, "https://blog.test/settings");
        assertThat(origins.resolveSession(request)).isEqualTo("blog");

        request.setMethod("POST");
        assertThatExceptionOfType(ResponseStatusException.class)
                .isThrownBy(() -> origins.resolveSession(request))
                .extracting(ResponseStatusException::getStatusCode).isEqualTo(HttpStatus.FORBIDDEN);
    }
}
