package com.xuan.controller.blog;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Primary;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.jdbc.Sql;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * 用固定首发边界、独立 Redis 和 H2 验证公开文章的真实 HTTP 行为。
 */
@EnabledIfEnvironmentVariable(named = "TEST_REDIS_PORT", matches = "[0-9]+")
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT, properties = {
        "app.sites.blog-base-url=https://blog.test", "app.sites.admin-base-url=https://admin.test",
        "spring.data.redis.host=127.0.0.1", "spring.data.redis.port=${TEST_REDIS_PORT}",
        "spring.data.redis.password=", "spring.data.redis.database=0",
        "spring.datasource.url=jdbc:h2:mem:publicarticles;MODE=MySQL;QUERY_STATISTICS=TRUE",
        "spring.datasource.username=sa", "spring.datasource.driver-class-name=org.h2.Driver",
        "spring.datasource.password=", "spring.datasource.druid.validation-query=SELECT 1"
})
@Sql("/sql/public-articles.sql")
class ArticleApiTest {

    /** 博客跨域来源。 */
    private static final String BLOG = "https://blog.test";

    /** 文章分页入口。 */
    private static final String ARTICLES = "/blog/articles";

    /** 导航入口。 */
    private static final String NAVIGATION = "/blog/navigation";

    /** 同时覆盖三个公开映射。 */
    private static final List<String> PATHS = List.of(ARTICLES, ARTICLES + "/Post", NAVIGATION);

    /** 随机端口的接口基址。 */
    private final String baseUrl;

    /** 测试数据与计数核对。 */
    private final JdbcTemplate jdbc;

    /** 真实响应解析器。 */
    private final JsonMapper jsonMapper;

    /** 仅用于模拟自动封禁的独立实例。 */
    private final StringRedisTemplate redis;

    /** 当前用例使用的客户端。 */
    private final HttpClient client = HttpClient.newHttpClient();

    /**
     * 绑定当前应用的随机端口和隔离数据源。
     *
     * @param port 测试服务器端口
     * @param jdbc 内存库访问对象
     * @param jsonMapper 应用 JSON 解析器
     * @param redis 独立测试实例
     */
    @Autowired
    ArticleApiTest(@LocalServerPort int port, JdbcTemplate jdbc, JsonMapper jsonMapper, StringRedisTemplate redis) {
        this.baseUrl = "http://127.0.0.1:" + port + "/api";
        this.jdbc = jdbc;
        this.jsonMapper = jsonMapper;
        this.redis = redis;
    }

    /** 固定数据库时钟以验证精确到毫秒的发布边界。 */
    @TestConfiguration(proxyBeanMethods = false)
    static class ArticleTimeConfig {

        /**
         * 固定为上海时间五月一日零点。
         *
         * @return 文章读取与采集共用的测试时钟
         */
        @Bean
        @Primary
        Clock articleClock() {
            return Clock.fixed(Instant.parse("2026-04-30T16:00:00Z"), ZoneId.of("Asia/Shanghai"));
        }
    }

    /** 每个用例只关闭自己创建的客户端。 */
    @AfterEach
    void closeClient() {
        client.close();
    }

