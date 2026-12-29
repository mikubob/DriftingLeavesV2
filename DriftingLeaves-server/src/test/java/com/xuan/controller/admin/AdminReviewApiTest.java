package com.xuan.controller.admin;

import org.h2.api.Trigger;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.mockito.ArgumentCaptor;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.cache.CacheManager;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.mail.SimpleMailMessage;
import org.springframework.test.context.TestPropertySource;
import tools.jackson.databind.JsonNode;

import java.net.http.HttpRequest;
import java.sql.Connection;
import java.sql.SQLException;
import java.time.Duration;
import java.time.LocalDate;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Map;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;
import java.util.stream.IntStream;

import static org.assertj.core.api.Assertions.assertThat;
import static org.awaitility.Awaitility.await;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;

/**
 * 用管理站 Cookie 和移动令牌验证两类审核、工作台及提交后的副作用。
 */
@EnabledIfEnvironmentVariable(named = "TEST_REDIS_PORT", matches = "[0-9]+")
@TestPropertySource(properties = "spring.datasource.url=jdbc:h2:mem:review;MODE=MySQL")
class AdminReviewApiTest extends AdminFileApiSupport {

    private static final String COMMENTS = "/admin/comments";
    private static final String MESSAGES = "/admin/messages";
    private static final String DASHBOARD = "/admin/dashboard";
    private static final String QUEUE = "/admin/review-queue?kind=";
    private static final String REPLY = """
            {"content":"  **私密文字**<script>bad()</script>  ","contentFormat":1,"notifyReply":1}
            """;

    @Autowired
    private CacheManager cacheManager;

    /**
     * 扩充公共测试夹具的占位表，只在独立 H2 库建表。
     *
     * @param jdbc 本类使用的内存库
     */
    @BeforeAll
    static void createReviewTables(@Autowired JdbcTemplate jdbc) {
        jdbc.execute("""
                ALTER TABLE blog_article ADD (article_id BIGINT PRIMARY KEY, title VARCHAR, slug VARCHAR,
                    deleted_at TIMESTAMP, comment_count BIGINT DEFAULT 0);
                ALTER TABLE blog_comment ADD (comment_id BIGINT PRIMARY KEY, article_id BIGINT, parent_id BIGINT,
                    root_id BIGINT, content VARCHAR, location VARCHAR, user_agent_os VARCHAR, user_agent_browser VARCHAR,
                    status INT DEFAULT 0, create_time TIMESTAMP DEFAULT '2024-01-01', update_time TIMESTAMP DEFAULT NOW());
                ALTER TABLE blog_message ADD (message_id BIGINT AUTO_INCREMENT PRIMARY KEY, parent_id BIGINT,
                    root_id BIGINT, content VARCHAR, location VARCHAR, user_agent_os VARCHAR, user_agent_browser VARCHAR,
                    content_format INT DEFAULT 0, is_secret INT DEFAULT 0, notify_reply INT DEFAULT 1, status INT DEFAULT 0,
                    create_time TIMESTAMP DEFAULT '2024-01-01', update_time TIMESTAMP DEFAULT NOW());
                CREATE TABLE blog_site_config(config_key VARCHAR PRIMARY KEY, config_value VARCHAR,
                    description VARCHAR, is_public INT, update_time TIMESTAMP);
                CREATE TABLE blog_rss_subscription(user_id BIGINT, email VARCHAR, verified_at TIMESTAMP, status INT);
                CREATE TABLE blog_page_view(view_time TIMESTAMP, site_code VARCHAR);
                INSERT INTO sys_user(user_id,nickname,email,status,avatar)
                    VALUES(41,'甲','a@test.com',1,'avatar'),(42,'乙','b@test.com',1,null);
                """);
    }

    /**
     * 准备两篇不同作者的文章、三层对话和一条有效订阅。
     */
    @BeforeEach
    void seedReviews() {
        jdbc.execute("""
                DELETE FROM blog_article;
                DELETE FROM blog_comment;
                DELETE FROM blog_message;
                DELETE FROM blog_page_view;
                DELETE FROM blog_site_config;
                DELETE FROM blog_rss_subscription;
                INSERT INTO sys_role_permission SELECT 1,permission_id FROM sys_permission
                    WHERE permission_code LIKE 'blog:comment:%' OR permission_code LIKE 'blog:message:%'
                       OR permission_code IN ('blog:statistics:query','blog:article:publish');
                INSERT INTO blog_site_config VALUES('message','{"enabled":true,"reviewRequired":true}',null,0,NOW());
                INSERT INTO blog_rss_subscription VALUES(41,'a@test.com',NOW(),1);
                INSERT INTO blog_comment(comment_id,article_id,user_id,parent_id,root_id,content,status) VALUES
                    (1,1,41,null,null,'根评论',0),(2,1,42,1,1,'第二层',0),(3,1,41,2,1,'第三层',1),
                    (4,1,42,1,1,'同级',1),(5,2,41,null,null,'另一篇',0);
                INSERT INTO blog_message(message_id,user_id,parent_id,root_id,content,is_secret,status) VALUES
                    (1,41,null,null,'悄悄话',1,0),(2,42,1,1,'私密回复',1,0),(3,41,2,1,'第三层',1,0),
                    (4,42,null,null,'公开留言',0,1);
                """);
        jdbc.update("INSERT INTO blog_article(author_id,article_id,title,slug,deleted_at) VALUES "
                + "(?,1,'文章','post',null),(41,2,'回收站','trash',NOW())", userId);
    }

