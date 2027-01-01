package xyz.xuan.server.websocket;

import cn.dev33.satoken.SaManager;
import cn.dev33.satoken.stp.StpLogic;
import cn.hutool.core.util.EnumUtil;
import jakarta.servlet.Filter;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import jakarta.validation.Validator;
import jakarta.websocket.CloseReason;
import jakarta.websocket.HandshakeResponse;
import jakarta.websocket.OnClose;
import jakarta.websocket.OnError;
import jakarta.websocket.OnMessage;
import jakarta.websocket.OnOpen;
import jakarta.websocket.Session;
import jakarta.websocket.server.HandshakeRequest;
import jakarta.websocket.server.ServerEndpoint;
import jakarta.websocket.server.ServerEndpointConfig;
import lombok.Getter;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.web.servlet.FilterRegistrationBean;
import org.springframework.context.annotation.Bean;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;
import org.springframework.web.context.request.RequestContextHolder;
import org.springframework.web.context.request.ServletRequestAttributes;
import org.springframework.web.cors.CorsUtils;
import tools.jackson.core.JacksonException;
import tools.jackson.databind.DeserializationFeature;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;
import xyz.xuan.common.constants.AuthConstants;
import xyz.xuan.common.utils.OriginUtils;
import xyz.xuan.pojo.dto.VisitorDTO;
import xyz.xuan.pojo.enums.SiteEnum;
import xyz.xuan.pojo.vo.admin.OnlineVisitorVO;
import xyz.xuan.server.properties.WebsiteProperties;
import xyz.xuan.server.service.IpBlockService;
import xyz.xuan.server.utils.IpUtils;

import java.io.IOException;
import java.net.URI;
import java.time.Clock;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;

import static jakarta.websocket.CloseReason.CloseCodes.VIOLATED_POLICY;
import static java.util.stream.Collectors.groupingBy;
import static java.util.stream.Collectors.summingInt;

