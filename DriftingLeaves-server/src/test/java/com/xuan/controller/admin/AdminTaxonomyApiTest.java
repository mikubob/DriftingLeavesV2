package com.xuan.controller.admin;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.cache.CacheManager;
import org.springframework.data.redis.cache.RedisCacheConfiguration;
import org.springframework.data.redis.cache.RedisCacheManager;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.mail.javamail.JavaMailSender;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.Duration;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.atomic.AtomicLong;

import static org.assertj.core.api.Assertions.assertThat;
import static org.awaitility.Awaitility.await;
import static org.mockito.Mockito.verifyNoInteractions;

/**
 * 通过真实 HTTP 登录管理网页和 Android，验证分类、标签的授权、文章关联和编辑器选项。
 */
@EnabledIfEnvironmentVariable(named = "TEST_REDIS_PORT", matches = "[0-9]+")
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT, properties = {
        "app.sites.blog-base-url=https://blog.test", "app.sites.admin-base-url=https://admin.test",
        "app.database-zone=Asia/Shanghai", "spring.cache.type=redis",
        "spring.mail.host=localhost", "app.mail-from=no-reply@example.test",
        "spring.data.redis.host=127.0.0.1", "spring.data.redis.port=${TEST_REDIS_PORT}",
        "spring.data.redis.password=", "spring.data.redis.database=0",
        "spring.datasource.url=jdbc:h2:mem:taxonomy;MODE=MySQL", "spring.datasource.username=sa",
        "spring.datasource.driver-class-name=org.h2.Driver", "spring.datasource.password=",
        "spring.datasource.druid.validation-query=SELECT 1"
})
class AdminTaxonomyApiTest {

    private static final String ADMIN = "https://admin.test";
    private static final String PHONE = "android";
    private static final String BLOG = "https://blog.test";
    private static final String COOKIE = "__Host-dl-admin-session=";
    private static final String BLOG_COOKIE = "__Host-dl-blog-session=";
    private static final String EXPECTED = "X-Expected-User-Id";
    private static final String CATEGORIES = "/admin/categories";
    private static final String TAGS = "/admin/tags";
    private static final String ORDER = CATEGORIES + "/sort-order";
    private static final String SORT = CATEGORIES + "/BatchUpdateSortOrder";
    private static final String STATUS = CATEGORIES + "/BatchUpdateStatus";
    private static final String DELETE = "/BatchDelete";
    private static final String IDS = "{\"ids\":[\"1\",\"2\"]}";
    private static final String HIDE = "{\"ids\":[\"1\",\"2\"],\"status\":0}";
    private static final String CATEGORY = """
            {"categoryName":"后端","slug":"Back-End","description":"介绍","sortOrder":3,"status":0}
            """;
    private static final String EDIT_CATEGORY = """
            {"categoryName":"开发","slug":"dev","description":null,"sortOrder":-1}
            """;
    private static final String TAG = "{\"tagName\":\"缓存\",\"slug\":\"cache\"}";
    private static final String EDIT_TAG = "{\"tagName\":\"数据库\",\"slug\":\"db\"}";
    private static final AtomicLong USER_IDS = new AtomicLong(9300);

    @LocalServerPort private int port;
    @Autowired private JdbcTemplate jdbc;
    @Autowired private StringRedisTemplate redis;
    @Autowired private CacheManager caches;
    @Autowired private JsonMapper mapper;
    @MockitoBean private JavaMailSender sender;
    private final HttpClient http = HttpClient.newBuilder().version(HttpClient.Version.HTTP_1_1).build();
    private final long userId = USER_IDS.incrementAndGet();