    /**
     * 发送带换号保护的后台写请求。
     *
     * @param session 当前会话
     * @param path 后台路径
     * @param body 审核或回复表单，删除时为空
     * @return 可继续覆盖请求头的请求
     */
    private HttpRequest.Builder write(AdminTestSession session, String path, String body) {
        HttpRequest.Builder request = authenticated(session, path).header(EXPECTED, session.getAccountId());
        if (body == null) {
            return request.DELETE();
        }
        return request.header("Content-Type", "application/json")
                .method(path.endsWith("/replies") ? "POST" : "PUT", HttpRequest.BodyPublishers.ofString(body));
    }

    /**
     * 组装审核请求，保留提交顺序。
     *
     * @param session 登录会话
     * @param path 评论或留言入口
     * @param status 审核结果
     * @param ids 所选发言 ID
     * @return 批量审核请求
     */
    private HttpRequest.Builder review(AdminTestSession session, String path, int status, String... ids) {
        return write(session, path + "/status", mapper.writeValueAsString(Map.of("ids", ids, "status", status)));
    }

    /**
     * 双端列表和跨页对话均保留直接父项，末页外仍能取得根。
     *
     * @param client 管理网页或手机
     */
    @ParameterizedTest
    @ValueSource(strings = {ADMIN, PHONE})
    void reviewDetails(String client) throws Exception {
        AdminTestSession session = login(client);
        jdbc.update("UPDATE blog_comment SET user_id=?,location='上海',user_agent_os='Android' WHERE comment_id=2", userId);
        jdbc.update("UPDATE blog_message SET content=? WHERE message_id=2", "🍂".repeat(130));
        JsonNode comment = get(session, COMMENTS + "?id=2&articleId=1&status=0&userId=" + userId).at("/records/0");
        assertThat(comment.path("articleAuthor").asBoolean()).isTrue();
        assertThat(comment.path("siteAuthor").asBoolean()).isTrue();
        assertThat(comment.path("siteAdmin").asBoolean()).isTrue();
        assertThat(comment.path("userId").stringValue()).isEqualTo(session.getAccountId());
        assertThat(comment.path("location").stringValue()).isEqualTo("上海");
        assertThat(comment.path("articleSlug").stringValue()).isEqualTo("post");
        assertThat(get(session, COMMENTS + "?parentId=0").path("total").stringValue()).isEqualTo("2");
        assertThat(get(session, COMMENTS + "?id=5").at("/records/0/articleTitle").stringValue()).isEqualTo("回收站");
        assertThat(get(session, MESSAGES + "?parentId=0&isSecret=1&userId=41&status=0&id=1"
                + "&begin=2024-01-01 00:00&end=2024-01-01 00:01").path("total").stringValue()).isEqualTo("1");
        assertThat(get(session, MESSAGES + "?end=2024-01-01 00:00").path("records").isEmpty()).isTrue();
        for (String path : List.of(COMMENTS, MESSAGES)) {
            String id = path.equals(COMMENTS) ? "commentId" : "messageId";
            String conversation = path + "/3/conversation?pageSize=1";
            JsonNode page = get(session, conversation);
            assertThat(page.path("page").asInt()).isEqualTo(2);
            assertThat(page.path("total").stringValue()).isEqualTo(path.equals(COMMENTS) ? "3" : "2");
            assertThat(page.path("totalPages")).isEqualTo(page.path("total"));
            assertThat(page.at("/root/" + id).stringValue()).isEqualTo("1");
            assertThat(page.at("/root/hasChildren").asBoolean()).isTrue();
            assertThat(page.at("/root/replyTarget").isNull()).isTrue();
            assertThat(page.at("/root/author/avatar").stringValue()).isEqualTo("avatar");
            assertThat(page.at("/records/0/" + id).stringValue()).isEqualTo("3");
            assertThat(page.at("/records/0/rootParentId").stringValue()).isEqualTo("1");
            assertThat(page.at("/records/0/hasChildren").asBoolean()).isFalse();
            assertThat(page.at("/records/0/replyTarget/content").stringValue())
                    .isEqualTo(path.equals(COMMENTS) ? "第二层" : "🍂".repeat(120));
            assertThat(get(session, conversation + "&page=1").at("/records/0/hasChildren").asBoolean()).isTrue();
            assertThat(get(session, conversation + "&page=100000").path("records").isEmpty()).isTrue();
            assertThat(get(session, path + "/1/conversation").path("pageSize").asInt()).isEqualTo(20);
            assertThat(get(session, path + "?id=999").path("total").stringValue()).isEqualTo("0");
            assertThat(page.toString()).doesNotContain("password", "email", "rootId");
        }
    }

    /**
     * 单独按发言、账号或文章筛选时，分页结果只包含指定的大 ID，不能带出相邻记录。
     */
    @Test
    void filtersLargeReviewIds() throws Exception {
        AdminTestSession session = login(ADMIN);
        long firstId = 9_007_199_254_740_992L;
        long secondId = firstId + 1;
        for (long reviewId : List.of(firstId, secondId)) {
            jdbc.update("INSERT INTO blog_article(article_id, author_id, title) VALUES (?, ?, '文章')", reviewId, userId);
            jdbc.update("INSERT INTO blog_comment(comment_id, article_id, user_id, content) VALUES (?, ?, ?, '评论')",
                    reviewId, reviewId, reviewId);
            jdbc.update("INSERT INTO blog_message(user_id, content) VALUES (?, '留言')", reviewId);
            jdbc.update("UPDATE blog_message SET message_id=? WHERE user_id=?", reviewId, reviewId);
        }

        for (String filter : List.of("id", "userId", "articleId")) {
            JsonNode page = get(session, COMMENTS + "?" + filter + "=" + secondId);
            assertThat(page.path("total").stringValue()).as(filter).isEqualTo("1");
            assertThat(page.at("/records/0/commentId").stringValue()).as(filter).isEqualTo(Long.toString(secondId));
        }
        for (String filter : List.of("id", "userId")) {
            JsonNode page = get(session, MESSAGES + "?" + filter + "=" + secondId);
            assertThat(page.path("total").stringValue()).as(filter).isEqualTo("1");
            assertThat(page.at("/records/0/messageId").stringValue()).as(filter).isEqualTo(Long.toString(secondId));
        }
    }

