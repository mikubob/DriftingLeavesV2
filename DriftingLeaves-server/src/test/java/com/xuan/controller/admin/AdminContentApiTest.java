package com.xuan.controller.admin;

import com.xuan.entity.article.BlogArticleContent;
import com.xuan.mapper.article.ArticleContentMapper;
import com.xuan.mapper.article.ArticleMapper;
import org.apache.ibatis.session.ResultHandler;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.mockito.ArgumentMatchers;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.cache.Cache;
import org.springframework.cache.CacheManager;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.mail.SimpleMailMessage;
import org.springframework.test.context.TestPropertySource;
import org.springframework.test.context.bean.override.mockito.MockitoSpyBean;
import org.springframework.transaction.support.TransactionTemplate;
import tools.jackson.databind.JsonNode;

import javax.imageio.ImageIO;
import java.awt.image.BufferedImage;
import java.io.ByteArrayOutputStream;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.file.Files;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;

import static org.assertj.core.api.Assertions.assertThat;
import static org.awaitility.Awaitility.await;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.clearInvocations;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;

/**
 * 使用隔离内存库、临时文件、邮件替身及真实双端 HTTP 会话验证内容管理。
 */
@EnabledIfEnvironmentVariable(named = "TEST_REDIS_PORT", matches = "[0-9]+")
@TestPropertySource(properties = "spring.datasource.url=jdbc:h2:mem:content;MODE=MySQL")
class AdminContentApiTest extends AdminFileApiSupport {

    private static final String ARTICLES = "/admin/articles";
    private static final String MUSIC = "/admin/music";
    private static final String RSS = "/admin/subscriptions";
    private static final String POST = """
            {"title":"文章","slug":"post","summary":"摘要","coverUrl":null,"markdownContent":"正文",
             "categoryId":"3","tagIds":["5","6"],"articleType":1,"originalUrl":null,
             "visibility":1,"isTop":0,"allowComment":1}
            """;
    private static final String TRACK = """
            {"title":"曲名","audioUrl":"https://audio.test/track.mp3","sortOrder":3,"status":1}
            """;

    @Autowired
    private CacheManager cacheManager;

    @Autowired
    private TransactionTemplate transactionTemplate;

    @MockitoSpyBean private ArticleMapper articleMapper;
    @MockitoSpyBean private ArticleContentMapper articleContentMapper;

    /**
     * 在文件用例的最小表基础上补齐文章、订阅与曲库字段。
     *
     * @param jdbc 本类独立的 H2 数据源
     */
    @BeforeAll
    static void contentTables(@Autowired JdbcTemplate jdbc) {
        jdbc.execute("""
                DROP TABLE blog_article;
                CREATE TABLE blog_article(article_id BIGINT AUTO_INCREMENT PRIMARY KEY, author_id BIGINT,
                    category_id BIGINT, title VARCHAR(200), slug VARCHAR(200), summary VARCHAR, cover_url VARCHAR,
                    article_type INT, original_url VARCHAR, status INT, visibility INT, is_top INT, allow_comment INT,
                    view_count BIGINT DEFAULT 0, comment_count BIGINT DEFAULT 0, publish_time TIMESTAMP(3),
                    deleted_at TIMESTAMP(3), create_time TIMESTAMP(3), update_time TIMESTAMP(3));
                CREATE UNIQUE INDEX uk_article_slug ON blog_article(slug);
                CREATE TABLE blog_article_content(article_id BIGINT PRIMARY KEY, markdown_content LONGTEXT,
                    html_content LONGTEXT, update_time TIMESTAMP(3), CHECK(markdown_content <> '模拟写入失败'));
                CREATE TABLE blog_article_like(article_id BIGINT,user_id BIGINT,PRIMARY KEY(article_id,user_id));
                CREATE TABLE blog_article_tag(article_id BIGINT,tag_id BIGINT,PRIMARY KEY(article_id,tag_id));
                CREATE TABLE blog_category(category_id BIGINT PRIMARY KEY,category_name VARCHAR,slug VARCHAR,
                    description VARCHAR,sort_order INT,status INT,create_time TIMESTAMP,update_time TIMESTAMP);
                CREATE TABLE blog_tag(tag_id BIGINT PRIMARY KEY,tag_name VARCHAR,slug VARCHAR,
                    create_time TIMESTAMP,update_time TIMESTAMP);
                INSERT INTO blog_category VALUES(3,'隐藏分类','hidden',null,0,0,NOW(),NOW());
                INSERT INTO blog_tag VALUES(5,'甲','a',NOW(),NOW()),(6,'乙','b',NOW(),NOW());
                ALTER TABLE blog_comment ADD (article_id BIGINT, parent_id BIGINT);
                CREATE TABLE blog_page_view(article_id BIGINT, visitor_id BIGINT);
                CREATE TABLE blog_rss_subscription(subscription_id BIGINT PRIMARY KEY,user_id BIGINT UNIQUE,
                    email VARCHAR,status INT,verified_at TIMESTAMP,subscribe_time TIMESTAMP,unsubscribe_time TIMESTAMP,
                    create_time TIMESTAMP DEFAULT NOW(),update_time TIMESTAMP DEFAULT NOW(),
                    occupied VARCHAR AS (CASE WHEN status IN (0,1) THEN email END));
                CREATE UNIQUE INDEX uk_rss_email ON blog_rss_subscription(occupied);
                """);
    }

    /**
     * 自定义角色取得各项全站权限，订阅样本包括停用、换绑、退订和待验证。
     */
    @BeforeEach
    void seedContent() {
        jdbc.execute("""
                DELETE FROM blog_article; DELETE FROM blog_article_tag; DELETE FROM blog_article_content;
                DELETE FROM blog_article_like; DELETE FROM blog_comment; DELETE FROM blog_page_view;
                DELETE FROM blog_rss_subscription; DELETE FROM sys_user WHERE user_id BETWEEN 41 AND 46;
                INSERT INTO sys_role_permission SELECT 1,permission_id FROM sys_permission
                    WHERE permission_code LIKE 'blog:article:%' OR permission_code LIKE 'blog:music:%'
                       OR permission_code LIKE 'blog:rss:%';
                INSERT INTO sys_user(user_id,email,status) VALUES(41,'a@test.com',1),(42,'b@test.com',0),
                    (43,'new@test.com',1),(44,'c@test.com',1),(45,'d@test.com',1),(46,'e@test.com',1);
                INSERT INTO blog_rss_subscription(subscription_id,user_id,email,status,verified_at,subscribe_time,unsubscribe_time)
                    VALUES(1,41,'a@test.com',1,NOW(),NOW(),null),(2,42,'b@test.com',1,NOW(),NOW(),null),
                    (3,43,'old@test.com',1,NOW(),NOW(),null),(4,44,'c@test.com',2,NOW(),NOW(),NOW()),
                    (5,45,'d@test.com',0,null,null,null),(6,46,'e@test.com',2,null,null,NOW());
                """);
    }