    /**
     * 建立登录授权表、文章关联和字典唯一索引。额外的外键用于在解除关联后模拟删除失败。
     *
     * @param jdbc 测试内存库
     */
    @BeforeAll
    static void createTables(@Autowired JdbcTemplate jdbc) {
        jdbc.execute("""
                CREATE TABLE sys_user(user_id BIGINT PRIMARY KEY, username VARCHAR_IGNORECASE, nickname VARCHAR,
                    password_hash VARCHAR(60), email VARCHAR(254), avatar VARCHAR, intro VARCHAR, status INT,
                    last_login_ip VARCHAR, last_login_location VARCHAR, last_login_time TIMESTAMP(3),
                    create_time TIMESTAMP DEFAULT '2026-10-01 08:30:00', update_time TIMESTAMP DEFAULT CURRENT_TIMESTAMP);
                CREATE TABLE sys_role(role_id BIGINT, role_code VARCHAR, data_scope VARCHAR, status INT);
                CREATE TABLE sys_user_role(user_id BIGINT, role_id BIGINT);
                CREATE TABLE sys_permission(permission_id BIGINT, permission_code VARCHAR, status INT);
                CREATE TABLE sys_role_permission(role_id BIGINT, permission_id BIGINT);
                CREATE TABLE sys_role_menu(role_id BIGINT, menu_id BIGINT);
                CREATE TABLE sys_menu(menu_id BIGINT, parent_id BIGINT, menu_type CHAR, menu_code VARCHAR,
                    menu_name VARCHAR, route_name VARCHAR, path VARCHAR, component VARCHAR, icon VARCHAR,
                    permission_id BIGINT, sort_order INT, is_visible INT, keep_alive INT DEFAULT 0, status INT,
                    create_time TIMESTAMP DEFAULT '2026-10-01 08:30:00', update_time TIMESTAMP DEFAULT CURRENT_TIMESTAMP);
                CREATE TABLE sys_operation_log(log_id BIGINT AUTO_INCREMENT PRIMARY KEY, user_id BIGINT,
                    operation_target VARCHAR, operation_type VARCHAR, target_id BIGINT, permission_code VARCHAR,
                    operation_data VARCHAR, result INT, error_message VARCHAR, ip_address VARCHAR, operation_time TIMESTAMP);
                INSERT INTO sys_role VALUES(1,'admin','ALL',1),(2,'author','SELF',1),(3,'visitor','SELF',1);
                INSERT INTO sys_permission VALUES(1,'admin:access',1),
                    (20,'blog:category:query',1),(21,'blog:category:create',1),
                    (22,'blog:category:update',1),(23,'blog:category:delete',1),
                    (30,'blog:tag:query',1),(31,'blog:tag:create',1),(32,'blog:tag:update',1),(33,'blog:tag:delete',1);
                INSERT INTO sys_role_permission SELECT 1, permission_id FROM sys_permission;
                INSERT INTO sys_role_permission VALUES(2,1),(2,20),(2,30),(3,1);
                CREATE TABLE blog_category(category_id BIGINT AUTO_INCREMENT PRIMARY KEY, category_name VARCHAR(64),
                    slug VARCHAR(100), description VARCHAR(255), sort_order INT, status INT,
                    create_time TIMESTAMP DEFAULT CURRENT_TIMESTAMP, update_time TIMESTAMP DEFAULT CURRENT_TIMESTAMP);
                CREATE TABLE blog_tag(tag_id BIGINT AUTO_INCREMENT PRIMARY KEY, tag_name VARCHAR(64), slug VARCHAR(100),
                    create_time TIMESTAMP DEFAULT CURRENT_TIMESTAMP, update_time TIMESTAMP DEFAULT CURRENT_TIMESTAMP);
                CREATE UNIQUE INDEX uk_category_name ON blog_category(category_name);
                CREATE UNIQUE INDEX uk_category_slug ON blog_category(slug);
                CREATE UNIQUE INDEX uk_tag_name ON blog_tag(tag_name);
                CREATE UNIQUE INDEX uk_tag_slug ON blog_tag(slug);
                CREATE TABLE blog_article(article_id BIGINT PRIMARY KEY, category_id BIGINT, status INT);
                CREATE TABLE blog_article_tag(article_id BIGINT, tag_id BIGINT);
                CREATE TABLE delete_guard(category_id BIGINT REFERENCES blog_category(category_id),
                    tag_id BIGINT REFERENCES blog_tag(tag_id));
                """);
    }

    /**
     * 每次使用独立账号核对异步日志，避免上一条用例的写入影响断言。
     */
    @BeforeEach
    void prepare() {
        redis.delete(redis.keys("drifting-leaves:rate-limit:*AuthController*"));
        for (String name : List.of("articleCategories", "articleTags", "articleList", "blogReport")) {
            caches.getCache(name).clear();
        }
        jdbc.execute("""
                UPDATE sys_permission SET status=1;
                DELETE FROM delete_guard;
                DELETE FROM blog_article_tag;
                DELETE FROM blog_article;
                DELETE FROM blog_category;
                DELETE FROM blog_tag;
                INSERT INTO blog_category(category_id,category_name,slug,sort_order,status)
                    VALUES(1,'Java','java',1,1),(2,'Go','go',2,1);
                INSERT INTO blog_tag(tag_id,tag_name,slug) VALUES(1,'Java','java'),(2,'Go','go');
                INSERT INTO blog_article VALUES(10,1,1),(11,2,0);
                INSERT INTO blog_article_tag VALUES(10,1),(11,2);
                """);
        jdbc.update("INSERT INTO sys_user(user_id,username,nickname,password_hash,status) VALUES(?,?,?,?,1)",
                userId, "user" + userId, "测试账号", new BCryptPasswordEncoder(4).encode("test1234"));
        jdbc.update("INSERT INTO sys_user_role VALUES(?,1)", userId);
    }

    /**
     * 关闭当前测试使用的 HTTP 客户端。
     */
    @AfterEach
    void close() {
        http.close();
        verifyNoInteractions(sender);
    }

