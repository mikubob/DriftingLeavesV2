package com.xuan.controller.admin;

import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.TestPropertySource;
import org.springframework.transaction.support.TransactionTemplate;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.node.ObjectNode;

import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;
import java.util.stream.IntStream;

import static org.assertj.core.api.Assertions.assertThat;
import static org.awaitility.Awaitility.await;

/**
 * 使用独立内存库和真实 HTTP 会话，检查站点后台写入及三站公开结果。
 */
@EnabledIfEnvironmentVariable(named = "TEST_REDIS_PORT", matches = "[0-9]+")
@TestPropertySource(properties = {
        "spring.datasource.url=jdbc:h2:mem:admin_site;MODE=MySQL",
        "app.sites.cv-base-url=https://cv.test", "app.sites.home-base-url=https://home.test"
})
class AdminSiteApiTest extends AdminFileApiSupport {

    private static final String HOME = "https://home.test";
    private static final String CV = "https://cv.test";
    private static final String CONFIG = "/admin/configs";
    private static final String PROFILE = "/admin/profile";
    private static final String SOCIAL = "/admin/socials";
    private static final String SKILL = "/admin/skills";
    private static final String EXPERIENCE = "/admin/experiences";
    private static final String LINK = "/admin/links";
    private static final String SITE_FORM = """
            {"configValue":{"title":"Leaves","description":"介绍","icp":"","publicSecurityRecord":"",
            "startDate":"2024-02-29"},"description":"站点","isPublic":1}
            """;
    private static final String POLICY = """
            {"configValue":{"enabled":true,"reviewRequired":false},"description":null,"isPublic":0}
            """;
    private static final String CARD = """
            {"nickname":"站长","tagline":"开发","description":"简介","location":"湖南","avatar":null,
            "website":"https://home.test","githubUrl":"https://github.com/test","publicEmail":"show@example.test"}
            """;
    private static final String SOCIAL_FORM = """
            {"name":"主页","url":"https://example.test","icon":"github","sortOrder":7,"status":1}
            """;
    private static final String SKILL_FORM = """
            {"name":"Java","description":"开发","icon":"java","sortOrder":7,"status":1}
            """;
    private static final String EXPERIENCE_FORM = """
            {"title":"学校","experienceType":0,"subtitle":"专业","logoUrl":null,"content":"**原文**",
            "startDate":"2020-09-01","endDate":"2024-06-01","sortOrder":7,"status":1}
            """;
    private static final String LINK_FORM = """
            {"linkName":"友站","url":"https://example.test","sortOrder":7,"status":1}
            """;

    @Autowired private TransactionTemplate transaction;

    /**
     * 沿用文件测试的授权、账号和文件表，补齐站点及删号联动需要的表。
     *
     * @param jdbc 隔离的站点内存库
     */
    @BeforeAll
    static void siteTables(@Autowired JdbcTemplate jdbc) {
        jdbc.execute("""
                CREATE TABLE blog_site_config(config_key VARCHAR PRIMARY KEY, config_value VARCHAR,
                    description VARCHAR, is_public INT, update_time TIMESTAMP);
                CREATE TABLE site_owner_profile(profile_id BIGINT PRIMARY KEY, nickname VARCHAR, tagline VARCHAR,
                    description VARCHAR, avatar VARCHAR, website VARCHAR, public_email VARCHAR, github_url VARCHAR,
                    location VARCHAR, create_time TIMESTAMP, update_time TIMESTAMP);
                CREATE TABLE home_social_link(social_id BIGINT AUTO_INCREMENT PRIMARY KEY, name VARCHAR, icon VARCHAR,
                    url VARCHAR, sort_order INT, status INT, create_time TIMESTAMP, update_time TIMESTAMP);
                CREATE TABLE cv_skill(skill_id BIGINT AUTO_INCREMENT PRIMARY KEY, name VARCHAR, icon VARCHAR,
                    description VARCHAR, sort_order INT, status INT, create_time TIMESTAMP, update_time TIMESTAMP);
                CREATE TABLE cv_experience(experience_id BIGINT AUTO_INCREMENT PRIMARY KEY, title VARCHAR,
                    experience_type INT, subtitle VARCHAR, logo_url VARCHAR, content VARCHAR, start_date DATE,
                    end_date DATE, sort_order INT, status INT, create_time TIMESTAMP, update_time TIMESTAMP);
                CREATE TABLE blog_friend_link(link_id BIGINT AUTO_INCREMENT PRIMARY KEY, link_name VARCHAR,
                    applicant_id BIGINT, source VARCHAR, url VARCHAR, avatar VARCHAR, description VARCHAR,
                    sort_order INT, status INT, create_time TIMESTAMP, update_time TIMESTAMP);
                CREATE UNIQUE INDEX uk_friend_link_applicant ON blog_friend_link(applicant_id);
                CREATE TABLE blog_friend_link_quota(user_id BIGINT PRIMARY KEY, submission_count INT);
                CREATE TABLE sys_user_oauth(user_id BIGINT);
                CREATE TABLE blog_rss_subscription(user_id BIGINT);
                CREATE TABLE blog_article_like(user_id BIGINT);
                CREATE TABLE blog_page_view(user_id BIGINT);
                ALTER TABLE blog_comment ADD status INT;
                ALTER TABLE blog_message ADD status INT;
                """);
    }

    /**
     * 每项使用独立登录账号，提供两个可绑定账号和一个停用账号。
     */
    @BeforeEach
    void prepareSite() {
        redis.delete(redis.keys("drifting-leaves:rate-limit:*Controller*"));
        jdbc.execute("""
                DELETE FROM blog_site_config; DELETE FROM site_owner_profile; DELETE FROM home_social_link;
                DELETE FROM cv_skill; DELETE FROM cv_experience; DELETE FROM blog_friend_link;
                DELETE FROM blog_friend_link_quota; DELETE FROM blog_comment; DELETE FROM blog_message;
                DELETE FROM sys_user WHERE user_id IN (61,62,63);
                INSERT INTO sys_user(user_id,username,nickname,status) VALUES
                    (61,'one','甲',1),(62,'two','乙',1),(63,'offline','丙',0);
                INSERT INTO sys_role_permission SELECT 1,permission_id FROM sys_permission
                    WHERE permission_code LIKE 'blog:config:%' OR permission_code LIKE 'site:ownerProfile:%'
                    OR permission_code LIKE 'home:social:%' OR permission_code LIKE 'cv:%'
                    OR permission_code LIKE 'blog:link:%';
                """);
    }