    /**
     * 统一附上换号保护和请求体。
     *
     * @param session 登录会话
     * @param path 管理路径
     * @param method HTTP 方法
     * @param body 表单，删除时为空
     * @return 可继续修改请求头的请求
     */
    private HttpRequest.Builder buildWriteRequest(AdminTestSession session, String path, String method, String body) {
        return authenticated(session, path)
                .header(EXPECTED, session.getAccountId())
                .header("Content-Type", "application/json")
                .method(method, body == null ? HttpRequest.BodyPublishers.noBody() : HttpRequest.BodyPublishers.ofString(body));
    }

    /**
     * 新增后取得服务端分配的字符串 ID。
     *
     * @param session 登录会话
     * @param path 新增路径
     * @param body 完整表单
     * @return 文章或曲目 ID
     */
    private String addArticleOrTrack(AdminTestSession session, String path, String body) throws Exception {
        return check(buildWriteRequest(session, path, "POST", body), 201, "OK")
                .at(ARTICLES.equals(path) ? "/data/articleId" : "/data/musicId").stringValue();
    }

    /**
     * 提交选中的 ID 和统一状态。
     *
     * @param ids 逗号分隔的 ID
     * @param status 目标状态
     * @return 批量表单
     */
    private String buildStatusBody(String ids, int status) {
        return "{\"ids\":[\"" + ids.replace(",", "\",\"") + "\"],\"status\":" + status + "}";
    }

    /**
     * 两端都能筛选、退订和重新激活。未验证、已换绑、停用和并发占用都不能代确认。
     *
     * @param client 管理网页或 Android
     */
    @ParameterizedTest
    @ValueSource(strings = {ADMIN, PHONE})
    void subscriptions(String client) throws Exception {
        AdminTestSession session = login(client);
        JsonNode page = get(session, RSS + "?id=4&userId=44&email=C%40&status=2");
        assertThat(page.at("/records/0/subscriptionId").stringValue()).isEqualTo("4");
        assertThat(page.path("total").stringValue()).isEqualTo("1");
        for (String invalid : List.of("2", "3", "5", "6")) {
            check(buildWriteRequest(session, RSS + "/status", "PUT", buildStatusBody("4," + invalid, 1)), 409);
        }
        check(buildWriteRequest(session, RSS + "/status", "PUT", buildStatusBody("4", 0)), 400);
        assertThat(get(session, RSS + "?id=4").at("/records/0/status").intValue()).isEqualTo(2);
        jdbc.update("UPDATE blog_rss_subscription SET email='c@test.com' WHERE subscription_id=5");
        check(buildWriteRequest(session, RSS + "/status", "PUT", buildStatusBody("4", 1)), 409, "UNIQUE_CONFLICT");
        check(buildWriteRequest(session, RSS + "/status", "PUT", buildStatusBody("5", 2)), 200);
        check(buildWriteRequest(session, RSS + "/status", "PUT", buildStatusBody("4", 1)), 200);
        assertThat(get(session, RSS + "?id=4").at("/records/0/unsubscribeTime").isNull()).isTrue();
        check(buildWriteRequest(session, RSS + "/status", "PUT", buildStatusBody("1,4", 2)), 200);
        check(buildWriteRequest(session, RSS + "?ids=1,99", "DELETE", null), 404);
        check(buildWriteRequest(session, RSS + "?ids=1,4", "DELETE", null), 200);
        assertThat(get(session, RSS + "?id=1").path("records").isEmpty()).isTrue();
        verifyNoInteractions(sender);
    }

    /**
     * 分别按作者、分类和标签筛选时，超过双精度整数精确范围的相邻 ID 不能命中同一篇文章。
     */
    @Test
    void filtersLargeArticleIds() throws Exception {
        AdminTestSession session = login(ADMIN);
        long firstId = 9_007_199_254_740_992L;
        long secondId = firstId + 1;
        jdbc.update("""
                INSERT INTO blog_article(article_id, author_id, category_id, title, slug)
                VALUES (11, ?, ?, '第一篇', 'first'), (12, ?, ?, '第二篇', 'second')
                """, firstId, firstId, secondId, secondId);
        jdbc.update("INSERT INTO blog_article_tag VALUES (11, ?), (12, ?)", firstId, secondId);

        for (String filter : List.of("authorId", "categoryId", "tagId")) {
            JsonNode page = get(session, ARTICLES + "?" + filter + "=" + secondId);
            assertThat(page.path("total").stringValue()).as(filter).isEqualTo("1");
            assertThat(page.at("/records/0/articleId").stringValue()).as(filter).isEqualTo("12");
        }
    }

    /**
     * 订阅、账号和曲目 ID 以字符串提交，分页总数和返回主键都应精确匹配。
     */
    @Test
    void filtersLargeContentIds() throws Exception {
        AdminTestSession session = login(ADMIN);
        long firstId = 9_007_199_254_740_992L;
        long secondId = firstId + 1;
        jdbc.update("UPDATE blog_rss_subscription SET subscription_id=?, user_id=? WHERE subscription_id=1",
                firstId, firstId);
        jdbc.update("UPDATE blog_rss_subscription SET subscription_id=?, user_id=? WHERE subscription_id=2",
                secondId, secondId);
        jdbc.update("INSERT INTO blog_music(title) VALUES ('第一首'), ('第二首')");
        jdbc.update("UPDATE blog_music SET music_id=? WHERE title='第一首'", firstId);
        jdbc.update("UPDATE blog_music SET music_id=? WHERE title='第二首'", secondId);

        for (String filter : List.of("id", "userId")) {
            JsonNode page = get(session, RSS + "?" + filter + "=" + secondId);
            assertThat(page.path("total").stringValue()).as(filter).isEqualTo("1");
            assertThat(page.at("/records/0/subscriptionId").stringValue()).as(filter).isEqualTo(Long.toString(secondId));
        }
        JsonNode musicPage = get(session, MUSIC + "?id=" + secondId);
        assertThat(musicPage.path("total").stringValue()).isEqualTo("1");
        assertThat(musicPage.at("/records/0/musicId").stringValue()).isEqualTo(Long.toString(secondId));
    }