    /**
     * 分类、标签和归档采用默认有效期，列表、详情和报表仍按各自的刷新频率过期。
     *
     * @param cacheManager 当前应用的 Redis 缓存管理器
     */
    @Test
    void keepsArticleCacheLifetimes(@Autowired RedisCacheManager cacheManager) {
        Map<String, RedisCacheConfiguration> configurations = cacheManager.getCacheConfigurations();
        Map<String, Integer> expectedMinutes = Map.of(
                "articleCategories", 30, "articleTags", 30, "articleArchive", 30,
                "articleList", 10, "articleDetail", 15, "blogReport", 5);
        expectedMinutes.forEach((name, minutes) -> {
            RedisCacheConfiguration configuration = configurations.get(name);
            assertThat(configuration).as(name).isNotNull();
            assertThat(configuration.getTtlFunction().getTimeToLive("sample", "value"))
                    .as(name).isEqualTo(Duration.ofMinutes(minutes));
        });
    }

    /**
     * 验证新增、详情、编辑、显隐和拖动排序，检查写入前后缓存及日志中的实际账号。
     *
     * @param client 登录终端
     */
    @ParameterizedTest
    @ValueSource(strings = {ADMIN, PHONE})
    void managesCategoriesAndTags(String client) throws Exception {
        AdminTestSession session = login(client);
        // 1. 先缓存列表，新增后应能从管理列表和详情读到新记录。
        for (String path : List.of(CATEGORIES, TAGS)) {
            assertThat(get(session, path).path("total").asString()).isEqualTo("2");
        }
        JsonNode category = write(session, "POST", CATEGORIES + "/add", CATEGORY);
        JsonNode tag = write(session, "POST", TAGS + "/add", TAG);
        String categoryId = category.path("categoryId").stringValue();
        String tagId = tag.path("tagId").stringValue();
        assertThat(categoryId).matches("[1-9][0-9]{0,18}");
        assertThat(tagId).matches("[1-9][0-9]{0,18}");
        assertThat(get(session, CATEGORIES + "/detail/" + categoryId)).isEqualTo(category);
        assertThat(get(session, TAGS + "/detail/" + tagId)).isEqualTo(tag);
        assertThat(get(session, CATEGORIES).at("/records/2")).isEqualTo(category);
        assertThat(get(session, TAGS).at("/records/2")).isEqualTo(tag);

        // 2. 清空说明时保留隐藏状态。编辑后从原缓存键重新读取详情。
        assertThat(caches.getCache("articleCategories").get("vo:detail:" + categoryId)).isNotNull();
        assertThat(caches.getCache("articleTags").get("vo:detail:" + tagId)).isNotNull();
        JsonNode updated = write(session, "PUT", CATEGORIES + "/update/" + categoryId, EDIT_CATEGORY);
        assertThat(updated.path("description").isNull()).isTrue();
        assertThat(updated.path("status").asInt()).isZero();
        assertThat(updated.path("categoryName").asString()).isEqualTo("开发");
        assertThat(get(session, CATEGORIES + "/detail/" + categoryId)).isEqualTo(updated);
        JsonNode editedTag = write(session, "PUT", TAGS + "/update/" + tagId, EDIT_TAG);
        assertThat(editedTag.path("tagName").asString()).isEqualTo("数据库");
        assertThat(get(session, TAGS + "/detail/" + tagId)).isEqualTo(editedTag);

        // 3. 显隐不改变文章发布状态。排序包含隐藏项，缺项或重复时原顺序不变。
        assertThat(get(session, CATEGORIES + "?status=0").path("total").asString()).isEqualTo("1");
        assertThat(write(session, "PUT", STATUS, HIDE).isNull()).isTrue();
        assertThat(get(session, CATEGORIES + "?status=0").path("total").asString()).isEqualTo("3");
        assertThat(jdbc.queryForList("SELECT status FROM blog_article ORDER BY article_id", Integer.class))
                .containsExactly(1, 0);
        JsonNode order = get(session, ORDER);
        assertThat(order.size()).isEqualTo(3);
        assertThat(order.at("/0/id").stringValue()).isEqualTo(categoryId);
        assertThat(order.at("/0/label").asString()).isEqualTo("开发");
        check(request(session, "PUT", SORT, IDS), 400);
        check(request(session, "PUT", SORT, "{\"ids\":[\"1\",\"2\",\"2\"]}"), 400);
        assertThat(get(session, ORDER)).isEqualTo(order);
        String ids = mapper.writeValueAsString(Map.of("ids", List.of("2", categoryId, "1")));
        assertThat(write(session, "PUT", SORT, ids).isNull()).isTrue();
        JsonNode sorted = get(session, ORDER);
        assertThat(sorted.at("/0/id").stringValue()).isEqualTo("2");
        assertThat(sorted.at("/1/id").stringValue()).isEqualTo(categoryId);
        assertThat(sorted.at("/2/id").stringValue()).isEqualTo("1");
        for (int i = 0; i < 3; i++) {
            assertThat(sorted.get(i).path("sortOrder").intValue()).isEqualTo(i);
        }
        assertThat(get(session, CATEGORIES + "?status=0").at("/records/0/categoryId").stringValue()).isEqualTo("2");
        await().untilAsserted(() -> assertThat(jdbc.queryForList("""
                SELECT permission_code FROM sys_operation_log WHERE user_id=? AND result=1
                """, String.class, userId)).containsExactlyInAnyOrder("blog:category:create", "blog:tag:create",
                "blog:category:update", "blog:tag:update", "blog:category:update", "blog:category:update"));
    }

