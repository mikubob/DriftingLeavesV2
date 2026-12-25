package com.xuan.websocket;

import com.xuan.service.stats.OnlineService;
import com.xuan.service.stats.OnlineService.Connection;
import com.xuan.service.stats.OnlineService.Counts;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;
import org.springframework.web.server.ResponseStatusException;
import org.springframework.web.socket.CloseStatus;
import org.springframework.web.socket.TextMessage;
import org.springframework.web.socket.WebSocketSession;
import org.springframework.web.socket.handler.ConcurrentWebSocketSessionDecorator;
import org.springframework.web.socket.handler.TextWebSocketHandler;
import tools.jackson.core.JacksonException;
import tools.jackson.databind.json.JsonMapper;

import java.io.IOException;
import java.time.Clock;
import java.time.format.DateTimeFormatter;
import java.time.format.DateTimeFormatterBuilder;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

/**
 * 在线连接消息处理器。连接建立后 5 秒内入场，入场后只接受心跳。
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class OnlineWebSocketHandler extends TextWebSocketHandler {

    private static final DateTimeFormatter UTC_TIME = new DateTimeFormatterBuilder().appendInstant(3).toFormatter();
    private static final TextMessage PONG = new TextMessage("{\"type\":\"pong\"}");
    private final Map<String, Client> clients = new ConcurrentHashMap<>();
    private final OnlineService onlineService;
    private final JsonMapper jsonMapper;
    private final Clock clock;
    private Counts lastCounts;

    /** 本机连接状态。推送和心跳可能同时写入同一连接。 */
    private static class Client {
        final WebSocketSession session;
        volatile Connection connection;
        volatile long deadline;

        Client(WebSocketSession session, long deadline) {
            this.session = new ConcurrentWebSocketSessionDecorator(session, 5000, 16384);
            this.deadline = deadline;
        }
    }

    /**
     * 建立待入场连接，此时不计入在线人数。
     *
     * @param session 当前连接
     */
    @Override
    public void afterConnectionEstablished(WebSocketSession session) {
        session.setTextMessageSizeLimit(1024);
        clients.put(session.getId(), new Client(session, clock.millis() + 5000));
    }

    /**
     * 处理一次入场或心跳，超时和非法消息均关闭连接。
     *
     * @param session 当前连接
     * @param message 客户端文本消息
     */
    @Override
    protected void handleTextMessage(WebSocketSession session, TextMessage message) throws IOException {
        Client client = clients.get(session.getId());
        if (client == null) {
            return;
        }
        try {
            var frame = jsonMapper.readTree(message.getPayload());
            String type = frame.path("type").asString("");
            String token = (String) session.getAttributes().get("blogToken");
            synchronized (client) {
                if (clock.millis() >= client.deadline || clients.get(session.getId()) != client) {
                    throw new IllegalArgumentException("连接已超时");
                }
                if (client.connection == null && "join".equals(type) && frame.size() == 2) {
                    client.connection = onlineService.join(frame.path("ticket").asString(""),
                            session.getHandshakeHeaders().getOrigin(), token);
                } else if (client.connection != null && "ping".equals(type) && frame.size() == 1) {
                    onlineService.ping(client.connection, token);
                } else {
                    throw new IllegalArgumentException("消息类型错误");
                }
                client.deadline = clock.millis() + OnlineService.HEARTBEAT_TIMEOUT;
            }
            if ("join".equals(type)) {
                pushCounts(client);
            } else {
                client.session.sendMessage(PONG);
            }
        } catch (JacksonException | IllegalArgumentException | ResponseStatusException ex) {
            disconnect(client, CloseStatus.POLICY_VIOLATION);
        }
    }

    /**
     * 移除断开连接，其他连接只在人数变化时收到推送。
     *
     * @param session 已断开的连接
     * @param status 关闭状态
     */
    @Override
    public void afterConnectionClosed(WebSocketSession session, CloseStatus status) {
        Client client = clients.get(session.getId());
        if (client != null && remove(client)) {
            pushCounts(null);
        }
    }

    /** 传输失败时立即清理，不等待下次心跳。 */
    @Override
    public void handleTransportError(WebSocketSession session, Throwable exception) {
        Client client = clients.get(session.getId());
        if (client != null) {
            disconnect(client, CloseStatus.SERVER_ERROR);
        }
    }

    /** 回收未入场或失去心跳的连接，同时同步其他实例引起的人数变化。 */
    @Scheduled(fixedDelay = 1000)
    public void checkTimeouts() {
        if (clients.isEmpty()) {
            return;
        }
        for (Client client : clients.values()) {
            if (clock.millis() >= client.deadline) {
                synchronized (client) {
                    // 心跳续期可能与定时检查同时发生。
                    if (clock.millis() >= client.deadline) {
                        disconnect(client, CloseStatus.POLICY_VIOLATION);
                    }
                }
            }
        }
        pushCounts(null);
    }

    /**
     * 推送人数快照，新连接即使未引起人数变化也能收到当前快照。
     *
     * @param joined 刚入场的连接，定时检查或断开时为空
     */
    private synchronized void pushCounts(Client joined) {
        if (clients.values().stream().noneMatch(client -> client.connection != null)) {
            lastCounts = null;
            return;
        }
        Counts counts = onlineService.counts();
        boolean changed = !counts.equals(lastCounts);
        if (!changed && joined == null) {
            return;
        }
        lastCounts = counts;
        var data = Map.of("onlineCount", String.valueOf(counts.users() + counts.guests()),
                "userCount", String.valueOf(counts.users()), "guestCount", String.valueOf(counts.guests()),
                "serverTime", UTC_TIME.format(clock.instant()));
        TextMessage snapshot = new TextMessage(jsonMapper.writeValueAsString(Map.of("type", "online.count", "data", data)));
        for (Client client : clients.values()) {
            if (client.connection != null && (changed || client == joined)) {
                try {
                    client.session.sendMessage(snapshot);
                } catch (IOException | IllegalStateException ex) {
                    disconnect(client, CloseStatus.SERVER_ERROR);
                }
            }
        }
    }

    /** 串行处理同一连接的入场、心跳和清理，避免断开后再次写入在线集合。 */
    private boolean remove(Client client) {
        synchronized (client) {
            if (clients.remove(client.session.getId(), client) && client.connection != null) {
                onlineService.leave(client.connection);
                return true;
            }
            return false;
        }
    }

    /** 主动断开时先清理计数，关闭回调不会重复扣减。 */
    private void disconnect(Client client, CloseStatus status) {
        try {
            remove(client);
        } finally {
            try {
                client.session.close(status);
            } catch (IOException ex) {
                log.debug("关闭在线连接失败，连接 ID={}", client.session.getId());
            }
        }
    }
}