    /** 置顶优先，时间相同按 ID 降序，整页只查一次标签，空页不查。 */
    @Test
    void pagesPublicArticlesAndFillsTagsInOneBatch() throws Exception {
        long before = countTagQueries();
        JsonNode page = get(ARTICLES + "?pageSize=100");
        assertThat(page.path("total").stringValue()).isEqualTo("12");
        assertThat(page.path("totalPages").stringValue()).isEqualTo("1");
        assertThat(page.path("page").isIntegralNumber()).isTrue();
        assertThat(page.path("pageSize").asInt()).isEqualTo(100);
        assertThat(articleIds(page.path("records"))).containsExactly(
                "12", "10", "21", "20", "19", "18", "17", "16", "15", "14", "13", "11");
        assertThat(countTagQueries()).isEqualTo(before + 1);
        assertThat(page.at("/records/1/category").isNull()).isTrue();
        assertThat(page.at("/records/11/category").isNull()).isTrue();
        assertThat(page.at("/records/11/tags").isEmpty()).isTrue();
        JsonNode article = page.at("/records/4");
        assertThat(article.propertyNames()).containsExactlyInAnyOrder("articleId", "title", "slug", "summary",
                "coverUrl", "author", "category", "tags", "articleType", "originalUrl", "isTop", "allowComment",
                "viewCount", "likeCount", "commentCount", "publishTime", "createTime", "updateTime");
        assertThat(article.path("author").propertyNames()).containsExactlyInAnyOrder("userId", "nickname", "avatar");
        assertThat(article.at("/author/userId").stringValue()).isEqualTo("1");
        assertThat(article.at("/author/avatar").stringValue()).isEqualTo("https://img.test/a");
        assertThat(article.path("category").propertyNames()).containsExactlyInAnyOrder(
                "categoryId", "categoryName", "slug", "description", "sortOrder");
        assertThat(article.at("/category/categoryId").stringValue()).isEqualTo("3");
        assertThat(article.at("/category/slug").stringValue()).isEqualTo("Cat");
        assertThat(article.at("/tags/0").propertyNames()).containsExactlyInAnyOrder("tagId", "tagName", "slug");
        assertThat(article.at("/tags/0/tagId").stringValue()).isEqualTo("7");
        assertThat(article.at("/tags/1/tagId").stringValue()).isEqualTo("8");
        assertThat(article.path("tags").size()).isEqualTo(2);
        assertThat(article.path("viewCount").stringValue()).isEqualTo("10");
        assertThat(article.path("likeCount").stringValue()).isEqualTo("2");
        assertThat(article.path("commentCount").stringValue()).isEqualTo("3");
        assertThat(article.path("isTop").isIntegralNumber()).isTrue();
        assertThat(article.path("publishTime").stringValue()).isEqualTo("2026-04-09 00:00");
        assertThat(get(ARTICLES + "?page=100000").path("records").isEmpty()).isTrue();
        assertThat(countTagQueries()).isEqualTo(before + 1);
        assertThat(get(ARTICLES).path("records").size()).isEqualTo(10);
        assertThat(articleIds(get(ARTICLES + "?page=2").path("records"))).containsExactly("13", "11");
        assertThat(totalViews()).isEqualTo(180);
    }

    /** 同维度二选一，跨维度取交集，关键词按字面匹配标题、摘要和正文。 */
    @Test
    void intersectsPublicArticleFilters() throws Exception {
        for (String filter : List.of("category=Cat&tagId=8", "categoryId=3&tag=only")) {
            JsonNode page = get(ARTICLES + "?" + filter + "&month=2026-04&authorId=1&keyword=FindMe");
            assertThat(page.path("total").stringValue()).isEqualTo("1");
            assertThat(articleIds(page.path("records"))).containsExactly("19");
            assertThat(page.at("/records/0/tags").size()).isEqualTo(2);
        }
        for (String filter : List.of("categoryId=2", "category=hidden", "category=cat", "tag=tag",
                "authorId=2&keyword=FindMe", "tagId=99", "categoryId=99", "tag=only&month=2026-05", "month=9999-12")) {
            assertThat(get(ARTICLES + "?" + filter).path("total").stringValue()).as(filter).isEqualTo("0");
        }
        assertThat(get(ARTICLES + "?keyword=Top").at("/records/0/articleId").stringValue()).isEqualTo("12");
        assertThat(get(ARTICLES + "?keyword=Summary").at("/records/0/articleId").stringValue()).isEqualTo("18");
        assertThat(get(ARTICLES + "?keyword=%25_").path("total").stringValue()).isEqualTo("1");
        assertThat(get(ARTICLES + "?month=2026-04").path("total").stringValue()).isEqualTo("9");
        assertThat(articleIds(get(ARTICLES + "?month=2026-05").path("records"))).containsExactly("21", "20");
    }