    /**
     * 读取完整顺序不受分页限制，手机保存后网页应立即看到新顺序和显隐状态。
     */
    @Test
    void sharesFullOrderAcrossClientsBeyondBatchLimit() throws Exception {
        jdbc.execute("""
                INSERT INTO blog_category(category_id,category_name,slug,sort_order,status)
                    SELECT X, CONCAT('Code',X), CONCAT('c-',X), X, 0 FROM SYSTEM_RANGE(3,101);
                """);
        AdminTestSession web = login(ADMIN);
        AdminTestSession phone = login(PHONE);
        JsonNode order = get(web, ORDER);
        List<String> ids = new ArrayList<>();
        for (JsonNode row : order) {
            ids.add(row.path("id").stringValue());
        }
        assertThat(ids).hasSize(101).startsWith("1", "2").endsWith("101");
        assertThat(get(web, CATEGORIES).at("/records/0/categoryId").stringValue()).isEqualTo("1");

        // 1. 批量显隐拒绝超限或含缺失 ID 的整批请求，不改变已存在的分类。
        String oversized = mapper.writeValueAsString(Map.of("ids", ids, "status", 0));
        check(request(phone, "PUT", STATUS, oversized), 400);
        check(request(phone, "PUT", STATUS, "{\"ids\":[\"1\",\"102\"],\"status\":0}"), 404);
        assertThat(get(web, CATEGORIES + "?status=1").path("total").stringValue()).isEqualTo("2");

        // 2. 用排序接口返回的全部 ID 倒序提交，重新读取网页上已缓存的排序和分页。
        String reversed = mapper.writeValueAsString(Map.of("ids", ids.reversed()));
        assertThat(write(phone, "PUT", SORT, reversed).isNull()).isTrue();
        JsonNode sorted = get(web, ORDER);
        assertThat(sorted.size()).isEqualTo(ids.size());
        for (int i = 0; i < ids.size(); i++) {
            assertThat(sorted.get(i).path("id").stringValue()).isEqualTo(ids.get(ids.size() - i - 1));
            assertThat(sorted.get(i).path("sortOrder").intValue()).isEqualTo(i);
        }
        assertThat(get(web, CATEGORIES).at("/records/0/categoryId").stringValue()).isEqualTo("101");
        write(phone, "PUT", STATUS, "{\"ids\":[\"101\",\"100\"],\"status\":1}");
        assertThat(get(web, CATEGORIES + "?status=1").path("total").stringValue()).isEqualTo("4");
    }

    /**
     * 隐藏分类也参与重排。按原顺序保存后，两个终端都应读到从 0 开始的连续序号。
     */
    @Test
    void normalizesUnchangedCategoryOrder() throws Exception {
        AdminTestSession web = login(ADMIN);
        AdminTestSession phone = login(PHONE);

        // 1. 先让网页读取带空档的排序，确保保存时还会清理旧缓存。
        jdbc.update("UPDATE blog_category SET sort_order=10 WHERE category_id=1");
        jdbc.update("UPDATE blog_category SET sort_order=20, status=0 WHERE category_id=2");
        JsonNode original = get(web, ORDER);
        assertThat(original.at("/0/sortOrder").intValue()).isEqualTo(10);
        assertThat(original.at("/1/sortOrder").intValue()).isEqualTo(20);

        // 2. 手机按原顺序提交，网页重新查询后，手机再次读取也得到同一列表。
        assertThat(write(phone, "PUT", SORT, IDS).isNull()).isTrue();
        JsonNode sorted = get(web, ORDER);
        assertThat(sorted.at("/0/id").stringValue()).isEqualTo("1");
        assertThat(sorted.at("/0/sortOrder").intValue()).isZero();
        assertThat(sorted.at("/1/id").stringValue()).isEqualTo("2");
        assertThat(sorted.at("/1/sortOrder").intValue()).isOne();
        assertThat(get(phone, ORDER)).isEqualTo(sorted);
    }