    /**
     * 两端可分别修改公开设置和策略，只向主页和博客发送公开站点字段。
     *
     * @param client 管理端类型
     */
    @ParameterizedTest
    @ValueSource(strings = {ADMIN, PHONE})
    void configVisibility(String client) throws Exception {
        AdminTestSession session = login(client);
        jdbc.execute("""
                INSERT INTO blog_comment VALUES(61,2); INSERT INTO blog_message VALUES(61,0);
                INSERT INTO blog_site_config VALUES('internal','{}',null,0,NOW());
                """);
        assertThat(get(session, CONFIG).isEmpty()).isTrue();
        JsonNode site = put(session, CONFIG + "/site", SITE_FORM);
        assertThat(site.at("/configValue/title").asString()).isEqualTo("Leaves");
        assertThat(site.path("updateTime").isString()).isTrue();
        for (String key : List.of("comment", "message")) {
            JsonNode saved = put(session, CONFIG + "/" + key, POLICY);
            assertThat(saved.at("/configValue/enabled").booleanValue()).isTrue();
            assertThat(get(session, CONFIG + "?configKey=" + key).get(0)).isEqualTo(saved);
        }
        assertThat(get(session, CONFIG).size()).isEqualTo(3);
        assertThat(jdbc.queryForObject("SELECT status FROM blog_comment", Integer.class)).isEqualTo(2);
        assertThat(jdbc.queryForObject("SELECT status FROM blog_message", Integer.class)).isZero();
        for (String origin : List.of(HOME, BLOG, CV)) {
            JsonNode data = publicData(origin, "/site");
            assertThat(data.toString()).doesNotContain("enabled", "reviewRequired");
            if (CV.equals(origin)) {
                assertThat(data.path("site").isNull()).isTrue();
            } else {
                assertThat(data.path("site")).isEqualTo(site.path("configValue"));
            }
        }
        put(session, CONFIG + "/site", SITE_FORM.replace(":1}", ":0}"));
        for (String origin : List.of(HOME, BLOG, CV)) {
            assertThat(publicData(origin, "/site").path("site").isNull()).isTrue();
        }
        await().untilAsserted(() -> assertThat(jdbc.queryForObject("""
                SELECT COUNT(*) FROM sys_operation_log WHERE user_id=? AND operation_target='blog:config'
                AND operation_data LIKE '%configKey%' AND operation_data NOT LIKE '%configValue%' AND result=1
                """, Integer.class, userId)).isEqualTo(4));
    }

    /**
     * 重复保存固定主键时，清空旧资料，保留名片创建时间和配置内容。
     */
    @Test
    void clearOptionalFieldsOnUpdate() throws Exception {
        AdminTestSession session = login(ADMIN);

        // 1. 配置说明与 JSON 中的站点介绍独立，清空说明不能改动介绍。
        JsonNode first = put(session, CONFIG + "/site", SITE_FORM);
        ObjectNode settings = (ObjectNode) mapper.readTree(SITE_FORM);
        JsonNode updated = put(session, CONFIG + "/site", settings.putNull("description").toString());
        assertThat(updated.path("description").isNull()).isTrue();
        assertThat(updated.path("configValue")).isEqualTo(first.path("configValue"));
        assertThat(get(session, CONFIG).get(0)).isEqualTo(updated);

        // 2. 再次提交完整名片，两端读到的可选字段都应为空。
        ObjectNode card = (ObjectNode) mapper.readTree(CARD);
        card.put("avatar", "https://images.test/owner.png");
        JsonNode created = put(session, PROFILE, card.toString());
        assertThat(created.path("createTime").isString()).isTrue();
        for (String key : List.of("description", "avatar", "website", "publicEmail", "githubUrl", "location")) {
            assertThat(created.path(key).isString()).isTrue();
            card.putNull(key);
        }
        JsonNode saved = put(session, PROFILE, card.toString());
        assertThat(saved.path("createTime")).isEqualTo(created.path("createTime"));
        assertThat(get(session, PROFILE)).isEqualTo(saved);
        assertThat(publicData(HOME, "/site").path("profile")).isEqualTo(card);
    }

    /**
     * 非法配置键、越界内容、日期及假布尔开关都不允许写入。
     */
    @Test
    void invalidConfigs() throws Exception {
        AdminTestSession session = login(PHONE);
        check(authenticated(session, CONFIG + "?configKey=internal"), 400);
        check(write(session, "PUT", CONFIG + "/internal", POLICY), 400);
        for (String body : List.of(POLICY.replace(":0}", ":1}"), POLICY.replace("true", "1"),
                POLICY.replace("false", "\"false\""), POLICY.replace("enabled", "enable"),
                POLICY.replace("\"enabled\"", "\"secret\":1,\"enabled\""), SITE_FORM)) {
            check(write(session, "PUT", CONFIG + "/message", body), 400);
        }
        for (String body : List.of(SITE_FORM.replace("2024", "2023"), SITE_FORM.replace("Leaves", " "),
                SITE_FORM.replace("Leaves", "字".repeat(101)), SITE_FORM.replace("介绍", "字".repeat(5500)),
                SITE_FORM.replace("icp", "secret"), SITE_FORM.replace(":1}", ":1.1}"), POLICY,
                "{\"configValue\":[],\"description\":null,\"isPublic\":0}")) {
            check(write(session, "PUT", CONFIG + "/site", body), 400);
        }
        assertThat(get(session, CONFIG).isEmpty()).isTrue();
    }

    /**
     * 首次填写、再次编辑和清空可选字段均可立即从三个来源读取，登录邮箱保持原值。
     *
     * @param client 管理端类型
     */
    @ParameterizedTest
    @ValueSource(strings = {ADMIN, PHONE})
    void ownerProfile(String client) throws Exception {
        AdminTestSession session = login(client);
        jdbc.update("UPDATE sys_user SET email='login@example.test' WHERE user_id=?", userId);
        assertThat(get(session, PROFILE).isNull()).isTrue();
        JsonNode saved = put(session, PROFILE, CARD);
        assertThat(saved.path("profileId").stringValue()).isEqualTo("1");
        assertThat(get(session, PROFILE)).isEqualTo(saved);
        for (String origin : List.of(HOME, BLOG, CV)) {
            JsonNode profile = publicData(origin, "/site").path("profile");
            assertThat(profile).isEqualTo(mapper.readTree(CARD));
            assertThat(profile.toString()).doesNotContain("login@", "profileId", "createTime");
        }
        put(session, PROFILE, CARD.replace("\"show@example.test\"", "null").replace("站长", "作者"));
        for (String origin : List.of(HOME, BLOG, CV)) {
            JsonNode profile = publicData(origin, "/site").path("profile");
            assertThat(profile.path("publicEmail").isNull()).isTrue();
            assertThat(profile.path("nickname").asString()).isEqualTo("作者");
        }
        assertThat(jdbc.queryForObject("SELECT email FROM sys_user WHERE user_id=?", String.class, userId))
                .isEqualTo("login@example.test");
    }

    /**
     * 无效网址、邮箱和不完整的保存请求不能覆盖原资料。
     */
    @Test
    void invalidProfile() throws Exception {
        AdminTestSession session = login(ADMIN);
        for (String body : List.of(CARD.replace("站长", "  "), CARD.replace("开发", "a".repeat(101)),
                CARD.replace("show@example.test", "broken"), CARD.replace("https://home.test", "file:///home"),
                CARD.replace("github.com", "u:p@host"), CARD.replace("\"avatar\":null,", ""),
                CARD.replace("location", "password"))) {
            check(write(session, "PUT", PROFILE, body), 400);
        }
        assertThat(get(session, PROFILE).isNull()).isTrue();
    }