    /** 冲突条件、非法主键、月份、别名和分页参数返回输入错误。 */
    @Test
    void rejectsInvalidArticleFilters() throws Exception {
        for (String filter : List.of("category=Cat&categoryId=3", "tag=Tag&tagId=7", "tag=", "category=A--B",
                "categoryId=01", "tagId=9223372036854775808", "authorId=0", "month=2026-13", "month=2026-00",
                "month=2026-1", "month=", "page=0", "page=100001", "pageSize=0", "pageSize=101", "keyword=%20")) {
            check(request(ARTICLES + "?" + filter), 400);
        }
        check(request(ARTICLES + "/bad--slug"), 400);
        assertThat(totalViews()).isEqualTo(180);
    }

    /** 导航包含空项，隐藏分类不展示，公开文章仍参与标签计数。 */
    @Test
    void countsOnlyPublicArticlesInNavigation() throws Exception {
        JsonNode navigation = get(NAVIGATION);
        assertThat(navigation.path("categories").size()).isEqualTo(3);
        assertThat(navigation.at("/categories/0/categoryId").stringValue()).isEqualTo("5");
        assertThat(navigation.at("/categories/0/articleCount").stringValue()).isEqualTo("0");
        assertThat(navigation.at("/categories/1/categoryId").stringValue()).isEqualTo("3");
        assertThat(navigation.at("/categories/1/articleCount").stringValue()).isEqualTo("9");
        assertThat(navigation.at("/categories/2/articleCount").stringValue()).isEqualTo("1");
        assertThat(navigation.path("tags").size()).isEqualTo(3);
        assertThat(navigation.at("/tags/0/tagId").stringValue()).isEqualTo("7");
        assertThat(navigation.at("/tags/0/articleCount").stringValue()).isEqualTo("11");
        assertThat(navigation.at("/tags/1/articleCount").stringValue()).isEqualTo("2");
        assertThat(navigation.at("/tags/2/articleCount").stringValue()).isEqualTo("0");
        assertThat(navigation.toString()).doesNotContain("status", "hidden", "createTime");
        jdbc.update("UPDATE blog_category SET status=0 WHERE category_id=3");
        assertThat(get(NAVIGATION).path("categories").size()).isEqualTo(2);
        assertThat(get(ARTICLES + "?category=Cat").path("records").isEmpty()).isTrue();
        jdbc.update("DELETE FROM blog_tag");
        jdbc.update("DELETE FROM blog_category");
        assertThat(get(NAVIGATION).toString()).isEqualTo("{\"categories\":[],\"tags\":[]}");
        assertThat(totalViews()).isEqualTo(180);
    }

    /** 不可见、大小写不符和不存在都返回业务 404，恰好到时立即可读。 */
    @Test
    void hidesUnavailableArticlesWithoutCountingViews() throws Exception {
        for (String slug : List.of("draft", "offline", "private", "trash", "future", "undated", "post", "absent")) {
            check(request(ARTICLES + "/" + slug), 404);
        }
        assertThat(totalViews()).isEqualTo(180);
        JsonNode article = get(ARTICLES + "/now");
        assertThat(article.path("viewCount").stringValue()).isEqualTo("11");
        assertThat(article.at("/prevArticle/articleId").stringValue()).isEqualTo("19");
        assertThat(article.at("/nextArticle/articleId").stringValue()).isEqualTo("21");
        jdbc.update("UPDATE blog_article SET status=2 WHERE article_id=20");
        check(request(ARTICLES + "/now"), 404);
        assertThat(totalViews()).isEqualTo(181);
    }