    /**
     * 评论与留言审核都使用固定的审计分组，详情保留审核结果且不带正文。
     */
    @Test
    void recordsReviewStatus() throws Exception {
        AdminTestSession session = login(ADMIN);
        check(review(session, COMMENTS, 1, "1"), 200);
        check(review(session, MESSAGES, 2, "1"), 200);

        for (String target : List.of("blog:comment", "blog:message")) {
            int expectedStatus = target.equals("blog:comment") ? 1 : 2;
            await().untilAsserted(() -> {
                JsonNode logs = get(session, "/admin/logs?userId=" + userId + "&operationTarget=" + target);
                assertThat(logs.path("records").size()).isOne();
                String logId = logs.at("/records/0/logId").stringValue();
                String snapshot = jdbc.queryForObject("SELECT operation_data FROM sys_operation_log WHERE log_id=?",
                        String.class, Long.valueOf(logId));
                assertThat(mapper.readTree(snapshot).at("/reviewStatusDTO/status").intValue()).isEqualTo(expectedStatus);
                assertThat(snapshot).doesNotContain("根评论", "悄悄话");
                JsonNode detail = get(session, "/admin/logs/" + logId).path("operationData");
                assertThat(detail.at("/reviewStatusDTO/status").intValue()).isEqualTo(expectedStatus);
            });
        }
    }

    /**
     * 通过子项不改变祖先，重试和父子重叠删除不能重复计数。
     *
     * @param client 管理网页或手机
     */
    @ParameterizedTest
    @ValueSource(strings = {ADMIN, PHONE})
    void commentCounts(String client) throws Exception {
        AdminTestSession session = login(client);
        check(review(session, COMMENTS, 1, "2"), 200);
        assertCommentCount(0);
        List<String> caches = List.of("articleList", "articleDetail", "articleArchive", "blogReport");
        caches.forEach(name -> cacheManager.getCache(name).put("review", "old"));
        check(review(session, COMMENTS, 1, "1", "999"), 404);
        assertThat(cacheManager.getCache("articleList").get("review", String.class)).isEqualTo("old");
        check(review(session, COMMENTS, 1, "1", "2"), 200);
        assertCommentCount(4);
        caches.forEach(name -> assertThat(cacheManager.getCache(name).get("review")).isNull());
        cacheManager.getCache("articleDetail").put("review", "fresh");
        check(review(session, COMMENTS, 1, "1"), 200);
        assertThat(cacheManager.getCache("articleDetail").get("review", String.class)).isEqualTo("fresh");
        assertCommentCount(4);
        check(review(session, COMMENTS, 2, "2"), 200);
        assertCommentCount(2);
        assertThat(get(session, COMMENTS + "?id=3").at("/records/0/status").asInt()).isOne();
        check(review(session, COMMENTS, 1, "2"), 200);
        check(write(session, COMMENTS + "?ids=2,3", null), 200);
        assertCommentCount(2);
        assertThat(get(session, COMMENTS + "/1/conversation").at("/records/0/commentId").stringValue()).isEqualTo("4");
        check(write(session, COMMENTS + "?ids=1", null), 200);
        assertCommentCount(0);
        assertThat(get(session, COMMENTS).path("total").stringValue()).isEqualTo("1");
    }

    /**
     * 核对已提交的整篇文章评论总数。
     *
     * @param expected 预期可见条数
     */
    private void assertCommentCount(int expected) {
        assertThat(jdbc.queryForObject("SELECT comment_count FROM blog_article WHERE article_id=1", Integer.class))
                .isEqualTo(expected);
    }

    /**
     * 先通过子项必须整批回滚。父子一起通过只通知直接父项，重试不重复发信。
     *
     * @param client 管理网页或手机
     */
    @ParameterizedTest
    @ValueSource(strings = {ADMIN, PHONE})
    void messageReview(String client) throws Exception {
        AdminTestSession session = login(client);
        check(review(session, MESSAGES, 1, "3", "2"), 409);
        assertThat(get(session, MESSAGES + "?status=0").path("total").stringValue()).isEqualTo("3");
        verifyNoInteractions(sender);
        check(review(session, MESSAGES, 1, "3", "2", "1"), 200);
        check(review(session, MESSAGES, 1, "2"), 200);
        await().untilAsserted(() -> verify(sender).send(any(SimpleMailMessage.class)));
        check(review(session, MESSAGES, 2, "1"), 200);
        check(write(session, MESSAGES + "/3/replies", REPLY), 409);
        check(write(session, MESSAGES + "?ids=2,999", null), 404);
        check(write(session, MESSAGES + "?ids=2,3", null), 200);
        assertThat(get(session, MESSAGES + "/1/conversation").path("total").stringValue()).isEqualTo("0");
        assertThat(get(session, MESSAGES + "?id=4").path("total").stringValue()).isEqualTo("1");
        verify(sender, times(1)).send(any(SimpleMailMessage.class));
    }

