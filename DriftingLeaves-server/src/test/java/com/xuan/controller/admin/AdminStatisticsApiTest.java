package com.xuan.controller.admin;

import org.h2.api.Trigger;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.TestPropertySource;
import tools.jackson.databind.JsonNode;

import java.net.URI;
import java.net.http.HttpRequest;
import java.net.http.WebSocket;
import java.net.http.WebSocketHandshakeException;
import java.sql.Connection;
import java.sql.SQLException;
import java.sql.Statement;
import java.time.LocalDate;
import java.time.ZoneOffset;
import java.util.List;
import java.util.concurrent.CompletionException;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;

import static org.assertj.core.api.Assertions.assertThat;
import static org.awaitility.Awaitility.await;
import static org.junit.jupiter.api.Assertions.assertThrows;

/**
 * 通过回环 HTTP 和握手验证访客管理、报表和两种封禁。
 */
@EnabledIfEnvironmentVariable(named = "TEST_REDIS_PORT", matches = "[0-9]+")
@TestPropertySource(properties = {"spring.datasource.url=jdbc:h2:mem:statistics;MODE=MySQL",
        "app.sites.home-base-url=https://home.test", "app.sites.cv-base-url=https://cv.test"})
class AdminStatisticsApiTest extends AdminFileApiSupport {

    private static final String VISITORS = "/admin/visitors";
    private static final String VIEWS = "/admin/page-views";
    private static final String STATS = "/admin/statistics/";
    private static final String REPORT = "/security/not-found";
    private static final String RANGE = "?begin=2024-02-28&end=2024-03-01";
    private static final String MISSING = "drifting-leaves:security:missing:127.0.0.1";
    private static final String BLOCKED = "drifting-leaves:security:blocked:127.0.0.1";
    private static final String PERMANENT = """
            {"ids":["1"],"isBlocked":1,"blockedUntil":null}
            """;
    private static final String UNBLOCK = """
            {"ids":["1"],"isBlocked":0}
            """;

    /**
     * 仅在本类的独立 H2 中补全统计字段。
     *
     * @param jdbc 测试数据库
     */
    @BeforeAll
    static void createStatisticsTables(@Autowired JdbcTemplate jdbc) {
        jdbc.execute("""
                DROP TABLE blog_visitor;
                CREATE TABLE blog_visitor(visitor_id BIGINT AUTO_INCREMENT PRIMARY KEY, fingerprint VARCHAR UNIQUE,
                    ip_address VARCHAR, user_agent VARCHAR, country VARCHAR, province VARCHAR, city VARCHAR,
                    is_blocked INT DEFAULT 0, blocked_until TIMESTAMP, blocked_ip_address VARCHAR,
                    first_visit_time TIMESTAMP, last_visit_time TIMESTAMP DEFAULT NOW(),
                    create_time TIMESTAMP DEFAULT NOW(), update_time TIMESTAMP DEFAULT NOW());
                CREATE TABLE blog_page_view(view_id BIGINT AUTO_INCREMENT PRIMARY KEY, visitor_id BIGINT, user_id BIGINT,
                    article_id BIGINT, site_code VARCHAR, page_path VARCHAR, page_title VARCHAR, referer VARCHAR,
                    ip_address VARCHAR, user_agent VARCHAR, view_time TIMESTAMP);
                ALTER TABLE blog_article ADD (article_id BIGINT PRIMARY KEY, title VARCHAR, slug VARCHAR,
                    deleted_at TIMESTAMP, status INT, view_count BIGINT DEFAULT 99);
                ALTER TABLE blog_comment ADD status INT;
                ALTER TABLE blog_message ADD status INT;
                """);
    }