    /**
     * 两端均能保存单邮箱链接，隐藏项只在后台出现，编辑后公开列表立即变更。
     *
     * @param client 管理端类型
     */
    @ParameterizedTest
    @ValueSource(strings = {ADMIN, PHONE})
    void socialVisibility(String client) throws Exception {
        AdminTestSession session = login(client);
        JsonNode first = create(session, SOCIAL, SOCIAL_FORM);
        String mail = SOCIAL_FORM.replace("主页", "邮箱").replace("github", "mail")
                .replace("https://example.test", "mailto:a+b@example.test");
        String id = create(session, SOCIAL, mail).path("socialId").stringValue();
        assertThat(get(session, SOCIAL).get(0)).isEqualTo(first);
        assertThat(get(session, SOCIAL + "?id=" + id + "&status=1").get(0).path("icon").asString()).isEqualTo("mail");
        put(session, SOCIAL + "/" + id, mail.replace("\"mail\"", "null"));
        put(session, SOCIAL + "/status", mapper.writeValueAsString(
                Map.of("status", 0, "ids", List.of(first.path("socialId").stringValue()))));
        for (String origin : List.of(HOME, BLOG, CV)) {
            JsonNode links = publicData(origin, "/site").path("socials");
            assertThat(links.size()).isOne();
            assertThat(links.at("/0/url").asString()).isEqualTo("mailto:a+b@example.test");
            assertThat(links.at("/0/icon").isNull()).isTrue();
            assertThat(links.toString()).doesNotContain("status", "createTime");
        }
        assertThat(get(session, SOCIAL).size()).isEqualTo(2);
    }

    /**
     * 拒绝多收件人、带参数的邮箱和未注册图标。
     */
    @Test
    void invalidSocial() throws Exception {
        AdminTestSession session = login(ADMIN);
        for (String url : List.of("mailto:", "mailto:a", "mailto:a@test.com,b@test.com", "mailto:a@test.com?cc=b",
                "mailto:a%0d%0a@example.test", "mailto:a@test.com#x", "javascript:alert(1)", "/api/health")) {
            check(write(session, "POST", SOCIAL, SOCIAL_FORM.replace("https://example.test", url)), 400);
        }
        for (String icon : List.of("unknown-key", "<svg>", "data:image/png;base64,abc", "file:///a.png")) {
            check(write(session, "POST", SOCIAL, SOCIAL_FORM.replace("github", icon)), 400);
            check(write(session, "POST", SKILL, SKILL_FORM.replace("java", icon)), 400);
        }
    }

    /**
     * 后台保留原文，公开端仅渲染当前页，隐藏项不参与数量和类型筛选。
     *
     * @param client 管理端类型
     */
    @ParameterizedTest
    @ValueSource(strings = {ADMIN, PHONE})
    void experienceVisibility(String client) throws Exception {
        AdminTestSession session = login(client);
        String raw = "**原文**<script>alert(1)</script>";
        String form = EXPERIENCE_FORM.replace("**原文**", raw);
        for (int type = 0; type < 3; type++) {
            JsonNode row = create(session, EXPERIENCE, form.replace("Type\":0", "Type\":" + type));
            assertThat(row.path("content").asString()).isEqualTo(raw);
            assertThat(row.has("htmlContent")).isFalse();
            assertThat(row.path("experienceType").asInt()).isEqualTo(type);
            JsonNode page = get(session, EXPERIENCE + "?experienceType=" + type);
            assertThat(page.at("/records/0")).isEqualTo(row);
            assertThat(page.path("total").stringValue()).isEqualTo("1");
        }
        JsonNode order = get(session, EXPERIENCE + "/order");
        String id = order.at("/0/id").stringValue();
        put(session, EXPERIENCE + "/" + id, form.replace("\"2024-06-01\"", "null"));
        JsonNode visible = publicData(CV, "/cv/experiences?pageSize=1");
        assertThat(visible.path("total").stringValue()).isEqualTo("3");
        assertThat(visible.at("/records/0/htmlContent").asString()).contains("<strong>原文</strong>")
                .doesNotContain("<script", "alert(");
        assertThat(visible.at("/records/0/endDate").isNull()).isTrue();
        assertThat(visible.at("/records/0").has("content")).isFalse();
        put(session, EXPERIENCE + "/status", mapper.writeValueAsString(Map.of("status", 0, "ids", List.of(id))));
        assertThat(publicData(CV, "/cv/experiences?experienceType=0").path("total").asString()).isEqualTo("0");
        assertThat(publicData(CV, "/cv/experiences").path("total").asString()).isEqualTo("2");
        assertThat(get(session, EXPERIENCE + "/order")).isEqualTo(order);
        assertThat(get(session, EXPERIENCE + "?pageSize=1&page=4").path("records").isEmpty()).isTrue();
    }

    /**
     * UTF-8 三字节汉字恰好填满 TEXT 时允许保存，再加一字节即拒绝。
     */
    @Test
    void experienceLimits() throws Exception {
        AdminTestSession session = login(PHONE);
        String content = "文".repeat(21845);
        JsonNode row = create(session, EXPERIENCE, EXPERIENCE_FORM.replace("**原文**", content));
        String path = EXPERIENCE + "/" + row.path("experienceId").stringValue();
        for (String body : List.of(EXPERIENCE_FORM.replace("**原文**", content + "1"),
                EXPERIENCE_FORM.replace("**原文**", "  "), EXPERIENCE_FORM.replace("2024-06-01", "2018-03-02"),
                EXPERIENCE_FORM.replace("2020-09-01", "2021-02-29"), EXPERIENCE_FORM.replace("Type\":0", "Type\":3"),
                EXPERIENCE_FORM.replace("Type\":0", "Type\":1.5"), EXPERIENCE_FORM.replace("学校", "a".repeat(201)))) {
            check(write(session, "PUT", path, body), 400);
        }
        assertThat(get(session, EXPERIENCE).at("/records/0/content").asString()).isEqualTo(content);
        check(authenticated(session, EXPERIENCE + "?experienceType=3"), 400);
    }

    /**
     * 同序时按 ID 分页，调整顺序和状态后复读公开结果。
     *
     * @param client 管理端类型
     */
    @ParameterizedTest
    @ValueSource(strings = {ADMIN, PHONE})
    void skillVisibility(String client) throws Exception {
        AdminTestSession session = login(client);
        String first = create(session, SKILL, SKILL_FORM).path("skillId").stringValue();
        String second = create(session, SKILL, SKILL_FORM.replace("Java", "SQL")).path("skillId").stringValue();
        assertThat(publicData(CV, "/cv/skills?pageSize=1&page=2").at("/records/0/skillId").asString()).isEqualTo(second);
        put(session, SKILL + "/" + second, SKILL_FORM.replace("\"开发\"", "null")
                .replace("\"java\"", "\"https://images.test/icon.png\""));
        put(session, SKILL + "/order", mapper.writeValueAsString(Map.of("ids", List.of(second, first))));
        JsonNode visible = publicData(CV, "/cv/skills?pageSize=1");
        assertThat(visible.at("/records/0/icon").asString()).isEqualTo("https://images.test/icon.png");
        assertThat(visible.at("/records/0/description").isNull()).isTrue();
        assertThat(visible.path("totalPages").stringValue()).isEqualTo("2");
        put(session, SKILL + "/status", mapper.writeValueAsString(Map.of("status", 0, "ids", List.of(second))));
        assertThat(get(session, SKILL).size()).isEqualTo(2);
        JsonNode hidden = publicData(CV, "/cv/skills?pageSize=1");
        assertThat(hidden.path("total").stringValue()).isEqualTo("1");
        assertThat(hidden.at("/records/0/skillId").stringValue()).isEqualTo(first);
    }

