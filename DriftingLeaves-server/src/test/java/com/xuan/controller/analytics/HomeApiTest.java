package com.xuan.controller.analytics;

import cn.dev33.satoken.context.mock.SaTokenContextMockUtil;
import cn.dev33.satoken.stp.StpUtil;
import cn.dev33.satoken.stp.parameter.SaLoginParameter;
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
import org.springframework.transaction.support.TransactionTemplate;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.net.http.WebSocket;
import java.net.http.WebSocketHandshakeException;
import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.BlockingQueue;
import java.util.concurrent.CompletionException;
import java.util.concurrent.CompletionStage;
import java.util.concurrent.Executors;
import java.util.concurrent.LinkedBlockingQueue;
import java.util.concurrent.TimeUnit;

import static org.assertj.core.api.Assertions.assertThat;
import static org.awaitility.Awaitility.await;
import static org.junit.jupiter.api.Assertions.assertThrows;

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
    private final HttpClient http = HttpClient.newBuilder().version(HttpClient.Version.HTTP_1_1).build();
    private final List<Socket> sockets = new ArrayList<>();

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

    @BeforeEach
    void reset() {
        jdbc.execute("""
                DELETE FROM blog_site_config; DELETE FROM site_owner_profile; DELETE FROM home_social_link;
                DELETE FROM blog_page_view; DELETE FROM blog_visitor;
                """);
    }

    @AfterEach
    void closeClients() {
        for (Socket socket : sockets) {
            socket.close();
        }
        http.close();
    }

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

    @Test
    void restrictsResumeListsToCvOriginOrSameSiteReferer() throws Exception {
        for (String path : List.of("/cv/experiences", "/cv/skills")) {
            var response = send(path, CV, null);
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
        org.awaitility.Awaitility.await().until(() -> onlineService.counts().guests() == 0);
    }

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

    /** 浏览请求通过会话校验后若遇到账号删除，等待提交并按匿名历史落库。 */
    @Test
    void detachesInFlightVisit(@Autowired TransactionTemplate transaction) throws Exception {
        String token = login("blog");
        String body = VISIT.replace("home", "blog").replace("/?token", "/posts/?token");
        try (var executor = Executors.newSingleThreadExecutor()) {
            var pending = transaction.execute(status -> {
                jdbc.update("DELETE FROM sys_user WHERE user_id=9021");
                var future = executor.submit(() -> send(VIEWS, BLOG, body, "Cookie", COOKIE + token,
                        "X-Expected-User-Id", "9021"));
                // 等待采集事务确实阻塞在账号锁上，避免仅靠延时推测请求已经通过会话校验。
                await().pollInSameThread().atMost(1500, TimeUnit.MILLISECONDS).until(() -> jdbc.queryForObject(
                        "SELECT COUNT(*) FROM INFORMATION_SCHEMA.SESSIONS WHERE BLOCKER_ID IS NOT NULL", Integer.class) > 0);
                return future;
            });
            json(pending.get(5, TimeUnit.SECONDS), 200);
            assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM blog_page_view WHERE user_id IS NULL AND visitor_id IS NOT NULL",
                    Integer.class)).isOne();
        } finally {
            jdbc.execute("DELETE FROM sys_user WHERE user_id=9021; INSERT INTO sys_user VALUES(9021,1)");
        }
    }

    @Test
    void checksAdminPermissionsAndPublicOrigins() throws Exception {
        json(send("/admin/categories", null, null), 401);
        json(send("/admin/tags", null, null), 401);
        json(send("/admin/tags", null, null, "Authorization", login("blog")), 401);
        json(send("/api/site", HOME, null), 404);
        json(send(SITE, null, null), 403);
        json(send(SITE, "https://admin.test", null), 403);
        var preflight = HttpRequest.newBuilder(URI.create("http://127.0.0.1:" + port + "/api" + VIEWS))
                .header("Origin", HOME).header("Access-Control-Request-Method", "POST")
                .header("Access-Control-Request-Headers", "content-type")
                .method("OPTIONS", HttpRequest.BodyPublishers.noBody()).build();
        var response = http.send(preflight, HttpResponse.BodyHandlers.ofString());
        assertThat(response.statusCode()).isEqualTo(200);
        assertThat(response.headers().firstValue("Access-Control-Allow-Origin")).contains(HOME);
        json(send(TICKETS, BLOG, ticketBody("blog", BROWSER), "Cookie", COOKIE + login("other"),
                "X-Expected-User-Id", "9021"), 401);
        json(send(TICKETS, HOME, ticketBody("home", "INVALID")), 400);
        json(send(TICKETS, HOME, ticketBody("blog", BROWSER)), 403);
    }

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

    private String login(String device) {
        return SaTokenContextMockUtil.setMockContext(() ->
                StpUtil.createLoginSession(9021L, new SaLoginParameter().setDeviceType(device)));
    }

    private HttpResponse<String> send(String path, String origin, String body, String... headers) throws Exception {
        var builder = HttpRequest.newBuilder(URI.create("http://127.0.0.1:" + port + "/api" + path))
                .timeout(Duration.ofSeconds(10));
        if (origin != null) builder.header("Origin", origin);
        if (headers.length > 0) builder.headers(headers);
        if (body != null) builder.header("Content-Type", "application/json").POST(HttpRequest.BodyPublishers.ofString(body));
        return http.send(builder.build(), HttpResponse.BodyHandlers.ofString());
    }

    private JsonNode json(HttpResponse<String> response, int status) {
        assertThat(response.statusCode()).as(response.body()).isEqualTo(status);
        JsonNode body = mapper.readTree(response.body());
        assertThat(body.path("code").asString()).isNotBlank();
        if (status == 200) assertThat(body.path("code").asString()).isEqualTo("OK");
        else assertThat(body.path("data").isNull()).isTrue();
        return body;
    }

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

    @Test
    void limitsOneBrowserWithoutConsumingViews() throws Exception {
        String id = java.util.UUID.randomUUID().toString().replace("-", "");
        HttpResponse<String> response = null;
        for (int i = 0; i < 35; i++) {
            response = send(TICKETS, HOME, ticketBody("home", id));
            if (response.statusCode() == 429) break;
            json(response, 200);
        }
        json(response, 429);
        assertThat(response.headers().firstValueAsLong("Retry-After").orElseThrow()).isPositive();
        assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM blog_page_view", Integer.class)).isZero();
    }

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
        org.awaitility.Awaitility.await().until(() -> onlineService.counts().guests() == 0);
    }

    @Test
    void requiresJoinBeforeHeartbeatAndClosesIdleHandshake() throws Exception {
        Socket early = open(HOME, null);
        early.send("{\"type\":\"ping\"}");
        early.expectClosed();
        Socket idle = open(HOME, null);
        idle.expectClosed();
    }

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
        assertThat(onlineService.counts().users()).isZero();
    }

    private String ticketBody(String site, String browser) {
        String path = site.equals("blog") ? "/posts/" : "/";
        return "{\"siteCode\":\"" + site + "\",\"fingerprint\":\"visitor-12345678\",\"pagePath\":\"" + path
                + "\"" + (browser == null ? "" : ",\"browserId\":\"" + browser + "\"") + "}";
    }

    private String ticket(String origin, String browser, String token) throws Exception {
        String site = origin.equals(HOME) ? "home" : origin.equals(CV) ? "cv" : "blog";
        String[] headers = token == null ? new String[0]
                : new String[]{"Cookie", COOKIE + token, "X-Expected-User-Id", "9021"};
        JsonNode data = json(send(TICKETS, origin, ticketBody(site, browser), headers), 200).path("data");
        assertThat(data.path("expiresIn").asInt()).isEqualTo(30);
        return data.path("ticket").asString();
    }

    private Socket joined(String origin, String browser, String token) throws Exception {
        String ticket = ticket(origin, browser, token);
        Socket socket = open(origin, token);
        socket.join(ticket);
        return socket;
    }

    private Socket open(String origin, String token) {
        Socket socket = new Socket(origin, token, "");
        sockets.add(socket);
        return socket;
    }

    private void rejected(String origin, String query, int status) {
        var ex = assertThrows(CompletionException.class, () -> new Socket(origin, null, query));
        assertThat(((WebSocketHandshakeException) ex.getCause()).getResponse().statusCode()).isEqualTo(status);
    }

    /** 客户端按收到的顺序检查快照和心跳，避免固定休眠。 */
    private class Socket implements WebSocket.Listener {
        private final BlockingQueue<String> messages = new LinkedBlockingQueue<>();
        private final WebSocket socket;

        Socket(String origin, String token, String query) {
            var builder = http.newWebSocketBuilder().connectTimeout(Duration.ofSeconds(5));
            if (origin != null) builder.header("Origin", origin);
            if (token != null) builder.header("Cookie", COOKIE + token);
            socket = builder.buildAsync(URI.create("ws://127.0.0.1:" + port + "/api/ws/online" + query), this).join();
        }

        @Override
        public CompletionStage<?> onText(WebSocket ws, CharSequence data, boolean last) {
            messages.add(data.toString());
            ws.request(1);
            return null;
        }

        @Override
        public CompletionStage<?> onClose(WebSocket ws, int code, String reason) {
            messages.add("closed:" + code);
            return null;
        }

        void send(String text) {
            socket.sendText(text, true).join();
        }

        void join(String ticket) {
            send("{\"type\":\"join\",\"ticket\":\"" + ticket + "\"}");
        }

        JsonNode next() throws InterruptedException {
            String frame = messages.poll(4, TimeUnit.SECONDS);
            assertThat(frame).isNotNull().startsWith("{");
            return mapper.readTree(frame);
        }

        void count(int users, int guests) throws InterruptedException {
            JsonNode frame = next();
            assertThat(frame.path("type").asString()).isEqualTo("online.count");
            JsonNode data = frame.path("data");
            assertThat(data.path("userCount").asString()).isEqualTo(String.valueOf(users));
            assertThat(data.path("guestCount").asString()).isEqualTo(String.valueOf(guests));
            assertThat(data.path("onlineCount").toString()).isEqualTo("\"" + (users + guests) + "\"");
            assertThat(data.path("serverTime").asString()).matches("[0-9]{4}-[0-9]{2}-[0-9]{2} [0-9]{2}:[0-9]{2}");
        }

        void expectClosed() throws InterruptedException {
            assertThat(messages.poll(8, TimeUnit.SECONDS)).isEqualTo("closed:1008");
        }

        void close() {
            if (!socket.isInputClosed() && !socket.isOutputClosed()) {
                socket.sendClose(1000, "done").join();
            }
        }
    }
}
