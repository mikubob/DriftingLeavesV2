package com.xuan.controller.analytics;

import cn.dev33.satoken.context.mock.SaTokenContextMockUtil;
import cn.dev33.satoken.stp.StpUtil;
import cn.dev33.satoken.stp.parameter.SaLoginParameter;
import com.xuan.mapper.system.UserMapper;
import com.xuan.security.SessionCredentials;
import com.xuan.service.stats.IOnlineService;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.bean.override.mockito.MockitoSpyBean;
import org.springframework.transaction.support.TransactionSynchronizationManager;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.net.http.WebSocket;
import java.net.http.WebSocketHandshakeException;
import java.sql.Connection;
import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.BlockingQueue;
import java.util.concurrent.CompletionException;
import java.util.concurrent.CompletionStage;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.LinkedBlockingQueue;
import java.util.concurrent.TimeUnit;

import static org.assertj.core.api.Assertions.assertThat;
import static org.awaitility.Awaitility.await;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.clearInvocations;
import static org.mockito.Mockito.doAnswer;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;

/**
 * 使用内存库和独立 Redis，从随机端口验证 HTTP 和 WebSocket 的实际协议。
 */
@EnabledIfEnvironmentVariable(named = "TEST_REDIS_PORT", matches = "[0-9]+")
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT, properties = {
        "app.sites.home-base-url=https://home.test", "app.sites.cv-base-url=https://cv.test",
        "app.sites.blog-base-url=https://blog.test/posts",
        "spring.data.redis.host=127.0.0.1", "spring.data.redis.port=${TEST_REDIS_PORT}",
        "spring.data.redis.password=", "spring.data.redis.database=0",
        "spring.datasource.url=jdbc:h2:mem:home;MODE=MySQL", "spring.datasource.username=sa",
        "spring.datasource.driver-class-name=org.h2.Driver", "spring.datasource.password=",
        "spring.datasource.druid.validation-query=SELECT 1"
})
class HomeApiTest {

    private static final String HOME = "https://home.test";
    private static final String BLOG = "https://blog.test";
    private static final String CV = "https://cv.test";
    private static final String SITE = "/site";
    private static final String VIEWS = "/analytics/page-views";
    private static final String TICKETS = "/analytics/online-tickets";
    private static final String BROWSER = "0123456789abcdef0123456789abcdef";
    private static final String COOKIE = "__Host-dl-blog-session=";
    private static final String VISIT = """
            {"siteCode":"home","fingerprint":"visitor-12345678","pagePath":"/?token=secret#x",
             "pageTitle":"主页","referer":"https://news.test/page?login=secret#part","articleId":null}
            """;

    @LocalServerPort private int port;
    @Autowired private JdbcTemplate jdbc;
    @Autowired private JsonMapper mapper;
    @Autowired private StringRedisTemplate redis;
    @Autowired private IOnlineService onlineService;
    @MockitoSpyBean private SessionCredentials credentials;
    @MockitoSpyBean private UserMapper userMapper;
    private final HttpClient http = HttpClient.newBuilder().version(HttpClient.Version.HTTP_1_1).build();
    private final List<Socket> sockets = new ArrayList<>();

