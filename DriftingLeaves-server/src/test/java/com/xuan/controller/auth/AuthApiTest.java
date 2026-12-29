package com.xuan.controller.auth;

import cn.dev33.satoken.stp.StpUtil;
import cn.hutool.crypto.digest.DigestUtil;
import lombok.Data;
import lombok.ToString;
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
import org.springframework.mail.MailSendException;
import org.springframework.mail.SimpleMailMessage;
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
import java.util.Base64;
import java.util.List;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import static org.assertj.core.api.Assertions.assertThat;
import static org.awaitility.Awaitility.await;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.doAnswer;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.verifyNoInteractions;

/**
 * 从随机端口验证三端登录，业务表使用 H2，邮件只交给测试替身。
 */
@EnabledIfEnvironmentVariable(named = "TEST_REDIS_PORT", matches = "[0-9]+")
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT, properties = {
        "app.sites.blog-base-url=https://blog.test", "app.sites.admin-base-url=https://admin.test",
        "app.database-zone=Asia/Shanghai", "spring.cache.type=none",
        "spring.mail.host=localhost", "app.mail-from=no-reply@example.test",
        "spring.data.redis.host=127.0.0.1", "spring.data.redis.port=${TEST_REDIS_PORT}",
        "spring.data.redis.password=", "spring.data.redis.database=0",
        "spring.datasource.url=jdbc:h2:mem:auth;MODE=MySQL", "spring.datasource.username=sa",
        "spring.datasource.driver-class-name=org.h2.Driver", "spring.datasource.password=",
        "spring.datasource.druid.validation-query=SELECT 1"
})
class AuthApiTest {

    private static final String BLOG = "https://blog.test";
    private static final String ADMIN = "https://admin.test";
    private static final String PHONE = "android";
    private static final String BLOG_COOKIE = "__Host-dl-blog-session=";
    private static final String ADMIN_COOKIE = "__Host-dl-admin-session=";
    private static final String EXPECTED = "X-Expected-User-Id";
    private static final String CAPTCHA = "drifting-leaves:captcha:";
    private static final String EMAIL = "reader@example.test";
    private static final String PASSWORD = "{\"username\":\"READER\",\"password\":\" test 123 \"}";
    private static final String SEND = "{\"email\":\"  Reader@EXAMPLE.test \",\"purpose\":\"LOGIN\"}";

    @LocalServerPort private int port;
    @Autowired private JdbcTemplate jdbc;
    @Autowired private StringRedisTemplate redis;
    @Autowired private JsonMapper mapper;
    @MockitoBean private JavaMailSender sender;
    private final HttpClient http = HttpClient.newBuilder().version(HttpClient.Version.HTTP_1_1).build();
    private volatile SimpleMailMessage message;

