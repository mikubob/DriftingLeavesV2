package xyz.xuan.server.websocket;

import cn.dev33.satoken.SaManager;
import cn.dev33.satoken.stp.StpLogic;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.context.bean.override.mockito.MockitoSpyBean;
import xyz.xuan.common.constants.AuthConstants;
import xyz.xuan.server.service.IpBlockService;

import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.WebSocket;
import java.net.http.WebSocketHandshakeException;
import java.time.Clock;
import java.time.Instant;
import java.util.List;
import java.util.concurrent.BlockingQueue;
import java.util.concurrent.CompletionException;
import java.util.concurrent.CompletionStage;
import java.util.concurrent.LinkedBlockingQueue;
import java.util.concurrent.TimeUnit;

import static org.assertj.core.api.Assertions.assertThat;
import static org.awaitility.Awaitility.await;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

/**
 * 通过内嵌容器验证握手、分站去重与后台推送
 */
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT, properties = {
        "app.website.home=https://home.test", "app.website.blog=https://blog.test",
        "app.website.cv=https://cv.test", "app.website.admin=https://admin.test",
        "app.origins=https://home.test,https://blog.test,https://cv.test,https://admin.test"
})
class OnlineVisitorTest implements WebSocket.Listener {

    private static final String VISITOR = "/ws/visitor?visitorKey=4a79c217-462a-43b4-85ef-7eb97e059938&site=";
    private final BlockingQueue<String> messages = new LinkedBlockingQueue<>();
    private final HttpClient client = HttpClient.newHttpClient();

    @LocalServerPort
    private int port;

    @Autowired
    private OnlineCount statistics;

    @MockitoSpyBean
    private Clock clock;

    @MockitoBean
    private IpBlockService ipBlockService;

    /**
     * 同站多标签页只推送首次上线和最后离线，跨站独立计数，撤权后停止推送
     *
     * @throws InterruptedException 测试等待被中断
     */
    @Test
    void shouldPushDistinctVisitorsBySite() throws InterruptedException {
        StpLogic original = SaManager.getStpLogic(AuthConstants.ADMIN_LOGIN_TYPE);
        StpLogic admin = mock(StpLogic.class);
        when(admin.getLoginType()).thenReturn(AuthConstants.ADMIN_LOGIN_TYPE);
        when(admin.getLoginIdByToken("test")).thenReturn(1L);
        when(admin.getPermissionList(1L)).thenReturn(List.of(AuthConstants.ADMIN_ACCESS, "traffic:statistics:online"));
        SaManager.putStpLogic(admin);
        try {
            WebSocket dashboard = connect("admin", "/admin/ws/statistics");
            dashboard.sendText("{\"type\":\"AUTH\",\"token\":\"test\"}", true).join();
            assertEquals("{\"blog\":0,\"home\":0,\"cv\":0}", messages.poll(5, TimeUnit.SECONDS));
            dashboard.sendText("ping", true).join();
            assertEquals("pong", messages.poll(5, TimeUnit.SECONDS));
            WebSocket first = connect("home", VISITOR + "HOME");
            assertEquals("{\"blog\":0,\"home\":1,\"cv\":0}", messages.poll(5, TimeUnit.SECONDS));
            WebSocket second = connect("home", VISITOR + "HOME");
            second.sendText("ping", true).join();
            assertEquals("pong", messages.poll(5, TimeUnit.SECONDS));
            first.sendClose(1000, "").join();
            assertEquals("1000", messages.poll(5, TimeUnit.SECONDS));
            WebSocket blog = connect("blog", VISITOR + "BLOG");
            assertEquals("{\"blog\":1,\"home\":1,\"cv\":0}", messages.poll(5, TimeUnit.SECONDS));
            second.sendClose(1000, "").join();
            List<String> events = List.of(messages.poll(5, TimeUnit.SECONDS), messages.poll(5, TimeUnit.SECONDS));
            assertThat(events).containsExactlyInAnyOrder("1000", "{\"blog\":1,\"home\":0,\"cv\":0}");
            WebSocket cv = connect("cv", VISITOR + "CV");
            assertEquals("{\"blog\":1,\"home\":0,\"cv\":1}", messages.poll(5, TimeUnit.SECONDS));
            when(admin.getPermissionList(1L)).thenReturn(List.of(AuthConstants.ADMIN_ACCESS));
            blog.sendClose(1000, "").join();
            List<String> closes = List.of(messages.poll(5, TimeUnit.SECONDS), messages.poll(5, TimeUnit.SECONDS));
            assertThat(closes).containsExactlyInAnyOrder("1000", "1008");
            cv.sendClose(1000, "").join();
            assertEquals("1000", messages.poll(5, TimeUnit.SECONDS));
            await().atMost(5, TimeUnit.SECONDS).until(statistics.connections::isEmpty);
        } finally {
            SaManager.putStpLogic(original);
        }
    }