    /**
     * 两位访客共用地址。包含跨站访问、同周期重复、已解绑明细和 UTC 边界。
     */
    @BeforeEach
    void prepareStatistics() {
        clearAddress();
        jdbc.execute("""
                DELETE FROM blog_page_view;
                DELETE FROM blog_visitor;
                DELETE FROM blog_article;
                DELETE FROM blog_comment;
                DELETE FROM blog_message;
                INSERT INTO sys_role_permission SELECT 1, permission_id FROM sys_permission
                    WHERE permission_code LIKE 'blog:visitor:%' OR permission_code LIKE 'blog:view:%'
                       OR permission_code = 'blog:statistics:query';
                INSERT INTO blog_visitor(visitor_id,fingerprint,ip_address,country,province,city,first_visit_time) VALUES
                    (1,'visitor-00000001','127.0.0.1','CN','East','City','2024-02-28 07:59:59.999'),
                    (2,'visitor-00000002','127.0.0.1','CN',null,null,'2024-02-29 08:00'),
                    (3,'visitor-00000003',null,null,null,null,'2024-03-02 08:00');
                INSERT INTO blog_article(article_id,title,slug,status,deleted_at) VALUES
                    (1,'甲','first',1,null),(2,'乙','second',0,null),(3,'回收站','trash',1,NOW());
                INSERT INTO blog_comment(status) VALUES(0),(0),(2);
                INSERT INTO blog_message(status) VALUES(1),(0);
                INSERT INTO blog_page_view(view_id,visitor_id,user_id,article_id,site_code,page_path,referer,view_time)
                VALUES (1,1,null,null,'home','/',null,'2024-02-28 07:59:59.999'),
                       (2,1,12,1,'blog','/a_b','https://a.test/x','2024-02-28 08:00'),
                       (3,1,null,1,'blog','/axb','https://a.test/x','2024-02-28 09:00'),
                       (4,1,null,2,'blog','/b',null,'2024-02-29 08:00'),
                       (5,2,null,null,'cv','/',null,'2024-02-29 08:00'),
                       (6,null,12,2,'blog','/b','https://b.test','2024-03-02 07:59:59.999'),
                       (7,3,null,null,'home','/',null,'2024-03-02 08:00');
                """);
    }

    /**
     * 只清除本类对回环地址写入的计数。
     */
    @AfterEach
    void clearAddress() {
        redis.delete(List.of(MISSING, BLOCKED));
    }

    /**
     * 提交封禁表单，默认带当前会话对应的账号。
     *
     * @param session 操作者
     * @param body 原始表单
     * @return 可继续修改请求头的请求
     */
    private HttpRequest.Builder block(AdminTestSession session, String body) {
        return authenticated(session, VISITORS + "/block").header(EXPECTED, session.getAccountId())
                .header("Content-Type", "application/json").PUT(HttpRequest.BodyPublishers.ofString(body));
    }

    /**
     * 通过查询串删除所选记录。
     *
     * @param session 操作者
     * @param path 操作路径
     * @param ids 逗号分隔的 ID
     * @return 带预期账号的请求
     */
    private HttpRequest.Builder delete(AdminTestSession session, String path, String ids) {
        return authenticated(session, path + "?ids=" + ids).header(EXPECTED, session.getAccountId()).DELETE();
    }

    /**
     * 两端读取同一分页，封禁先冻结地址，解除其中一人后同地址仍受限。
     *
     * @param client 网页或安卓
     */
    @ParameterizedTest
    @ValueSource(strings = {ADMIN, PHONE})
    void visitorLifecycle(String client) throws Exception {
        AdminTestSession session = login(client);
        JsonNode first = get(session, VISITORS + "?country=CN&province=East&city=City&isBlocked=0");
        assertThat(first.path("total").stringValue()).isEqualTo("1");
        assertThat(first.at("/records/0/visitorId").stringValue()).isEqualTo("1");
        assertThat(first.at("/records/0/totalViews").stringValue()).isEqualTo("4");
        assertThat(get(session, VISITORS + "?id=99").path("records").isEmpty()).isTrue();
        check(block(session, PERMANENT.replace("[\"1\"]", "[\"1\",\"2\"]")), 200, "OK");
        check(report(BLOG), 403);
        check(report(ADMIN), 200);
        rejectHandshake();
        jdbc.update("UPDATE blog_visitor SET ip_address='192.0.2.1' WHERE visitor_id=1");
        check(block(session, PERMANENT.replace("null", "\"2099-02-01 12:30\"")), 200);
        JsonNode visitor = get(session, VISITORS + "?id=1&isBlocked=1").at("/records/0");
        assertThat(visitor.path("blockedUntil").stringValue()).isEqualTo("2099-02-01 12:30");
        assertThat(visitor.path("blockedIpAddress").stringValue()).isEqualTo("127.0.0.1");
        check(delete(session, VISITORS, "3,1"), 409, "CONFLICT");
        assertThat(get(session, VISITORS + "?id=3").path("total").asInt()).isOne();
        check(block(session, UNBLOCK), 200);
        check(report(BLOG), 403);
        jdbc.update("UPDATE blog_visitor SET blocked_until='2001-01-01' WHERE visitor_id=2");
        assertThat(get(session, VISITORS + "?isBlocked=1").path("total").asInt()).isZero();
        check(report(BLOG), 200);
        check(delete(session, VISITORS, "1,2"), 200);
        JsonNode view = get(session, VIEWS + "?userId=12&articleId=1").at("/records/0");
        assertThat(view.path("visitorId").isNull()).isTrue();
        assertThat(view.path("viewId").stringValue()).isEqualTo("2");
        assertThat(view.path("userId").stringValue()).isEqualTo("12");
        JsonNode overview = get(session, STATS + "overview" + RANGE);
        assertThat(overview.path("pageViewCount").stringValue()).isEqualTo("5");
        assertThat(overview.path("visitorCount").stringValue()).isEqualTo("0");
        await().untilAsserted(() -> assertThat(jdbc.queryForObject("""
                SELECT operation_data FROM sys_operation_log WHERE user_id=? AND permission_code='blog:visitor:block'
                    AND operation_type='batch-status' AND result=1
                """, String.class, userId)).contains("\"ids\":[\"1\",\"2\"]", "\"visitorBlockDTO\":{\"isBlocked\":1}")
                .doesNotContain("127.0.0.1", "visitor-00000001", session.getToken()));
    }