    /**
     * 核对后有一项被其他事务删除，本次删除应回滚并恢复文章关联，保留原缓存。
     *
     * @param path 分类或标签接口路径
     */
    @ParameterizedTest
    @ValueSource(strings = {CATEGORIES, TAGS})
    void rollsBackConcurrentTaxonomyDeletion(String path) throws Exception {
        AdminTestSession session = login(ADMIN);
        boolean category = CATEGORIES.equals(path);
        String table = category ? "blog_category" : "blog_tag";
        String idColumn = category ? "category_id" : "tag_id";
        String cacheName = category ? "articleCategories" : "articleTags";

        // 1. 竞争事务仅删除没有文章引用的 802，当前请求还会尝试删除已有引用的 1。
        jdbc.update("INSERT INTO " + table + "(" + idColumn + ") VALUES(802)");
        get(session, path + "/detail/1");
        jdbc.execute("CREATE TRIGGER delete_taxonomy BEFORE DELETE ON " + table
                + " CALL \"" + ConcurrentDeleteTrigger.class.getName() + "\"");
        try {
            check(request(session, "POST", path + DELETE, "{\"ids\":[\"1\",\"802\"]}"), 404, "NOT_FOUND");

            // 2. 竞争事务已经提交，当前事务的删除和关联变更都应撤销。
            assertThat(jdbc.queryForList("SELECT " + idColumn + " FROM " + table + " ORDER BY " + idColumn, Long.class))
                    .containsExactly(1L, 2L);
            String associationTable = category ? "blog_article" : "blog_article_tag";
            assertThat(jdbc.queryForObject("SELECT " + idColumn + " FROM " + associationTable + " WHERE article_id=10",
                    Long.class)).isEqualTo(1L);
            assertThat(caches.getCache(cacheName).get("vo:detail:1")).isNotNull();
        } finally {
            jdbc.execute("DROP TRIGGER delete_taxonomy");
        }
    }

    /**
     * 先让删除语句失败，核对同一事务内的文章关联已恢复，再检查成功删除只解除所选关联。
     *
     * @param client 登录终端
     */
    @ParameterizedTest
    @ValueSource(strings = {ADMIN, PHONE})
    void rollsBackAndRetriesBatchDeletion(String client) throws Exception {
        AdminTestSession session = login(client);
        jdbc.execute("""
                INSERT INTO blog_category(category_id,category_name,slug,sort_order,status) VALUES(3,'C','c',3,1);
                INSERT INTO blog_tag(tag_id,tag_name,slug) VALUES(3,'C','c');
                INSERT INTO blog_article VALUES(12,3,1);
                INSERT INTO blog_article_tag VALUES(10,3);
                INSERT INTO delete_guard VALUES(2,2);
                """);
        for (String path : List.of(CATEGORIES, TAGS)) {
            get(session, path + "/detail/1");
            check(request(session, "POST", path + DELETE, "{\"ids\":[\"1\",\"99\"]}"), 404);
            check(request(session, "POST", path + DELETE, IDS), 400);
            assertThat(get(session, path).path("total").asString()).isEqualTo("3");
        }
        assertThat(jdbc.queryForList("SELECT category_id FROM blog_article ORDER BY article_id", Long.class))
                .containsExactly(1L, 2L, 3L);
        assertThat(jdbc.queryForList("SELECT tag_id FROM blog_article_tag ORDER BY tag_id", Long.class))
                .containsExactly(1L, 2L, 3L);
        assertThat(caches.getCache("articleCategories").get("vo:detail:1")).isNotNull();
        assertThat(caches.getCache("articleTags").get("vo:detail:1")).isNotNull();

        jdbc.update("DELETE FROM delete_guard");
        for (String path : List.of(CATEGORIES, TAGS)) {
            assertThat(write(session, "POST", path + DELETE, IDS).isNull()).isTrue();
            check(request(session, "GET", path + "/detail/1", null), 404);
            assertThat(get(session, path).path("total").asString()).isEqualTo("1");
        }
        assertThat(jdbc.queryForList("SELECT category_id FROM blog_article ORDER BY article_id", Long.class))
                .containsExactly(null, null, 3L);
        assertThat(jdbc.queryForObject("SELECT tag_id FROM blog_article_tag", Long.class)).isEqualTo(3L);
        await().untilAsserted(() -> {
            List<String> logs = jdbc.queryForList("""
                    SELECT operation_data FROM sys_operation_log WHERE user_id=? AND operation_type='batch-delete'
                    AND result=1 AND target_id IS NULL
                    """, String.class, userId);
            assertThat(logs).hasSize(2);
            for (String log : logs) {
                assertThat(mapper.readTree(log)).isEqualTo(mapper.readTree("{\"ids\":[\"1\",\"2\"],\"count\":2}"));
            }
        });
    }

