package com.xuan.config;

import com.xuan.handler.OnlineWebSocketHandler;
import com.xuan.interceptor.OnlineHandshakeInterceptor;
import com.xuan.properties.SiteProperties;
import lombok.RequiredArgsConstructor;
import org.jspecify.annotations.NullMarked;
import org.springframework.context.annotation.Configuration;
import org.springframework.scheduling.annotation.EnableScheduling;
import org.springframework.web.socket.config.annotation.EnableWebSocket;
import org.springframework.web.socket.config.annotation.WebSocketConfigurer;
import org.springframework.web.socket.config.annotation.WebSocketHandlerRegistry;

/**
 * 在线连接配置类，为三个公开站点注册共用的 WebSocket 入口。
 */
@EnableScheduling
@EnableWebSocket
@Configuration(proxyBeanMethods = false)
@RequiredArgsConstructor
public class WebSocketConfig implements WebSocketConfigurer {

    private final SiteProperties siteProperties;
    private final OnlineHandshakeInterceptor onlineHandshakeInterceptor;
    private final OnlineWebSocketHandler onlineWebSocketHandler;

    /**
     * 注册在线连接及握手来源白名单。
     *
     * @param registry WebSocket 处理器注册表
     */
    @Override
    @NullMarked
    public void registerWebSocketHandlers(WebSocketHandlerRegistry registry) {
        registry.addHandler(onlineWebSocketHandler, "/ws/online")
                .addInterceptors(onlineHandshakeInterceptor)
                .setAllowedOrigins(siteProperties.origins().keySet().toArray(String[]::new));
    }
}