    /**
     * 查询结果保留隐藏分类，两个标签和两个点赞不扩大分页。
     *
     * @param client 管理网页或 Android
     */
    @ParameterizedTest
    @ValueSource(strings = {ADMIN, PHONE})
    void articleEditor(String client) throws Exception {
        AdminTestSession session = login(client);
        String articleId = addArticleOrTrack(session, ARTICLES, POST);
        jdbc.update("INSERT INTO blog_article_like VALUES(?,41),(?,42)", articleId, articleId);
        JsonNode page = get(session, ARTICLES + "?tagId=6&categoryId=3&keyword=正文&status=0&visibility=1");
        JsonNode articleRow = page.at("/records/0");
        assertThat(articleRow.has("markdownContent")).isFalse();
        assertThat(articleRow.at("/category/categoryId").stringValue()).isEqualTo("3");
        assertThat(articleRow.at("/category/status").intValue()).isZero();
        assertThat(articleRow.at("/author/userId").stringValue()).isEqualTo(session.getAccountId());
        assertThat(articleRow.path("likeCount").stringValue()).isEqualTo("2");
        assertThat(articleRow.path("tags").size()).isEqualTo(2);
        assertThat(articleRow.at("/tags/0/tagId").stringValue()).isEqualTo("5");
        assertThat(articleRow.at("/tags/1/tagId").stringValue()).isEqualTo("6");
        assertThat(page.path("total").stringValue()).isEqualTo("1");
        String path = ARTICLES + "/" + articleId;
        assertThat(get(session, path).at("/tagIds/0").stringValue()).isEqualTo("5");
        check(buildWriteRequest(session, path, "PUT", POST.replace("[\"5\",\"6\"]", "[]")), 200);
        assertThat(get(session, path).path("tags").isEmpty()).isTrue();
        check(buildWriteRequest(session, ARTICLES + "/status", "PUT", buildStatusBody(articleId, 1)), 200);
        await().untilAsserted(() -> verify(sender).send(any(SimpleMailMessage.class)));
        assertThat(get(session, path).path("publishTime").isTextual()).isTrue();
    }

    /**
     * 全量顺序含隐藏曲目，两端都可重排并移出曲库。
     *
     * @param client 管理网页或 Android
     */
    @ParameterizedTest
    @ValueSource(strings = {ADMIN, PHONE})
    void musicOrder(String client) throws Exception {
        AdminTestSession session = login(client);
        String musicId = addArticleOrTrack(session, MUSIC, TRACK);
        String secondMusicId = addArticleOrTrack(session, MUSIC, TRACK.replace("曲名", "另一个"));
        check(buildWriteRequest(session, MUSIC + "/status", "PUT", buildStatusBody(musicId, 0)), 200);
        assertThat(get(session, MUSIC + "/order").size()).isEqualTo(2);
        check(buildWriteRequest(session, MUSIC + "/order", "PUT", "{\"ids\":[\"" + secondMusicId + "\"]}"), 400);
        String order = "{\"ids\":[\"" + secondMusicId + "\",\"" + musicId + "\"]}";
        check(buildWriteRequest(session, MUSIC + "/order", "PUT", order), 200);
        assertThat(get(session, MUSIC + "/order").at("/0/id").stringValue()).isEqualTo(secondMusicId);
        assertThat(get(session, MUSIC + "?status=0&keyword=曲名").at("/records/0/sortOrder").intValue()).isOne();
        check(buildWriteRequest(session, MUSIC + "?ids=" + musicId + "," + secondMusicId, "DELETE", null), 200);
        assertThat(get(session, MUSIC + "/order").isEmpty()).isTrue();
    }

    /** 后台保存和发布允许普通邮箱与自动链接，公开详情只返回原文及可见字数。 */
    @Test
    void publishesMarkdownWithAutomaticLinks() throws Exception {
        AdminTestSession session = login(ADMIN);
        String markdown = """
                # 记录

                - [x] done
                - [ ] todo

                https://example.com/文章，后文。 <https://example.com/文章>
                author@example.com <author@example.com> [说明](https://example.com/链接)
                """;
        String body = POST.replace("\"正文\"", mapper.writeValueAsString(markdown));
        String articleId = addArticleOrTrack(session, ARTICLES, body);
        check(buildWriteRequest(session, ARTICLES + "/status", "PUT", buildStatusBody(articleId, 1)), 200);
        JsonNode detail = check(builder("/blog/articles/post").header("Origin", BLOG), 200, "OK").path("data");
        assertThat(detail.path("markdownContent").stringValue()).isEqualTo(markdown);
        assertThat(detail.has("htmlContent")).isFalse();
        assertThat(detail.path("wordCount").stringValue()).isEqualTo("8");
        assertThat(detail.path("readingMinutes").asInt()).isOne();
        assertThat(detail.path("viewCount").stringValue()).isEqualTo("1");
    }

    /** 自动邮箱的例外不适用于显式协议、原生链接或图片。 */
    @Test
    void rejectsExplicitUnsupportedProtocols() throws Exception {
        AdminTestSession session = login(ADMIN);
        for (String markdown : List.of("[地址](mailto:author@example.com)",
                "[author@example.com](mailto:author@example.com)", "<mailto:author@example.com>",
                "<a href='mailto:author@example.com'>author@example.com</a>",
                "![图片](mailto:author@example.com)", "[下载](ftp://example.com/a)",
                "[危险](javascript:alert%281%29)", "![图片](data:image/png,invalid)", "[链接](//example.com)")) {
            check(buildWriteRequest(session, ARTICLES, "POST", POST.replace("正文", markdown)), 400);
        }
    }