    /**
     * 封禁和解封各自记录实际使用的权限，详情只回显状态和目标，不展示访客地址或期限。
     */
    @Test
    void displaysVisitorBlockAudit() throws Exception {
        AdminTestSession session = login(ADMIN);
        check(block(session, PERMANENT), 200);
        check(block(session, UNBLOCK), 200);

        for (int expectedStatus : List.of(1, 0)) {
            String permission = expectedStatus == 1 ? "blog:visitor:block" : "blog:visitor:unblock";
            await().untilAsserted(() -> {
                List<Long> logIds = jdbc.queryForList("""
                        SELECT log_id FROM sys_operation_log
                        WHERE user_id=? AND permission_code=? AND target_id=1 AND result=1
                        """, Long.class, userId, permission);
                assertThat(logIds).hasSize(1);
                JsonNode data = get(session, "/admin/logs/" + logIds.getFirst()).path("operationData");
                assertThat(data).isEqualTo(mapper.readTree("""
                        {"ids":["1"],"count":"1","visitorBlockDTO":{"isBlocked":%d}}
                        """.formatted(expectedStatus)));
            });
        }
    }

    /**
     * 省略、空串、非法日期和类型不能开出永久封禁，中途缺地址要回滚前一行。
     */
    @Test
    void validatesBlockAndRollsBack() throws Exception {
        AdminTestSession session = login(PHONE);
        for (String body : List.of(PERMANENT.replace(",\"blockedUntil\":null", ""),
                PERMANENT.replace("null", "\"\""), PERMANENT.replace("null", "\"2020-01-01 00:00\""),
                PERMANENT.replace("null", "\"2099-02-29 00:00\""), PERMANENT.replace(":1,", ":\"1\","),
                PERMANENT.replace("[\"1\"]", "[1]"), PERMANENT.replace("[\"1\"]", "[\"1\",\"1\"]"),
                PERMANENT.replace("null", "null,\"untilSpecified\":true"))) {
            check(block(session, body), 400);
        }
        check(block(session, PERMANENT.replace("[\"1\"]", "[\"1\",\"3\"]")), 409);
        check(block(session, PERMANENT.replace("[\"1\"]", "[\"1\",\"9\"]")), 404);
        check(delete(session, VISITORS, "1,9"), 404);
        assertThat(get(session, VISITORS + "?isBlocked=0").path("total").asInt()).isEqualTo(3);
        check(block(session, PERMANENT), 200);
        check(block(session, PERMANENT), 200);
        check(block(session, UNBLOCK), 200);
        check(block(session, UNBLOCK), 200);
    }

    /**
     * 明细按本地半开区间和字面包含筛选，清理只改变明细数。
     *
     * @param client 网页或安卓
     */
    @ParameterizedTest
    @ValueSource(strings = {ADMIN, PHONE})
    void filtersAndClearsViews(String client) throws Exception {
        AdminTestSession session = login(client);
        String filter = "?begin=2024-02-28 08:00&end=2024-02-28 09:00";
        JsonNode views = get(session, VIEWS + filter + "&visitorId=1&userId=12&articleId=1&siteCode=blog"
                + "&referer=a.test&pagePath=a_b");
        assertThat(views.path("total").stringValue()).isEqualTo("1");
        assertThat(views.at("/records/0/viewTime").stringValue()).isEqualTo("2024-02-28 08:00");
        assertThat(get(session, VIEWS + filter).path("total").asInt()).isOne();
        assertThat(get(session, VIEWS + "?pagePath=_").path("total").asInt()).isOne();
        assertThat(get(session, VIEWS + "?page=2&pageSize=2").at("/records/0/viewId").asInt()).isEqualTo(5);
        check(delete(session, VIEWS, "2,99"), 404);
        assertThat(get(session, VIEWS).path("total").asInt()).isEqualTo(7);
        check(delete(session, VIEWS, "2,3"), 200);
        assertThat(get(session, VISITORS + "?id=1").at("/records/0/totalViews").stringValue()).isEqualTo("2");
        assertThat(jdbc.queryForObject("SELECT view_count FROM blog_article WHERE article_id=1", Long.class))
                .isEqualTo(99L);
        assertThat(get(session, STATS + "articles" + RANGE).size()).isOne();
        for (String query : List.of("?begin=2024-02-29 08:00&end=2024-02-29 08:00", "?userId=01",
                "?siteCode=admin", "?begin=2023-02-29 08:00", "?pageSize=101")) {
            check(authenticated(session, VIEWS + query), 400);
        }
        check(delete(session, VIEWS, "1,1"), 400);
        await().untilAsserted(() -> assertThat(jdbc.queryForObject("""
                SELECT operation_data FROM sys_operation_log WHERE user_id=? AND operation_target='blog:view'
                    AND permission_code='blog:view:delete' AND result=1
                """, String.class, userId)).contains("\"ids\":[\"2\",\"3\"]")
                .doesNotContain("a.test", "/a_b", session.getToken()));
    }