    /**
     * 为站点资料、浏览统计和在线访问准备独立的内存表。
     *
     * @param jdbc 当前用例的内存库访问对象
     */
    @BeforeAll
    static void createTables(@Autowired JdbcTemplate jdbc) {
        jdbc.execute("""
                CREATE TABLE blog_site_config(config_key VARCHAR PRIMARY KEY, config_value VARCHAR, is_public INT);
                CREATE TABLE site_owner_profile(profile_id BIGINT, nickname VARCHAR, tagline VARCHAR,
                    description VARCHAR, avatar VARCHAR, website VARCHAR, public_email VARCHAR, github_url VARCHAR,
                    location VARCHAR, email VARCHAR);
                CREATE TABLE home_social_link(social_id BIGINT, name VARCHAR, icon VARCHAR, url VARCHAR,
                    sort_order INT, status INT);
                CREATE TABLE cv_experience(experience_id BIGINT, experience_type INT, title VARCHAR,
                    subtitle VARCHAR, logo_url VARCHAR, content VARCHAR, start_date DATE, end_date DATE,
                    sort_order INT, status INT);
                CREATE TABLE cv_skill(skill_id BIGINT, name VARCHAR, description VARCHAR, icon VARCHAR,
                    sort_order INT, status INT);
                INSERT INTO cv_experience VALUES (1,0,'学校',NULL,NULL,'**本科**','2020-09-01',NULL,0,1);
                INSERT INTO cv_skill VALUES (1,'Java',NULL,NULL,0,1);
                CREATE TABLE blog_visitor(visitor_id BIGINT AUTO_INCREMENT PRIMARY KEY, fingerprint VARCHAR UNIQUE,
                    ip_address VARCHAR, user_agent VARCHAR(1024), country VARCHAR, province VARCHAR, city VARCHAR,
                    first_visit_time TIMESTAMP(3), last_visit_time TIMESTAMP(3), is_blocked INT DEFAULT 0,
                    blocked_ip_address VARCHAR, blocked_until TIMESTAMP(3));
                CREATE TABLE blog_page_view(view_id BIGINT AUTO_INCREMENT PRIMARY KEY, visitor_id BIGINT NOT NULL,
                    user_id BIGINT, article_id BIGINT, site_code VARCHAR, page_path VARCHAR, page_title VARCHAR,
                    referer VARCHAR, ip_address VARCHAR, user_agent VARCHAR(1024), view_time TIMESTAMP(3),
                    CHECK (page_title <> 'rollback'));
                CREATE TABLE blog_article(article_id BIGINT, slug VARCHAR, status INT, visibility INT,
                    deleted_at TIMESTAMP, publish_time TIMESTAMP, view_count INT);
                INSERT INTO blog_article VALUES (7,'Hello',1,1,NULL,'2020-01-01',90),
                    (8,'hidden',1,2,NULL,'2020-01-01',0),(9,'future',1,1,NULL,'2099-01-01',0);
                CREATE TABLE sys_user(user_id BIGINT, status INT);
                CREATE TABLE sys_role(role_id BIGINT, role_code VARCHAR, data_scope VARCHAR, status INT);
                CREATE TABLE sys_user_role(user_id BIGINT, role_id BIGINT);
                CREATE TABLE sys_permission(permission_id BIGINT, permission_code VARCHAR, status INT);
                CREATE TABLE sys_role_permission(role_id BIGINT, permission_id BIGINT);
                INSERT INTO sys_user VALUES (9021,1);
                """);
    }

    /**
     * 恢复每个用例需要的站点、账号和访问数据。
     */
    @BeforeEach
    void reset() {
        jdbc.execute("""
                DELETE FROM blog_site_config; DELETE FROM site_owner_profile; DELETE FROM home_social_link;
                DELETE FROM blog_page_view; DELETE FROM blog_visitor;
                """);
    }

    /**
     * 测试结束后关闭本次打开的客户端连接。
     */
    @AfterEach
    void closeClients() {
        for (Socket socket : sockets) {
            socket.close();
        }
        http.close();
    }

    /**
     * 站点资料只返回可公开的字段，展示项按配置顺序排列。
     */
    @Test
    void readsOnlyPublicFieldsInDisplayOrder() throws Exception {
        jdbc.execute("""
                INSERT INTO blog_site_config VALUES ('site','{"title":"Leaves","secret":"private"}',1),
                    ('comment','{"reviewRequired":true}',1);
                INSERT INTO site_owner_profile(profile_id,nickname,tagline,public_email,email)
                    VALUES (1,'站长','hello','public@test.com','login@test.com');
                INSERT INTO home_social_link VALUES (5,'C',NULL,'https://c.test',3,1),
                    (3,'B','github','https://b.test',1,1),(2,'A',NULL,'mailto:a@test.com',1,1),
                    (1,'hidden',NULL,'https://hidden.test',0,0);
                """);
        JsonNode data = json(send(SITE, HOME, null), 200).path("data");
        assertThat(data.at("/site/title").asString()).isEqualTo("Leaves");
        assertThat(data.at("/profile/publicEmail").asString()).isEqualTo("public@test.com");
        assertThat(data.toString()).doesNotContain("secret", "reviewRequired", "hidden", "login@", "profileId",
                "status", "Time");
        assertThat(data.path("socials").size()).isEqualTo(3);
        assertThat(data.at("/socials/0/socialId").toString()).isEqualTo("\"2\"");
        assertThat(data.at("/socials/1/name").asString()).isEqualTo("B");
        JsonNode cv = json(send(SITE, CV, null), 200).path("data");
        assertThat(cv.path("site").isNull()).isTrue();
        assertThat(cv.path("profile")).isEqualTo(data.path("profile"));
        assertThat(cv.path("socials")).isEqualTo(data.path("socials"));
        assertThat(json(send(SITE, null, null, "Referer", BLOG + "/posts/"), 200)
                .at("/data/site/title").asString()).isEqualTo("Leaves");

        jdbc.execute("UPDATE blog_site_config SET is_public=0; DELETE FROM site_owner_profile; DELETE FROM home_social_link");
        data = json(send(SITE, HOME, null), 200).path("data");
        assertThat(data.path("site").isNull()).isTrue();
        assertThat(data.path("profile").isNull()).isTrue();
        assertThat(data.path("socials").toString()).isEqualTo("[]");
    }