    /**
     * 准备登录、授权及操作日志测试所需的内存表。
     *
     * @param jdbc 当前用例的内存库访问对象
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
                CREATE TABLE blog_tag(tag_id BIGINT AUTO_INCREMENT PRIMARY KEY, tag_name VARCHAR,
                    slug VARCHAR, create_time TIMESTAMP, update_time TIMESTAMP);
                CREATE TABLE sys_operation_log(log_id BIGINT AUTO_INCREMENT PRIMARY KEY, user_id BIGINT,
                    operation_target VARCHAR, operation_type VARCHAR, target_id BIGINT, permission_code VARCHAR,
                    operation_data VARCHAR, result INT, error_message VARCHAR, ip_address VARCHAR, operation_time TIMESTAMP);
                INSERT INTO sys_role VALUES(71,'writer','SELF',1),(72,'editor','ALL',1),(73,'admin','ALL',0);
                INSERT INTO sys_user_role VALUES(801,71),(801,72),(801,73);
                INSERT INTO sys_permission VALUES(1,'admin:access',1),(2,'blog:tag:query',1),(3,'blog:article:update',1),
                    (4,'blog:tag:create',1),(5,'blog:tag:delete',0);
                INSERT INTO sys_role_permission VALUES(71,1),(71,2),(71,3),(72,2),(73,4),(72,5);
                INSERT INTO sys_role_menu VALUES(71,11),(72,11),(71,12),(71,13),(71,14),(71,15),(71,16),(71,17),(73,18);
                INSERT INTO sys_menu(menu_id,parent_id,menu_type,menu_code,permission_id,sort_order,is_visible,status)
                    VALUES(11,NULL,'D','root',NULL,3,1,1),(12,11,'M','tags',2,1,1,1),(13,12,'B','edit',3,0,0,1),
                    (14,11,'M','missing',4,0,1,1),(15,NULL,'D','disabled',NULL,0,1,0),(16,15,'M','child',2,0,1,1),
                    (17,11,'M','disabledPermission',5,0,1,1),(18,NULL,'M','disabledRole',2,0,1,1),
                    (19,NULL,'M','notGranted',2,0,1,1);
                """);
        String hash = new BCryptPasswordEncoder(4).encode(" test 123 ");
        jdbc.update("""
                INSERT INTO sys_user(user_id,username,nickname,password_hash,email,status)
                VALUES (801,'reader','读者',?,'reader@example.test',1),(802,'member','会员',?,NULL,1),
                       (803,'locked','停用',?,NULL,0),(804,'oauth','未设密码',NULL,NULL,1)
                """, hash, hash, hash);
    }

    /**
     * 重置账号、验证码和邮件替身，隔离每次登录测试。
     */
    @BeforeEach
    void prepare() {
        redis.delete(redis.keys("drifting-leaves:rate-limit:*AuthController*"));
        redis.delete(redis.keys("drifting-leaves:rate-limit:auth:*"));
        redis.delete(redis.keys("drifting-leaves:email-code:*"));
        doAnswer(call -> {
            message = call.getArgument(0);
            return null;
        }).when(sender).send(any(SimpleMailMessage.class));
    }

    /**
     * 关闭当前测试使用的 HTTP 客户端。
     */
    @AfterEach
    void close() {
        http.close();
    }

    /**
     * 允许已配置站点使用网页认证请求头，拒绝越权的跨域预检。
     */
    @Test
    void allowsOnlyWebAuthenticationHeadersFromConfiguredSites() throws Exception {
        HttpRequest.Builder builder = HttpRequest.newBuilder(URI.create("http://127.0.0.1:" + port + "/api/auth/login"))
                .header("Origin", ADMIN).header("Access-Control-Request-Method", "POST")
                .header("Access-Control-Request-Headers", "content-type,x-captcha-id,x-captcha-code")
                .method("OPTIONS", HttpRequest.BodyPublishers.noBody());
        HttpResponse<String> accepted = http.send(builder.build(), HttpResponse.BodyHandlers.ofString());
        assertThat(accepted.statusCode()).isEqualTo(200);
        assertThat(accepted.headers().firstValue("Access-Control-Allow-Origin")).contains(ADMIN);
        assertThat(accepted.headers().firstValue("Access-Control-Allow-Credentials")).contains("true");
        builder.setHeader("Access-Control-Request-Headers", "x-client");
        json(http.send(builder.build(), HttpResponse.BodyHandlers.ofString()), 403);
    }

    /**
     * 图形验证码只能使用一次，题型、有效期和终端均须匹配。
     */
    @Test
    void checksImageOnceAndRejectsMathExpiredOrWrongClient() throws Exception {
        json(send("/auth/captcha?type=other", BLOG, null), 400);
        json(send("/auth/captcha?type=image", null, null), 403);
        json(send("/auth/captcha?type=image", "https://evil.test", null), 403);
        json(send("/auth/captcha?type=image", BLOG, null, "X-Client", PHONE), 403);
        JsonNode math = json(send("/auth/captcha?type=math", BLOG, null), 200);
        assertThat(math.path("question").asString()).contains("+", "?");
        assertThat(math.has("imageBase64")).isFalse();
        String id = math.path("captchaId").asString();
        json(post("/auth/email-codes", BLOG, SEND, new TestCaptcha(id, "000000")), 400);
        assertThat(redis.hasKey(CAPTCHA + id)).isFalse();

        TestCaptcha wrong = image(BLOG);
        json(login(BLOG, PASSWORD, new TestCaptcha(wrong.getId(), "invalid")), 400);
        json(login(BLOG, PASSWORD, wrong), 400);
        TestCaptcha expired = image(PHONE);
        redis.expire(CAPTCHA + expired.getId(), Duration.ZERO);
        json(login(PHONE, PASSWORD, expired), 400);
        json(login(ADMIN, PASSWORD, image(BLOG)), 400);
        verifyNoInteractions(sender);
    }

