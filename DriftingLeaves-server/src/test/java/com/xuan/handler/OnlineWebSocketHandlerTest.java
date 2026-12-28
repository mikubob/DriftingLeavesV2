package com.xuan.handler;

import com.xuan.model.stats.OnlineConnection;
import com.xuan.model.stats.OnlineCounts;
import com.xuan.service.stats.IOnlineService;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpHeaders;
import org.springframework.web.socket.CloseStatus;
import org.springframework.web.socket.TextMessage;
import org.springframework.web.socket.WebSocketSession;
import tools.jackson.databind.json.JsonMapper;

import java.time.Clock;
import java.time.Instant;
import java.time.ZoneId;
import java.util.Map;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

/**
 * 使用可控时钟验证入场和心跳边界，无需等待完整的 75 秒。
 */
class OnlineWebSocketHandlerTest {

    private final Clock clock = mock(Clock.class);
    private final IOnlineService service = mock(IOnlineService.class);
    private final OnlineWebSocketHandler handler = new OnlineWebSocketHandler(service, JsonMapper.builder().build(), clock);
    private final WebSocketSession session = mock(WebSocketSession.class);

    /**
     * Redis 中的连接快照保留去重所需的摘要，日志字符串不能包含该值。
     */
    @Test
    void keepsBrowserDigestOnlyInConnectionSnapshot() {
        OnlineConnection connection = new OnlineConnection(UUID.randomUUID(), "browser-digest", null);
        JsonMapper mapper = JsonMapper.builder().build();
        String snapshot = mapper.writeValueAsString(connection);
        assertThat(mapper.readValue(snapshot, OnlineConnection.class)).isEqualTo(connection);
        assertThat(connection.toString()).doesNotContain("browser-digest");
    }

    /**
     * 心跳续期后连接仍有效，多次关闭只清理一次在线记录。
     */
    @Test
    void heartbeatRenewsDeadlineAndCleanupRunsOnce() throws Exception {
        HttpHeaders headers = new HttpHeaders();
        headers.setOrigin("https://home.test");
        when(session.getId()).thenReturn("test");
        when(session.getHandshakeHeaders()).thenReturn(headers);
        when(session.getAttributes()).thenReturn(Map.of());
        when(clock.instant()).thenReturn(Instant.EPOCH);
        when(clock.getZone()).thenReturn(ZoneId.of("Asia/Shanghai"));
        OnlineConnection connection = new OnlineConnection(UUID.randomUUID(), "browser", null);
        when(service.join("ticket", headers.getOrigin(), null)).thenReturn(connection);
        when(service.counts()).thenReturn(new OnlineCounts(0, 1));
        handler.afterConnectionEstablished(session);
        handler.handleTextMessage(session, new TextMessage("{\"type\":\"join\",\"ticket\":\"ticket\"}"));

        // 25 秒时收到心跳，下一次超时应为第 100 秒。
        when(clock.millis()).thenReturn(25_000L);
        handler.handleTextMessage(session, new TextMessage("{\"type\":\"ping\"}"));
        verify(service).ping(connection, null);
        when(clock.millis()).thenReturn(99_999L);
        handler.checkTimeouts();
        verify(service, never()).leave(any());
        when(clock.millis()).thenReturn(100_000L);
        handler.checkTimeouts();
        handler.afterConnectionClosed(session, CloseStatus.NORMAL);
        verify(service).leave(connection);
        verify(session).close(CloseStatus.POLICY_VIOLATION);
    }

    /**
     * 入场超时先关闭连接，不消费请求中的票据。
     */
    @Test
    void rejectsLateJoinBeforeConsumingTicket() throws Exception {
        when(session.getId()).thenReturn("pending");
        handler.afterConnectionEstablished(session);
        when(clock.millis()).thenReturn(5000L);
        handler.handleTextMessage(session, new TextMessage("{\"type\":\"join\",\"ticket\":\"ticket\"}"));
        verifyNoInteractions(service);
        verify(session).close(CloseStatus.POLICY_VIOLATION);
    }
}