    /**
     * 全站新增取首次访问，单站从该站历史取首次。UV 在选区内只去重一次。
     *
     * @param client 网页或安卓
     */
    @ParameterizedTest
    @ValueSource(strings = {ADMIN, PHONE})
    void overviewAndTrends(String client) throws Exception {
        AdminTestSession session = login(client);
        JsonNode all = get(session, STATS + "overview" + RANGE);
        assertThat(all.path("pageViewCount").stringValue()).isEqualTo("5");
        assertThat(all.path("visitorCount").stringValue()).isEqualTo("2");
        assertThat(all.path("newVisitorCount").stringValue()).isEqualTo("1");
        assertThat(all.path("articleCount").stringValue()).isEqualTo("2");
        assertThat(all.path("publishedArticleCount").stringValue()).isEqualTo("1");
        assertThat(all.path("commentCount").stringValue()).isEqualTo("3");
        assertThat(all.path("pendingCommentCount").stringValue()).isEqualTo("2");
        assertThat(all.path("messageCount").stringValue()).isEqualTo("2");
        assertThat(all.path("pendingMessageCount").stringValue()).isEqualTo("1");
        JsonNode trend = get(session, STATS + "trends" + RANGE);
        assertThat(trend.size()).isEqualTo(3);
        assertThat(trend.at("/0/pageViewCount").stringValue()).isEqualTo("2");
        assertThat(trend.at("/0/visitorCount").stringValue()).isEqualTo("1");
        assertThat(trend.at("/0/newVisitorCount").stringValue()).isEqualTo("0");
        assertThat(trend.at("/1/date").stringValue()).isEqualTo("2024-02-29");
        assertThat(trend.at("/1/visitorCount").stringValue()).isEqualTo("2");
        assertThat(trend.at("/1/newVisitorCount").stringValue()).isEqualTo("1");
        assertThat(trend.at("/2/cumulativeNewVisitorCount").stringValue()).isEqualTo("1");
        assertThat(trend.at("/2/visitorCount").stringValue()).isEqualTo("0");
        JsonNode blog = get(session, STATS + "trends" + RANGE + "&siteCode=blog");
        assertThat(blog.at("/0/newVisitorCount").asInt()).isOne();
        assertThat(blog.at("/1/newVisitorCount").asInt()).isZero();
        JsonNode later = get(session, STATS + "overview?begin=2024-02-29&end=2024-03-01&siteCode=blog");
        assertThat(later.path("newVisitorCount").stringValue()).isEqualTo("0");
        assertThat(later.path("visitorCount").stringValue()).isEqualTo("1");
        assertThat(later.path("pageViewCount").stringValue()).isEqualTo("2");
        assertThat(later.path("articleCount")).isEqualTo(all.path("articleCount"));
        assertThat(later.path("pendingMessageCount")).isEqualTo(all.path("pendingMessageCount"));
    }