    /**
     * 并发提交同一图形验证码时，只有一次请求可以消费答案。
     */
    @Test
    void consumesImageOnlyOnceUnderConcurrentRequests() throws Exception {
        TestCaptcha image = image(PHONE);
        String wrong = PASSWORD.replace("READER", "unknown");
        try (ExecutorService pool = Executors.newVirtualThreadPerTaskExecutor()) {
            Future<HttpResponse<String>> first = pool.submit(() -> login(PHONE, wrong, image));
            Future<HttpResponse<String>> second = pool.submit(() -> login(PHONE, wrong, image));
            assertThat(List.of(first.get().statusCode(), second.get().statusCode())).containsExactlyInAnyOrder(400, 401);
        }
    }

    /** 发码表单同时校验继承的邮箱和独立的用途，非法请求不触发投递。 */
    @Test
    void validatesEmailAndPurpose() throws Exception {
        for (String body : List.of(SEND.replace("Reader@EXAMPLE.test", ""),
                SEND.replace("Reader@EXAMPLE.test", "bad"), SEND.replace("LOGIN", "CHANGE"))) {
            json(post("/auth/email-codes", BLOG, body, image(BLOG)), 400);
        }
    }

    /**
     * 手机邮箱登录后可以执行授权的后台写入，并留下操作审计。
     */
    @Test
    void mobileEmailLoginUsesExistingAdminWriteAndAudit() throws Exception {
        // 管理网页取得的邮件码可用于手机登录，两个入口仍须各自取得图形码。
        json(post("/auth/email-codes", ADMIN, SEND, image(ADMIN)), 200);
        JsonNode session = json(login(PHONE, byEmail(delivered()), image(PHONE)), 200);
        String auth = "Bearer " + session.path("token").asString();
        String tag = "{\"tagName\":\"测试标签\",\"slug\":\"auth-test\"}";
        try {
            jdbc.update("INSERT INTO sys_role_permission VALUES(71,4)");
            json(send("/admin/tags/add", null, tag, "Authorization", auth), 400);
            json(send("/admin/tags/add", null, tag, "Authorization", auth, EXPECTED, "802"), 409,
                    "SESSION_ACCOUNT_CHANGED");
            assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM blog_tag", Integer.class)).isZero();
            json(send("/admin/tags/add", null, tag, "Authorization", auth, EXPECTED, "801"), 200);
            assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM blog_tag", Integer.class)).isOne();
            await().untilAsserted(() -> assertThat(jdbc.queryForObject("""
                    SELECT COUNT(*) FROM sys_operation_log
                    WHERE user_id=801 AND permission_code='blog:tag:create' AND result=1
                    """, Integer.class)).isOne());
        } finally {
            jdbc.update("DELETE FROM sys_role_permission WHERE role_id=71 AND permission_id=4");
        }
    }

    /**
     * 邮件码按用途隔离，并发登录时只有一次校验成功。
     */
    @Test
    void separatesPurposesAndConsumesOnlyOneConcurrentLogin() throws Exception {
        TestCaptcha used = image(ADMIN);
        json(post("/auth/email-codes", ADMIN, SEND, used), 200);
        String code = delivered();
        String key = "drifting-leaves:email-code:ADMIN_LOGIN:" + DigestUtil.sha256Hex(EMAIL);
        assertThat(redis.getExpire(key)).isBetween(295L, 300L);
        json(login(ADMIN, byEmail(code), used), 400);
        json(login(BLOG, byEmail(code), image(BLOG)), 401, "AUTH_FAILED");

        // 两个终端各自持有新图形码，只有先消费后台邮件码的请求成功。
        TestCaptcha phone = image(PHONE);
        TestCaptcha web = image(ADMIN);
        try (ExecutorService pool = Executors.newVirtualThreadPerTaskExecutor()) {
            Future<HttpResponse<String>> first = pool.submit(() -> login(PHONE, byEmail(code), phone));
            Future<HttpResponse<String>> second = pool.submit(() -> login(ADMIN, byEmail(code), web));
            assertThat(List.of(first.get().statusCode(), second.get().statusCode())).containsExactlyInAnyOrder(200, 401);
        }
        assertThat(redis.hasKey(key)).isFalse();
        json(login(PHONE, byEmail(code), image(PHONE)), 401, "AUTH_FAILED");

        json(post("/auth/email-codes", BLOG, SEND.replace("LOGIN", "REGISTER"), image(BLOG)), 200);
        json(login(BLOG, byEmail(delivered()), image(BLOG)), 401, "AUTH_FAILED");
        json(post("/auth/email-codes", BLOG, SEND, image(BLOG)), 200);
        JsonNode session = json(login(BLOG, byEmail(delivered()), image(BLOG)), 200);
        assertThat(session.path("account").path("menus").isEmpty()).isTrue();
        json(post("/auth/email-codes", BLOG, SEND, image(BLOG)), 429);
    }