    /**
     * 后台和申请来源共用绑定名额，换绑、下架、解绑与删除均不改写当日申请次数。
     *
     * @param client 管理端类型
     */
    @ParameterizedTest
    @ValueSource(strings = {ADMIN, PHONE})
    void linkBinding(String client) throws Exception {
        AdminTestSession session = login(client);
        jdbc.execute("""
                INSERT INTO blog_friend_link(link_id,link_name,applicant_id,source,status,sort_order,url)
                    VALUES(9001,'申请',61,'APPLICATION',0,1,'https://site.test');
                INSERT INTO blog_friend_link_quota VALUES(61,3);
                """);
        String path = LINK + "/9001";
        String first = LINK_FORM.replace("{", "{\"applicantId\":\"61\",");
        String second = first.replace("61", "62");
        JsonNode retained = put(session, path, LINK_FORM);
        assertThat(retained.path("applicant")).isEqualTo(mapper.readTree("""
                {"userId":"61","nickname":"甲"}
                """));
        check(write(session, "POST", LINK, first), 409, "UNIQUE_CONFLICT");
        JsonNode changed = put(session, path, second);
        assertThat(changed.path("source").asString()).isEqualTo("APPLICATION");
        assertThat(changed.at("/applicant/userId").asString()).isEqualTo("62");
        assertThat(get(session, LINK + "?status=1&source=APPLICATION&applicantId=62").at("/records/0")).isEqualTo(changed);
        JsonNode admin = create(session, LINK, first);
        assertThat(admin.path("source").asString()).isEqualTo("ADMIN");
        check(write(session, "PUT", path, first.replace("友站", "冲突")), 409);
        assertThat(get(session, LINK + "?id=9001").at("/records/0")).isEqualTo(changed);
        for (int status : List.of(2, 0, 1)) {
            put(session, LINK + "/status", mapper.writeValueAsString(Map.of("ids", List.of("9001"), "status", status)));
            JsonNode row = get(session, LINK + "?applicantId=62&status=" + status).at("/records/0");
            assertThat(row.path("source").asString()).isEqualTo("APPLICATION");
            check(write(session, "POST", LINK, second), 409);
        }
        assertThat(put(session, path, first.replace("\"61\"", "null")).path("applicant").isNull()).isTrue();
        create(session, LINK, second);
        check(authenticated(session, LINK + "?ids=" + admin.path("linkId").asString())
                .header(EXPECTED, session.getAccountId()).DELETE(), 200);
        create(session, LINK, first);
        assertThat(jdbc.queryForObject("SELECT submission_count FROM blog_friend_link_quota", Integer.class)).isEqualTo(3);
    }

    /**
     * 禁止伪造来源和绑定停用账号。删号只解除绑定，不删除友链或改变来源。
     */
    @Test
    void linkAccountDeletion() throws Exception {
        AdminTestSession session = login(ADMIN);
        for (String field : List.of("\"source\":\"APPLICATION\"", "\"applicantId\":\"63\"", "\"applicantId\":61",
                "\"applicantId\":\"061\"", "\"applicantId\":\"999\"", "\"applicantSpecified\":true")) {
            check(write(session, "POST", LINK, LINK_FORM.replace("{", "{" + field + ",")), 400);
        }
        for (String query : List.of("source=admin", "source=OTHER", "applicantId=00", "status=3", "pageSize=101")) {
            check(authenticated(session, LINK + "?" + query), 400);
        }
        jdbc.execute("""
                INSERT INTO blog_friend_link(link_id,link_name,applicant_id,source,status,sort_order,url)
                    VALUES(9010,'申请',61,'APPLICATION',2,1,'https://site.test');
                UPDATE sys_user SET status=0 WHERE user_id=61;
                """);
        assertThat(put(session, LINK + "/9010", LINK_FORM).at("/applicant/userId").asString()).isEqualTo("61");
        check(authenticated(session, "/admin/users?ids=61").header(EXPECTED, session.getAccountId()).DELETE(), 200);
        JsonNode record = get(session, LINK + "?source=APPLICATION").at("/records/0");
        assertThat(record.path("linkId").asString()).isEqualTo("9010");
        assertThat(record.path("applicant").isNull()).isTrue();
    }

    /**
     * 四个列表都要拒绝缺失、多余、重复及只含展示项的顺序，整批缺项时保留旧记录。
     *
     * @param client 操作终端
     */
    @ParameterizedTest
    @ValueSource(strings = {ADMIN, PHONE})
    void catalogOperations(String client) throws Exception {
        AdminTestSession session = login(client);
        for (String path : List.of(SOCIAL, SKILL, EXPERIENCE, LINK)) {
            String form = form(path);
            String id = idField(path);
            String first = create(session, path, form).path(id).stringValue();
            // 原值保存仍应返回同一条记录。
            assertThat(put(session, path + "/" + first, form).path(id).asString()).isEqualTo(first);
            String last = create(session, path, form.replace("status\":1", "status\":0")).path(id).stringValue();
            boolean paged = path.equals(EXPERIENCE) || path.equals(LINK);
            String orderPath = paged ? path + "/order" : path;
            JsonNode order = get(session, orderPath);
            assertThat(order.size()).isEqualTo(2);
            if (paged) {
                assertThat(order.get(0).size()).isEqualTo(3);
                assertThat(order.at("/0/label").isString()).isTrue();
                assertThat(get(session, path + "?pageSize=1").path("total").asString()).isEqualTo("2");
            }
            assertThat(order.get(0).path(paged ? "id" : id).stringValue()).isEqualTo(first);
            assertThat(get(session, path + "?id=" + last + "&status=1").toString()).doesNotContain("\"" + id + "\"");
            check(authenticated(session, path + "?id=01"), 400);
            check(authenticated(session, path + "?status=3"), 400);
            check(write(session, "PUT", path + "/01", form), 400);
            check(write(session, "PUT", path + "/999999", form), 404);
            for (List<String> invalid : List.of(List.of(first), List.of(first, first), List.of(first, "999999"),
                    List.of(last, first, "999999"))) {
                check(write(session, "PUT", path + "/order", mapper.writeValueAsString(Map.of("ids", invalid))), 400);
            }
            check(write(session, "PUT", path + "/status", mapper.writeValueAsString(
                    Map.of("ids", List.of(first, "999999"), "status", 0))), 404);
            check(authenticated(session, path + "?ids=" + first + ",999999").header(EXPECTED, session.getAccountId())
                    .DELETE(), 404);
            assertThat(get(session, orderPath)).isEqualTo(order);
            assertThat(get(session, path + "?status=1").toString()).contains("\"" + id + "\":\"" + first + "\"");
            put(session, path + "/order", mapper.writeValueAsString(Map.of("ids", List.of(first, last))));
            assertThat(get(session, orderPath).at("/0/sortOrder").asInt()).isZero();
            put(session, path + "/order", mapper.writeValueAsString(Map.of("ids", List.of(last, first))));
            JsonNode sorted = get(session, orderPath);
            assertThat(sorted.get(0).path(paged ? "id" : id).asString()).isEqualTo(last);
            assertThat(sorted.at("/1/sortOrder").asInt()).isOne();
            String enable = mapper.writeValueAsString(Map.of("ids", List.of(first, last), "status", 1));
            put(session, path + "/status", enable);
            // 已全部启用时，更新零行也应成功。
            put(session, path + "/status", enable);
            assertThat(get(session, path + "?status=0").toString()).doesNotContain("\"" + id + "\"");
            check(authenticated(session, path + "?ids=" + last + "," + first).header(EXPECTED, session.getAccountId())
                    .DELETE(), 200, "OK");
            assertThat(get(session, orderPath).isEmpty()).isTrue();
        }
    }