    /**
     * 工作台和默认概览只计 UTC 当日，删除后第二次查询同步变化。
     */
    @Test
    void matchesDashboard() throws Exception {
        AdminTestSession session = login(ADMIN);
        LocalDate today = LocalDate.now(ZoneOffset.UTC);
        jdbc.update("""
                INSERT INTO blog_page_view(view_id,view_time,site_code) VALUES
                    (21,?,'home'),(22,?,'cv'),(23,?,'blog'),(24,?,'blog')
                """, today.atTime(8, 0).minusNanos(1000000), today.atTime(8, 0),
                today.plusDays(1).atTime(7, 59), today.plusDays(1).atTime(8, 0));
        for (int count : List.of(2, 1)) {
            JsonNode dashboard = get(session, "/admin/dashboard");
            assertThat(dashboard.path("pageViewCount").asInt()).isEqualTo(count);
            assertThat(get(session, STATS + "overview").path("pageViewCount")).isEqualTo(dashboard.path("pageViewCount"));
            assertThat(get(session, STATS + "trends").at("/0/date")).isEqualTo(dashboard.path("statisticsDate"));
            check(delete(session, VIEWS, count == 2 ? "22" : "23"), 200);
        }
    }

    /**
     * 核对 367 天、整三年和十年上限，跨月、跨年和空期不丢失或重复计数。
     */
    @Test
    void calendarBoundaries() throws Exception {
        AdminTestSession session = login(PHONE);
        String trends = STATS + "trends?begin=2024-01-01&end=";
        JsonNode daily = get(session, trends + "2025-01-01");
        assertThat(daily.size()).isEqualTo(367);
        assertThat(daily.at("/366/granularity").stringValue()).isEqualTo("day");
        JsonNode monthly = get(session, trends + "2025-01-02");
        assertThat(monthly.size()).isEqualTo(13);
        assertThat(monthly.at("/1/granularity").stringValue()).isEqualTo("month");
        assertThat(monthly.at("/1/visitorCount").stringValue()).isEqualTo("2");
        assertThat(monthly.at("/12/date").stringValue()).isEqualTo("2025-01-01");
        assertThat(monthly.at("/12/pageViewCount").stringValue()).isEqualTo("0");
        assertThat(monthly.at("/12/cumulativeNewVisitorCount").stringValue()).isEqualTo("3");
        assertThat(get(session, trends + "2026-12-31").size()).isEqualTo(36);
        JsonNode yearly = get(session, trends + "2027-01-01");
        assertThat(yearly.size()).isEqualTo(4);
        assertThat(yearly.at("/0/granularity").stringValue()).isEqualTo("year");
        assertThat(yearly.at("/0/visitorCount").stringValue()).isEqualTo("3");
        String leap = STATS + "trends?begin=2024-02-29&end=2034-02-";
        assertThat(get(session, leap + "27").at("/0/pageViewCount").asInt()).isEqualTo(4);
        check(authenticated(session, leap + "28"), 400);
        for (String path : List.of("overview?begin=2023-02-29", "trends?begin=2024-03-01&end=2024-02-29",
                "trends?siteCode=admin", "overview?begin=2024-01-01 08:00", "articles?siteCode=blog",
                "articles?limit=0", "referers?limit=101", "provinces?limit=10", "overview?limit=1")) {
            check(authenticated(session, STATS + path), 400);
        }
    }

    /**
     * 空省份保留一组，直接访问和已解绑来源保留 PV，文章并列时取较小 ID。
     *
     * @param client 网页或安卓
     */
    @ParameterizedTest
    @ValueSource(strings = {ADMIN, PHONE})
    void ranksVisits(String client) throws Exception {
        AdminTestSession session = login(client);
        JsonNode provinces = get(session, STATS + "provinces" + RANGE);
        assertThat(provinces.size()).isEqualTo(2);
        assertThat(provinces.at("/0/province").isNull()).isTrue();
        assertThat(provinces.at("/1/visitorCount").stringValue()).isEqualTo("1");
        assertThat(get(session, STATS + "provinces" + RANGE + "&siteCode=blog").size()).isOne();
        JsonNode articles = get(session, STATS + "articles" + RANGE + "&limit=1");
        assertThat(articles.size()).isOne();
        assertThat(articles.at("/0/articleId").stringValue()).isEqualTo("1");
        assertThat(articles.at("/0/pageViewCount").stringValue()).isEqualTo("2");
        assertThat(articles.at("/0/slug").stringValue()).isEqualTo("first");
        JsonNode sources = get(session, STATS + "referers" + RANGE);
        assertThat(sources.at("/0/source").stringValue()).isEmpty();
        assertThat(sources.at("/0/visitorCount").stringValue()).isEqualTo("2");
        assertThat(sources.at("/1/visitorCount").stringValue()).isEqualTo("1");
        assertThat(sources.at("/1/pageViewCount").stringValue()).isEqualTo("2");
        assertThat(sources.at("/2/visitorCount").stringValue()).isEqualTo("0");
        assertThat(get(session, STATS + "referers" + RANGE + "&limit=1&siteCode=cv").at("/0/pageViewCount")
                .stringValue()).isEqualTo("1");
        for (String report : List.of("provinces", "articles", "referers")) {
            assertThat(get(session, STATS + report + "?begin=2022-01-01&end=2022-01-01").isEmpty()).isTrue();
        }
    }