    /**
     * 不同邮箱的验证码不能相互使用。
     */
    @Test
    void keepsDistinctEmailAddressesSeparate() throws Exception {
        // 只改变重音的邮箱可以收到自己的邮件码，但不能用它登录另一个地址的账号。
        String address = "réader@example.test";
        json(post("/auth/email-codes", BLOG, SEND.replace("Reader", "Réader"), image(BLOG)), 200);
        assertThat(message.getTo()).containsExactly(address);
        String body = byEmail(mailCode()).replace("Reader", "Réader");
        json(login(BLOG, body, image(BLOG)), 401, "AUTH_FAILED");
    }

    /**
     * 过期邮件码不能登录，投递失败后不保留可用验证码。
     */
    @Test
    void expiresEmailAndHandlesDeliveryFailure() throws Exception {
        json(post("/auth/email-codes", ADMIN, SEND, image(ADMIN)), 200);
        String key = "drifting-leaves:email-code:ADMIN_LOGIN:" + DigestUtil.sha256Hex(EMAIL);
        redis.expire(key, Duration.ZERO);
        json(login(PHONE, byEmail(delivered()), image(PHONE)), 401, "AUTH_FAILED");
        doThrow(new MailSendException("private")).when(sender).send(any(SimpleMailMessage.class));
        HttpResponse<String> failed = post("/auth/email-codes", ADMIN, SEND, image(ADMIN));
        json(failed, 503);
        assertThat(failed.body()).doesNotContain("private", EMAIL);
        assertThat(redis.hasKey(key)).isFalse();
    }

    /**
     * 图形验证码和邮件验证码分别限流，耗尽一种额度不影响另一种。
     */
    @Test
    void limitsImagesAndEmailRequestsSeparately() throws Exception {
        for (int i = 0; i < 6; i++) {
            json(send("/auth/email-codes", ADMIN, SEND), 400);
        }
        json(send("/auth/email-codes", ADMIN, SEND), 429);
        for (int i = 0; i < 30; i++) {
            json(send("/auth/captcha?type=math", ADMIN, null), 200);
        }
        json(send("/auth/captcha?type=math", ADMIN, null), 429);
        verifyNoInteractions(sender);
    }

    /**
     * 拒绝无效凭据，登录被拒绝后不保留可用会话。
     */
    @Test
    void validatesCredentialsAndRevokesRejectedSessions() throws Exception {
        for (String body : List.of(PASSWORD.replace("READER", "unknown"), PASSWORD.replace("READER", "oauth"),
                PASSWORD.replace(" test 123 ", "test 123"))) {
            json(login(ADMIN, body, image(ADMIN)), 401, "AUTH_FAILED");
        }
        for (String body : List.of(PASSWORD.replace("READER", "ab"), PASSWORD.replace(" test 123 ", "short"),
                PASSWORD.replace(" test 123 ", "汉".repeat(25)), PASSWORD.replace(" test 123 ", "a".repeat(65)),
                PASSWORD.replace("}", ",\"email\":\"reader@example.test\"}"),
                PASSWORD.replace("\" test 123 \"", "12345678"), "{}")) {
            json(login(BLOG, body, image(BLOG)), 400);
        }
        for (String site : List.of(ADMIN, PHONE)) {
            json(login(site, PASSWORD.replace("READER", "member"), image(site)), 403);
            json(login(site, PASSWORD.replace("READER", "locked"), image(site)), 403);
        }
        assertThat(StpUtil.getTokenValueListByLoginId(802L)).isEmpty();
        assertThat(StpUtil.getTokenValueListByLoginId(803L)).isEmpty();
        json(login(BLOG, PASSWORD.replace("READER", "member"), image(BLOG)), 200);
    }