    /**
     * 按两个编辑器的取数方式逐页合并，使用字符串 ID 回显末页隐藏分类和跨页标签。
     *
     * @param client 登录终端
     */
    @ParameterizedTest
    @ValueSource(strings = {ADMIN, PHONE})
    void loadsAllEditorOptionsAsAuthor(String client) throws Exception {
        jdbc.update("UPDATE sys_user_role SET role_id=2 WHERE user_id=?", userId);
        jdbc.execute("""
                INSERT INTO blog_category(category_id,category_name,slug,sort_order,status)
                    SELECT 9007199254740992+X, CONCAT('Code',X), CONCAT('c-',X), X+2,
                        CASE WHEN X=101 THEN 0 ELSE 1 END FROM SYSTEM_RANGE(1,101);
                INSERT INTO blog_tag(tag_id,tag_name,slug)
                    SELECT 9007199254740992+X, CONCAT('Tag',X), CONCAT('t-',X) FROM SYSTEM_RANGE(1,101);
                UPDATE blog_article SET category_id=9007199254741093 WHERE article_id=10;
                INSERT INTO blog_article_tag VALUES(10,9007199254741093);
                """);
        AdminTestSession session = login(client);
        // 1. 管理列表先筛选后分页，编辑器则不传状态或关键词。
        JsonNode hidden = get(session, CATEGORIES + "?keyword=Code&status=0&page=1&pageSize=20");
        assertThat(hidden.path("total").stringValue()).isEqualTo("1");
        assertThat(hidden.at("/records/0/status").intValue()).isZero();
        JsonNode tags = get(session, TAGS + "?keyword=Tag&page=6&pageSize=20");
        assertThat(tags.path("total").stringValue()).isEqualTo("101");
        assertThat(tags.at("/records/0/tagName").asString()).isEqualTo("Tag101");

        // 2. 从测试文章的实际关联取已选 ID，不依赖尚未实现的文章详情接口。
        String categoryId = jdbc.queryForObject("SELECT category_id FROM blog_article WHERE article_id=10", String.class);
        List<String> tagIds = jdbc.queryForList("""
                SELECT tag_id FROM blog_article_tag WHERE article_id=10 ORDER BY tag_id
                """, String.class);
        assertThat(options(session, CATEGORIES, "categoryId", "categoryName")).containsEntry(categoryId, "Code101");
        Map<String, String> names = options(session, TAGS, "tagId", "tagName");
        assertThat(tagIds.stream().map(names::get)).containsExactly("Java", "Tag101");
        assertThat(get(session, CATEGORIES + "/detail/" + categoryId)).isEqualTo(hidden.at("/records/0"));
        assertThat(get(session, TAGS + "/detail/" + tagIds.getLast())).isEqualTo(tags.at("/records/0"));

        // 3. 作者可查询字典，但不能进入手动排序或执行写操作。
        check(request(session, "GET", ORDER, null), 403);
        for (AdminTestOperation operation : WRITES) {
            check(request(session, operation.getMethod(), operation.getPath(), operation.getBody()), 403);
        }
    }

    /**
     * 按每页 100 条加载全部选项，核对分页元数据及每条记录的 ID 类型和唯一性。
     *
     * @param session 当前会话
     * @param path 列表路径
     * @param id 主键字段
     * @param name 名称字段
     * @return 按 ID 索引的选项名称
     */
    private Map<String, String> options(AdminTestSession session, String path, String id, String name) throws Exception {
        Map<String, String> options = new LinkedHashMap<>();
        int pages = 1;
        for (int page = 1; page <= pages; page++) {
            JsonNode data = get(session, path + "?page=" + page + "&pageSize=100");
            assertThat(data.path("page").intValue()).isEqualTo(page);
            assertThat(data.path("pageSize").intValue()).isEqualTo(100);
            assertThat(data.path("total").stringValue()).isEqualTo("103");
            assertThat(data.path("totalPages").stringValue()).isEqualTo("2");
            pages = Integer.parseInt(data.path("totalPages").stringValue());
            assertThat(data.path("records").size()).isEqualTo(page == 1 ? 100 : 3);
            for (JsonNode row : data.path("records")) {
                String key = row.path(id).stringValue();
                assertThat(key).matches("[1-9][0-9]{0,18}");
                assertThat(options.put(key, row.path(name).stringValue())).isNull();
            }
        }
        assertThat(options).hasSize(103);
        return options;
    }

    private static final List<AdminTestOperation> WRITES = List.of(
            new AdminTestOperation("POST", CATEGORIES + "/add", CATEGORY, "blog:category:create"),
            new AdminTestOperation("PUT", CATEGORIES + "/update/1", EDIT_CATEGORY, "blog:category:update"),
            new AdminTestOperation("PUT", STATUS, HIDE, "blog:category:update"),
            new AdminTestOperation("PUT", SORT, IDS, "blog:category:update"),
            new AdminTestOperation("POST", CATEGORIES + DELETE, IDS, "blog:category:delete"),
            new AdminTestOperation("POST", TAGS + "/add", TAG, "blog:tag:create"),
            new AdminTestOperation("PUT", TAGS + "/update/1", EDIT_TAG, "blog:tag:update"),
            new AdminTestOperation("POST", TAGS + DELETE, IDS, "blog:tag:delete"));