/**
 * 单实例按站点统计在线访客，人数变化时通知已认证的后台连接
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class OnlineCount {

    private static final String VISITOR = "/ws/visitor";
    private static final String ADMIN = "/admin/ws/statistics";

    private final WebsiteProperties websiteProperties;
    private final Validator validator;
    private final Clock clock;
    private final JsonMapper jsonMapper;
    private final IpBlockService ipBlockService;

    @Value("${app.origins}")
    private List<String> allowedOrigins;

    final Set<Connection> connections = ConcurrentHashMap.newKeySet();

    @Getter
    private volatile OnlineVisitorVO onlineCount = new OnlineVisitorVO(0, 0, 0);

    /**
     * 升级协议前检查来源、访客参数和实际 IP
     *
     * @return 握手过滤器
     */
    @Bean
    public FilterRegistrationBean<Filter> onlineHandshakeFilter() {
        FilterRegistrationBean<Filter> registration = new FilterRegistrationBean<>();
        registration.addUrlPatterns(VISITOR, ADMIN);
        registration.setFilter((request, response, chain) -> {
            HttpServletRequest handshake = (HttpServletRequest) request;
            HttpServletResponse result = (HttpServletResponse) response;
            String origin = handshake.getHeader("Origin");
            boolean visitorRequest = VISITOR.equals(handshake.getServletPath());
            URI siteUrl;
            if (visitorRequest) {
                VisitorDTO visitor = new VisitorDTO();
                visitor.setSite(EnumUtil.getEnumMap(SiteEnum.class).get(request.getParameter("site")));
                visitor.setVisitorKey(request.getParameter("visitorKey"));
                if (!validator.validate(visitor).isEmpty()) {
                    result.setStatus(HttpServletResponse.SC_BAD_REQUEST);
                    return;
                }
                siteUrl = websiteProperties.getSiteUrl(visitor.getSite());
                request.setAttribute("visitor", visitor);
            } else {
                siteUrl = websiteProperties.getAdmin();
            }
            boolean originMatched = OriginUtils.matches(siteUrl, origin);
            if (!originMatched) {
                result.setStatus(HttpServletResponse.SC_FORBIDDEN);
                return;
            }
            if (CorsUtils.isCorsRequest(handshake) && !allowedOrigins.contains(origin)) {
                result.setStatus(HttpServletResponse.SC_FORBIDDEN);
                return;
            }
            if (visitorRequest) {
                String clientIp = IpUtils.getClientIp(handshake);
                boolean blocked = ipBlockService.isIpBlocked(clientIp);
                if (blocked) {
                    result.setStatus(HttpServletResponse.SC_FORBIDDEN);
                    return;
                }
                request.setAttribute("clientIp", clientIp);
            }
            request.setAttribute("statistics", this);
            chain.doFilter(request, response);
        });
        return registration;
    }

    /**
     * 将通过校验的属性交给容器创建的连接
     */
    public static class Handshake extends ServerEndpointConfig.Configurator {

        /**
         * 仅前台连接绑定访客身份
         *
         * @param config   当前连接配置
         * @param request  握手请求
         * @param response 握手响应
         */
        @Override
        public void modifyHandshake(ServerEndpointConfig config, HandshakeRequest request, HandshakeResponse response) {
            ServletRequestAttributes attributes =
                    (ServletRequestAttributes) RequestContextHolder.currentRequestAttributes();
            HttpServletRequest handshake = attributes.getRequest();
            config.getUserProperties().put("statistics", handshake.getAttribute("statistics"));
            if (VISITOR.equals(handshake.getServletPath())) {
                config.getUserProperties().put("visitor", handshake.getAttribute("visitor"));
                config.getUserProperties().put("clientIp", handshake.getAttribute("clientIp"));
            }
        }
    }

    /**
     * 仅在前台连接变化时按站点和 UUID 去重，快照未变时跳过推送
     */
    private void updateCount() {
        synchronized (this) {
            Map<SiteEnum, Integer> counts = connections.stream()
                    .map(connection -> connection.visitor)
                    .filter(Objects::nonNull)
                    .distinct()
                    .collect(groupingBy(VisitorDTO::getSite, summingInt(visitor -> 1)));
            OnlineVisitorVO current = new OnlineVisitorVO(counts.getOrDefault(SiteEnum.BLOG, 0),
                    counts.getOrDefault(SiteEnum.HOME, 0), counts.getOrDefault(SiteEnum.CV, 0));
            if (current.equals(onlineCount)) {
                return;
            }
            onlineCount = current;
        }
        for (Connection connection : connections) {
            if (connection.token != null) {
                connection.sendCount();
            }
        }
    }

    /**
     * 服务端推送不延长客户端的认证或心跳时限
     */
    @Scheduled(fixedDelay = 1000)
    public void closeExpiredSessions() {
        Instant now = clock.instant();
        for (Connection connection : connections) {
            synchronized (connection) {
                if (!now.isBefore(connection.deadline)) {
                    connection.close(VIOLATED_POLICY);
                }
            }
        }
    }

    /**
     * 访客与后台共用连接生命周期，连接用途由握手入口决定
     */
    @Component
    @ServerEndpoint(value = VISITOR, configurator = Handshake.class)
    public static class Connection {

        private OnlineCount statistics;
        private Session session;
        private Instant deadline;
        private VisitorDTO visitor;
        private String clientIp;
        private volatile String token;

        /**
         * 前台立即登记，后台等待认证
         *
         * @param session 当前连接
         */
        @OnOpen
        public void onOpen(Session session) {
            this.session = session;
            session.setMaxTextMessageBufferSize(2048);
            statistics = (OnlineCount) session.getUserProperties().get("statistics");
            visitor = (VisitorDTO) session.getUserProperties().get("visitor");
            clientIp = (String) session.getUserProperties().get("clientIp");
            if (visitor == null) {
                deadline = statistics.clock.instant().plusSeconds(10);
                statistics.connections.add(this);
                return;
            }
            deadline = statistics.clock.instant().plusSeconds(90);
            statistics.connections.add(this);
            statistics.updateCount();
        }

        /**
         * 后台首次发送认证消息，之后两端只接受心跳
         *
         * @param message 文本消息
         * @throws IOException 心跳回复失败
         */
        @OnMessage
        public synchronized void onMessage(String message) throws IOException {
            Instant now = statistics.clock.instant();
            if (!now.isBefore(deadline)) {
                close(VIOLATED_POLICY);
                return;
            }
            deadline = now.plusSeconds(90);
            if (visitor == null && token == null) {
                JsonNode auth;
                try {
                    auth = statistics.jsonMapper.reader()
                            .with(DeserializationFeature.FAIL_ON_TRAILING_TOKENS)
                            .readTree(message);
                } catch (JacksonException exception) {
                    close(CloseReason.CloseCodes.NOT_CONSISTENT);
                    return;
                }
                if (!"AUTH".equals(auth.path("type").asString("")) || !auth.path("token").isString()) {
                    close(VIOLATED_POLICY);
                    return;
                }
                token = auth.get("token").asString();
                sendCount();
                return;
            }
            if (!"ping".equals(message)) {
                close(VIOLATED_POLICY);
                return;
            }
            boolean allowed = isAllowed();
            if (!allowed) {
                close(VIOLATED_POLICY);
                return;
            }
            session.getBasicRemote().sendText("pong");
        }

        /**
         * 前台复核 IP 封禁，后台复核会话、入口权限和在线人数权限
         *
         * @return 是否允许继续通信
         */
        private boolean isAllowed() {
            if (visitor != null) {
                boolean blocked = statistics.ipBlockService.isIpBlocked(clientIp);
                return !blocked;
            }
            if (token.isBlank()) {
                return false;
            }
            StpLogic admin = SaManager.getStpLogic(AuthConstants.ADMIN_LOGIN_TYPE);
            Object loginId = admin.getLoginIdByToken(token);
            if (loginId == null) {
                return false;
            }
            List<String> permissions = admin.getPermissionList(loginId);
            return permissions.contains(AuthConstants.ADMIN_ACCESS) && permissions.contains("traffic:statistics:online");
        }

        /**
         * 同一后台连接串行发送最新快照，单个连接失败不影响其他订阅者
         */
        private synchronized void sendCount() {
            try {
                if (!session.isOpen()) {
                    return;
                }
                boolean allowed = isAllowed();
                if (!allowed || !statistics.clock.instant().isBefore(deadline)) {
                    close(VIOLATED_POLICY);
                    return;
                }
                String snapshot = statistics.jsonMapper.writeValueAsString(statistics.onlineCount);
                session.getBasicRemote().sendText(snapshot);
            } catch (IOException | RuntimeException exception) {
                onError(exception);
            }
        }

        /**
         * 移除连接，最后一个标签页离开时更新人数
         */
        @OnClose
        public void onClose() {
            boolean removed = statistics.connections.remove(this);
            if (removed && visitor != null) {
                statistics.updateCount();
            }
        }

        /**
         * 连接异常时关闭会话
         *
         * @param error 连接异常
         */
        @OnError
        public void onError(Throwable error) {
            log.warn("在线连接异常 {}", error.getClass().getSimpleName());
            close(CloseReason.CloseCodes.UNEXPECTED_CONDITION);
        }

        /**
         * 关闭连接，由容器触发离线回调
         *
         * @param code 关闭码
         */
        private void close(CloseReason.CloseCode code) {
            try {
                session.close(new CloseReason(code, ""));
            } catch (IOException exception) {
                log.warn("在线连接关闭失败 {}", exception.getClass().getSimpleName());
            }
        }
    }

    /**
     * 后台订阅使用独立路径，复用在线连接的生命周期
     */
    @Component
    @ServerEndpoint(value = ADMIN, configurator = Handshake.class)
    public static class AdminConnection extends Connection {
    }
}