    /**
     * 私密回复以操作者署名，安全渲染，邮件和审计都没有原文。
     *
     * @param client 管理网页或手机
     */
    @ParameterizedTest
    @ValueSource(strings = {ADMIN, PHONE})
    void privateReply(String client) throws Exception {
        AdminTestSession session = login(client);
        String path = MESSAGES + "/1/replies";
        check(write(session, path, REPLY), 409);
        check(review(session, MESSAGES, 1, "1"), 200);
        JsonNode reply = check(write(session, path, REPLY), 201, "OK").path("data");
        assertThat(reply.path("isSecret").asInt()).isOne();
        assertThat(reply.path("isOwn").asBoolean()).isTrue();
        assertThat(reply.path("status").asInt()).isOne();
        assertThat(reply.path("notifyReply").asInt()).isOne();
        assertThat(reply.at("/author/userId").stringValue()).isEqualTo(session.getAccountId());
        assertThat(reply.path("htmlContent").stringValue()).contains("<strong>").doesNotContain("script");
        assertThat(reply.path("content").stringValue()).startsWith("**");
        assertThat(reply.has("userId")).isFalse();
        String id = reply.path("messageId").stringValue();
        assertThat(get(session, MESSAGES + "/" + id + "/conversation").at("/root/messageId").stringValue()).isEqualTo("1");
        ArgumentCaptor<SimpleMailMessage> mail = ArgumentCaptor.forClass(SimpleMailMessage.class);
        await().untilAsserted(() -> verify(sender).send(mail.capture()));
        assertThat(mail.getValue().getTo()).containsExactly("a@test.com");
        assertThat(mail.getValue().getText()).contains("登录").doesNotContain("私密文字", "悄悄话");
        await().untilAsserted(() -> assertThat(jdbc.queryForObject("""
                SELECT COUNT(*) FROM sys_operation_log WHERE user_id=? AND operation_target='blog:message'
                    AND operation_type='create' AND target_id=? AND permission_code='blog:message:review' AND result=1
                """, Integer.class, userId, Long.valueOf(id))).isOne());
        assertThat(jdbc.queryForList("SELECT operation_data FROM sys_operation_log WHERE user_id=?", userId)
                .toString()).doesNotContain("私密文字", "悄悄话", "script");
        jdbc.update("UPDATE blog_site_config SET config_value='{\"enabled\":false}'");
        check(write(session, path, REPLY), 409);
        check(review(session, MESSAGES, 2, "1"), 200);
    }

    /**
     * 工作台按 UTC 日统计全部站点，提醒跨日期且只取最新二十条。
     *
     * @param client 管理网页或手机
     */
    @ParameterizedTest
    @ValueSource(strings = {ADMIN, PHONE})
    void dashboardWindows(String client) throws Exception {
        AdminTestSession session = login(client);
        LocalDate date = LocalDate.now(ZoneOffset.UTC);
        jdbc.update("INSERT INTO blog_page_view VALUES(?, 'blog'),(?, 'home'),(?, 'cv'),(?, 'blog')",
                date.atTime(8, 0).minusNanos(1000000), date.atTime(8, 0),
                date.plusDays(1).atTime(7, 59), date.plusDays(1).atTime(8, 0));
        for (int id = 10; id <= 30; id++) {
            jdbc.update("INSERT INTO blog_comment(comment_id,article_id,user_id,content) VALUES(?,1,41,?)",
                    id, "🍂".repeat(181));
            jdbc.update("INSERT INTO blog_message(message_id,user_id,content,is_secret) VALUES(?,41,'保密',1)", id);
        }
        JsonNode dashboard = get(session, DASHBOARD);
        assertThat(dashboard.path("userId").stringValue()).isEqualTo(session.getAccountId());
        assertThat(dashboard.path("statisticsDate").stringValue()).isEqualTo(date.toString());
        assertThat(dashboard.path("pageViewCount").stringValue()).isEqualTo("2");
        assertThat(dashboard.path("pendingCommentCount").stringValue()).isEqualTo("24");
        assertThat(dashboard.path("pendingMessageCount").stringValue()).isEqualTo("24");
        for (String key : List.of("pendingComments", "pendingMessages")) {
            assertThat(dashboard.path(key).size()).isEqualTo(20);
            assertThat(dashboard.at("/" + key + "/0").size()).isEqualTo(2);
            assertThat(dashboard.at("/" + key + "/0/id").stringValue()).isEqualTo("30");
            assertThat(dashboard.at("/" + key + "/19/id").stringValue()).isEqualTo("11");
        }
        assertThat(dashboard.toString()).doesNotContain("保密", "avatar", "nickname");
        JsonNode messages = get(session, QUEUE + "message");
        assertThat(messages.at("/items/pageSize").asInt()).isEqualTo(20);
        assertThat(messages.at("/items/records/0/preview").isNull()).isTrue();
        assertThat(messages.at("/items/records/0/secret").asBoolean()).isTrue();
        assertThat(messages.toString()).doesNotContain("保密");
        JsonNode comments = get(session, QUEUE + "comment&pageSize=1");
        assertThat(comments.at("/items/records/0/preview").stringValue()).isEqualTo("🍂".repeat(180));
        assertThat(comments.at("/items/total").stringValue()).isEqualTo("24");
        assertThat(comments.path("canReview").asBoolean()).isTrue();
        assertThat(get(session, QUEUE + "message&page=3").at("/items/records").isEmpty()).isTrue();
    }