    /**
     * 跨文章地址、预览地址及代码块不能授予附件访问权限，先鉴权再处理区间。
     *
     * @param client 管理网页或 Android
     */
    @ParameterizedTest
    @ValueSource(strings = {ADMIN, PHONE})
    void attachmentScope(String client) throws Exception {
        AdminTestSession session = login(client);
        String articleId = addArticleOrTrack(session, ARTICLES, POST);
        ByteArrayOutputStream bytes = new ByteArrayOutputStream();
        ImageIO.write(new BufferedImage(2, 3, BufferedImage.TYPE_INT_RGB), "png", bytes);
        String fileId = check(upload(session, "a.png", bytes.toByteArray(), Map.of("usage", "ARTICLE_IMAGE")),
                201, "OK").at("/data/fileId").stringValue();
        String path = ARTICLES + "/" + articleId;
        String previewPath = path + "/files/" + fileId + "/content";
        String attachmentUrl = "/api/blog/articles/" + articleId + "/files/" + fileId + "/content";
        String body = POST.replace("正文", "![说明](" + attachmentUrl + ")");
        check(buildWriteRequest(session, path, "PUT", body.replace(attachmentUrl, "/api" + previewPath)), 400);
        check(buildWriteRequest(session, path, "PUT", body.replace("/" + articleId + "/files", "/9999/files")), 400);
        check(buildWriteRequest(session, path, "PUT", POST.replace("正文", "`![示例](" + attachmentUrl + ")`")), 200);
        check(authenticated(session, previewPath), 404);
        // 只有明确引用才允许读取，裸绝对地址、路径与各类代码示例都不能授权。
        String examples = """
                %s %s%s <author@example.com> author@example.com

                    [缩进](%s)

                ~~~markdown
                ![围栏](%s)
                ~~~

                <pre><a href='%s'>示例</a></pre>
                """.formatted(attachmentUrl, BLOG, attachmentUrl, attachmentUrl, attachmentUrl, attachmentUrl);
        check(buildWriteRequest(session, path, "PUT", POST.replace("\"正文\"", mapper.writeValueAsString(examples))), 200);
        check(authenticated(session, previewPath).header("Range", "bytes=0-2"), 404);
        check(buildWriteRequest(session, path, "PUT", POST.replace("正文", "[查看](" + BLOG + attachmentUrl + ")")), 200);
        readFile(authenticated(session, previewPath), 200);
        check(buildWriteRequest(session, path, "PUT", body), 200);
        assertThat(readFile(authenticated(session, previewPath).header("Range", "bytes=1-4"), 206).body()).hasSize(4);
        readFile(authenticated(session, previewPath).header("Range", "bytes=999999-"), 416);
        jdbc.update("UPDATE blog_file SET upload_usage='AVATAR'");
        check(authenticated(session, previewPath), 404);
        check(buildWriteRequest(session, ARTICLES + "/status", "PUT", buildStatusBody(articleId, 1)), 404);
        jdbc.update("UPDATE blog_file SET upload_usage='ARTICLE_IMAGE',uploader_id=41");
        restrictToSelf("blog:file:query");
        check(authenticated(session, previewPath).header("Range", "bytes=999999-"), 404);
        jdbc.update("UPDATE blog_file SET uploader_id=?", userId);
        readFile(authenticated(session, previewPath), 200);
        restrictToSelf("blog:article:query");
        jdbc.update("UPDATE blog_article SET author_id=41");
        check(authenticated(session, previewPath), 404);
        check(authenticated(session, path), 404);
        assertThat(get(session, ARTICLES + "?authorId=41").path("total").stringValue()).isEqualTo("0");
        verifyNoInteractions(sender);
    }

    /**
     * 仅将指定授权移到第二个本人角色，其他权限保持全站范围。
     *
     * @param code 操作权限码
     */
    private void restrictToSelf(String code) {
        jdbc.update("""
                UPDATE sys_role_permission SET role_id=2 WHERE role_id=1
                AND permission_id=(SELECT permission_id FROM sys_permission WHERE permission_code=?)
                """, code);
    }

    /**
     * 署名不随编辑变化；编辑、发布和永久删除分别取授权交集。
     */
    @Test
    void authorScopes() throws Exception {
        AdminTestSession session = login(PHONE);
        String articleId = addArticleOrTrack(session, ARTICLES, POST);
        String path = ARTICLES + "/" + articleId;
        jdbc.update("UPDATE blog_article SET author_id=41");
        restrictToSelf("blog:article:publish");
        assertThat(check(buildWriteRequest(session, path, "PUT", POST), 200, "OK").at("/data/authorId").stringValue()).isEqualTo("41");
        check(buildWriteRequest(session, path, "PUT", POST.replace("1}", "1,\"status\":1}")), 404);
        check(buildWriteRequest(session, ARTICLES + "/status", "PUT", buildStatusBody(articleId, 1)), 404);
        jdbc.update("UPDATE blog_article SET status=1,publish_time=NOW()");
        check(buildWriteRequest(session, path, "PUT", POST), 404);
        check(buildWriteRequest(session, ARTICLES + "?ids=" + articleId, "DELETE", null), 200);
        restrictToSelf("blog:article:purge");
        check(buildWriteRequest(session, ARTICLES + "/trash?ids=" + articleId, "DELETE", null), 404);
        assertThat(get(session, ARTICLES + "?trash=1").path("records").size()).isOne();
    }

