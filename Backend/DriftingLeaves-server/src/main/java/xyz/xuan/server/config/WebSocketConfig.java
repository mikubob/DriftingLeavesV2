package xyz.xuan.server.config;

import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.web.socket.server.standard.ServerEndpointExporter;

/**
 * WebSocket 端点注册配置
 */
@Configuration
public class WebSocketConfig {

    /**
     * 自动注册标有 @ServerEndpoint 的端点
     *
     * @return 端点注册器
     */
    @Bean
    public ServerEndpointExporter serverEndpointExporter() {
        return new ServerEndpointExporter();
    }
}