    /** 同一时间按 ID 取相邻项，忽略置顶，推荐只有当前展示分类的其他公开文章。 */
    @Test
    void readsChronologicalNeighborsAndSixRelatedArticles() throws Exception {
        JsonNode article = get(ARTICLES + "/Post");
        assertThat(article.at("/prevArticle/articleId").stringValue()).isEqualTo("18");
        assertThat(article.at("/nextArticle/articleId").stringValue()).isEqualTo("20");
        assertThat(article.path("prevArticle").propertyNames()).containsExactlyInAnyOrder("articleId", "title", "slug");
        assertThat(articleIds(article.path("relatedArticles"))).containsExactly("20", "18", "17", "16", "15", "14");
        assertThat(article.at("/relatedArticles/0").propertyNames()).containsExactlyInAnyOrder("articleId", "title", "slug");
        assertThat(article.path("markdownContent").stringValue()).isEqualTo("FindMe");
        assertThat(article.path("updateTime").stringValue()).isEqualTo("2026-04-11 10:30");
        assertThat(article.path("tags").size()).isEqualTo(2);
        assertThat(article.path("likeCount").stringValue()).isEqualTo("2");
        assertThat(article.toString()).doesNotContain("liked", "email", "deletedAt", "authorId", "visibility", "status");
        JsonNode first = get(ARTICLES + "/hidden-post");
        assertThat(first.path("prevArticle").isNull()).isTrue();
        assertThat(first.path("category").isNull()).isTrue();
        assertThat(first.path("relatedArticles").isEmpty()).isTrue();
        assertThat(get(ARTICLES + "/missing-post").path("category").isNull()).isTrue();
        assertThat(get(ARTICLES + "/last").path("nextArticle").isNull()).isTrue();
    }

    /** 链接仅统计文字，行内代码可见，围栏与缩进代码块忽略，阅读时长向上取整。 */
    @Test
    void countsVisibleMarkdownWordsAndRoundsMinutesUp() throws Exception {
        String markdown = """
                # 中**文** Test123 [标题](https://link.test/hidden) `inline42`
                <https://link.test/hidden> https://link.test/hidden

                    ignore this 代码

                ~~~java
                ignore this 代码
                ~~~
                """;
        jdbc.update("UPDATE blog_article_content SET markdown_content=? WHERE article_id=19", markdown);
        assertThat(get(ARTICLES + "/Post").path("wordCount").stringValue()).isEqualTo("6");
        for (int words : List.of(0, 1, 300, 301, 600, 601)) {
            jdbc.update("UPDATE blog_article_content SET markdown_content=? WHERE article_id=19", "字".repeat(words));
            JsonNode article = get(ARTICLES + "/Post");
            assertThat(article.path("wordCount").stringValue()).isEqualTo(String.valueOf(words));
            assertThat(article.path("readingMinutes").isIntegralNumber()).isTrue();
            assertThat(article.path("readingMinutes").asInt()).isEqualTo(Math.max(1, (words + 299) / 300));
        }
    }

    /** 自动链接中的中文路径与邮箱均为地址，普通链接只计可见标题。 */
    @Test
    void excludesAutomaticLinkAddressesFromWordCount() throws Exception {
        String markdown = "<https://blog.test/文章> <author@example.com> [阅读说明](https://blog.test/说明)";
        jdbc.update("UPDATE blog_article_content SET markdown_content=? WHERE article_id=19", markdown);
        assertThat(get(ARTICLES + "/Post").path("wordCount").stringValue()).isEqualTo("4");
    }