    /** 一批中混入另一位作者的文章时，SELF 不能发布其中任何一篇。 */
    @Test
    void rejectsMixedAuthorsBeforePublication() throws Exception {
        AdminTestSession session = login(ADMIN);
        String own = addArticleOrTrack(session, ARTICLES, POST);
        String other = addArticleOrTrack(session, ARTICLES, POST.replace("post", "other"));
        jdbc.update("UPDATE blog_article SET author_id=41 WHERE article_id=?", other);
        restrictToSelf("blog:article:publish");

        check(buildWriteRequest(session, ARTICLES + "/status", "PUT", buildStatusBody(own + "," + other, 1)), 404);
        assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM blog_article WHERE status=0 AND publish_time IS NULL",
                Integer.class)).isEqualTo(2);
        check(buildWriteRequest(session, ARTICLES + "/status", "PUT", buildStatusBody(own, 1)), 200);
        assertThat(get(session, ARTICLES + "/" + other).path("status").intValue()).isZero();
    }

    /** 跨批读取原文，整批只更新一次主表、核对一次分类与标签，保留既有首发时间。 */
    @Test
    void batchesPublicationReads() throws Exception {
        AdminTestSession session = login(ADMIN);
        jdbc.update("""
                INSERT INTO blog_article(article_id,author_id,status,article_type,visibility)
                SELECT x,?,0,1,2 FROM SYSTEM_RANGE(1,9)
                """, userId);
        jdbc.execute("""
                UPDATE blog_article SET category_id=3 WHERE article_id<9;
                UPDATE blog_article SET status=2, publish_time='2022-01-01 01:02:03' WHERE article_id=2;
                UPDATE blog_article SET status=1, publish_time='2022-01-01 01:02:03',
                    update_time='2022-01-01 01:02:03' WHERE article_id=3;
                INSERT INTO blog_article_tag SELECT article_id,5 FROM blog_article WHERE article_id<9;
                INSERT INTO blog_article_content(article_id,markdown_content) SELECT article_id,'正文' FROM blog_article
                """);
        String body = buildStatusBody("1,2,3,4,5,6,7,8,9", 1);
        check(buildWriteRequest(session, ARTICLES + "/status", "PUT", body), 200);
        verify(articleContentMapper, times(2)).selectList(any(),
                ArgumentMatchers.<ResultHandler<BlogArticleContent>>any());
        verify(articleMapper).selectList(any());
        verify(articleMapper).update(any(), any());
        verify(articleMapper).countValidArticleLinks(any(), eq(20));
        assertThat(jdbc.queryForObject("""
                SELECT COUNT(*) FROM blog_article WHERE publish_time='2022-01-01 01:02:03'
                    AND (article_id=2 OR (article_id=3 AND update_time='2022-01-01 01:02:03'))
                """, Integer.class)).isEqualTo(2);
        assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM blog_article WHERE status=1", Integer.class)).isEqualTo(9);
    }

    /** 悬空分类、已删除标签和单篇超限均须回滚整批，不能被其他文章的有效关联抵消。 */
    @Test
    void rejectsInvalidPublicationLinks() throws Exception {
        AdminTestSession session = login(ADMIN);
        String first = addArticleOrTrack(session, ARTICLES, POST);
        String second = addArticleOrTrack(session, ARTICLES, POST.replace("post", "another"));
        String body = buildStatusBody(first + "," + second, 1);
        jdbc.update("UPDATE blog_article SET category_id=999 WHERE article_id=?", second);
        check(buildWriteRequest(session, ARTICLES + "/status", "PUT", body), 409);
        jdbc.update("UPDATE blog_article SET category_id=3 WHERE article_id=?", second);
        jdbc.update("INSERT INTO blog_article_tag VALUES(?,999)", second);
        check(buildWriteRequest(session, ARTICLES + "/status", "PUT", body), 409);
        jdbc.update("DELETE FROM blog_article_tag WHERE tag_id=999");
        jdbc.update("INSERT INTO blog_tag(tag_id) SELECT x FROM SYSTEM_RANGE(101,119)");
        try {
            jdbc.update("INSERT INTO blog_article_tag SELECT ?,x FROM SYSTEM_RANGE(101,119)", second);
            check(buildWriteRequest(session, ARTICLES + "/status", "PUT", body), 409);
            assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM blog_article WHERE publish_time IS NOT NULL",
                    Integer.class)).isZero();
            verifyNoInteractions(sender);
        } finally {
            jdbc.update("DELETE FROM blog_tag WHERE tag_id BETWEEN 101 AND 119");
        }
    }

    /**
     * 批次后项失败必须回滚首篇状态、缓存和通知，成功后仅向有效地址发一封。
     */
    @Test
    void publicationRollback() throws Exception {
        AdminTestSession session = login(ADMIN);
        String articleId = addArticleOrTrack(session, ARTICLES, POST);
        String emptyArticleId = addArticleOrTrack(session, ARTICLES, POST.replace("post", "empty").replace("正文", ""));
        Cache cache = cacheManager.getCache("articleDetail");
        cache.put(articleId, "原文");
        check(buildWriteRequest(session, ARTICLES + "/status", "PUT", buildStatusBody(articleId + "," + emptyArticleId, 1)), 400);
        String path = ARTICLES + "/" + articleId;
        check(buildWriteRequest(session, path, "PUT", POST.replace("正文", "模拟写入失败").replace("文章", "修改后")), 400);
        assertThat(cache.get(articleId, String.class)).isEqualTo("原文");
        assertThat(get(session, path).path("title").stringValue()).isEqualTo("文章");
        assertThat(get(session, path).path("publishTime").isNull()).isTrue();
        verifyNoInteractions(sender);
        check(buildWriteRequest(session, ARTICLES + "/status", "PUT", buildStatusBody(articleId, 1)), 200);
        assertThat(cache.get(articleId)).isNull();
        JsonNode published = get(session, path);
        check(buildWriteRequest(session, ARTICLES + "/status", "PUT", buildStatusBody(articleId, 2)), 200);
        check(buildWriteRequest(session, ARTICLES + "/status", "PUT", buildStatusBody(articleId, 1)), 200);
        assertThat(get(session, path).path("publishTime")).isEqualTo(published.path("publishTime"));
        await().untilAsserted(() -> verify(sender).send(any(SimpleMailMessage.class)));
        org.mockito.ArgumentCaptor<SimpleMailMessage> mail = org.mockito.ArgumentCaptor.forClass(SimpleMailMessage.class);
        verify(sender).send(mail.capture());
        assertThat(mail.getValue().getTo()).containsExactly("a@test.com");
        assertThat(mail.getValue().getText()).contains("https://blog.test/articles/post");
    }

    /**
     * 隐私首发、转公开、回收恢复后重发均不补发。永久删除保留浏览历史和字典。
     *
     * @param client 管理网页或 Android
     */
    @ParameterizedTest
    @ValueSource(strings = {ADMIN, PHONE})
    void recycleAndPurge(String client) throws Exception {
        AdminTestSession session = login(client);
        String articleId = addArticleOrTrack(session, ARTICLES, POST.replace("\"visibility\":1", "\"visibility\":2,\"status\":1"));
        String path = ARTICLES + "/" + articleId;
        check(buildWriteRequest(session, path, "PUT", POST), 200);
        check(buildWriteRequest(session, ARTICLES + "/trash?ids=" + articleId, "DELETE", null), 409);
        jdbc.update("INSERT INTO blog_page_view VALUES(?,81)", articleId);
        jdbc.update("INSERT INTO blog_comment VALUES(41,?,null),(42,?,1)", articleId, articleId);
        jdbc.update("INSERT INTO blog_article_like VALUES(?,41)", articleId);
        check(buildWriteRequest(session, ARTICLES + "?ids=" + articleId, "DELETE", null), 200);
        check(buildWriteRequest(session, path, "PUT", POST), 409);
        check(buildWriteRequest(session, ARTICLES, "POST", POST), 409, "UNIQUE_CONFLICT");
        assertThat(get(session, ARTICLES).path("total").stringValue()).isEqualTo("0");
        assertThat(get(session, ARTICLES + "?trash=1").at("/records/0/status").intValue()).isOne();
        assertThat(get(session, path).path("markdownContent").stringValue()).isEqualTo("正文");
        check(buildWriteRequest(session, ARTICLES + "/restore", "PUT", "{\"ids\":[\"" + articleId + "\"]}"), 200);
        assertThat(get(session, path).path("status").intValue()).isEqualTo(2);
        check(buildWriteRequest(session, ARTICLES + "/status", "PUT", buildStatusBody(articleId, 1)), 200);
        check(buildWriteRequest(session, ARTICLES + "?ids=" + articleId, "DELETE", null), 200);
        check(buildWriteRequest(session, ARTICLES + "/trash?ids=" + articleId, "DELETE", null), 200);
        for (String table : List.of("blog_article", "blog_article_tag", "blog_comment", "blog_article_like", "blog_article_content")) {
            assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM " + table, Integer.class)).isZero();
        }
        assertThat(jdbc.queryForObject("SELECT visitor_id FROM blog_page_view WHERE article_id IS NULL", Long.class)).isEqualTo(81);
        assertThat(addArticleOrTrack(session, ARTICLES, POST)).isNotEqualTo(articleId);
        verifyNoInteractions(sender);
    }

    /**
     * 保留共用音频的独立快照。未提交、手动清空和重置全部默认有不同结果。
     *
     * @param client 管理网页或 Android
     */
    @ParameterizedTest
    @ValueSource(strings = {ADMIN, PHONE})
    void musicOverrides(String client) throws Exception {
        AdminTestSession session = login(client);
        JsonNode file = check(upload(session, "sample.mp3", taggedAudio("[00:01.00]测试"), Map.of()), 201, "OK")
                .path("data");
        String audioFileId = file.path("fileId").stringValue();
        String url = "/api/blog/music/files/" + audioFileId + "/content";
        String musicForm = TRACK.replace("https://audio.test/track.mp3", url);
        String customMusicForm = musicForm.replace("{", """
                {"overrideFields":["TITLE","ARTIST","LYRIC","DURATION"],"artist":null,
                 "durationSeconds":4294967295,"lyricUrl":null,"lyricType":null,
                """);
        String musicId = addArticleOrTrack(session, MUSIC, customMusicForm);
        String secondMusicId = addArticleOrTrack(session, MUSIC, musicForm);
        JsonNode saved = get(session, MUSIC + "?id=" + musicId).at("/records/0");
        assertThat(saved.path("audioFileId").stringValue()).isEqualTo(audioFileId);
        assertThat(saved.path("artist").isNull()).isTrue();
        assertThat(saved.path("lyricUrl").isNull()).isTrue();
        assertThat(saved.path("durationSeconds").longValue()).isEqualTo(4294967295L);
        assertThat(saved.path("album").stringValue()).isEqualTo("测试专辑");
        String oldCover = saved.path("coverUrl").stringValue();
        check(reparse(session, audioFileId), 200);
        assertThat(get(session, MUSIC + "?id=" + musicId).at("/records/0/coverUrl").stringValue()).isEqualTo(oldCover);
        String path = MUSIC + "/" + musicId;
        JsonNode kept = check(buildWriteRequest(session, path, "PUT", musicForm.replace("\"title\":\"曲名\",", "")), 200, "OK").path("data");
        assertThat(kept.path("title").stringValue()).isEqualTo("曲名");
        assertThat(kept.path("artist").isNull()).isTrue();
        assertThat(kept.path("coverUrl").stringValue()).isNotEqualTo(oldCover);
        JsonNode reset = check(buildWriteRequest(session, path, "PUT", musicForm.replace("{", "{\"overrideFields\":[],")), 200, "OK").path("data");
        assertThat(reset.path("title").stringValue()).isEqualTo("静音测试");
        assertThat(reset.path("artist").stringValue()).isEqualTo("测试作者");
        assertThat(reset.path("lyricType").stringValue()).isEqualTo("lrc");
        assertThat(get(session, MUSIC + "?id=" + secondMusicId).at("/records/0/coverUrl").stringValue()).isEqualTo(oldCover);
        check(buildWriteRequest(session, MUSIC + "/status", "PUT", buildStatusBody(musicId + "," + secondMusicId, 0)), 200);
        restrictToSelf("blog:file:query");
        jdbc.update("UPDATE blog_file SET uploader_id=41 WHERE file_id=?", audioFileId);
        check(buildWriteRequest(session, MUSIC + "/status", "PUT", buildStatusBody(musicId, 1)), 404);
        jdbc.update("UPDATE blog_file SET uploader_id=? WHERE file_id=?", userId, audioFileId);
        check(buildWriteRequest(session, MUSIC + "/status", "PUT", buildStatusBody(musicId, 1)), 200);
        check(buildWriteRequest(session, MUSIC + "/status", "PUT", buildStatusBody(musicId, 0)), 200);
        Files.delete(directory.resolve("private/audio/" + file.path("storedName").stringValue()));
        check(buildWriteRequest(session, MUSIC + "/status", "PUT", buildStatusBody(musicId + "," + secondMusicId, 1)), 503);
        assertThat(get(session, MUSIC + "?status=0").path("total").stringValue()).isEqualTo("2");
        check(buildWriteRequest(session, MUSIC + "?ids=" + musicId + "," + secondMusicId, "DELETE", null), 200);
        assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM blog_file", Integer.class)).isEqualTo(5);
        assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM blog_audio_metadata", Integer.class)).isOne();
    }

    /**
     * 拒绝越界字段、重复 ID、非法状态、来源和歌词格式，按 UTF-8 字节核对正文。
     */
    @Test
    void limits() throws Exception {
        AdminTestSession session = login(ADMIN);
        for (String invalid : List.of("\"durationSeconds\":-1", "\"durationSeconds\":4294967296",
                "\"durationSeconds\":1.25", "\"overrideFields\":null", "\"overrideFields\":[\"ARTIST\",\"ARTIST\"]",
                "\"overrideFields\":[\"NAME\"]", "\"lyricUrl\":\"https://lyrics.test/a.txt\"",
                "\"lyricType\":\"mp3\",\"lyricUrl\":\"https://lyrics.test/a.txt\"", "\"artist\":true")) {
            check(buildWriteRequest(session, MUSIC, "POST", TRACK.replace("{", "{" + invalid + ",")), 400);
        }
        check(buildWriteRequest(session, MUSIC, "POST", TRACK.replace("https://audio.test/track.mp3", "/api/admin/files/1/content")), 400);
        String lyric = uploadText(session);
        check(buildWriteRequest(session, MUSIC, "POST", TRACK.replace("{", "{\"lyricType\":\"lrc\",\"lyricUrl\":\"/api/blog/music/files/"
                + lyric + "/content\",")), 404);
        for (String invalid : List.of(POST.replace("文章", "文".repeat(201)), POST.replace("post", "x--y"),
                POST.replace("\"5\"", "\"6\""), POST.replace("articleType\":1", "articleType\":2"),
                POST.replace("visibility\":1", "visibility\":3"), POST.replace("{", "{\"authorId\":\"42\","),
                POST.replace("{", "{\"status\":null,"), POST.replace("正文", "文".repeat(349526)))) {
            check(buildWriteRequest(session, ARTICLES, "POST", invalid), 400);
        }
        check(buildWriteRequest(session, ARTICLES, "POST", POST.replace("\"5\"", "\"99\"")), 409);
        check(buildWriteRequest(session, ARTICLES, "POST", POST.replace("{", "{\"status\":2,")), 409);
        String articleId = addArticleOrTrack(session, ARTICLES, POST.replace("正文", "文".repeat(349525) + "a"));
        check(buildWriteRequest(session, ARTICLES + "/status", "PUT", buildStatusBody(articleId, 2)), 409);
        check(buildWriteRequest(session, ARTICLES + "?ids=" + articleId + "," + articleId, "DELETE", null), 400);
        check(buildWriteRequest(session, RSS + "/status", "PUT", buildStatusBody("1,1", 2)), 400);
        check(authenticated(session, ARTICLES + "?pageSize=101"), 400);
        check(authenticated(session, MUSIC + "?page=0"), 400);
        check(authenticated(session, RSS + "?status=3"), 400);
    }

    /**
     * 管理入口、换号和各项操作独立检查。撤权回滚可写，撤权提交后立即拒绝。
     *
     * @param client 管理网页或 Android
     */
    @ParameterizedTest
    @ValueSource(strings = {ADMIN, PHONE})
    void credentialsAndGrants(String client) throws Exception {
        AdminTestSession session = login(client);
        for (String path : List.of(ARTICLES, MUSIC, RSS)) {
            check(builder(path).header("Origin", ADMIN), 401);
            check(buildWriteRequest(session, path + "/status", "PUT", buildStatusBody("1", 1)).setHeader(EXPECTED, "41"), 409);
        }
        transactionTemplate.executeWithoutResult(transactionStatus -> {
            jdbc.update("UPDATE sys_permission SET status=0 WHERE permission_code='blog:article:create'");
            transactionStatus.setRollbackOnly();
        });
        String articleId = addArticleOrTrack(session, ARTICLES, POST);
        transactionTemplate.executeWithoutResult(transactionStatus -> jdbc.update("""
                UPDATE sys_permission SET status=0 WHERE permission_code IN
                ('blog:article:create','blog:article:publish','blog:music:update','blog:rss:delete')
                """));
        check(buildWriteRequest(session, ARTICLES, "POST", POST), 403);
        check(buildWriteRequest(session, ARTICLES + "/" + articleId, "PUT", POST.replace("{", "{\"status\":1,")), 403);
        check(authenticated(session, MUSIC + "/order"), 403);
        check(buildWriteRequest(session, RSS + "?ids=1", "DELETE", null), 403);
        restrictToSelf("blog:rss:query");
        restrictToSelf("blog:music:query");
        check(authenticated(session, RSS), 403);
        check(authenticated(session, MUSIC), 403);
        jdbc.update("UPDATE sys_permission SET status=0 WHERE permission_code='admin:access'");
        check(authenticated(session, ARTICLES), 403);
    }

    /**
     * 两端同时首发只允许一次触发通知，重复设置同状态也不能再次通知。
     */
    @Test
    void concurrentPublish() throws Exception {
        AdminTestSession web = login(ADMIN);
        AdminTestSession phone = login(PHONE);
        String articleId = addArticleOrTrack(web, ARTICLES, POST);
        String path = ARTICLES + "/status";
        try (ExecutorService executor = Executors.newFixedThreadPool(2)) {
            Future<Integer> first = executor.submit(() -> http.send(buildWriteRequest(web, path, "PUT", buildStatusBody(articleId, 1)).build(),
                    HttpResponse.BodyHandlers.discarding()).statusCode());
            Future<Integer> second = executor.submit(() -> http.send(buildWriteRequest(phone, path, "PUT", buildStatusBody(articleId, 1)).build(),
                    HttpResponse.BodyHandlers.discarding()).statusCode());
            assertThat(List.of(first.get(10, TimeUnit.SECONDS), second.get(10, TimeUnit.SECONDS)))
                    .contains(200).allMatch(code -> code == 200 || code == 409);
        }
        check(buildWriteRequest(web, path, "PUT", buildStatusBody(articleId, 1)), 200);
        await().untilAsserted(() -> verify(sender, times(1)).send(any(SimpleMailMessage.class)));
        await().untilAsserted(() -> assertThat(jdbc.queryForObject("""
                SELECT COUNT(*) FROM sys_operation_log WHERE user_id=? AND operation_target='blog:article'
                    AND operation_type='status' AND result=1
                """, Integer.class, userId)).isGreaterThanOrEqualTo(2));
        assertThat(get(phone, ARTICLES + "/" + articleId).path("status").intValue()).isOne();
    }

    /**
     * 一个地址拒收不影响其他收件人和已提交的文章。
     */
    @Test
    void deliveryFailure() throws Exception {
        AdminTestSession session = login(ADMIN);
        check(buildWriteRequest(session, RSS + "/status", "PUT", buildStatusBody("4", 1)), 200);
        doThrow(new org.springframework.mail.MailSendException("测试拒收")).doNothing()
                .when(sender).send(any(SimpleMailMessage.class));
        String articleId = addArticleOrTrack(session, ARTICLES, POST.replace("{", "{\"status\":1,"));
        await().untilAsserted(() -> verify(sender, times(2)).send(any(SimpleMailMessage.class)));
        assertThat(get(session, ARTICLES + "/" + articleId).path("status").intValue()).isOne();
    }

    /**
     * 单条编辑和批量状态都必须识别缺项，整批回滚保留另一首曲目。
     *
     * @param batch 是否使用批量入口
     */
    @ParameterizedTest
    @ValueSource(booleans = {true, false})
    void concurrentTrackDeletion(boolean batch) throws Exception {
        AdminTestSession session = login(ADMIN);
        jdbc.update("INSERT INTO blog_music(music_id,title,status) VALUES(801,'保留',1),(802,'原曲目',1)");
        jdbc.execute("CREATE TRIGGER delete_track BEFORE UPDATE ON blog_music CALL \""
                + ConcurrentDeleteTrigger.class.getName() + "\"");
        try {
            check(buildWriteRequest(session, MUSIC + (batch ? "/status" : "/802"), "PUT",
                    batch ? buildStatusBody("801,802", 0) : TRACK), 404, "NOT_FOUND");
            assertThat(jdbc.queryForObject("SELECT status FROM blog_music", Integer.class)).isOne();
        } finally {
            jdbc.execute("DROP TRIGGER delete_track");
        }
    }

    /**
     * 列表取过顺序后增加隐藏项，旧顺序无效。完整排序不限 100 项，批量显隐有限制。
     */
    @Test
    void staleMusicOrder() throws Exception {
        AdminTestSession session = login(PHONE);
        jdbc.update("""
                INSERT INTO blog_music(music_id,title,status,sort_order)
                SELECT x,'示例',1,8 FROM SYSTEM_RANGE(1,100)
                """);
        List<String> musicIds = get(session, MUSIC + "/order").valueStream()
                .map(row -> row.path("id").stringValue()).toList();
        String order = mapper.writeValueAsString(Map.of("ids", musicIds));
        jdbc.update("INSERT INTO blog_music(music_id,title,status,sort_order) VALUES(101,'隐藏',0,8)");
        check(buildWriteRequest(session, MUSIC + "/order", "PUT", order), 400);
        assertThat(get(session, MUSIC + "/order").at("/0/sortOrder").intValue()).isEqualTo(8);
        List<String> allMusicIds = new ArrayList<>(musicIds);
        allMusicIds.addFirst("101");
        check(buildWriteRequest(session, MUSIC + "/status", "PUT", mapper.writeValueAsString(Map.of("ids", allMusicIds, "status", 0))), 400);
        check(buildWriteRequest(session, MUSIC + "/order", "PUT", mapper.writeValueAsString(Map.of("ids", allMusicIds))), 200);
        assertThat(get(session, MUSIC + "/order").at("/100/sortOrder").intValue()).isEqualTo(100);
    }

    /**
     * 批量恢复文章后，审计详情应按提交顺序保留文章 ID，不能丢失参数绑定。
     */
    @Test
    void batchRestoreArticleAudit() throws Exception {
        // 1. 先回收两篇草稿，再按相反顺序恢复，便于核对日志中的目标。
        AdminTestSession session = login(ADMIN);
        String firstArticleId = addArticleOrTrack(session, ARTICLES, POST);
        String secondArticleId = addArticleOrTrack(session, ARTICLES, POST.replace("post", "second-post"));
        check(buildWriteRequest(session, ARTICLES + "?ids=" + firstArticleId + "," + secondArticleId, "DELETE", null), 200);
        String restoreBody = mapper.writeValueAsString(Map.of("ids", List.of(secondArticleId, firstArticleId)));
        check(buildWriteRequest(session, ARTICLES + "/restore", "PUT", restoreBody), 200);

        // 2. 等待异步审计写入，再通过日志详情确认数量和两个目标 ID。
        await().untilAsserted(() -> {
            JsonNode logs = get(session, "/admin/logs?userId=" + userId
                    + "&operationTarget=blog:article&operationType=batch-status");
            assertThat(logs.path("records").size()).isOne();
            String logId = logs.at("/records/0/logId").stringValue();
            JsonNode operationData = get(session, "/admin/logs/" + logId).path("operationData");
            assertThat(operationData.path("count").stringValue()).isEqualTo("2");
            assertThat(operationData.at("/ids/0").stringValue()).isEqualTo(secondArticleId);
            assertThat(operationData.at("/ids/1").stringValue()).isEqualTo(firstArticleId);
        });
    }

    /**
     * 操作详情保留目标、状态和排序，不显示邮件地址、正文或链接。
     */
    @Test
    void contentAudit() throws Exception {
        AdminTestSession session = login(ADMIN);
        addArticleOrTrack(session, ARTICLES, POST);
        addArticleOrTrack(session, MUSIC, TRACK);
        check(buildWriteRequest(session, RSS + "/status", "PUT", buildStatusBody("1", 2)), 200);
        await().untilAsserted(() -> assertThat(jdbc.queryForObject(
                "SELECT COUNT(*) FROM sys_operation_log WHERE user_id=? AND result=1", Integer.class, userId)).isEqualTo(3));
        for (Long logId : jdbc.queryForList("SELECT log_id FROM sys_operation_log WHERE user_id=?", Long.class, userId)) {
            JsonNode log = get(session, "/admin/logs/" + logId);
            JsonNode data = log.path("operationData");
            assertThat(data.toString()).doesNotContain("正文", "文章", "audio.test", "test.com");
            switch (log.path("operationTarget").stringValue()) {
                case "blog:article" -> assertThat(data.at("/form/visibility").intValue()).isOne();
                case "blog:music" -> assertThat(data.at("/form/sortOrder").intValue()).isEqualTo(3);
                case "blog:rss" -> assertThat(data.at("/statusDTO/status").intValue()).isEqualTo(2);
                default -> throw new AssertionError("意外的操作目标");
            }
        }
    }

    /**
     * 封面和插图分开授权。清空封面后预览失效，永久删除文章也不删除对象。
     */
    @Test
    void coverAndFileRetention() throws Exception {
        AdminTestSession session = login(PHONE);
        ByteArrayOutputStream bytes = new ByteArrayOutputStream();
        ImageIO.write(new BufferedImage(3, 4, BufferedImage.TYPE_INT_RGB), "png", bytes);
        JsonNode file = check(upload(session, "cover.png", bytes.toByteArray(),
                Map.of("usage", "ARTICLE_COVER", "publicImage", "1")), 201, "OK").path("data");
        String coverUrl = file.path("url").stringValue();
        String articleForm = POST.replace("\"coverUrl\":null", "\"coverUrl\":\"" + coverUrl + "\"");
        String articleId = addArticleOrTrack(session, ARTICLES, articleForm);
        String previewPath = ARTICLES + "/" + articleId + "/files/" + file.path("fileId").stringValue() + "/content";
        clearInvocations(articleContentMapper);
        readFile(authenticated(session, previewPath), 200);
        verifyNoInteractions(articleContentMapper);
        check(buildWriteRequest(session, ARTICLES + "/" + articleId, "PUT", POST.replace("正文", "![图](" + coverUrl + ")")), 404);
        check(buildWriteRequest(session, ARTICLES + "/" + articleId, "PUT", POST), 200);
        check(authenticated(session, previewPath), 404);
        check(buildWriteRequest(session, ARTICLES + "/" + articleId, "PUT", articleForm), 200);
        check(buildWriteRequest(session, ARTICLES + "?ids=" + articleId, "DELETE", null), 200);
        readFile(authenticated(session, previewPath), 200);
        check(buildWriteRequest(session, ARTICLES + "/trash?ids=" + articleId, "DELETE", null), 200);
        check(authenticated(session, previewPath), 404);
        readFile(authenticated(session, file.path("previewUrl").stringValue().substring(4)), 200);
    }

    /**
     * 预先保存的文章按置顶优先、时间和主键倒序分页，通配符只匹配字面。
     */
    @Test
    void articleSearchAndOrdering() throws Exception {
        AdminTestSession session = login(ADMIN);
        String topArticleId = addArticleOrTrack(session, ARTICLES, POST.replace("isTop\":0", "isTop\":1"));
        addArticleOrTrack(session, ARTICLES, POST.replace("post", "post-2"));
        String newestArticleId = addArticleOrTrack(session, ARTICLES, POST.replace("post", "post-3").replace("摘要", "100%_"));
        jdbc.update("UPDATE blog_article SET update_time='2026-10-01 07:00:00'");
        assertThat(get(session, ARTICLES + "?pageSize=1").at("/records/0/articleId").stringValue()).isEqualTo(topArticleId);
        JsonNode second = get(session, ARTICLES + "?pageSize=1&page=2");
        assertThat(second.at("/records/0/articleId").stringValue()).isEqualTo(newestArticleId);
        assertThat(second.path("total").stringValue()).isEqualTo("3");
        assertThat(get(session, ARTICLES + "?keyword=%25_").path("total").stringValue()).isEqualTo("1");
        assertThat(get(session, ARTICLES + "?page=50").path("records").isEmpty()).isTrue();
    }
}
