package com.xuan.integration;

import com.xuan.config.properties.OAuthProperties;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import tools.jackson.databind.json.JsonMapper;

import java.io.IOException;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.util.ArrayList;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

/**
 * 在 HTTP 发送边界替换客户端，离线检查三家平台的请求和身份解析。
 */
class OAuthClientTest {

    private final OAuthProperties properties = new OAuthProperties();
    private final HttpClient transport = mock(HttpClient.class);
    private final OAuthClient client = new OAuthClient(properties, JsonMapper.builder().build(), transport);
    private final List<HttpRequest> requests = new ArrayList<>();

    /**
     * 默认不开启。启用时缺少凭据不能参与最后登录方式判断。
     */
    @Test
    void checksConfiguration() {
        properties.validatePlatforms();
        assertThat(properties.enabledSources()).isEmpty();
        properties.getGithub().setEnabled(true);
        assertThatThrownBy(properties::validatePlatforms).isInstanceOf(IllegalStateException.class);
    }

    /**
     * 只取数字 ID 或本应用的 OpenID，授权地址不能带密钥。
     *
     * @param source 待验证的平台
     */
    @ParameterizedTest
    @ValueSource(strings = {"GITHUB", "GITEE", "QQ"})
    void exchangesCode(String source) throws Exception {
        configure(source);
        String url = client.authorizationUrl(source, "state123");
        assertThat(url).contains("client_id=123", "state=state123", "%2F" + source + "%2Fcallback")
                .doesNotContain("private");
        boolean qq = "QQ".equals(source);
        respond(qq ? """
                {"client_id":"123","openid":"Aa0909"}
                """ : """
                {"id":1001,"login":"ignored"}
                """);
        assertThat(client.resolveIdentity(source, "code&1")).isEqualTo(qq ? "Aa0909" : "1001");
        assertThat(requests).hasSize(2);
        assertThat(requests.getFirst().method()).isEqualTo(qq ? "GET" : "POST");
        assertThat(requests.getFirst().uri().getHost()).isEqualTo(switch (source) {
            case "GITHUB" -> "github.com";
            case "GITEE" -> "gitee.com";
            default -> "graph.qq.com";
        });
        if (qq) {
            assertThat(requests.getFirst().uri().getRawQuery()).contains("code=code%261");
            assertThat(requests.getLast().uri().getRawQuery()).contains("fmt=json", "access_token=short");
        } else {
            assertThat(requests.getLast().headers().firstValue("Authorization")).contains("Bearer short");
            assertThat(requests.getFirst().uri().getQuery()).isNull();
        }
    }

    /**
     * 错误应用、异常响应和传输失败都不能返回可绑定的身份。
     */
    @Test
    void rejectsInvalidIdentity() throws Exception {
        configure("QQ");
        respond("""
                {"client_id":"999","openid":"other"}
                """);
        assertThat(client.resolveIdentity("QQ", "code")).isNull();
        requests.clear();
        respond("invalid");
        assertThat(client.resolveIdentity("QQ", "code")).isNull();
        when(transport.send(any(), any())).thenThrow(new IOException("private"));
        assertThat(client.resolveIdentity("QQ", "code")).isNull();
    }

    /**
     * 配置虚构的应用和回调。
     *
     * @param source 测试平台
     */
    private void configure(String source) {
        properties.setCallbackBaseUrl("https://api.test/");
        OAuthProperties.Platform platform = properties.platform(source);
        platform.setClientId("123");
        platform.setClientSecret("private");
        platform.setEnabled(true);
        properties.validatePlatforms();
    }

    /**
     * 依次返回令牌与平台身份，不发起任何网络请求。
     *
     * @param identity 模拟身份响应
     */
    private void respond(String identity) throws Exception {
        when(transport.send(any(), any())).thenAnswer(call -> {
            requests.add(call.getArgument(0));
            HttpResponse<?> response = mock(HttpResponse.class);
            when(response.statusCode()).thenReturn(200);
            org.mockito.Mockito.doReturn(requests.size() == 1 ? "{\"access_token\":\"short\"}" : identity)
                    .when(response).body();
            return response;
        });
    }
}