    /**
     * 登录只返回有效权限和已授权的菜单分支。
     */
    @Test
    void returnsOnlyEffectiveGrantsAndAuthorizedBranches() throws Exception {
        HttpResponse<String> response = login(ADMIN, PASSWORD, image(ADMIN));
        String cookie = cookie(response, ADMIN_COOKIE, 604800);
        JsonNode session = json(response, 200);
        JsonNode account = session.path("account");
        assertThat(account.path("user").path("userId").asString()).isEqualTo("801");
        assertThat(account.path("user").path("hasPassword").asBoolean()).isTrue();
        assertThat(account.path("user").path("createTime").asString()).isEqualTo("2026-10-01 08:30");
        assertThat(account.path("user").path("lastLoginTime").asString()).matches("[0-9]{4}-[0-9]{2}-[0-9]{2} [0-9]{2}:[0-9]{2}");
        assertThat(account.path("roleCodes").toString()).contains("writer", "editor").doesNotContain("admin");
        assertThat(account.path("permissionCodes").size()).isEqualTo(3);
        assertThat(account.path("dataScopes").path("blog:tag:query").asString()).isEqualTo("ALL");
        assertThat(account.path("dataScopes").path("blog:article:update").asString()).isEqualTo("SELF");
        JsonNode roots = account.path("menus");
        assertThat(roots.size()).isEqualTo(1);
        assertThat(roots.get(0).path("createTime").asString()).isEqualTo("2026-10-01 08:30");
        JsonNode pages = roots.get(0).path("children");
        assertThat(pages.size()).isEqualTo(1);
        assertThat(pages.get(0).path("menuId").asString()).isEqualTo("12");
        assertThat(pages.get(0).path("children").get(0).path("isVisible").asInt()).isZero();
        assertThat(response.body()).doesNotContain("passwordHash", "lastLoginIp", "lastLoginLocation", "token");
        assertThat(json(send("/me", ADMIN, null, "Cookie", cookie), 200)).isEqualTo(account);
        json(send("/admin/tags", ADMIN, null, "Cookie", cookie), 200);
        json(send("/admin/tags/add", ADMIN, "{}", "Cookie", cookie, EXPECTED, "801"), 403);
        json(send("/admin/tags/add", ADMIN, "{}", "Cookie", cookie), 400);
        json(send("/admin/tags/add", ADMIN, "{}", "Cookie", cookie, EXPECTED, "802"), 409, "SESSION_ACCOUNT_CHANGED");
        json(send("/admin/tags/add", null, "{}", "Cookie", cookie, EXPECTED, "801"), 403);
        json(send("/auth/logout", "https://evil.test", "{}", "Cookie", cookie, EXPECTED, "801"), 403);
        json(send("/me", null, null, "Cookie", cookie, "Referer", ADMIN + "/settings"), 200);
    }