    /**
     * 保留其余授权，每次只撤掉待测权限。排序列表同时要求分类查询和编辑权限。
     *
     * @param client 登录终端
     */
    @ParameterizedTest
    @ValueSource(strings = {ADMIN, PHONE})
    void checksEachPermissionAndExpectedAccount(String client) throws Exception {
        AdminTestSession session = login(client);
        for (AdminTestOperation op : WRITES) {
            HttpRequest.Builder request = request(session, op.getMethod(), op.getPath(), op.getBody());
            check(request.setHeader(EXPECTED, "1"), 409, "SESSION_ACCOUNT_CHANGED");
            check(authenticated(session, op.getMethod(), op.getPath(), op.getBody()), 400);
        }
        List<AdminTestOperation> operations = new ArrayList<>(WRITES);
        operations.add(new AdminTestOperation("GET", CATEGORIES, null, "blog:category:query"));
        operations.add(new AdminTestOperation("GET", CATEGORIES + "/detail/1", null, "blog:category:query"));
        operations.add(new AdminTestOperation("GET", ORDER, null, "blog:category:query"));
        operations.add(new AdminTestOperation("GET", ORDER, null, "blog:category:update"));
        operations.add(new AdminTestOperation("GET", TAGS, null, "blog:tag:query"));
        operations.add(new AdminTestOperation("GET", TAGS + "/detail/1", null, "blog:tag:query"));
        for (AdminTestOperation op : operations) {
            jdbc.update("UPDATE sys_permission SET status=CASE WHEN permission_code=? THEN 0 ELSE 1 END", op.getPermission());
            check(request(session, op.getMethod(), op.getPath(), op.getBody()), 403);
        }

        // 后台入口被撤销时，即使所有分类和标签操作仍有授权，也不得继续访问。
        jdbc.update("UPDATE sys_permission SET status=CASE WHEN permission_code='admin:access' THEN 0 ELSE 1 END");
        for (AdminTestOperation op : operations) {
            check(request(session, op.getMethod(), op.getPath(), op.getBody()), 403);
        }
        assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM sys_operation_log WHERE user_id=?", Integer.class, userId))
                .isZero();
    }

    /**
     * 只有后台入口的账号不能读取字典，网页和手机也不能互换令牌或混用凭据。
     */
    @Test
    void rejectsMissingPermissionsAndMixedCredentials() throws Exception {
        AdminTestSession web = login(ADMIN);
        AdminTestSession phone = login(PHONE);
        AdminTestSession blog = login(BLOG);
        for (String path : List.of(CATEGORIES, TAGS)) {
            check(builder(path), 401, "UNAUTHORIZED");
            check(builder(path).header("Authorization", phone.getToken()), 401);
            check(builder(path).header("Authorization", "Bearer " + web.getToken()), 401);
            check(builder(path).header("Origin", ADMIN).header("Cookie", COOKIE + phone.getToken()), 401);
            check(builder(path).header("Origin", ADMIN).header("Cookie", COOKIE + blog.getToken()), 401);
            check(request(blog, "GET", path, null), 403);
            check(request(phone, "GET", path, null).header("Cookie", COOKIE + web.getToken()), 403);
        }
        jdbc.update("UPDATE sys_user_role SET role_id=3 WHERE user_id=?", userId);
        for (AdminTestSession session : List.of(web, phone)) {
            check(request(session, "GET", CATEGORIES, null), 403);
            check(request(session, "GET", TAGS, null), 403);
        }
    }

    /**
     * 唯一约束冲突应指向具体字段，失败时不覆盖原记录，审计只保存错误码。
     *
     * @param client 登录终端
     */
    @ParameterizedTest
    @ValueSource(strings = {ADMIN, PHONE})
    void reportsUniqueConflicts(String client) throws Exception {
        AdminTestSession session = login(client);
        for (String path : List.of(CATEGORIES, TAGS)) {
            String name = path.equals(CATEGORIES) ? "categoryName" : "tagName";
            String add = path.equals(CATEGORIES) ? CATEGORY.replace("后端", "Go") : TAG.replace("缓存", "Go");
            String edit = path.equals(CATEGORIES) ? EDIT_CATEGORY.replace("dev", "go") : EDIT_TAG.replace("db", "go");
            JsonNode original = get(session, path + "/detail/1");
            JsonNode duplicate = check(request(session, "POST", path + "/add", add), 409, "UNIQUE_CONFLICT");
            assertThat(duplicate.at("/errors/0/field").asString()).isEqualTo(name);
            JsonNode conflict = check(request(session, "PUT", path + "/update/1", edit), 409, "UNIQUE_CONFLICT");
            assertThat(conflict.at("/errors/0/field").asString()).isEqualTo("slug");
            assertThat(get(session, path + "/detail/1")).isEqualTo(original);
        }
        await().untilAsserted(() -> assertThat(jdbc.queryForObject("""
                SELECT COUNT(*) FROM sys_operation_log WHERE user_id=? AND result=0 AND error_message='UNIQUE_CONFLICT'
                """, Integer.class, userId)).isEqualTo(4));
    }

