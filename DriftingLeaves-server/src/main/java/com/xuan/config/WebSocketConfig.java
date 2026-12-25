package com.xuan.config;

import com.xuan.properties.SiteProperties;
import com.xuan.websocket.OnlineHandshakeInterceptor;
import com.xuan.websocket.OnlineWebSocketHandler;
import lombok.RequiredArgsConstructor;
import org.springframework.context.annotation.Configuration;
import org.springframework.scheduling.annotation.EnableScheduling;
import org.springframework.web.socket.config.annotation.EnableWebSocket;
import org.springframework.web.socket.config.annotation.WebSocketConfigurer;
import org.springframework.web.socket.config.annotation.WebSocketHandlerRegistry;

/**
 * 三站共用在线连接入口。
 */
@EnableScheduling
@EnableWebSocket
@Configuration(proxyBeanMethods = false)
@RequiredArgsConstructor
public class WebSocketConfig implements WebSocketConfigurer {

    private final SiteProperties sites;
    private final OnlineHandshakeInterceptor interceptor;
    private final OnlineWebSocketHandler handler;

    /**
     * 注册在线连接及握手来源白名单。
     *
     * @param registry WebSocket 处理器注册表
     */
    @Override
    public void registerWebSocketHandlers(WebSocketHandlerRegistry registry) {
        registry.addHandler(handler, "/ws/online").addInterceptors(interceptor)
                .setAllowedOrigins(sites.origins().keySet().toArray(String[]::new));
    }
}