    /**
     * 两个排行都在排序后取默认十条或指定的前一百条。
     */
    @Test
    void rankingLimits() throws Exception {
        AdminTestSession session = login(ADMIN);
        for (int id = 10; id <= 110; id++) {
            jdbc.update("INSERT INTO blog_article(article_id,title,slug) VALUES(?,?,?)", id, "文章", "post-" + id);
            jdbc.update("""
                    INSERT INTO blog_page_view(article_id,site_code,referer,view_time)
                    VALUES(?,'blog',?,'2024-02-29 12:00')
                    """, id, "https://test/" + id);
        }
        for (String path : List.of("articles", "referers")) {
            assertThat(get(session, STATS + path + RANGE).size()).isEqualTo(10);
            String top = STATS + path + RANGE + "&limit=100";
            JsonNode first = get(session, top);
            assertThat(first.size()).isEqualTo(100);
            assertThat(get(session, top)).isEqualTo(first);
        }
    }

    /**
     * 手动解封不能删掉同一地址的自动限制，自动到期也不能清除手动限制。
     */
    @Test
    void keepsBansIndependent() throws Exception {
        AdminTestSession session = login(ADMIN);
        check(block(session, PERMANENT), 200);
        redis.opsForValue().set(BLOCKED, "1", 1, TimeUnit.HOURS);
        check(block(session, UNBLOCK), 403);
        redis.delete(BLOCKED);
        check(report(BLOG), 403);
        check(block(session, UNBLOCK), 200);
        check(report(BLOG), 200);

        // 其他地址被自动封禁时，管理员仍可从本机解除该地址的手动限制。
        jdbc.execute("UPDATE blog_visitor SET ip_address='192.0.2.1' WHERE visitor_id=2");
        String other = "drifting-leaves:security:blocked:192.0.2.1";
        try {
            check(block(session, PERMANENT.replace("[\"1\"]", "[\"2\"]")), 200);
            redis.opsForValue().set(other, "1", 1, TimeUnit.HOURS);
            check(block(session, UNBLOCK.replace("[\"1\"]", "[\"2\"]")), 200);
            assertThat(redis.getExpire(other)).isBetween(3500L, 3600L);
        } finally {
            redis.delete(other);
        }
        await().untilAsserted(() -> assertThat(jdbc.queryForObject("""
                SELECT COUNT(*) FROM sys_operation_log WHERE user_id=? AND target_id=1
                    AND permission_code='blog:visitor:unblock' AND result=1
                """, Integer.class, userId)).isOne());
    }

    /**
     * 两端需有效会话和预期账号。全站权限可以跨角色合并，撤权下次查询立即生效。
     *
     * @param client 网页或安卓
     */
    @ParameterizedTest
    @ValueSource(strings = {ADMIN, PHONE})
    void checksGrantsAndAccount(String client) throws Exception {
        check(builder(VISITORS), 401);
        check(builder(VIEWS), 401);
        check(builder(STATS + "overview"), 401);
        AdminTestSession session = login(client);
        check(authenticated(session, VIEWS + "?ids=1").DELETE(), 400);
        check(authenticated(session, VISITORS + "/block").header("Content-Type", "application/json")
                .PUT(HttpRequest.BodyPublishers.ofString(PERMANENT)), 400);
        check(block(session, PERMANENT).setHeader(EXPECTED, "99"), 409, "SESSION_ACCOUNT_CHANGED");
        check(delete(session, VISITORS, "1").setHeader(EXPECTED, "99"), 409);
        check(authenticated(login(BLOG), STATS + "overview"), 403);

        jdbc.execute("""
                UPDATE sys_role_permission SET role_id=2 WHERE permission_id IN (190,192,201,210);
                """);
        check(authenticated(session, VISITORS), 403);
        check(block(session, PERMANENT), 200);
        check(block(session, UNBLOCK), 403);
        check(delete(session, VIEWS, "2"), 403);
        assertThat(get(session, VIEWS).path("total").asInt()).isEqualTo(7);
        for (String path : List.of("overview", "trends", "provinces", "articles", "referers")) {
            check(authenticated(session, STATS + path), 403);
        }
        jdbc.execute("UPDATE sys_role SET data_scope='ALL' WHERE role_id=2");
        check(block(session, UNBLOCK), 200);
        check(authenticated(session, VISITORS), 200);
        check(authenticated(session, STATS + "overview"), 200);
        jdbc.execute("UPDATE sys_permission SET status=0 WHERE permission_id IN (191,193,200,210)");
        check(block(session, PERMANENT), 403);
        check(delete(session, VISITORS, "1"), 403);
        check(authenticated(session, VIEWS), 403);
        check(authenticated(session, STATS + "overview"), 403);
        jdbc.execute("UPDATE sys_role SET data_scope='SELF' WHERE role_id=1");
        check(authenticated(session, VISITORS), 403);
        check(delete(session, VIEWS, "1"), 403);
        jdbc.execute("UPDATE sys_permission SET status=0 WHERE permission_code='admin:access'");
        check(authenticated(session, VISITORS), 403);
    }