    /**
     * 从独立 Redis 读取图形码答案，通过登录接口取得当前终端凭据。
     *
     * @param client 站点来源或移动端标记
     * @return 登录响应中的账号 ID 和会话凭据
     */
    private AdminTestSession login(String client) throws Exception {
        String header = PHONE.equals(client) ? "X-Client" : "Origin";
        String id = check(builder("/auth/captcha?type=image").header(header, client), 200, "OK")
                .at("/data/captchaId").asString();
        String answer = redis.opsForValue().get("drifting-leaves:captcha:" + id);
        String body = mapper.writeValueAsString(Map.of("username", "user" + userId, "password", "test1234"));
        HttpRequest.Builder login = builder("/auth/login").header(header, client).header("X-Captcha-Id", id)
                .header("X-Captcha-Code", answer.substring(answer.lastIndexOf(':') + 1))
                .header("Content-Type", "application/json").POST(HttpRequest.BodyPublishers.ofString(body));
        HttpResponse<String> response = http.send(login.build(), HttpResponse.BodyHandlers.ofString());
        assertThat(response.statusCode()).isEqualTo(200);
        JsonNode data = mapper.readTree(response.body()).path("data");
        String accountId = data.at("/account/user/userId").stringValue();
        assertThat(accountId).isEqualTo(String.valueOf(userId));
        if (PHONE.equals(client)) {
            assertThat(response.headers().firstValue("Set-Cookie")).isEmpty();
            return new AdminTestSession(client, data.path("token").stringValue(), accountId);
        }
        String cookie = response.headers().firstValue("Set-Cookie").orElseThrow();
        String prefix = ADMIN.equals(client) ? COOKIE : BLOG_COOKIE;
        assertThat(cookie).startsWith(prefix);
        assertThat(data.has("token")).isFalse();
        return new AdminTestSession(client, cookie.substring(prefix.length(), cookie.indexOf(';')), accountId);
    }

    /**
     * 使用当前测试的回环地址和随机端口构造请求。
     *
     * @param path 接口路径
     * @return 使用本地测试端口的请求构造器
     */
    private HttpRequest.Builder builder(String path) {
        return HttpRequest.newBuilder(URI.create("http://127.0.0.1:" + port + "/api" + path));
    }

    /**
     * 网页只带来源和 Cookie，手机只带登录签发的 Bearer。
     *
     * @param session 当前登录会话
     * @param method HTTP 方法
     * @param path 接口路径
     * @param body 请求体，无请求体时为空
     * @return 携带对应终端凭据的请求
     */
    private HttpRequest.Builder authenticated(AdminTestSession session, String method, String path, String body) {
        HttpRequest.Builder request = builder(path);
        if (PHONE.equals(session.getClient())) {
            request.header("Authorization", "Bearer " + session.getToken());
        } else {
            String prefix = ADMIN.equals(session.getClient()) ? COOKIE : BLOG_COOKIE;
            request.header("Origin", session.getClient()).header("Cookie", prefix + session.getToken());
        }
        if (body != null) {
            request.header("Content-Type", "application/json").method(method, HttpRequest.BodyPublishers.ofString(body));
        }
        return request;
    }

    /**
     * 受保护的写操作使用登录响应中的账号 ID。
     *
     * @param session 当前登录会话
     * @param method HTTP 方法
     * @param path 接口路径
     * @param body 请求体，无请求体时为空
     * @return 按读写要求设置请求头的请求
     */
    private HttpRequest.Builder request(AdminTestSession session, String method, String path, String body) {
        HttpRequest.Builder request = authenticated(session, method, path, body);
        return body == null ? request : request.header(EXPECTED, session.getAccountId());
    }

    /**
     * 查询指定资源，核对成功响应并取出业务数据。
     *
     * @param session 当前登录会话
     * @param path 接口路径
     * @return 响应中的业务数据
     */
    private JsonNode get(AdminTestSession session, String path) throws Exception {
        return check(request(session, "GET", path, null), 200, "OK").path("data");
    }

    /**
     * 执行授权后的写请求，核对响应并取出业务数据。
     *
     * @param session 当前登录会话
     * @param method HTTP 方法
     * @param path 接口路径
     * @param body 请求体，无请求体时为空
     * @return 响应中的业务数据
     */
    private JsonNode write(AdminTestSession session, String method, String path, String body) throws Exception {
        return check(request(session, method, path, body), 200, "OK").path("data");
    }

    /**
     * 发送请求并核对 HTTP 状态和统一响应结构。
     *
     * @param request 待发送的请求
     * @param status 预期 HTTP 状态
     */
    private void check(HttpRequest.Builder request, int status) throws Exception {
        check(request, status, null);
    }

    /**
     * 验证 HTTP 状态、统一响应结构和业务码。
     *
     * @param request 待发送请求
     * @param status 预期 HTTP 状态
     * @param code 预期业务码，为空时仅检查响应结构和状态
     * @return 完整响应体
     */
    private JsonNode check(HttpRequest.Builder request, int status, String code) throws Exception {
        HttpResponse<String> response = http.send(request.build(), HttpResponse.BodyHandlers.ofString());
        assertThat(response.statusCode()).as("%s %s", response.request().method(), response.uri()).isEqualTo(status);
        JsonNode result = mapper.readTree(response.body());
        if (code != null) {
            assertThat(result.path("code").asString()).isEqualTo(code);
        }
        assertThat(result.path("errors").isArray()).isTrue();
        if (status == 200) {
            assertThat(response.headers().firstValue("Cache-Control")).contains("no-store");
            assertThat(response.headers().firstValue("Location")).isEmpty();
            assertThat(result.path("errors").isEmpty()).isTrue();
        } else {
            assertThat(result.path("data").isNull()).isTrue();
        }
        return result;
    }
}