    /**
     * 超过一百项时只允许完整排序，状态和删除仍按批次限制。
     *
     * @param path 列表路径
     */
    @ParameterizedTest
    @ValueSource(strings = {SOCIAL, EXPERIENCE, SKILL, LINK})
    void batchLimits(String path) throws Exception {
        AdminTestSession session = login(PHONE);
        String insert = switch (path) {
            case SOCIAL -> "INSERT INTO home_social_link(social_id,name,status,sort_order)";
            case SKILL -> "INSERT INTO cv_skill(skill_id,name,status,sort_order)";
            case EXPERIENCE -> "INSERT INTO cv_experience(experience_id,title,status,sort_order)";
            default -> "INSERT INTO blog_friend_link(link_id,link_name,status,sort_order)";
        };
        jdbc.execute(insert + " SELECT X, 'test', MOD(X,2), 7 FROM SYSTEM_RANGE(1,101)");
        String order = path.equals(EXPERIENCE) || path.equals(LINK) ? path + "/order" : path;
        List<String> ids = IntStream.rangeClosed(1, 101).mapToObj(x -> String.valueOf(102 - x)).toList();
        assertThat(get(session, order).size()).isEqualTo(101);
        put(session, path + "/order", mapper.writeValueAsString(Map.of("ids", ids)));
        assertThat(get(session, order).at("/100/sortOrder").asInt()).isEqualTo(100);
        for (List<String> bad : List.of(ids, List.of("1", "1"), List.of("0"), List.of("02"), List.<String>of())) {
            check(write(session, "PUT", path + "/status", mapper.writeValueAsString(Map.of("ids", bad, "status", 1))), 400);
            check(authenticated(session, path + "?ids=" + String.join(",", bad)).header(EXPECTED, session.getAccountId())
                    .DELETE(), 400);
        }
        for (String body : List.of("{\"ids\":[1]}", "{\"ids\":[]}", "{\"ids\":[\"1\"],\"extra\":true}")) {
            check(write(session, "PUT", path + "/order", body), 400);
        }
        List<String> batch = ids.subList(0, 100);
        put(session, path + "/status", mapper.writeValueAsString(Map.of("ids", batch, "status", 0)));
        check(authenticated(session, path + "?ids=" + String.join(",", batch)).header(EXPECTED, session.getAccountId())
                .DELETE(), 200);
        assertThat(get(session, order).size()).isOne();
    }

    /**
     * 每项入口、操作码与预期账号分别校验。分页列表的专用顺序读取还要编辑权限。
     *
     * @param client 管理端类型
     */
    @ParameterizedTest
    @ValueSource(strings = {ADMIN, PHONE})
    void permissions(String client) throws Exception {
        AdminTestSession session = login(client);
        for (String path : List.of(CONFIG, PROFILE, SOCIAL, EXPERIENCE, SKILL, LINK)) {
            String prefix = permission(path);
            boolean singleton = CONFIG.equals(path) || PROFILE.equals(path);
            boolean paged = LINK.equals(path) || EXPERIENCE.equals(path);
            String target = CONFIG.equals(path) ? CONFIG + "/site" : singleton ? path : path + "/1";
            String body = form(path);
            check(write(session, "PUT", target, body).setHeader(EXPECTED, "42"), 409);
            check(authenticated(session, target).header("Content-Type", "application/json")
                    .PUT(HttpRequest.BodyPublishers.ofString(body)), 400);
            changeGrant("admin:access", 0);
            check(authenticated(session, path), 403);
            changeGrant("admin:access", 1);
            changeGrant(prefix + ":query", 0);
            check(authenticated(session, path), 403);
            if (paged) {
                check(authenticated(session, path + "/order"), 403);
            }
            changeGrant(prefix + ":query", 1);
            changeGrant(prefix + ":update", 0);
            check(write(session, "PUT", target, body), 403);
            if (paged) {
                check(authenticated(session, path + "/order"), 403);
            }
            if (!singleton) {
                check(write(session, "PUT", path + "/status", "{\"ids\":[\"1\"],\"status\":0}"), 403);
                check(write(session, "PUT", path + "/order", "{\"ids\":[\"1\"]}"), 403);
                changeGrant(prefix + ":create", 0);
                changeGrant(prefix + ":delete", 0);
                check(write(session, "POST", path, body), 403);
                check(authenticated(session, path + "?ids=1").header(EXPECTED, session.getAccountId()).DELETE(), 403);
                changeGrant(prefix + ":create", 1);
                changeGrant(prefix + ":delete", 1);
            }
            changeGrant(prefix + ":update", 1);
        }
    }

    /**
     * 入口或操作范围单独降为本人时均拒绝站长资料和展示列表维护。
     *
     * @param entry 是否只降低入口范围
     */
    @ParameterizedTest
    @ValueSource(booleans = {true, false})
    void allScope(boolean entry) throws Exception {
        AdminTestSession session = login(ADMIN);
        jdbc.execute("UPDATE sys_role_permission SET role_id=2 WHERE role_id=1 AND permission_id IN "
                + "(SELECT permission_id FROM sys_permission WHERE permission_code "
                + (entry ? "=" : "<>") + "'admin:access')");
        check(authenticated(session, PROFILE), 403);
        check(write(session, "PUT", PROFILE, CARD), 403);
        for (String path : List.of(SOCIAL, EXPERIENCE, SKILL)) {
            check(authenticated(session, path), 403);
            check(write(session, "POST", path, form(path)), 403);
            check(write(session, "PUT", path + "/1", form(path)), 403);
            check(write(session, "PUT", path + "/status", "{\"ids\":[\"1\"],\"status\":0}"), 403);
            check(write(session, "PUT", path + "/order", "{\"ids\":[\"1\"]}"), 403);
            check(authenticated(session, path + "?ids=1").header(EXPECTED, session.getAccountId()).DELETE(), 403);
        }
        check(authenticated(session, EXPERIENCE + "/order"), 403);
        put(session, CONFIG + "/site", SITE_FORM);
        create(session, LINK, LINK_FORM);
    }