    /**
     * 将一项权限调至同账号的本人角色。
     *
     * @param permission 操作权限码
     */
    private void restrictToSelf(String permission) {
        jdbc.update("""
                UPDATE sys_role_permission SET role_id=2 WHERE role_id=1
                AND permission_id=(SELECT permission_id FROM sys_permission WHERE permission_code=?)
                """, permission);
    }

    /**
     * 后台入口、不同操作、文章作者和手机附加查询权各自生效。
     */
    @Test
    void intersectScopes() throws Exception {
        AdminTestSession phone = login(PHONE);
        AdminTestSession web = login(ADMIN);
        restrictToSelf("blog:comment:query");
        restrictToSelf("blog:comment:moderate");
        restrictToSelf("blog:message:review");
        restrictToSelf("blog:statistics:query");
        assertThat(get(phone, COMMENTS + "?id=5").path("records").isEmpty()).isTrue();
        check(authenticated(phone, COMMENTS + "/5/conversation"), 404);
        check(review(phone, COMMENTS, 1, "1", "5"), 404);
        check(write(web, COMMENTS + "?ids=1,5", null), 404);
        assertThat(get(phone, QUEUE + "comment").path("scope").stringValue()).isEqualTo("SELF");
        JsonNode dashboard = get(phone, DASHBOARD);
        assertThat(dashboard.path("pendingCommentCount").stringValue()).isEqualTo("2");
        assertThat(dashboard.path("commentReviewScope").stringValue()).isEqualTo("SELF");
        assertThat(dashboard.path("pageViewCount").isNull()).isTrue();
        assertThat(dashboard.path("pendingMessages").isNull()).isTrue();
        assertThat(get(phone, QUEUE + "message").path("canReview").asBoolean()).isFalse();
        check(review(web, MESSAGES, 1, "1"), 403);
        check(review(web, COMMENTS, 1, "5"), 200);
        jdbc.update("INSERT INTO sys_role_permission VALUES(1,40),(1,161)");
        assertThat(get(phone, COMMENTS + "?id=5").path("total").stringValue()).isEqualTo("1");
        restrictToSelf("blog:message:query");
        check(authenticated(web, MESSAGES), 403);
        check(authenticated(phone, QUEUE + "message"), 403);
        check(write(phone, MESSAGES + "/4/replies", REPLY), 403);
        check(review(phone, MESSAGES, 1, "1"), 403);
        check(review(web, MESSAGES, 1, "1"), 200);
        jdbc.update("UPDATE sys_permission SET status=0 WHERE permission_code='blog:comment:review'");
        check(review(web, COMMENTS, 1, "1"), 403);
        assertThat(get(phone, QUEUE + "comment").path("canReview").asBoolean()).isFalse();
        assertThat(get(web, DASHBOARD).path("pendingCommentCount").isNull()).isTrue();
        jdbc.update("UPDATE sys_permission SET status=0 WHERE permission_code='admin:access'");
        check(authenticated(phone, DASHBOARD), 403);
    }

    /**
     * 数字为零和权限不足是不同状态，跨文章的伪造父引用不返回其他正文。
     */
    @Test
    void emptyWindowsAndIsolation() throws Exception {
        AdminTestSession session = login(PHONE);
        jdbc.update("UPDATE blog_comment SET status=1");
        jdbc.update("UPDATE blog_message SET status=2");
        JsonNode dashboard = get(session, DASHBOARD);
        for (String key : List.of("pendingMessageCount", "pendingCommentCount", "pageViewCount")) {
            assertThat(dashboard.path(key).stringValue()).isEqualTo("0");
        }
        assertThat(dashboard.path("pendingMessages").isArray()).isTrue();
        assertThat(dashboard.path("pendingComments").isEmpty()).isTrue();
        jdbc.update("UPDATE blog_comment SET parent_id=5,root_id=5 WHERE comment_id=2");
        restrictToSelf("admin:access");
        check(authenticated(session, COMMENTS + "/2/conversation"), 404);
        assertThat(get(session, COMMENTS + "?id=2").at("/records/0/replyTarget").isNull()).isTrue();
        check(authenticated(session, MESSAGES), 403);
        check(write(session, MESSAGES + "?ids=1", null), 403);
        check(review(session, COMMENTS, 2, "5"), 404);
        check(write(session, COMMENTS + "?ids=1", null), 200);
        assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM blog_comment WHERE article_id=2", Integer.class)).isOne();
    }