    /**
     * 简历列表仅对简历站来源或允许的同站引用开放。
     */
    @Test
    void restrictsResumeListsToCvOriginOrSameSiteReferer() throws Exception {
        for (String path : List.of("/cv/experiences", "/cv/skills")) {
            HttpResponse<String> response = send(path, CV, null);
            assertThat(json(response, 200).at("/data/records").size()).isOne();
            assertThat(response.headers().firstValue("Access-Control-Allow-Origin")).contains(CV);
            assertThat(response.headers().firstValue("Cache-Control")).contains("no-store");
            json(send(path, null, null, "Referer", CV + "/resume"), 200);
            json(send(path, null, null), 403);
            json(send(path, null, null, "Referer", BLOG + "/posts/"), 403);
            json(send(path, HOME, null, "Referer", CV + "/"), 403);
            json(send(path, BLOG, null), 403);
            json(send(path, "https://cv.test.example", null), 403);
        }
    }

    /**
     * 即使浏览器带有有效博客会话，简历访问仍按匿名处理。
     */
    @Test
    void keepsCvAnonymousWithValidBlogSession() throws Exception {
        String token = login("blog");
        String visit = VISIT.replace("home", "cv").replace("主页", "简历");
        json(send(VIEWS, BLOG, visit), 403);
        json(send(VIEWS, CV, visit.replace("null", "\"7\"")), 400);
        json(send(TICKETS, CV, ticketBody("blog", BROWSER)), 403);
        json(send(TICKETS, HOME, ticketBody("cv", BROWSER)), 403);
        assertThat(json(send(VIEWS, CV, visit, "Cookie", COOKIE + token, "Authorization", token), 200)
                .at("/data/recorded").asBoolean()).isTrue();

        Socket cv = joined(CV, BROWSER, token);
        cv.count(0, 1);
        cv.send("{\"type\":\"ping\"}");
        assertThat(cv.next().path("type").asString()).isEqualTo("pong");
        assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM blog_page_view", Integer.class)).isOne();
        assertThat(jdbc.queryForObject("""
                SELECT COUNT(*) FROM blog_page_view WHERE site_code='cv' AND page_path='/'
                    AND user_id IS NULL AND article_id IS NULL
                """, Integer.class)).isOne();
        cv.close();
        org.awaitility.Awaitility.await().until(() -> onlineService.counts().getGuests() == 0);
    }

    /**
     * 匿名访问可以记录浏览量，写入失败时回滚相关统计。
     */
    @Test
    void recordsAnonymousViewsAndRollsBackFailedWrites() throws Exception {
        for (int i = 0; i < 2; i++) {
            JsonNode result = json(send(VIEWS, HOME, VISIT, "Cookie", COOKIE + "invalid",
                    "Authorization", "untrusted", "X-Forwarded-For", "203.0.113.7", "User-Agent", "HomeTest"), 200);
            assertThat(result.at("/data/recorded").asBoolean()).isTrue();
        }
        assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM blog_visitor", Integer.class)).isOne();
        assertThat(jdbc.queryForObject("""
                SELECT COUNT(*) FROM blog_page_view p JOIN blog_visitor v ON v.visitor_id=p.visitor_id
                WHERE p.site_code='home' AND p.page_path='/' AND p.referer='https://news.test/page'
                  AND p.ip_address='127.0.0.1' AND p.user_agent='HomeTest' AND p.user_id IS NULL
                  AND p.article_id IS NULL AND p.view_time BETWEEN v.first_visit_time AND v.last_visit_time
                """, Integer.class)).isEqualTo(2);
        assertThat(send(VIEWS, HOME, VISIT.replace("主页","rollback").replace("visitor","another")).statusCode())
                .isGreaterThanOrEqualTo(400);
        assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM blog_visitor", Integer.class)).isOne();
    }
    /**
     * 相同指纹的并发访问只产生一个访客，两条明细都要关联该访客。
     */
    @Test
    void mergesConcurrentVisits() throws Exception {
        try (ExecutorService executor = Executors.newFixedThreadPool(2)) {
            Future<HttpResponse<String>> first = executor.submit(() -> send(VIEWS, HOME, VISIT));
            Future<HttpResponse<String>> second = executor.submit(() -> send(VIEWS, HOME, VISIT));
            json(first.get(5, TimeUnit.SECONDS), 200);
            json(second.get(5, TimeUnit.SECONDS), 200);
        }
        assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM blog_visitor", Integer.class)).isOne();
        assertThat(jdbc.queryForObject("""
                SELECT COUNT(*) FROM blog_page_view p JOIN blog_visitor v ON p.visitor_id=v.visitor_id
                WHERE v.fingerprint='visitor-12345678'
                """, Integer.class)).isEqualTo(2);
    }