    /**
     * 构造无凭据的前端上报。
     *
     * @param origin 发起上报的网页来源
     * @return 无请求体的 POST
     */
    private HttpRequest.Builder report(String origin) {
        return builder(REPORT).header("Origin", origin).POST(HttpRequest.BodyPublishers.noBody());
    }

    /**
     * 通过真实握手确认封禁拒绝新连接。
     */
    private void rejectHandshake() {
        URI uri = URI.create("ws://127.0.0.1:" + port + "/api/ws/online");
        CompletionException error = assertThrows(CompletionException.class, () -> http.newWebSocketBuilder()
                .header("Origin", BLOG).buildAsync(uri, new WebSocket.Listener() { }).join());
        assertThat(((WebSocketHandshakeException) error.getCause()).getResponse().statusCode()).isEqualTo(403);
    }

    /**
     * 非网页、普通资源缺失不计数。两网页和服务端共用一个窗口，封禁后不续期。
     */
    @Test
    void countsMissingRoutes() throws Exception {
        AdminTestSession session = login(ADMIN);
        check(builder(REPORT).header("Referer", BLOG + "/").POST(HttpRequest.BodyPublishers.noBody()), 403);
        check(report(BLOG).header("Origin", BLOG), 403);
        check(report("https://home.test"), 403);
        check(report("https://cv.test"), 403);
        check(report(ADMIN).header("X-Client", PHONE), 403);
        check(report(BLOG).header("Authorization", "Bearer invalid"), 403);
        check(delete(session, VIEWS, "101"), 404);
        assertThat(redis.hasKey(MISSING)).isFalse();
        check(authenticated(session, REPORT).POST(HttpRequest.BodyPublishers.noBody()), 200);
        for (int count = 2; count <= 19; count++) {
            check(report(count % 2 == 0 ? BLOG : ADMIN), 200);
        }
        check(builder("/unknown-statistics-route"), 404);
        await().untilAsserted(() -> assertThat(redis.opsForValue().get(MISSING)).isEqualTo("20"));
        assertThat(redis.getExpire(MISSING)).isBetween(1L, 60L);
        assertThat(redis.hasKey(BLOCKED)).isFalse();
        check(report(ADMIN), 200);
        long ttl = redis.getExpire(BLOCKED, TimeUnit.MILLISECONDS);
        assertThat(ttl).isBetween(86_390_000L, 86_400_000L);
        check(report(BLOG), 403);
        check(authenticated(session, VISITORS), 403);
        check(builder("/unknown-statistics-route"), 403);
        check(builder("/site").header("Origin", BLOG), 403);
        rejectHandshake();
        assertThat(redis.getExpire(BLOCKED, TimeUnit.MILLISECONDS)).isLessThanOrEqualTo(ttl);
        assertThat(redis.opsForValue().get(MISSING)).isEqualTo("21");
    }

    /**
     * 在途采集先写访客，再由另一事务发起清理。提交后不能留下指向旧访客的明细。
     */
    @Test
    void deletesDuringCollection() throws Exception {
        AdminTestSession session = login(ADMIN);
        VisitOrder.inserted = new CountDownLatch(1);
        VisitOrder.deleting = new CountDownLatch(1);
        jdbc.execute("""
                CREATE TRIGGER wait_for_delete AFTER INSERT ON blog_page_view FOR EACH ROW
                    CALL "com.xuan.controller.admin.AdminStatisticsApiTest$VisitOrder";
                CREATE TRIGGER begin_delete BEFORE DELETE ON blog_visitor
                    CALL "com.xuan.controller.admin.AdminStatisticsApiTest$VisitOrder";
                """);
        String body = """
                {"siteCode":"blog","fingerprint":"visitor-00000001","pagePath":"/visit",
                 "pageTitle":null,"referer":null,"articleId":null}
                """;
        try (ExecutorService executor = Executors.newSingleThreadExecutor()) {
            Future<JsonNode> visit = executor.submit(() -> check(builder("/analytics/page-views").header("Origin", BLOG)
                    .header("Content-Type", "application/json").POST(HttpRequest.BodyPublishers.ofString(body)), 200, "OK"));
            assertThat(VisitOrder.inserted.await(5, TimeUnit.SECONDS)).isTrue();
            check(delete(session, VISITORS, "1"), 200);
            assertThat(visit.get(5, TimeUnit.SECONDS).at("/data/recorded").asBoolean()).isTrue();
        } finally {
            jdbc.execute("DROP TRIGGER wait_for_delete; DROP TRIGGER begin_delete");
        }
        assertThat(get(session, VIEWS + "?visitorId=1").path("total").asInt()).isZero();
        assertThat(get(session, VIEWS + "?pagePath=visit").at("/records/0/visitorId").isNull()).isTrue();
        assertThat(get(session, VIEWS).path("total").asInt()).isEqualTo(8);
    }