    /**
     * 缺少凭据、换号和表单越界均不得写入。
     *
     * @param client 管理网页或手机
     */
    @ParameterizedTest
    @ValueSource(strings = {ADMIN, PHONE})
    void invalidRequests(String client) throws Exception {
        AdminTestSession session = login(client);
        check(builder(DASHBOARD).header("Origin", ADMIN), 401);
        check(authenticated(login(BLOG), DASHBOARD), 403);
        for (String path : List.of(COMMENTS, MESSAGES)) {
            check(authenticated(session, path + "?ids=1").DELETE(), 400);
            check(review(session, path, 1, "1").setHeader(EXPECTED, "99"), 409, "SESSION_ACCOUNT_CHANGED");
            for (String suffix : List.of("?parentId=1", "?status=3", "?page=0", "?page=100001", "?userId=00",
                    "/01/conversation", "/1/conversation?pageSize=51", "/1/conversation?page=0")) {
                check(authenticated(session, path + suffix), 400);
            }
            check(review(session, path, 0, "1"), 400);
            check(review(session, path, 1, "1", "1"), 400);
            check(review(session, path, 1), 400);
            check(write(session, path + "/status", "{\"ids\":[\"1\"],\"status\":\"1\"}"), 400);
            check(write(session, path + "?ids=1,1", null), 400);
            check(authenticated(session, path + "/999/conversation"), 404);
        }
        check(authenticated(session, COMMENTS + "?pageSize=51"), 400);
        check(authenticated(session, MESSAGES + "?pageSize=100"), 200);
        check(authenticated(session, MESSAGES + "?isSecret=2"), 400);
        check(authenticated(session, MESSAGES + "?begin=2024-01-01 00:00&end=2024-01-01 00:00"), 400);
        check(authenticated(session, MESSAGES + "?end=2024-02-30 00:00"), 400);
        check(authenticated(session, QUEUE + "comments"), 400);
        check(authenticated(session, QUEUE + "message&pageSize=51"), 400);
        for (String body : List.of(REPLY.replace("1", "2"), REPLY.replace("私密文字", "字".repeat(2001)),
                REPLY.replace("}", ",\"isSecret\":0}"), "{\"content\":\"  \",\"contentFormat\":0,\"notifyReply\":0}")) {
            check(write(session, MESSAGES + "/4/replies", body), 400);
        }
        assertThat(get(session, MESSAGES).path("total").stringValue()).isEqualTo("4");
    }

    /**
     * 留言审核读完目标后，由另一个事务驳回第二条留言。
     */
    public static class RejectMessageBeforeReview implements Trigger {

        private boolean rejected;

        /**
         * 原审核逐条更新，只触发一次驳回，并跳过竞争连接自己的自动提交语句。
         *
         * @param connection 触发更新的连接
         * @param oldRow 语句级触发器不读取旧值
         * @param newRow 语句级触发器不读取新值
         * @throws SQLException 竞争写入未成功驳回待审留言
         */
        @Override
        public void fire(Connection connection, Object[] oldRow, Object[] newRow) throws SQLException {
            if (rejected || connection.getAutoCommit()) {
                return;
            }
            ConcurrentDeleteTrigger.commitConcurrentChange(connection,
                    "UPDATE blog_message SET status=2 WHERE message_id=2 AND status=0");
            rejected = true;
        }
    }

    /**
     * 并发删除使整批评论回滚，缓存原值不变。
     */
    @Test
    void concurrentRemoval() throws Exception {
        AdminTestSession session = login(ADMIN);
        cacheManager.getCache("articleDetail").put("concurrent", "old");
        jdbc.execute("CREATE TRIGGER change_review BEFORE UPDATE ON blog_comment CALL \""
                + ConcurrentDeleteTrigger.class.getName() + "\"");
        try {
            check(review(session, COMMENTS, 1, "1", "2"), 404);
            assertThat(get(session, COMMENTS + "?id=1").at("/records/0/status").asInt()).isZero();
            assertThat(get(session, COMMENTS + "?id=2").path("records").isEmpty()).isTrue();
            assertThat(get(session, MESSAGES + "?id=2").at("/records/0/status").asInt()).isZero();
            assertThat(cacheManager.getCache("articleDetail").get("concurrent", String.class)).isEqualTo("old");
            assertCommentCount(0);
        } finally {
            jdbc.execute("DROP TRIGGER change_review");
            cacheManager.getCache("articleDetail").evict("concurrent");
        }
    }

    /**
     * 竞争事务先驳回第二条留言，原审核整批回滚，不能误报通过。
     */
    @Test
    void concurrentRejection() throws Exception {
        AdminTestSession session = login(PHONE);
        jdbc.execute("CREATE TRIGGER reject_review BEFORE UPDATE ON blog_message CALL \""
                + RejectMessageBeforeReview.class.getName() + "\"");
        try {
            check(review(session, MESSAGES, 1, "1", "2"), 409);
            assertThat(get(session, MESSAGES + "?id=1").at("/records/0/status").asInt()).isZero();
            assertThat(get(session, MESSAGES + "?id=2").at("/records/0/status").asInt()).isEqualTo(2);
            assertThat(get(session, COMMENTS + "?id=2").at("/records/0/status").asInt()).isZero();
            verifyNoInteractions(sender);
        } finally {
            jdbc.execute("DROP TRIGGER reject_review");
        }
    }

    /**
     * 两端同时通过同一条回复，只允许实际改变状态的一方投递。
     */
    @Test
    void concurrentApproval() throws Exception {
        AdminTestSession web = login(ADMIN);
        AdminTestSession phone = login(PHONE);
        check(review(web, MESSAGES, 1, "1"), 200);
        try (ExecutorService executor = Executors.newFixedThreadPool(2)) {
            Future<JsonNode> first = executor.submit(() -> check(review(web, MESSAGES, 1, "2"), 200, "OK"));
            Future<JsonNode> second = executor.submit(() -> check(review(phone, MESSAGES, 1, "2"), 200, "OK"));
            assertThat(first.get().path("data").isNull()).isTrue();
            assertThat(second.get().path("data").isNull()).isTrue();
        }
        await().untilAsserted(() -> verify(sender, times(1)).send(any(SimpleMailMessage.class)));
        assertThat(get(phone, MESSAGES + "?id=2").at("/records/0/status").asInt()).isOne();
    }