    /**
     * 不同终端的凭据相互隔离，退出只注销当前会话。
     */
    @Test
    void isolatesClientsAndLogsOutOnlyTheSelectedSession() throws Exception {
        String blog = cookie(login(BLOG, PASSWORD, image(BLOG)), BLOG_COOKIE, 259200);
        String admin = cookie(login(ADMIN, PASSWORD, image(ADMIN)), ADMIN_COOKIE, 604800);
        HttpResponse<String> mobile = login(PHONE, PASSWORD, image(PHONE));
        JsonNode session = json(mobile, 200);
        assertThat(mobile.headers().firstValue("Set-Cookie")).isEmpty();
        assertThat(session.path("expiresIn").asInt()).isEqualTo(604800);
        String token = session.path("token").asString();
        String bearer = "Bearer " + token;
        String both = blog + "; " + admin;
        String blogToken = blog.substring(BLOG_COOKIE.length());
        String adminToken = admin.substring(ADMIN_COOKIE.length());
        assertThat(StpUtil.getTokenTimeout(blogToken)).isBetween(259180L, 259200L);
        assertThat(StpUtil.getTokenTimeout(adminToken)).isBetween(604780L, 604800L);
        assertThat(StpUtil.getTokenTimeout(token)).isBetween(604780L, 604800L);
        assertThat(json(send("/me", BLOG, null, "Cookie", both), 200).path("menus").isEmpty()).isTrue();
        assertThat(json(send("/me", ADMIN, null, "Cookie", both), 200).path("menus").size()).isEqualTo(1);
        json(send("/me", null, null, "Authorization", bearer), 200);
        json(send("/admin/tags", null, null, "Authorization", bearer), 200);
        json(send("/admin/tags", BLOG, null, "Cookie", blog), 403);
        json(send("/admin/tags", ADMIN, null, "Cookie", ADMIN_COOKIE + blogToken), 401);
        json(send("/me", BLOG, null, "Cookie", BLOG_COOKIE + token), 401);
        json(send("/me", BLOG, null, "Cookie", admin), 401);
        json(send("/me", null, null, "Authorization", "Bearer " + adminToken), 401);
        json(send("/me", null, null, "Authorization", token), 401);
        json(send("/me", null, null, "Authorization", bearer, "Cookie", blog), 403);
        json(send("/me", PHONE, null), 401);

        // 换号后的旧表单和缺少预期账号的退出均不得撤销新会话。
        json(send("/auth/logout", ADMIN, "{}", "Cookie", both), 400);
        json(send("/auth/logout", ADMIN, "{}", "Cookie", both, EXPECTED, "802"), 409, "SESSION_ACCOUNT_CHANGED");
        HttpResponse<String> logout = send("/auth/logout", ADMIN, "{}", "Cookie", both, EXPECTED, "801");
        cookie(logout, ADMIN_COOKIE, 0);
        json(send("/me", ADMIN, null, "Cookie", admin), 401);
        json(send("/me", BLOG, null, "Cookie", blog), 200);
        HttpResponse<String> phoneLogout = send("/auth/logout", null, "{}", "Authorization", bearer, EXPECTED, "801");
        json(phoneLogout, 200);
        assertThat(phoneLogout.headers().firstValue("Set-Cookie")).isEmpty();
        json(send("/me", null, null, "Authorization", bearer), 401);
        cookie(send("/auth/logout", BLOG, "{}", "Cookie", blog, EXPECTED, "801"), BLOG_COOKIE, 0);
        json(send("/me", BLOG, null, "Cookie", blog), 401);
    }

    /**
     * 后台入口权限被撤回后，原会话仍可主动退出。
     */
    @Test
    void permitsLogoutAfterLosingAdminAccess() throws Exception {
        String admin = cookie(login(ADMIN, PASSWORD, image(ADMIN)), ADMIN_COOKIE, 604800);
        try {
            jdbc.update("UPDATE sys_permission SET status=0 WHERE permission_id=1");
            json(send("/me", ADMIN, null, "Cookie", admin), 403);
            json(send("/admin/tags", ADMIN, null, "Cookie", admin), 403);
            cookie(send("/auth/logout", ADMIN, "{}", "Cookie", admin, EXPECTED, "801"), ADMIN_COOKIE, 0);
        } finally {
            jdbc.update("UPDATE sys_permission SET status=1 WHERE permission_id=1");
        }
    }

    /**
     * 测试用图形验证码及从隔离库取得的答案。
     */
    @Data
    private static final class TestCaptcha {

        /**
         * 验证码标识
         */
        private final String id;

        /**
         * 验证码答案
         */
        @ToString.Exclude
        private final String code;
    }

    /**
     * 测试只从独立 Redis 读取图形答案，不给业务接口增加测试参数。
     *
     * @param client 站点来源或移动端标记
     * @return 验证码标识和对应的答案
     */
    private TestCaptcha image(String client) throws Exception {
        JsonNode data = json(send("/auth/captcha?type=image", client, null), 200);
        assertThat(data.path("expiresIn").asInt()).isEqualTo(120);
        assertThat(data.has("question")).isFalse();
        assertThat(Base64.getDecoder().decode(data.path("imageBase64").asString())).startsWith(0x89, 0x50, 0x4e, 0x47);
        String id = data.path("captchaId").asString();
        assertThat(redis.getExpire(CAPTCHA + id)).isBetween(117L, 120L);
        String answer = redis.opsForValue().get(CAPTCHA + id);
        return new TestCaptcha(id, answer.substring(answer.lastIndexOf(':') + 1));
    }