    /** 同步发起多次真实读取，响应各有独立的累计值，数据库不丢失递增。 */
    @Test
    void incrementsConcurrentArticleViewsAtomically() throws Exception {
        int readers = 12;
        CountDownLatch ready = new CountDownLatch(readers);
        CountDownLatch start = new CountDownLatch(1);
        try (ExecutorService executor = Executors.newVirtualThreadPerTaskExecutor()) {
            List<Future<String>> views = new ArrayList<>();
            for (int index = 0; index < readers; index++) {
                views.add(executor.submit(() -> {
                    ready.countDown();
                    assertThat(start.await(10, TimeUnit.SECONDS)).isTrue();
                    return get(ARTICLES + "/Post").path("viewCount").stringValue();
                }));
            }
            assertThat(ready.await(10, TimeUnit.SECONDS)).isTrue();
            start.countDown();
            List<String> counts = new ArrayList<>();
            for (Future<String> view : views) {
                counts.add(view.get(20, TimeUnit.SECONDS));
            }
            assertThat(counts).doesNotHaveDuplicates().contains("11", "22");
        }
        assertThat(totalViews()).isEqualTo(180 + readers);
    }

    /** 用独立 H2 模拟递增之后正文查询失败，确认请求返回 500 且事务回滚。 */
    @Test
    void rollsBackArticleViews() throws Exception {
        jdbc.execute("ALTER TABLE blog_article_content RENAME TO unavailable_content");
        try {
            check(request(ARTICLES + "/Post"), 500);
        } finally {
            jdbc.execute("ALTER TABLE unavailable_content RENAME TO blog_article_content");
        }
        assertThat(totalViews()).isEqualTo(180);
        assertThat(get(ARTICLES + "/Post").path("viewCount").stringValue()).isEqualTo("11");
    }

    /** HEAD、列表、尚未开放的点赞子路径和实际 PV 采集均不增加阅读量。 */
    @Test
    void separatesPageViewsFromArticleReads() throws Exception {
        HttpRequest probe = HttpRequest.newBuilder(URI.create(baseUrl + ARTICLES + "/Post"))
                .method("HEAD", HttpRequest.BodyPublishers.noBody()).build();
        HttpResponse<String> head = client.send(probe, HttpResponse.BodyHandlers.ofString());
        assertThat(head.statusCode()).isEqualTo(200);
        get(ARTICLES);
        check(request(ARTICLES + "/19/like"), 403);
        String body = """
                {"siteCode":"blog","pagePath":"/articles/now","fingerprint":"public-article-2026",
                 "articleId":"20","pageTitle":null,"referer":null}
                """;
        check(request("/analytics/page-views").header("Content-Type", "application/json")
                .POST(HttpRequest.BodyPublishers.ofString(body)), 200);
        check(request("/analytics/page-views").header("Content-Type", "application/json")
                .POST(HttpRequest.BodyPublishers.ofString(body.replace("/now", "/future"))), 404);
        assertThat(jdbc.queryForObject("SELECT article_id FROM blog_page_view", Long.class)).isEqualTo(20L);
        assertThat(totalViews()).isEqualTo(180);
    }

    /** 只允许博客站 GET 跨域，旧会话不参与读取，预检、拒绝及其他受保护路径不累计。 */
    @Test
    void restrictsArticleCorsAndIgnoresOldSessions() throws Exception {
        for (String path : PATHS) {
            HttpResponse<String> preflight = preflight(path, "GET", "Content-Type");
            assertThat(preflight.statusCode()).isEqualTo(200);
            assertThat(preflight.headers().firstValue("Access-Control-Allow-Origin")).contains(BLOG);
            assertThat(preflight.headers().firstValue("Access-Control-Allow-Methods")).contains("GET");
            assertThat(preflight(path, "POST", "Content-Type").statusCode()).isEqualTo(403);
            assertThat(preflight(path, "GET", "Authorization").statusCode()).isEqualTo(403);
            check(HttpRequest.newBuilder(URI.create(baseUrl + path)).header("Origin", "https://admin.test"), 403);
            check(request(path).header("Cookie", "__Host-dl-blog-session=expired")
                    .header("X-Expected-User-Id", "999"), 200);
        }
        assertThat(preflight(ARTICLES + "/19/like", "GET", "Content-Type").statusCode()).isEqualTo(403);
        check(request("/me"), 401);
        assertThat(totalViews()).isEqualTo(181);
    }