    /**
     * 站点写入只检查本次操作的权限，撤权提交则拒绝，撤权回滚则继续保存。
     *
     * @param path 后台资源路径
     */
    @ParameterizedTest
    @ValueSource(strings = {CONFIG, PROFILE, SOCIAL, EXPERIENCE, SKILL, LINK})
    void checksGrantsAfterCommitAndRollback(String path) throws Exception {
        AdminTestSession session = login(PHONE);
        boolean singleton = CONFIG.equals(path) || PROFILE.equals(path);
        String method = singleton ? "PUT" : "POST";
        String target = CONFIG.equals(path) ? path + "/site" : path;
        String code = permission(path) + (singleton ? ":update" : ":create");
        // 1. 撤权回滚后，原会话仍有权写入。
        transaction.executeWithoutResult(status -> {
            changeGrant(code, 0);
            status.setRollbackOnly();
        });
        check(write(session, method, target, form(path)), singleton ? 200 : 201, "OK");

        // 2. 撤权提交后，同一终端的下一次写入被拒绝。
        transaction.executeWithoutResult(status -> changeGrant(code, 0));
        check(write(session, method, target, form(path)), 403, "FORBIDDEN");
        JsonNode result = get(session, path);
        if (!singleton) {
            assertThat(result.isArray() ? result.size() : result.path("records").size()).isOne();
        }
    }

    /**
     * 恢复权限缺项时，有权维护配置的账号仍可以保存站点设置。
     */
    @Test
    void writesConfigWithoutRecoveryDictionary() throws Exception {
        AdminTestSession session = login(ADMIN);
        assertThat(jdbc.update("DELETE FROM sys_permission WHERE permission_code='sys:role:grant'")).isOne();
        try {
            put(session, CONFIG + "/site", SITE_FORM);
            assertThat(get(session, CONFIG).at("/0/configValue/title").asString()).isEqualTo("Leaves");
        } finally {
            jdbc.update("INSERT INTO sys_permission SELECT * FROM seed_permission WHERE permission_code='sys:role:grant'");
        }
    }

    /**
     * 切换单个权限，模拟请求间的授权变化。
     *
     * @param code 权限码
     * @param status 启用状态
     */
    private void changeGrant(String code, int status) {
        assertThat(jdbc.update("UPDATE sys_permission SET status=? WHERE permission_code=?", status, code)).isOne();
    }

    /**
     * 为不同资源选择合法的完整表单。
     *
     * @param path 后台路径
     * @return 请求 JSON
     */
    private String form(String path) {
        return switch (path) {
            case CONFIG -> SITE_FORM;
            case PROFILE -> CARD;
            case SOCIAL -> SOCIAL_FORM;
            case EXPERIENCE -> EXPERIENCE_FORM;
            case SKILL -> SKILL_FORM;
            case LINK -> LINK_FORM;
            default -> throw new IllegalArgumentException(path);
        };
    }

    /**
     * 查询每项操作对应的权限组。
     *
     * @param path 后台路径
     * @return 权限前缀
     */
    private String permission(String path) {
        return switch (path) {
            case CONFIG -> "blog:config";
            case PROFILE -> "site:ownerProfile";
            case SOCIAL -> "home:social";
            case EXPERIENCE -> "cv:experience";
            case SKILL -> "cv:skill";
            case LINK -> "blog:link";
            default -> throw new IllegalArgumentException(path);
        };
    }

    /**
     * 读取独立管理记录的主键名。
     *
     * @param path 列表路径
     * @return 后台响应中的 ID 字段
     */
    private String idField(String path) {
        return switch (path) {
            case SOCIAL -> "socialId";
            case EXPERIENCE -> "experienceId";
            case SKILL -> "skillId";
            case LINK -> "linkId";
            default -> throw new IllegalArgumentException(path);
        };
    }