    /**
     * 同一批回复包含自己回复、拒收、不可见和失效订阅，只有最后一项应投递。
     */
    @Test
    void notificationEligibility() throws Exception {
        AdminTestSession session = login(PHONE);
        jdbc.execute("""
                INSERT INTO sys_user(user_id,email,status) VALUES
                    (51,'off@test.com',0),(52,'changed@test.com',1),(53,'out@test.com',1),(54,'new@test.com',1);
                INSERT INTO blog_rss_subscription VALUES
                    (42,'b@test.com',NOW(),1),(51,'off@test.com',NOW(),1),(52,'old@test.com',NOW(),1),
                    (53,'out@test.com',NOW(),2),(54,'new@test.com',null,1);
                UPDATE blog_message SET status=1 WHERE message_id IN (1,2);
                INSERT INTO blog_message(message_id,user_id,parent_id,root_id,content,is_secret,status,notify_reply) VALUES
                    (5,41,1,1,'自己回复',1,0,1),(6,41,null,null,'拒收',0,1,0),(7,42,6,6,'不发',0,0,1),
                    (8,51,null,null,'停用',0,1,1),(9,42,8,8,'不发',0,0,1),
                    (10,52,null,null,'换绑',0,1,1),(11,42,10,10,'不发',0,0,1),
                    (12,53,null,null,'退订',0,1,1),(13,42,12,12,'不发',0,0,1),
                    (14,54,null,null,'未确认',0,1,1),(15,42,14,14,'不发',0,0,1),
                    (16,42,1,1,'发给甲',1,0,1);
                """);
        check(review(session, MESSAGES, 1, "3", "5", "7", "9", "11", "13", "15", "16"), 200);
        ArgumentCaptor<SimpleMailMessage> mail = ArgumentCaptor.forClass(SimpleMailMessage.class);
        await().untilAsserted(() -> verify(sender).send(mail.capture()));
        assertThat(mail.getValue().getTo()).containsExactly("a@test.com");
        assertThat(mail.getValue().getText()).doesNotContain("发给甲");
    }

    /**
     * 第二个父链未通过时，第一条可通知的回复也回滚。投递故障不撤销已通过的回复。
     */
    @Test
    void notificationRollback() throws Exception {
        AdminTestSession session = login(ADMIN);
        jdbc.update("UPDATE blog_message SET status=1 WHERE message_id=1");
        jdbc.update("INSERT INTO blog_message(message_id,user_id,parent_id,root_id,content) VALUES(10,42,3,1,'新回复')");
        check(review(session, MESSAGES, 1, "2", "10"), 409);
        assertThat(get(session, MESSAGES + "?id=2").at("/records/0/status").asInt()).isZero();
        verifyNoInteractions(sender);
        doThrow(new IllegalStateException("模拟邮件失败")).when(sender).send(any(SimpleMailMessage.class));
        check(review(session, MESSAGES, 1, "2"), 200);
        await().untilAsserted(() -> verify(sender).send(any(SimpleMailMessage.class)));
        assertThat(get(session, MESSAGES + "?id=2").at("/records/0/status").asInt()).isOne();
    }

    /**
     * 验证批量上限、队列只读与删除权分离，以及同时来自不同角色的授权。
     */
    @Test
    void batchLimitsAndRevocation() throws Exception {
        AdminTestSession session = login(PHONE);
        String[] ids = IntStream.rangeClosed(1, 101).mapToObj(Integer::toString).toArray(String[]::new);
        for (String path : List.of(COMMENTS, MESSAGES)) {
            check(review(session, path, 1, ids), 400);
            check(write(session, path + "?ids=" + String.join(",", ids), null), 400);
            check(write(session, path + "/status", "{\"ids\":[1],\"status\":1}"), 400);
        }
        jdbc.update("UPDATE sys_permission SET status=0 WHERE permission_code LIKE '%:moderate'");
        check(write(session, COMMENTS + "?ids=1", null), 403);
        check(write(session, MESSAGES + "?ids=1", null), 403);
        restrictToSelf("blog:comment:review");
        check(review(session, COMMENTS, 1, "5"), 404);
        assertThat(get(session, QUEUE + "comment").path("scope").stringValue()).isEqualTo("SELF");
        jdbc.update("UPDATE sys_permission SET status=0 WHERE permission_code='blog:comment:query'");
        check(review(session, COMMENTS, 1, "1"), 403);
        check(authenticated(session, QUEUE + "comment"), 403);
        assertThat(get(session, DASHBOARD).path("pendingComments").isNull()).isTrue();
    }


    /** 留言展示表格、只读任务与网页链接，移除图片、事件、控件和非网页协议。 */
    @Test
    void cleansMarkdownReply() throws Exception {
        AdminTestSession session = login(ADMIN);
        String markdown = """
                | 标题 | 状态 |
                | --- | --- |
                | 内容 | 完成 |

                - [x] done
                - [ ] todo

                https://example.org/doc author@example.org [下载](ftp://example.org/file)
                <a href="https://actual.test/x">https://name.test/a</a> https://outside.test/
                <code>curl https://docs.test/</code>
                ![图片](https://img.test/image.png)
                <img src="https://img.test/raw.png" onerror="evil()">
                <input type="text" value="evil" onclick="evil()">
                <input type="checkbox" checked onchange="evil()">
                <a href="javascript:evil()">危险</a>
                """;
        String body = mapper.writeValueAsString(Map.of("content", markdown, "contentFormat", 1, "notifyReply", 0));
        JsonNode reply = check(write(session, MESSAGES + "/4/replies", body), 201, "OK").path("data");
        assertThat(reply.path("htmlContent").stringValue())
                .contains("<table>", "<th>标题</th>", "<td>完成</td>", "☑ done", "☐ todo",
                        "href=\"https://example.org/doc\"", "author@example.org")
                .contains("href=\"https://actual.test/x\"", "href=\"https://outside.test/\"",
                        "<code>curl https://docs.test/</code>")
                .doesNotContain("href=\"https://name.test/a\"")
                .doesNotContain("<input", "<img", "img.test", "evil", "javascript:", "ftp:", "mailto:", "onchange");
    }