    /**
     * 登录请求先读账号，另一连接才提交同一访客。合并没有改动时也要读回已有 ID。
     */
    @Test
    void readsVisitorCommittedAfterAccountQuery() throws Exception {
        String token = login("blog");
        String body = VISIT.replace("home", "blog").replace("/?token", "/posts/?token");
        try (ExecutorService executor = Executors.newSingleThreadExecutor()) {
            doAnswer(call -> {
                Long account = (Long) call.callRealMethod();
                // 1. 显式核对事务隔离级别，避免 H2 的默认读已提交掩盖 MySQL 的旧快照问题。
                assertThat(TransactionSynchronizationManager.getCurrentTransactionIsolationLevel())
                        .isEqualTo(Connection.TRANSACTION_READ_COMMITTED);
                assertThat(jdbc.queryForObject("SELECT status FROM sys_user WHERE user_id=?", Integer.class, account))
                        .isOne();

                // 2. 用较晚的时间模拟已经先入库的请求。
                Future<Integer> insert = executor.submit(() -> jdbc.update("""
                        INSERT INTO blog_visitor(visitor_id,fingerprint,ip_address,user_agent,country,province,city,
                                                 first_visit_time,last_visit_time)
                        VALUES(701,'visitor-12345678','127.0.0.1','SameBrowser','','','','2020-01-01','2099-01-01')
                        """));
                assertThat(insert.get(5, TimeUnit.SECONDS)).isOne();
                return account;
            }).when(credentials).trackingUserId(eq("blog"), any());

            json(send(VIEWS, BLOG, body, "Cookie", COOKIE + token, "X-Expected-User-Id", "9021",
                    "User-Agent", "SameBrowser"), 200);
            assertThat(jdbc.queryForObject("""
                    SELECT COUNT(*) FROM blog_page_view WHERE visitor_id=701 AND user_id=9021
                    """, Integer.class)).isOne();
        }
    }

    /**
     * 延迟到达的访问记录不能覆盖已有封禁或较新的访问时间。
     */
    @Test
    void lateVisitKeepsOriginalBanAndLatestVisitTime() throws Exception {
        // 模拟较晚的访问已先入库，当前请求从新地址到达。
        jdbc.execute("""
                INSERT INTO blog_visitor(fingerprint, ip_address, first_visit_time, last_visit_time,
                                         is_blocked, blocked_ip_address)
                VALUES ('visitor-12345678', '192.0.2.1', '2020-01-01', '2099-01-01', 1, '192.0.2.1')
                """);
        json(send(VIEWS, HOME, VISIT), 200);
        assertThat(jdbc.queryForObject("""
                SELECT COUNT(*) FROM blog_visitor v JOIN blog_page_view p ON p.visitor_id = v.visitor_id
                WHERE v.fingerprint = 'visitor-12345678' AND v.ip_address = '127.0.0.1'
                  AND v.first_visit_time = '2020-01-01' AND v.last_visit_time = '2099-01-01'
                  AND v.is_blocked = 1 AND v.blocked_ip_address = '192.0.2.1'
                """, Integer.class)).isOne();
    }

    /**
     * 浏览采集需核对来源、路径、字段和文章公开状态。
     */
    @Test
    void validatesSourcePathFieldsAndArticleVisibility() throws Exception {
        for (String bad : List.of("short", "bad_fingerprint_000", "a".repeat(151))) {
            json(send(VIEWS, HOME, VISIT.replace("visitor-12345678", bad)), 400);
        }
        for (String bad : List.of("relative", "//evil.test", "/a/../b", "/%2e%2e/", "/a//b", "/" + "x".repeat(2048))) {
            json(send(VIEWS, HOME, VISIT.replace("/?token=secret#x", bad)), 400);
        }
        json(send(VIEWS, HOME, VISIT.replace("null", "\"7\"")), 400);
        json(send(VIEWS, HOME, VISIT.replace("主页", "x".repeat(201))), 400);
        json(send(VIEWS, HOME, VISIT.replace("news.test", "user:pw@news.test")), 400);
        json(send(VIEWS, HOME, VISIT.replace("articleId", "userId")), 400);
        json(send(VIEWS, CV, VISIT), 403);
        json(send(VIEWS, null, VISIT), 403);
        String blog = VISIT.replace("home","blog").replace("/?token", "/posts/articles/Hello?token");
        json(send(VIEWS, BLOG, blog.replace("/posts/", "/posts2/")), 403);
        json(send(VIEWS, BLOG, blog.replace("null", "\"07\"")), 400);
        json(send(VIEWS, BLOG, blog.replace("null", "7")), 400);
        json(send(VIEWS, BLOG, blog.replace("null", "\"8\"")), 400);
        json(send(VIEWS, BLOG, blog.replace("Hello","hidden")), 404);
        json(send(VIEWS, BLOG, blog.replace("Hello","future")), 404);
        json(send(VIEWS, BLOG, blog.replace("Hello","hello")), 404);
        assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM blog_visitor", Integer.class)).isZero();
        String token = login("blog");
        json(send(VIEWS, BLOG, blog, "Cookie", COOKIE + token), 200);
        assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM blog_page_view WHERE user_id IS NULL", Integer.class))
                .isEqualTo(1);
        assertThat(json(send(VIEWS, BLOG, blog, "Cookie", COOKIE + token, "X-Expected-User-Id", "9020"), 409)
                .path("code").asString()).isEqualTo("SESSION_ACCOUNT_CHANGED");
        json(send(VIEWS, BLOG, blog, "Cookie", COOKIE + token, "X-Expected-User-Id", "9021"), 200);
        assertThat(jdbc.queryForObject("SELECT article_id FROM blog_page_view WHERE user_id=9021", Long.class))
                .isEqualTo(7L);
        assertThat(jdbc.queryForObject("SELECT view_count FROM blog_article WHERE article_id=7", Integer.class))
                .isEqualTo(90);
    }