    /**
     * 两端争抢同一个名额，只允许一方绑定成功。另一条记录不得被部分修改。
     *
     * @param edit 是否并发换绑两条已有记录
     */
    @ParameterizedTest
    @ValueSource(booleans = {false, true})
    void concurrentApplicant(boolean edit) throws Exception {
        AdminTestSession web = login(ADMIN);
        AdminTestSession phone = login(PHONE);
        String target = LINK_FORM.replace("{", "{\"applicantId\":\"61\",").replace("友站", "绑定");
        String first = edit ? "/" + create(web, LINK, LINK_FORM).path("linkId").asString() : "";
        String second = edit ? "/" + create(phone, LINK, LINK_FORM).path("linkId").asString() : "";
        String method = edit ? "PUT" : "POST";
        try (ExecutorService executor = Executors.newFixedThreadPool(2)) {
            // 1. 两端同时提交，由唯一索引拒绝重复绑定。
            Future<Integer> left = executor.submit(() -> http.send(write(web, method, LINK + first, target)
                    .build(), HttpResponse.BodyHandlers.ofString()).statusCode());
            Future<Integer> right = executor.submit(() -> http.send(write(phone, method, LINK + second, target)
                    .build(), HttpResponse.BodyHandlers.ofString()).statusCode());
            assertThat(List.of(left.get(5, TimeUnit.SECONDS), right.get(5, TimeUnit.SECONDS)))
                    .containsExactlyInAnyOrder(edit ? 200 : 201, 409);
        }

        // 2. 失败方不能创建第二条绑定，也不能把原名称改掉。
        assertThat(get(web, LINK + "?applicantId=61").path("total").asString()).isEqualTo("1");
        assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM blog_friend_link WHERE link_name='友站'",
                Integer.class)).isEqualTo(edit ? 1 : 0);
        await().untilAsserted(() -> assertThat(jdbc.queryForObject("""
                SELECT COUNT(*) FROM sys_operation_log WHERE user_id=? AND operation_target='blog:link' AND result=0
                """, Integer.class, userId)).isOne());
    }

    /**
     * 同一展示图在五个表单中都要核对公开分区、归属、原文件预览路径和删除后的失效地址。
     *
     * @param path 保存图片的资源
     */
    @ParameterizedTest
    @ValueSource(strings = {PROFILE, SOCIAL, EXPERIENCE, SKILL, LINK})
    void displayImage(String path) throws Exception {
        AdminTestSession session = login(ADMIN);
        String key = switch (path) {
            case EXPERIENCE -> "logoUrl";
            case SOCIAL, SKILL -> "icon";
            default -> "avatar";
        };
        String method = path.equals(PROFILE) ? "PUT" : "POST";
        String url = BLOG + "/api/blog/display-images/";
        ObjectNode body = (ObjectNode) mapper.readTree(form(path));
        jdbc.update("""
                INSERT INTO blog_file VALUES
                (71,61,'a.png','local','','public/images/a.png','image/png','AVATAR',10,NOW()),
                (72,?,'b.png','local','','private/images/b.png','image/png','AVATAR',10,NOW()),
                (73,?,'c.png','local','','public/images/c.png','image/png','AVATAR',10,NOW())
                """, userId, userId);
        jdbc.execute("""
                UPDATE sys_role_permission SET role_id=2 WHERE permission_id IN
                    (SELECT permission_id FROM sys_permission WHERE permission_code='blog:file:query')
                """);
        check(write(session, method, path, body.put(key, url + 71).toString()), 404);
        check(write(session, method, path, body.put(key, url + 72).toString()), 404);
        check(write(session, method, path, body.put(key, BLOG + "/api/admin/files/73/content").toString()), 400);
        check(write(session, method, path, body.put(key, url + "73?token=bad").toString()), 400);
        check(write(session, method, path, body.put(key, HOME + "/api/blog/display-images/73").toString()), 400);
        JsonNode saved = check(write(session, method, path, body.put(key, url + 73).toString()),
                path.equals(PROFILE) ? 200 : 201, "OK").path("data");
        assertThat(saved.path(key).asString()).isEqualTo(url + 73);
        String target = path.equals(PROFILE) ? path : path + "/" + saved.path(idField(path)).asString();
        jdbc.execute("""
                UPDATE sys_role_permission SET role_id=1 WHERE permission_id IN
                    (SELECT permission_id FROM sys_permission WHERE permission_code='blog:file:query')
                """);
        put(session, target, body.put(key, url + 71).toString());
        grantDelete(1);
        assertThat(check(deleteFiles(session, "71"), 200, "OK").at("/data/results/0/httpStatus").asInt()).isEqualTo(200);
        assertThat(get(session, path).toString()).contains(url + 71);
        check(write(session, "PUT", target, body.toString()), 404);
        assertThat(put(session, target, body.putNull(key).toString()).path(key).isNull()).isTrue();
    }

    /**
     * 单条编辑不能返回已删除的记录，批量启停少一项时也要回滚其他项。
     *
     * @param batch 是否批量启停
     */
    @ParameterizedTest
    @ValueSource(booleans = {false, true})
    void rejectsDeletionBetweenCheckAndUpdate(boolean batch) throws Exception {
        AdminTestSession session = login(ADMIN);
        jdbc.update("INSERT INTO cv_skill(skill_id,name,status) VALUES(801,'保留',1),(802,'待删',1)");
        jdbc.execute("CREATE TRIGGER delete_skill BEFORE UPDATE ON cv_skill CALL \""
                + ConcurrentDeleteTrigger.class.getName() + "\"");
        try {
            String path = batch ? SKILL + "/status" : SKILL + "/802";
            String body = batch ? "{\"ids\":[\"801\",\"802\"],\"status\":0}" : SKILL_FORM;
            check(write(session, "PUT", path, body), 404, "NOT_FOUND");
            assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM cv_skill WHERE skill_id=802", Integer.class))
                    .isZero();
            assertThat(jdbc.queryForObject("SELECT status FROM cv_skill WHERE skill_id=801", Integer.class))
                    .isOne();
        } finally {
            jdbc.execute("DROP TRIGGER delete_skill");
        }
    }

    /**
     * 完成批量校验后，另一事务先删除 802，本次删除应返回 404 并保留 801。
     *
     * @param path 展示列表接口路径
     * @param table 测试表名
     * @param idColumn 该表的主键列
     */
    @ParameterizedTest
    @CsvSource({
            SOCIAL + ",home_social_link,social_id",
            SKILL + ",cv_skill,skill_id",
            EXPERIENCE + ",cv_experience,experience_id",
            LINK + ",blog_friend_link,link_id"
    })
    void rollsBackConcurrentCatalogDeletion(String path, String table, String idColumn) throws Exception {
        AdminTestSession session = login(ADMIN);
        jdbc.update("INSERT INTO " + table + "(" + idColumn + ") VALUES(801),(802)");
        jdbc.execute("CREATE TRIGGER delete_catalog BEFORE DELETE ON " + table
                + " CALL \"" + ConcurrentDeleteTrigger.class.getName() + "\"");
        try {
            check(authenticated(session, path + "?ids=801,802").header(EXPECTED, session.getAccountId())
                    .DELETE(), 404, "NOT_FOUND");
            assertThat(jdbc.queryForList("SELECT " + idColumn + " FROM " + table, Long.class)).containsExactly(801L);
        } finally {
            jdbc.execute("DROP TRIGGER delete_catalog");
        }
    }

    /**
     * 相邻的两个大整数不能按浮点数比较，按记录或申请人 ID 筛选都只能返回目标行。
     */
    @Test
    void filtersAdjacentLargeCatalogIds() throws Exception {
        AdminTestSession session = login(PHONE);

        // 1. 用同一对 ID 准备四个列表。友链交叉绑定申请人，以区分两种筛选条件。
        jdbc.execute("""
                INSERT INTO home_social_link(social_id,name) VALUES(9007199254740992,'甲'),(9007199254740993,'乙');
                INSERT INTO cv_skill(skill_id,name) VALUES(9007199254740992,'甲'),(9007199254740993,'乙');
                INSERT INTO cv_experience(experience_id,title) VALUES(9007199254740992,'甲'),(9007199254740993,'乙');
                INSERT INTO blog_friend_link(link_id,link_name,applicant_id)
                    VALUES(9007199254740992,'甲',9007199254740993),(9007199254740993,'乙',9007199254740992);
                """);

        // 2. 普通列表和分页查询都须精确匹配，不能带回相邻记录。
        for (String path : List.of(SOCIAL, SKILL, EXPERIENCE, LINK)) {
            JsonNode data = get(session, path + "?id=9007199254740993");
            JsonNode rows = data.isArray() ? data : data.path("records");
            assertThat(rows.size()).isOne();
            assertThat(rows.get(0).path(idField(path)).stringValue()).isEqualTo("9007199254740993");
        }
        JsonNode links = get(session, LINK + "?applicantId=9007199254740993");
        assertThat(links.path("total").stringValue()).isEqualTo("1");
        assertThat(links.at("/records/0/linkId").stringValue()).isEqualTo("9007199254740992");
    }

    /**
     * 最后一条被外键引用时，不能只删掉前面的记录。失败也要有审计。
     */
    @Test
    void batchRollback() throws Exception {
        AdminTestSession session = login(ADMIN);
        String first = create(session, SKILL, SKILL_FORM).path("skillId").asString();
        String second = create(session, SKILL, SKILL_FORM).path("skillId").asString();
        jdbc.execute("CREATE TABLE skill_guard(id BIGINT REFERENCES cv_skill(skill_id))");
        try {
            jdbc.update("INSERT INTO skill_guard VALUES(?)", Long.valueOf(second));
            check(authenticated(session, SKILL + "?ids=" + first + "," + second).header(EXPECTED, session.getAccountId())
                    .DELETE(), 400);
            assertThat(get(session, SKILL).size()).isEqualTo(2);
            await().untilAsserted(() -> assertThat(jdbc.queryForObject("""
                    SELECT COUNT(*) FROM sys_operation_log WHERE user_id=? AND operation_target='cv:skill'
                    AND result=0 AND operation_data LIKE '%ids%'
                    """, Integer.class, userId)).isOne());
        } finally {
            jdbc.execute("DROP TABLE skill_guard");
        }
    }

    /**
     * 管理请求必须携带对应终端凭据，博客会话不能借用后台授权。
     */
    @Test
    void rejectsWrongClient() throws Exception {
        AdminTestSession blog = login(BLOG);
        for (String path : List.of(CONFIG, PROFILE, SOCIAL, EXPERIENCE, SKILL, LINK)) {
            check(builder(path).header("Origin", ADMIN), 401);
            check(authenticated(blog, path), 403);
        }
    }

    /**
     * 百分号和下划线必须作为普通字符，只匹配包含原始关键词的记录。
     *
     * @param path 后台列表路径
     */
    @ParameterizedTest
    @ValueSource(strings = {SOCIAL, SKILL, EXPERIENCE, LINK})
    void literalKeyword(String path) throws Exception {
        AdminTestSession session = login(ADMIN);
        String name = switch (path) {
            case LINK -> "linkName";
            case EXPERIENCE -> "title";
            default -> "name";
        };
        ObjectNode form = (ObjectNode) mapper.readTree(form(path));
        create(session, path, form.put(name, "abc").toString());
        JsonNode matched = create(session, path, form.put(name, "a%_b").toString());
        JsonNode data = get(session, path + "?keyword=%25_");
        JsonNode rows = data.isArray() ? data : data.path("records");
        assertThat(rows.size()).isOne();
        assertThat(rows.get(0)).isEqualTo(matched);
    }

    /**
     * 审计详情只展示维护字段，绑定和主动解绑要能与未提交申请人区分。
     */
    @Test
    void auditDetails() throws Exception {
        AdminTestSession session = login(PHONE);
        put(session, CONFIG + "/site", SITE_FORM);
        put(session, PROFILE, CARD);
        create(session, EXPERIENCE, EXPERIENCE_FORM);
        create(session, SOCIAL, SOCIAL_FORM);
        create(session, SKILL, SKILL_FORM);
        String bound = LINK_FORM.replace("{", "{\"applicantId\":\"61\",");
        String id = create(session, LINK, bound).path("linkId").asString();
        put(session, LINK + "/" + id, LINK_FORM);
        put(session, LINK + "/" + id, bound.replace("\"61\"", "null"));
        await().untilAsserted(() -> assertThat(jdbc.queryForObject("""
                SELECT COUNT(*) FROM sys_operation_log WHERE user_id=? AND result=1
                """, Integer.class, userId)).isEqualTo(8));
        List<Long> logs = jdbc.queryForList("SELECT log_id FROM sys_operation_log WHERE user_id=?", Long.class, userId);
        int linked = 0;
        int cleared = 0;
        int omitted = 0;
        for (Long logId : logs) {
            JsonNode detail = get(session, "/admin/logs/" + logId);
            JsonNode data = detail.path("operationData");
            assertThat(data.toString()).doesNotContain("content", "url", "publicEmail", "nickname", "configValue");
            switch (detail.path("operationTarget").asString()) {
                case "blog:config" -> {
                    assertThat(data.path("configKey").asString()).isEqualTo("site");
                    assertThat(data.at("/form/isPublic").asInt()).isOne();
                }
                case "site:ownerProfile" -> assertThat(detail.path("targetId").asString()).isEqualTo("1");
                case "blog:link" -> {
                    JsonNode applicant = data.at("/form/applicantId");
                    if (applicant.isMissingNode()) {
                        omitted++;
                    } else if (applicant.isNull()) {
                        cleared++;
                    } else {
                        assertThat(applicant.stringValue()).isEqualTo("61");
                        linked++;
                    }
                }
                default -> assertThat(data.at("/form/sortOrder").asInt()).isEqualTo(7);
            }
        }
        assertThat(List.of(linked, cleared, omitted)).containsExactly(1, 1, 1);
    }

    /**
     * 读取排序列表后新增隐藏项，再提交旧列表必须整批拒绝。
     */
    @Test
    void staleOrderAfterInsert() throws Exception {
        AdminTestSession session = login(ADMIN);
        String id = create(session, SKILL, SKILL_FORM).path("skillId").asString();
        String order = mapper.writeValueAsString(Map.of("ids", List.of(id)));
        transaction.executeWithoutResult(status ->
                jdbc.update("INSERT INTO cv_skill(name,status,sort_order) VALUES('新增',0,8)"));
        check(write(session, "PUT", SKILL + "/order", order), 400, "BAD_REQUEST");
        JsonNode rows = get(session, SKILL);
        assertThat(rows.at("/0/sortOrder").asInt()).isEqualTo(7);
        assertThat(rows.at("/1/sortOrder").asInt()).isEqualTo(8);
    }

    /**
     * 不支持的状态、非整数排序值、超长名称、空白及非法协议都不能写入。
     */
    @Test
    void invalidCatalogForms() throws Exception {
        AdminTestSession session = login(ADMIN);
        for (String path : List.of(SOCIAL, EXPERIENCE, SKILL, LINK)) {
            String name = switch (path) {
                case LINK -> "linkName";
                case EXPERIENCE -> "title";
                default -> "name";
            };
            ObjectNode form = (ObjectNode) mapper.readTree(form(path));
            for (String value : List.of(" ", "字".repeat(201))) {
                check(write(session, "POST", path, form.put(name, value).toString()), 400);
            }
            form.put(name, "有效");
            check(write(session, "POST", path, form.put("sortOrder", 1.5).toString()), 400);
            form.put("sortOrder", 1);
            int invalid = LINK.equals(path) ? 3 : 2;
            check(write(session, "POST", path, form.put("status", invalid).toString()), 400);
            check(write(session, "PUT", path + "/status", "{\"ids\":[\"1\"],\"status\":" + invalid + "}"), 400);
            check(write(session, "PUT", path + "/status", "{\"ids\":[\"1\"],\"status\":true}"), 400);
        }
        check(write(session, "POST", LINK, LINK_FORM.replace("https://example.test", "mailto:a@test.com")), 400);
        check(write(session, "POST", SKILL, SKILL_FORM.replace("开发", "字".repeat(501))), 400);
    }

    /**
     * 连续读两次，检查来源隔离与写后可见性。
     *
     * @param origin 公开站点来源
     * @param path 查询路径
     * @return 对照一致的业务数据
     */
    private JsonNode publicData(String origin, String path) throws Exception {
        JsonNode first = check(builder(path).header("Origin", origin), 200, "OK").path("data");
        assertThat(check(builder(path).header("Origin", origin), 200, "OK").path("data")).isEqualTo(first);
        return first;
    }

    /**
     * 使用当前登录账号的预期 ID 提交 JSON。
     *
     * @param session 当前会话
     * @param method 请求方法
     * @param path 业务路径
     * @param body 表单 JSON
     * @return 待发送的写请求
     */
    private HttpRequest.Builder write(AdminTestSession session, String method, String path, String body) {
        return authenticated(session, path).header(EXPECTED, session.getAccountId())
                .header("Content-Type", "application/json").method(method, HttpRequest.BodyPublishers.ofString(body));
    }

    /**
     * 核对编辑成功的响应。
     *
     * @param session 当前会话
     * @param path 业务路径
     * @param body 表单 JSON
     * @return 保存结果
     */
    private JsonNode put(AdminTestSession session, String path, String body) throws Exception {
        return check(write(session, "PUT", path, body), 200, "OK").path("data");
    }

    /**
     * 核对新增成功的响应。
     *
     * @param session 当前会话
     * @param path 业务路径
     * @param body 表单 JSON
     * @return 含新 ID 的记录
     */
    private JsonNode create(AdminTestSession session, String path, String body) throws Exception {
        return check(write(session, "POST", path, body), 201, "OK").path("data");
    }
}