    /**
     * 公开留言可用纯文本回复，作者和管理员标记按启用权限即时刷新。
     */
    @Test
    void displayGrants() throws Exception {
        AdminTestSession session = login(ADMIN);
        String path = MESSAGES + "/4/replies";
        String body = mapper.writeValueAsString(Map.of("content", "<b>内容</b>", "contentFormat", 0, "notifyReply", 0));
        JsonNode reply = check(write(session, path, body), 201, "OK").path("data");
        assertThat(reply.path("isSecret").asInt()).isZero();
        assertThat(reply.path("htmlContent").stringValue()).contains("&lt;b&gt;");
        assertThat(reply.path("siteAuthor").asBoolean()).isTrue();
        assertThat(reply.path("siteAdmin").asBoolean()).isTrue();
        String detail = MESSAGES + "?id=" + reply.path("messageId").stringValue();
        restrictToSelf("blog:message:review");
        jdbc.update("UPDATE sys_permission SET status=0 WHERE permission_code='blog:article:publish'");
        JsonNode current = get(session, detail).at("/records/0");
        assertThat(current.path("siteAuthor").asBoolean()).isFalse();
        assertThat(current.path("siteAdmin").asBoolean()).isFalse();
        assertThat(current.path("isOwn").asBoolean()).isTrue();
        check(write(session, path, body), 403);
    }

    /**
     * 在网页端已算出评论数、尚未写入文章时暂停，让手机端先提交审核。
     */
    public static class PauseFirstCommentCount implements Trigger {

        private static volatile CountDownLatch webCountReady;
        private static volatile CountDownLatch resumeWebWrite;

        /**
         * 只等待第一次更新文章的语句，手机端和后续复核写入直接通过。
         *
         * @param connection 正在更新文章的事务连接
         * @param oldRow 语句级触发器无旧值
         * @param newRow 语句级触发器无新值
         * @throws SQLException 等待手机端提交超时或线程中断
         */
        @Override
        public void fire(Connection connection, Object[] oldRow, Object[] newRow) throws SQLException {
            if (webCountReady.getCount() == 0) {
                return;
            }
            webCountReady.countDown();
            try {
                if (!resumeWebWrite.await(15, TimeUnit.SECONDS)) {
                    throw new SQLException("等待手机端提交评论审核超时");
                }
            } catch (InterruptedException ex) {
                Thread.currentThread().interrupt();
                throw new SQLException("等待手机端审核时被中断", ex);
            }
        }
    }

    /**
     * 网页端拿到旧计数后，手机端提交另一条评论。网页端复核后应计入两端通过的全部可见评论。
     *
     * @param separateRoots 是否把第二条评论及其后代移到独立的根下
     */
    @ParameterizedTest
    @ValueSource(booleans = {false, true})
    void concurrentCommentCounts(boolean separateRoots) throws Exception {
        if (separateRoots) {
            jdbc.update("UPDATE blog_comment SET parent_id=NULL, root_id=NULL WHERE comment_id=2");
            jdbc.update("UPDATE blog_comment SET root_id=2 WHERE comment_id=3");
        }
        AdminTestSession web = login(ADMIN);
        AdminTestSession phone = login(PHONE);

        // 1. 网页端先通过根评论，读到的计数还不含手机端即将通过的分支。
        PauseFirstCommentCount.webCountReady = new CountDownLatch(1);
        PauseFirstCommentCount.resumeWebWrite = new CountDownLatch(1);
        jdbc.execute("CREATE TRIGGER pause_count BEFORE UPDATE ON blog_article CALL \""
                + PauseFirstCommentCount.class.getName() + "\"");
        try (ExecutorService executor = Executors.newSingleThreadExecutor()) {
            Future<JsonNode> webResult = executor.submit(() ->
                    check(review(web, COMMENTS, 1, "1").timeout(Duration.ofSeconds(30)), 200, "OK"));
            try {
                assertThat(PauseFirstCommentCount.webCountReady.await(10, TimeUnit.SECONDS)).isTrue();

                // 2. 手机端看不到未提交的根评论，只有独立分支能提前计入文章。
                JsonNode phoneResult = check(review(phone, COMMENTS, 1, "2").timeout(Duration.ofSeconds(10)), 200, "OK");
                assertThat(phoneResult.path("data").isNull()).isTrue();
                assertCommentCount(separateRoots ? 2 : 0);
            } finally {
                PauseFirstCommentCount.resumeWebWrite.countDown();
            }
            assertThat(webResult.get(10, TimeUnit.SECONDS).path("data").isNull()).isTrue();
        } finally {
            jdbc.execute("DROP TRIGGER pause_count");
        }

        // 3. 网页端如果直接写回第一次统计的值，文章会少算两条评论。
        assertCommentCount(4);
        assertThat(get(phone, COMMENTS + "?status=1&articleId=1").path("total").stringValue()).isEqualTo("4");
        assertThat(get(web, DASHBOARD).path("pendingCommentCount").stringValue()).isEqualTo("1");
    }
}