    /**
     * 会话校验通过后，另一连接先提交删号，浏览记录应保留并按匿名处理。
     */
    @Test
    void detachesInFlightVisit() throws Exception {
        String token = login("blog");
        String body = VISIT.replace("home", "blog").replace("/?token", "/posts/?token");
        try (ExecutorService executor = Executors.newSingleThreadExecutor()) {
            doAnswer(call -> {
                Long account = (Long) call.callRealMethod();
                Future<Integer> deletion = executor.submit(() -> jdbc.update("DELETE FROM sys_user WHERE user_id=?", account));
                assertThat(deletion.get(5, TimeUnit.SECONDS)).isOne();
                return account;
            }).when(credentials).trackingUserId(eq("blog"), any());
            json(send(VIEWS, BLOG, body, "Cookie", COOKIE + token, "X-Expected-User-Id", "9021"), 200);
            assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM blog_page_view WHERE user_id IS NULL AND visitor_id IS NOT NULL",
                    Integer.class)).isOne();
        } finally {
            jdbc.execute("DELETE FROM sys_user WHERE user_id=9021; INSERT INTO sys_user VALUES(9021,1)");
        }
    }

    /**
     * 后台操作检查权限，公开采集检查站点来源和跨域预检。
     */
    @Test
    void checksAdminPermissionsAndPublicOrigins() throws Exception {
        json(send("/admin/categories", null, null), 401);
        json(send("/admin/tags", null, null), 401);
        json(send("/admin/tags", null, null, "Authorization", login("blog")), 401);
        json(send("/api/site", HOME, null), 404);
        json(send(SITE, null, null), 403);
        json(send(SITE, "https://admin.test", null), 403);
        HttpRequest preflight = HttpRequest.newBuilder(URI.create("http://127.0.0.1:" + port + "/api" + VIEWS))
                .header("Origin", HOME).header("Access-Control-Request-Method", "POST")
                .header("Access-Control-Request-Headers", "content-type")
                .method("OPTIONS", HttpRequest.BodyPublishers.noBody()).build();
        HttpResponse<String> response = http.send(preflight, HttpResponse.BodyHandlers.ofString());
        assertThat(response.statusCode()).isEqualTo(200);
        assertThat(response.headers().firstValue("Access-Control-Allow-Origin")).contains(HOME);
        json(send(TICKETS, BLOG, ticketBody("blog", BROWSER), "Cookie", COOKIE + login("other"),
                "X-Expected-User-Id", "9021"), 401);
        json(send(TICKETS, HOME, ticketBody("home", "INVALID")), 400);
        json(send(TICKETS, HOME, ticketBody("blog", BROWSER)), 403);
    }

    /**
     * 仅未知路径计入封禁次数，封禁期间重复访问不延长到期时间。
     */
    @Test
    void blocksOnlyUnknownRoutesAndDoesNotExtendTheBan() throws Exception {
        String missing = "drifting-leaves:security:missing:127.0.0.1";
        String blocked = "drifting-leaves:security:blocked:127.0.0.1";
        redis.delete(missing);
        try {
            String blog = VISIT.replace("home","blog").replace("/?token", "/posts/articles/hidden?token");
            json(send(VIEWS, BLOG, blog), 404);
            assertThat(redis.hasKey(missing)).isFalse();
            for (int i = 0; i < 21; i++) {
                json(send("/missing-" + i, null, null), 404);
            }
            long ttl = redis.getExpire(blocked, TimeUnit.MILLISECONDS);
            assertThat(ttl).isBetween(86_390_000L, 86_400_000L);
            json(send(SITE, HOME, null), 403);
            rejected(HOME, "", 403);
            assertThat(redis.getExpire(blocked, TimeUnit.MILLISECONDS)).isLessThanOrEqualTo(ttl);
        } finally {
            redis.delete(List.of(missing, blocked));
        }
    }

    /**
     * 为指定设备建立测试会话。
     *
     * @param device 会话所属终端
     * @return 指定设备的会话令牌
     */
    private String login(String device) {
        return SaTokenContextMockUtil.setMockContext(() ->
                StpUtil.createLoginSession(9021L, new SaLoginParameter().setDeviceType(device)));
    }

    /**
     * 使用指定来源和附加请求头发送本地 HTTP 请求。
     *
     * @param path 接口路径
     * @param origin 请求来源站点
     * @param body 请求体，无请求体时为空
     * @param headers 附加的请求头名称和值
     * @return 测试接口的原始响应
     */
    private HttpResponse<String> send(String path, String origin, String body, String... headers) throws Exception {
        HttpRequest.Builder builder = HttpRequest.newBuilder(URI.create("http://127.0.0.1:" + port + "/api" + path))
                .timeout(Duration.ofSeconds(10));
        if (origin != null) {
            builder.header("Origin", origin);
        }
        if (headers.length > 0) {
            builder.headers(headers);
        }
        if (body != null) {
            builder.header("Content-Type", "application/json")
                    .POST(HttpRequest.BodyPublishers.ofString(body));
        }
        return http.send(builder.build(), HttpResponse.BodyHandlers.ofString());
    }

    /**
     * 核对接口状态和统一响应结构。
     *
     * @param response 待校验的 HTTP 响应
     * @param status 预期 HTTP 状态
     * @return 完整的 JSON 响应体
     */
    private JsonNode json(HttpResponse<String> response, int status) {
        assertThat(response.statusCode()).as(response.body()).isEqualTo(status);
        JsonNode body = mapper.readTree(response.body());
        assertThat(body.path("code").asString()).isNotBlank();
        if (status == 200) {
            assertThat(body.path("code").asString()).isEqualTo("OK");
        } else {
            assertThat(body.path("data").isNull()).isTrue();
        }
        return body;
    }

    /**
     * 封禁同时阻止 HTTP 请求和在线握手，到期后可以重新访问。
     */
    @Test
    void blocksHttpAndHandshakeUntilExpiry() throws Exception {
        jdbc.execute("""
                INSERT INTO blog_visitor(fingerprint,is_blocked,blocked_ip_address)
                    VALUES ('blocked-12345678',1,'127.0.0.1')
                """);
        json(send(SITE, HOME, null), 403);
        json(send("/cv/experiences", CV, null), 403);
        json(send("/cv/skills", CV, null), 403);
        json(send(VIEWS, HOME, VISIT), 403);
        json(send(TICKETS, HOME, ticketBody("home", BROWSER)), 403);
        rejected(HOME, "", 403);
        json(send("/admin/tags", null, null), 401);
        json(send("/health", null, null), 200);
        jdbc.execute("UPDATE blog_visitor SET blocked_until='2020-01-01'");
        json(send(SITE, HOME, null), 200);
        rejected("https://admin.test", "", 403);
        rejected(null, "", 403);
        rejected(HOME, "?ticket=secret", 400);
    }

    /**
     * 同一浏览器申请票据超限时，页面浏览采集仍可使用。
     */
    @Test
    void limitsOneBrowserWithoutConsumingViews() throws Exception {
        String id = java.util.UUID.randomUUID().toString().replace("-", "");
        HttpResponse<String> response = null;
        for (int i = 0; i < 35; i++) {
            response = send(TICKETS, HOME, ticketBody("home", id));
            if (response.statusCode() == 429) {
                break;
            }
            json(response, 200);
        }
        json(response, 429);
        assertThat(response.headers().firstValueAsLong("Retry-After").orElseThrow()).isPositive();
        assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM blog_page_view", Integer.class)).isZero();
    }

    /**
     * 重复使用、已过期或跨站使用的票据不能入场。
     */
    @Test
    void rejectsReplayedExpiredAndCrossOriginTickets() throws Exception {
        String ticket = ticket(HOME, BROWSER, null);
        Socket wrong = open(CV, null);
        wrong.join(ticket);
        wrong.expectClosed();
        Socket first = open(HOME, null);
        first.join(ticket);
        first.count(0, 1);
        Socket replay = open(HOME, null);
        replay.join(ticket);
        replay.expectClosed();

        String expiring = ticket(HOME, BROWSER, null);
        String key = "drifting-leaves:online:ticket:" + expiring;
        assertThat(redis.getExpire(key)).isBetween(27L, 30L);
        redis.expire(key, Duration.ofMillis(1));
        org.awaitility.Awaitility.await().until(() -> !redis.hasKey(key));
        Socket expired = open(HOME, null);
        expired.join(expiring);
        expired.expectClosed();
        first.send("{\"type\":\"ping\"}");
        assertThat(first.next().path("type").asString()).isEqualTo("pong");
        assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM blog_page_view", Integer.class)).isZero();
    }

    /**
     * 同一账号多端在线只计一次，退出后仍连接的匿名页面恢复访客计数。
     */
    @Test
    void deduplicatesAccountsAndRestoresGuestsAfterLogout() throws Exception {
        Socket home = joined(HOME, BROWSER, null);
        home.count(0, 1);
        Socket cv = joined(CV, BROWSER, null);
        cv.count(0, 1);

        String token = login("blog");
        Socket signed = joined(BLOG, BROWSER, token);
        signed.count(1, 0);
        home.count(1, 0);
        Socket second = joined(BLOG, "22222222222222222222222222222222", token);
        second.count(1, 0);
        second.close();
        signed.close();
        home.count(0, 1);

        Socket fallback = joined(HOME, null, null);
        fallback.count(0, 2);
        home.count(0, 2);
        Socket other = joined(CV, null, null);
        other.count(0, 3);
        home.count(0, 3);
        other.close();
        home.count(0, 2);
        fallback.close();
        home.count(0, 1);
        cv.close();
        home.close();
        org.awaitility.Awaitility.await().until(() -> onlineService.counts().getGuests() == 0);
    }

    /**
     * 入场前不接受心跳，超时未入场的连接应关闭。
     */
    @Test
    void requiresJoinBeforeHeartbeatAndClosesIdleHandshake() throws Exception {
        Socket early = open(HOME, null);
        early.send("{\"type\":\"ping\"}");
        early.expectClosed();
        Socket idle = open(HOME, null);
        idle.expectClosed();
    }

    /**
     * 匿名票据即使带上浏览器的登录凭据也不能变成登录身份。
     */
    @Test
    void keepsAnonymousBlogTicketAnonymousWithBrowserCookie() throws Exception {
        String token = login("blog");
        String ticket = ticket(BLOG, BROWSER, null);
        Socket socket = open(BLOG, token);
        socket.join(ticket);
        socket.count(0, 1);
        socket.send("{\"type\":\"ping\"}");
        socket.close();
    }

    /** 签发票据、入场和心跳只核对启用状态，已停用账号在下次心跳断开。 */
    @Test
    void checksAccountWithoutLoadingGrants() throws Exception {
        String token = login("blog");
        clearInvocations(userMapper);
        Socket socket = open(BLOG, token);
        socket.join(ticket(BLOG, BROWSER, token));
        socket.count(1, 0);
        socket.send("{\"type\":\"ping\"}");
        assertThat(socket.next().path("type").asString()).isEqualTo("pong");
        jdbc.update("UPDATE sys_user SET status=0 WHERE user_id=9021");
        try {
            socket.send("{\"type\":\"ping\"}");
            socket.expectClosed();
            verify(userMapper, never()).listGrants(9021L);
        } finally {
            jdbc.update("UPDATE sys_user SET status=1 WHERE user_id=9021");
        }
    }

    /**
     * 登录票据只能由原会话使用，退出后不能再凭该票据入场。
     */
    @Test
    void bindsTicketToOriginalBlogSessionAndChecksLogout() throws Exception {
        String token = login("blog");
        String ticket = ticket(BLOG, BROWSER, token);
        Socket switched = open(BLOG, login("blog"));
        switched.join(ticket);
        switched.expectClosed();
        Socket original = open(BLOG, token);
        original.join(ticket);
        original.count(1, 0);
        SaTokenContextMockUtil.setMockContext(() -> StpUtil.logoutByTokenValue(token));
        original.send("{\"type\":\"ping\"}");
        original.expectClosed();
        assertThat(onlineService.counts().getUsers()).isZero();
    }

    /**
     * 根据站点和浏览器标识构造在线票据申请参数。
     *
     * @param site 站点编码
     * @param browser 匿名浏览器标识
     * @return 申请票据的请求体
     */
    private String ticketBody(String site, String browser) {
        String path = site.equals("blog") ? "/posts/" : "/";
        return "{\"siteCode\":\"" + site + "\",\"fingerprint\":\"visitor-12345678\",\"pagePath\":\"" + path
                + "\"" + (browser == null ? "" : ",\"browserId\":\"" + browser + "\"") + "}";
    }

    /**
     * 申请当前站点的一次性入场票据。
     *
     * @param origin 请求来源站点
     * @param browser 匿名浏览器标识
     * @param token 博客登录凭据，匿名访问时为空
     * @return 一次性入场票据
     */
    private String ticket(String origin, String browser, String token) throws Exception {
        String site = origin.equals(HOME) ? "home" : origin.equals(CV) ? "cv" : "blog";
        String[] headers = token == null ? new String[0]
                : new String[]{"Cookie", COOKIE + token, "X-Expected-User-Id", "9021"};
        JsonNode data = json(send(TICKETS, origin, ticketBody(site, browser), headers), 200).path("data");
        assertThat(data.path("expiresIn").asInt()).isEqualTo(30);
        return data.path("ticket").asString();
    }

    /**
     * 使用票据入场并保留连接，供后续核对人数。
     *
     * @param origin 请求来源站点
     * @param browser 匿名浏览器标识
     * @param token 博客登录凭据，匿名访问时为空
     * @return 本次建立的在线连接
     */
    private Socket joined(String origin, String browser, String token) throws Exception {
        String ticket = ticket(origin, browser, token);
        Socket socket = open(origin, token);
        socket.join(ticket);
        return socket;
    }

    /**
     * 建立在线连接，暂不发送入场消息。
     *
     * @param origin 请求来源站点
     * @param token 博客登录凭据，匿名访问时为空
     * @return 本次建立的在线连接
     */
    private Socket open(String origin, String token) {
        Socket socket = new Socket(origin, token, "");
        sockets.add(socket);
        return socket;
    }

    /**
     * 验证不符合要求的握手被拒绝，并核对响应状态。
     *
     * @param origin 请求来源站点
     * @param query 握手地址附加的查询串
     * @param status 预期 HTTP 状态
     */
    private void rejected(String origin, String query, int status) {
        CompletionException ex = assertThrows(CompletionException.class, () -> new Socket(origin, null, query));
        assertThat(((WebSocketHandshakeException) ex.getCause()).getResponse().statusCode()).isEqualTo(status);
    }

    /**
     * 客户端按收到的顺序检查快照和心跳，避免固定休眠。
     */
    private class Socket implements WebSocket.Listener {
        private final BlockingQueue<String> messages = new LinkedBlockingQueue<>();
        private final WebSocket socket;

        /**
         * 按指定来源和会话发起在线握手。
         *
         * @param origin 请求来源站点
         * @param token 博客登录凭据，匿名访问时为空
         * @param query 握手地址附加的查询串
         */
        Socket(String origin, String token, String query) {
            WebSocket.Builder builder = http.newWebSocketBuilder().connectTimeout(Duration.ofSeconds(5));
            if (origin != null) {
                builder.header("Origin", origin);
            }
            if (token != null) {
                builder.header("Cookie", COOKIE + token);
            }
            socket = builder.buildAsync(URI.create("ws://127.0.0.1:" + port + "/api/ws/online" + query), this).join();
        }

        /**
         * 将收到的文本放入队列，再请求下一帧。
         *
         * @param ws 当前在线连接
         * @param data 本次收到的文本
         * @param last 是否为消息的最后一段
         * @return 处理已同步完成，返回 null
         */
        @Override
        public CompletionStage<?> onText(WebSocket ws, CharSequence data, boolean last) {
            messages.add(data.toString());
            ws.request(1);
            return null;
        }

        /**
         * 记录服务端关闭状态，供连接断言使用。
         *
         * @param ws 当前在线连接
         * @param code 连接关闭状态码
         * @param reason 连接关闭原因
         * @return 处理已同步完成，返回 null
         */
        @Override
        public CompletionStage<?> onClose(WebSocket ws, int code, String reason) {
            messages.add("closed:" + code);
            return null;
        }

        /**
         * 通过当前在线连接发送一条完整的文本消息。
         *
         * @param text 待发送的文本消息
         */
        void send(String text) {
            socket.sendText(text, true).join();
        }

        /**
         * 发送带有一次性票据的入场消息。
         *
         * @param ticket 在线入场票据
         */
        void join(String ticket) {
            send("{\"type\":\"join\",\"ticket\":\"" + ticket + "\"}");
        }

        /**
         * 等待下一条消息并确认收到 JSON 对象。
         *
         * @return 解析后的消息内容
         */
        JsonNode next() throws InterruptedException {
            String frame = messages.poll(4, TimeUnit.SECONDS);
            assertThat(frame).isNotNull().startsWith("{");
            return mapper.readTree(frame);
        }

        /**
         * 核对登录人数、访客人数、总数和服务器时间格式。
         *
         * @param users 预期登录人数
         * @param guests 预期匿名访客数
         */
        void count(int users, int guests) throws InterruptedException {
            JsonNode frame = next();
            assertThat(frame.path("type").asString()).isEqualTo("online.count");
            JsonNode data = frame.path("data");
            assertThat(data.path("userCount").asString()).isEqualTo(String.valueOf(users));
            assertThat(data.path("guestCount").asString()).isEqualTo(String.valueOf(guests));
            assertThat(data.path("onlineCount").toString()).isEqualTo("\"" + (users + guests) + "\"");
            assertThat(data.path("serverTime").asString()).matches("[0-9]{4}-[0-9]{2}-[0-9]{2} [0-9]{2}:[0-9]{2}");
        }

        /**
         * 验证服务端按策略关闭连接，关闭码应为1008。
         */
        void expectClosed() throws InterruptedException {
            assertThat(messages.poll(8, TimeUnit.SECONDS)).isEqualTo("closed:1008");
        }

        /**
         * 主动关闭仍在线的测试连接。
         */
        void close() {
            if (!socket.isInputClosed() && !socket.isOutputClosed()) {
                socket.sendClose(1000, "done").join();
            }
        }
    }
}