    /** 手动和自动封禁均拒绝三条读取路径，预检仍可完成。 */
    @Test
    void checksManualAndAutomaticArticleBlocks() throws Exception {
        jdbc.update("INSERT INTO blog_visitor(is_blocked,blocked_ip_address) VALUES(1,'127.0.0.1')");
        for (String path : PATHS) {
            check(request(path), 403);
            assertThat(preflight(path, "GET", "Content-Type").statusCode()).isEqualTo(200);
        }
        jdbc.update("DELETE FROM blog_visitor");
        String key = "drifting-leaves:security:blocked:127.0.0.1";
        redis.opsForValue().set(key, "1", Duration.ofMinutes(1));
        try {
            for (String path : PATHS) {
                check(request(path), 403);
            }
        } finally {
            redis.delete(key);
        }
        assertThat(totalViews()).isEqualTo(180);
    }

    /**
     * 检查 H2 实际执行的标签批量查询次数。
     *
     * @return 本测试库的累计批量查询次数
     */
    private long countTagQueries() {
        return jdbc.queryForObject("""
                SELECT COALESCE(SUM(execution_count),0) FROM information_schema.query_statistics
                WHERE sql_statement LIKE ?
                """, Long.class, "%FROM blog_article_tag article_tag%");
    }

    /**
     * 汇总数据集中的阅读量。
     *
     * @return 包括不可见文章在内的阅读量总和
     */
    private long totalViews() {
        return jdbc.queryForObject("SELECT SUM(view_count) FROM blog_article", Long.class);
    }

    /**
     * 按响应顺序读取文章 ID。
     *
     * @param articles 文章列表或推荐
     * @return 按接口约定返回的字符串 ID
     */
    private List<String> articleIds(JsonNode articles) {
        return articles.values().stream().map(article -> article.path("articleId").stringValue()).toList();
    }

    /**
     * 构造博客跨域请求。
     *
     * @param path 接口相对路径
     * @return 含来源的请求构造器
     */
    private HttpRequest.Builder request(String path) {
        return HttpRequest.newBuilder(URI.create(baseUrl + path)).header("Origin", BLOG);
    }

    /**
     * 发送真实跨域预检。
     *
     * @param path 预检路径
     * @param method 目标方法
     * @param header 申请的请求头
     * @return 未解析的预检响应
     */
    private HttpResponse<String> preflight(String path, String method, String header) throws Exception {
        return client.send(request(path).header("Access-Control-Request-Method", method)
                .header("Access-Control-Request-Headers", header)
                .method("OPTIONS", HttpRequest.BodyPublishers.noBody()).build(), HttpResponse.BodyHandlers.ofString());
    }

    /**
     * 读取一项公开数据。
     *
     * @param path 接口路径
     * @return 成功响应的数据字段
     */
    private JsonNode get(String path) throws Exception {
        return check(request(path), 200);
    }

    /**
     * 核对真实 HTTP 状态与统一 JSON 响应。
     *
     * @param request 已构造的请求
     * @param status 期望状态
     * @return 业务数据，失败时为 JSON 空值
     */
    private JsonNode check(HttpRequest.Builder request, int status) throws Exception {
        HttpResponse<String> response = client.send(request.build(), HttpResponse.BodyHandlers.ofString());
        assertThat(response.statusCode()).as("%s %s", response.uri(), response.body()).isEqualTo(status);
        JsonNode result = jsonMapper.readTree(response.body());
        if (status == 200) {
            assertThat(result.path("code").stringValue()).isEqualTo("OK");
            assertThat(response.headers().firstValue("Cache-Control")).contains("no-store");
            assertThat(response.headers().firstValue("Access-Control-Allow-Origin")).contains(BLOG);
        } else {
            assertThat(result.path("data").isNull()).isTrue();
        }
        return result.path("data");
    }
}