    /**
     * 在采集写入明细但尚未提交时发起删除，不靠休眠推测两个事务的顺序。
     */
    public static class VisitOrder implements Trigger {

        private static CountDownLatch inserted;
        private static CountDownLatch deleting;

        /**
         * 采集等待删除语句开始，之后允许采集提交。
         *
         * @param connection 触发语句的连接
         * @param oldRow 语句级触发器无旧值
         * @param newRow 插入时为新明细，删除语句触发时为空
         */
        @Override
        public void fire(Connection connection, Object[] oldRow, Object[] newRow) throws SQLException {
            if (newRow != null) {
                inserted.countDown();
                try {
                    assertThat(deleting.await(5, TimeUnit.SECONDS)).isTrue();
                } catch (InterruptedException ex) {
                    Thread.currentThread().interrupt();
                    throw new SQLException(ex);
                }
            } else {
                deleting.countDown();
            }
        }
    }

    /**
     * 第一项写入后，第二个连接在下一项写入前删除目标或改变封禁状态。
     */
    public static class ChangeVisitor implements Trigger {

        private String concurrentUpdateSql;

        /**
         * 由当前触发器的名称选择竞争操作，避免两类场景共享可变的 SQL。
         *
         * @param connection 创建触发器的连接
         * @param schemaName 测试表所在模式
         * @param triggerName 当前场景的触发器名
         * @param tableName 访客表名
         * @param before 是否在原语句执行前触发
         * @param type 触发操作类型
         */
        @Override
        public void init(Connection connection, String schemaName, String triggerName, String tableName,
                         boolean before, int type) {
            concurrentUpdateSql = "delete_visitor".equalsIgnoreCase(triggerName)
                    ? "DELETE FROM blog_visitor WHERE visitor_id=2"
                    : "UPDATE blog_visitor SET is_blocked=1, blocked_ip_address='192.0.2.1' WHERE visitor_id=2";
        }

        /**
         * 只在当前事务已改动第一行时提交竞争写入。
         *
         * @param connection 原事务连接
         * @param oldRow 语句级触发器无旧值
         * @param newRow 语句级触发器无新值
         * @throws SQLException 读取第一行或修改第二行失败
         */
        @Override
        public void fire(Connection connection, Object[] oldRow, Object[] newRow) throws SQLException {
            if (connection.getAutoCommit()) {
                return;
            }
            try (Statement query = connection.createStatement()) {
                if (!query.executeQuery("SELECT 1 FROM blog_visitor WHERE visitor_id=1 AND is_blocked=1").next()) {
                    return;
                }
            }
            ConcurrentDeleteTrigger.commitConcurrentChange(connection, concurrentUpdateSql);
        }
    }

    /**
     * 丢失目标返回 404，原状态变化返回 409，两种情况都撤销本批第一项。
     *
     * @param delete 是否模拟并发删除
     */
    @ParameterizedTest
    @ValueSource(booleans = {true, false})
    void rollsBackConcurrentBlock(boolean delete) throws Exception {
        AdminTestSession session = login(ADMIN);
        String triggerName = delete ? "delete_visitor" : "block_visitor";
        jdbc.execute("CREATE TRIGGER " + triggerName + " BEFORE UPDATE ON blog_visitor CALL \""
                + ChangeVisitor.class.getName() + "\"");
        try {
            check(block(session, PERMANENT.replace("[\"1\"]", "[\"1\",\"2\"]")), delete ? 404 : 409);
        } finally {
            jdbc.execute("DROP TRIGGER " + triggerName);
        }
        assertThat(get(session, VISITORS + "?id=1").at("/records/0/isBlocked").asInt()).isZero();
        if (!delete) {
            assertThat(get(session, VISITORS + "?id=2").at("/records/0/blockedIpAddress").stringValue())
                    .isEqualTo("192.0.2.1");
        }
    }
}