    /**
     * 只使用模拟邮箱收到的邮件码验证登录。
     *
     * @return 发送至预期邮箱的验证码
     */
    private String delivered() {
        assertThat(message.getTo()).containsExactly(EMAIL);
        return mailCode();
    }

    /**
     * 从测试替身收到的正文提取六位数字。
     *
     * @return 邮件正文中的六位验证码
     */
    private String mailCode() {
        Matcher matcher = Pattern.compile("[0-9]{6}").matcher(message.getText());
        assertThat(matcher.find()).isTrue();
        return matcher.group();
    }

    /**
     * 构造带有首尾空格和混合大小写的邮箱登录请求。
     *
     * @param code 邮箱登录验证码
     * @return 邮箱登录请求体
     */
    private String byEmail(String code) {
        return "{\"email\":\" Reader@example.test \",\"emailCode\":\"" + code + "\"}";
    }

    /**
     * 核对网页会话的有效期与 Cookie 属性，登录响应中不应出现令牌。
     *
     * @param response 待校验的 HTTP 响应
     * @param prefix 预期的 Cookie 名称前缀
     * @param age 预期有效秒数
     * @return 不含属性的 Cookie 名称和值
     */
    private String cookie(HttpResponse<String> response, String prefix, int age) {
        JsonNode result = json(response, 200);
        if (age > 0) {
            assertThat(result.has("token")).isFalse();
            assertThat(result.path("expiresIn").asInt()).isEqualTo(age);
        }
        String cookie = response.headers().firstValue("Set-Cookie").orElseThrow();
        assertThat(cookie).startsWith(prefix).contains("HttpOnly", "Secure", "SameSite=Strict", "Path=/", "Max-Age=" + age)
                .doesNotContain("Domain=");
        return cookie.split(";")[0];
    }

    /**
     * 携带指定终端的图形验证码提交登录请求。
     *
     * @param client 站点来源或移动端标记
     * @param body 请求体，无请求体时为空
     * @param image 图形验证码及答案
     * @return 测试接口的原始响应
     */
    private HttpResponse<String> login(String client, String body, TestCaptcha image) throws Exception {
        return post("/auth/login", client, body, image);
    }

    /**
     * 将验证码标识和答案放入请求头后提交 JSON 请求。
     *
     * @param path 接口路径
     * @param client 站点来源或移动端标记
     * @param body 请求体，无请求体时为空
     * @param image 图形验证码及答案
     * @return 测试接口的原始响应
     */
    private HttpResponse<String> post(String path, String client, String body, TestCaptcha image) throws Exception {
        return send(path, client, body, "X-Captcha-Id", image.getId(), "X-Captcha-Code", image.getCode());
    }

    /**
     * 使用指定来源和附加请求头发送本地 HTTP 请求。
     *
     * @param path 接口路径
     * @param client 站点来源或移动端标记
     * @param body 请求体，无请求体时为空
     * @param headers 附加的请求头名称和值
     * @return 测试接口的原始响应
     */
    private HttpResponse<String> send(String path, String client, String body, String... headers) throws Exception {
        HttpRequest.Builder builder = HttpRequest.newBuilder(URI.create("http://127.0.0.1:" + port + "/api" + path));
        if (client != null) {
            builder.header(PHONE.equals(client) ? "X-Client" : "Origin", client);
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
     * @return 响应中的业务数据
     */
    private JsonNode json(HttpResponse<String> response, int status) {
        return json(response, status, status == 200 ? "OK" : null);
    }

    /**
     * 核对接口状态和统一响应结构。
     *
     * @param response 待校验的 HTTP 响应
     * @param status 预期 HTTP 状态
     * @param code 预期业务码，为空时不检查业务码
     * @return 响应中的业务数据
     */
    private JsonNode json(HttpResponse<String> response, int status, String code) {
        assertThat(response.statusCode()).as(response.uri().getPath()).isEqualTo(status);
        JsonNode body = mapper.readTree(response.body());
        if (code != null) {
            assertThat(body.path("code").asString()).isEqualTo(code);
        }
        if (status >= 400) {
            assertThat(body.path("data").isNull()).isTrue();
        }
        if (status == 200) {
            assertThat(response.headers().firstValue("Cache-Control")).contains("no-store");
        }
        if (status == 429) {
            assertThat(response.headers().firstValue("Retry-After")).isPresent();
        }
        return body.path("data");
    }
}
