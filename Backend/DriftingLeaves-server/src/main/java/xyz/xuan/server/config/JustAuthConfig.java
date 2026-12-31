package xyz.xuan.server.config;

import jakarta.annotation.PostConstruct;
import me.zhyd.oauth.log.Log;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.client.JdkClientHttpRequestFactory;
import org.springframework.web.client.RestClient;

import java.net.http.HttpClient;
import java.time.Duration;

/**
 * 第三方授权请求配置
 */
@Configuration
public class JustAuthConfig {

    /**
     * 关闭 JustAuth 直接写入标准错误流的原始异常输出
     */
    @PostConstruct
    public void disableJustAuthLog() {
        Log.Config.enable = false;
    }

    /**
     * 限制平台请求时间，禁止携带凭据跟随重定向
     *
     * @return 授权客户端
     */
    @Bean
    public RestClient justAuthRestClient() {
        HttpClient client = HttpClient.newBuilder()
                .connectTimeout(Duration.ofSeconds(3))
                .followRedirects(HttpClient.Redirect.NEVER)
                .build();
        JdkClientHttpRequestFactory factory = new JdkClientHttpRequestFactory(client);
        factory.setReadTimeout(Duration.ofSeconds(5));
        return RestClient.builder()
                .requestFactory(factory)
                .defaultHeader("User-Agent", "DriftingLeaves")
                .build();
    }
}