    /**
     * 同站两个浏览器独立计数，未认证的后台只能在认证成功后收到快照
     *
     * @throws InterruptedException 测试等待被中断
     */
    @Test
    void shouldCountDifferentVisitorsAndRejectInvalidToken() throws InterruptedException {
        StpLogic original = SaManager.getStpLogic(AuthConstants.ADMIN_LOGIN_TYPE);
        StpLogic admin = mock(StpLogic.class);
        when(admin.getLoginType()).thenReturn(AuthConstants.ADMIN_LOGIN_TYPE);
        SaManager.putStpLogic(admin);
        try {
            WebSocket dashboard = connect("admin", "/admin/ws/statistics");
            WebSocket first = connect("blog", VISITOR + "BLOG");
            WebSocket second = connect("blog", VISITOR.replace("4a79c217", "6b79c217") + "BLOG");
            await().atMost(5, TimeUnit.SECONDS).until(() -> statistics.getOnlineCount().getBlog() == 2);
            dashboard.sendText("{\"type\":\"AUTH\",\"token\":\"invalid\"}", true).join();
            assertEquals("1008", messages.poll(5, TimeUnit.SECONDS));
            first.sendClose(1000, "").join();
            await().atMost(5, TimeUnit.SECONDS).until(() -> statistics.getOnlineCount().getBlog() == 1);
            second.sendClose(1000, "").join();
            await().atMost(5, TimeUnit.SECONDS).until(() -> statistics.getOnlineCount().getBlog() == 0);
        } finally {
            SaManager.putStpLogic(original);
        }
    }

    /**
     * 认证超时和访客失联均关闭连接并移除计数
     *
     * @throws InterruptedException 测试等待被中断
     */
    @Test
    void shouldExpireIdleConnections() throws InterruptedException {
        Instant start = Instant.now();
        when(clock.instant()).thenReturn(start);
        connect("admin", "/admin/ws/statistics");
        WebSocket home = connect("home", VISITOR + "HOME");
        home.sendText("ping", true).join();
        assertEquals("pong", messages.poll(5, TimeUnit.SECONDS));
        when(clock.instant()).thenReturn(start.plusSeconds(10));
        statistics.closeExpiredSessions();
        assertEquals("1008", messages.poll(5, TimeUnit.SECONDS));
        int online = statistics.getOnlineCount().getHome();
        assertEquals(1, online);
        when(clock.instant()).thenReturn(start.plusSeconds(90));
        statistics.closeExpiredSessions();
        assertEquals("1008", messages.poll(5, TimeUnit.SECONDS));
        await().atMost(5, TimeUnit.SECONDS)
                .until(() -> statistics.getOnlineCount().getHome() == 0);
    }

    /**
     * 异常断开只移除对应标签页，封禁在下次心跳及握手生效
     *
     * @throws InterruptedException 测试等待被中断
     */
    @Test
    void shouldRemoveOnlyDisconnectedTabs() throws InterruptedException {
        WebSocket first = connect("home", VISITOR + "HOME");
        WebSocket second = connect("home", VISITOR + "HOME");
        second.sendText("ping", true).join();
        assertEquals("pong", messages.poll(5, TimeUnit.SECONDS));
        first.abort();
        await().atMost(5, TimeUnit.SECONDS)
                .until(() -> statistics.connections.size() == 1);
        int online = statistics.getOnlineCount().getHome();
        assertEquals(1, online);
        when(ipBlockService.isIpBlocked(anyString())).thenReturn(true);
        second.sendText("ping", true).join();
        assertEquals("1008", messages.poll(5, TimeUnit.SECONDS));
        await().atMost(5, TimeUnit.SECONDS)
                .until(() -> statistics.getOnlineCount().getHome() == 0);
        CompletionException failure = assertThrows(CompletionException.class, () -> connect("home", VISITOR + "HOME"));
        WebSocketHandshakeException handshake = (WebSocketHandshakeException) failure.getCause();
        assertEquals(403, handshake.getResponse().statusCode());
    }

    /**
     * 握手阶段拒绝跨端访问、站点来源不符和非法访客标识
     *
     * @param origin 站点域名前缀
     * @param path   握手路径
     * @param status 预期 HTTP 状态码
     */
    @ParameterizedTest
    @CsvSource({
            "blog, " + VISITOR + "HOME, 403",
            "admin, " + VISITOR + "HOME, 403",
            "home, /admin/ws/statistics, 403",
            "home, /ws/visitor?site=HOME&visitorKey=bad, 400"
    })
    void shouldRejectInvalidHandshake(String origin, String path, int status) {
        CompletionException failure = assertThrows(CompletionException.class, () -> connect(origin, path));
        WebSocketHandshakeException handshake = (WebSocketHandshakeException) failure.getCause();
        assertEquals(status, handshake.getResponse().statusCode());
    }

    /**
     * 建立指定来源的连接
     *
     * @param site 站点域名前缀
     * @param path 接口路径
     * @return 客户端连接
     */
    private WebSocket connect(String site, String path) {
        return client.newWebSocketBuilder()
                .header("Origin", "https://" + site + ".test")
                .buildAsync(URI.create("ws://127.0.0.1:" + port + "/api" + path), this)
                .join();
    }

    /**
     * 记录服务端文本消息
     *
     * @param socket 连接
     * @param data   文本内容
     * @param last   是否为最后一段
     * @return 后续消息处理结果
     */
    @Override
    public CompletionStage<?> onText(WebSocket socket, CharSequence data, boolean last) {
        messages.add(data.toString());
        return WebSocket.Listener.super.onText(socket, data, last);
    }

    /**
     * 记录关闭码
     *
     * @param socket 连接
     * @param status 关闭码
     * @param reason 关闭原因
     * @return 关闭处理结果
     */
    @Override
    public CompletionStage<?> onClose(WebSocket socket, int status, String reason) {
        messages.add(String.valueOf(status));
        return null;
    }
}
