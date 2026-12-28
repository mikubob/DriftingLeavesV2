package com.xuan.controller.auth;

import cn.dev33.satoken.context.mock.SaTokenContextMockUtil;
import cn.dev33.satoken.session.SaSession;
import cn.dev33.satoken.stp.StpUtil;
import cn.dev33.satoken.stp.parameter.SaLoginParameter;
import com.xuan.integration.oauth.OAuthClient;
import com.xuan.service.auth.IAccountService;
import com.xuan.service.auth.ICaptchaService;
import com.xuan.service.auth.IOAuthService;
import lombok.Data;
import lombok.ToString;
import org.h2.api.Trigger;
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
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.mail.MailSendException;
import org.springframework.mail.SimpleMailMessage;
import org.springframework.mail.javamail.JavaMailSender;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.transaction.support.TransactionTemplate;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.sql.Connection;
import java.sql.SQLException;
import java.time.Duration;
import java.util.List;
import java.util.Map;
import java.util.concurrent.Callable;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import static org.assertj.core.api.Assertions.assertThat;
import static org.awaitility.Awaitility.await;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.doAnswer;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.when;

/**
 * 用 H2、独立 Redis 和平台、邮件替身验证个人中心的三端访问与网页授权。
 */
@EnabledIfEnvironmentVariable(named = "TEST_REDIS_PORT", matches = "[0-9]+")
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT, properties = {
        "app.sites.blog-base-url=https://blog.test", "app.sites.admin-base-url=https://admin.test",
        "app.oauth.callback-base-url=https://api.test",
        "app.oauth.github.enabled=true", "app.oauth.github.client-id=test", "app.oauth.github.client-secret=fake",
        "app.oauth.gitee.enabled=true", "app.oauth.gitee.client-id=test", "app.oauth.gitee.client-secret=fake",
        "app.database-zone=Asia/Shanghai", "spring.cache.type=none",
        "spring.mail.host=localhost", "app.mail-from=no-reply@example.test",
        "spring.data.redis.host=127.0.0.1", "spring.data.redis.port=${TEST_REDIS_PORT}",
        "spring.data.redis.password=", "spring.data.redis.database=0",
        "spring.datasource.url=jdbc:h2:mem:personal;MODE=MySQL", "spring.datasource.username=sa",
        "spring.datasource.driver-class-name=org.h2.Driver", "spring.datasource.password=",
        "spring.datasource.druid.validation-query=SELECT 1"
})
class PersonalCenterApiTest {

    private static final String BLOG = "https://blog.test";
    private static final String ADMIN = "https://admin.test";
    private static final String PHONE = "android";
    private static final String BLOG_COOKIE = "__Host-dl-blog-session=";
    private static final String ADMIN_COOKIE = "__Host-dl-admin-session=";
    private static final String EXPECTED = "X-Expected-User-Id";
    private static final String BROWSER = "__Host-dl-oauth-browser=";
    private static final String EMAIL = "{\"email\":\" Next@Example.test \"}";
    private static final String CLEAR = "{\"currentPassword\":\" test 123 \"}";
    private static final String PASSWORD = "/me/password";
    private static final String BINDINGS = "/me/oauth-bindings";
    private static final String CHANGE = "/me/email-change-code";
    private static final String OAUTH = "/auth/oauth/";
    private static final String AUTHORIZE = OAUTH + "GITHUB/authorize";
    private static final String CALLBACK = OAUTH + "GITHUB/callback?state=";
    private static final String EXCHANGE = OAUTH + "exchange";
    private static final String BIND = "{\"operation\":\"BIND\"}";
    private static final String LOGIN = "{\"operation\":\"LOGIN\"}";
    private static final String HASH = new BCryptPasswordEncoder(4).encode(" test 123 ");

    @LocalServerPort private int port;
    @Autowired private JdbcTemplate jdbc;
    @Autowired private StringRedisTemplate redis;
    @Autowired private JsonMapper mapper;
    @Autowired private ICaptchaService captchaService;
    @Autowired private IAccountService accountService;
    @Autowired private IOAuthService oAuthService;
    @Autowired private TransactionTemplate transactionTemplate;
    @MockitoBean private JavaMailSender sender;
    @MockitoBean private OAuthClient oAuthClient;

    private final HttpClient http = HttpClient.newBuilder().version(HttpClient.Version.HTTP_1_1).build();
    private volatile String mailCode;

    /**
     * 复用普通登录的授权数据，补齐绑定的两项唯一约束。
     *
     * @param jdbc 隔离内存库
     */
    @BeforeAll
    static void createTables(@Autowired JdbcTemplate jdbc) {
        AuthApiTest.createTables(jdbc);
        jdbc.execute("""
                CREATE UNIQUE INDEX uk_user_email ON sys_user(email);
                CREATE TABLE sys_user_oauth(oauth_id BIGINT AUTO_INCREMENT PRIMARY KEY, user_id BIGINT,
                    source VARCHAR, uuid VARCHAR, create_time TIMESTAMP(3),
                    CONSTRAINT uk_oauth_identity UNIQUE(source,uuid),
                    CONSTRAINT uk_oauth_user_source UNIQUE(user_id,source));
                CREATE TABLE blog_file(file_id BIGINT PRIMARY KEY, uploader_id BIGINT, object_key VARCHAR,
                    mime_type VARCHAR, bucket VARCHAR, storage_type VARCHAR);
                INSERT INTO blog_file(file_id,uploader_id,object_key,mime_type) VALUES
                    (1,801,'public/images/a.png','image/png'),(2,802,'public/images/b.png','image/png'),
                    (3,801,'private/c.png','image/png');
                CREATE TABLE blog_rss_subscription(subscription_id BIGINT AUTO_INCREMENT PRIMARY KEY,
                    user_id BIGINT UNIQUE, email VARCHAR, status INT, verified_at TIMESTAMP,
                    unsubscribe_time TIMESTAMP, update_time TIMESTAMP);
                """);
    }

    /**
     * 每次还原账号和绑定，按授权码模拟不同的平台身份。
     */
    @BeforeEach
    void prepare() {
        redis.delete(redis.keys("drifting-leaves:rate-limit:*"));
        redis.delete(redis.keys("drifting-leaves:email-code:*"));
        redis.delete(redis.keys("drifting-leaves:oauth:*"));
        jdbc.execute("""
                DELETE FROM sys_user_oauth;
                DELETE FROM blog_rss_subscription;
                DELETE FROM sys_operation_log;
                UPDATE sys_permission SET status=1 WHERE permission_id=1;
                UPDATE sys_user SET email=NULL,avatar=NULL,intro=NULL WHERE user_id IN (801,802);
                UPDATE sys_user SET email='reader@example.test',nickname='读者' WHERE user_id=801;
                UPDATE sys_user SET password_hash=NULL WHERE user_id=804;
                """);
        jdbc.update("UPDATE sys_user SET password_hash=? WHERE user_id=801", HASH);
        doAnswer(call -> {
            SimpleMailMessage message = call.getArgument(0);
            Matcher matcher = Pattern.compile("[0-9]{6}").matcher(message.getText());
            assertThat(matcher.find()).isTrue();
            mailCode = matcher.group();
            return null;
        }).when(sender).send(any(SimpleMailMessage.class));
        when(oAuthClient.authorizationUrl(anyString(), anyString())).thenAnswer(call ->
                "https://platform.test/?state=" + call.getArgument(1));
        when(oAuthClient.resolveIdentity(anyString(), anyString())).thenAnswer(call ->
                "failed".equals(call.getArgument(1)) ? null : "identity-" + call.getArgument(1));
    }

    /**
     * 释放本次 HTTP 客户端。
     */
    @AfterEach
    void close() {
        http.close();
    }

    /**
     * 签发指定终端的真实 Sa-Token 会话。
     *
     * @param site 网页来源或手机标记
     * @param userId 测试账号 ID
     * @return 可直接用于对应请求头的凭据
     */
    private String login(String site, int userId) {
        String device = BLOG.equals(site) ? "blog" : ADMIN.equals(site) ? "admin" : "android";
        String prefix = BLOG.equals(site) ? BLOG_COOKIE : ADMIN.equals(site) ? ADMIN_COOKIE : "Bearer ";
        String[] token = new String[1];
        SaTokenContextMockUtil.setMockContext(() -> token[0] = StpUtil.createLoginSession(userId,
                new SaLoginParameter().setDeviceType(device).setTimeout(3600)));
        return prefix + token[0];
    }

    /**
     * 修改当前终端的签发时间，不等待实际五分钟。
     *
     * @param cookie 博客会话
     */
    private void expireAuthentication(String cookie) {
        SaSession session = StpUtil.getSessionByLoginId(801);
        session.getTerminal(cookie.substring(BLOG_COOKIE.length())).setCreateTime(System.currentTimeMillis() - 301000);
        session.update();
    }

    /**
     * 直接在内存库准备已绑定身份。
     *
     * @param userId 本站账号
     * @param source 平台编码
     * @param code 平台替身识别的授权码
     */
    private void bind(int userId, String source, String code) {
        jdbc.update("INSERT INTO sys_user_oauth(user_id,source,uuid,create_time) VALUES(?,?,?,CURRENT_TIMESTAMP)",
                userId, source, "identity-" + code);
    }

    /**
     * 使用实际 HTTP 请求，跨站回调不附带站点来源或 Strict 会话。
     *
     * @param method 请求方法
     * @param path 接口路径
     * @param site 原站点或手机标记，回调时为空
     * @param credentials 会话或浏览器凭据
     * @param expected 预期账号
     * @param body 请求体
     * @return 原始响应
     */
    private HttpResponse<String> request(String method, String path, String site, String credentials,
                                         String expected, String body) throws Exception {
        HttpRequest.Builder builder = HttpRequest.newBuilder(URI.create("http://127.0.0.1:" + port + "/api" + path));
        if (site != null && !PHONE.equals(site)) {
            builder.header("Origin", site);
        }
        if (credentials != null) {
            builder.header(PHONE.equals(site) ? "Authorization" : "Cookie", credentials);
        }
        if (expected != null) {
            builder.header(EXPECTED, expected);
        }
        builder.header("Content-Type", "application/json").method(method, body == null
                ? HttpRequest.BodyPublishers.noBody() : HttpRequest.BodyPublishers.ofString(body));
        return http.send(builder.build(), HttpResponse.BodyHandlers.ofString());
    }

    /**
     * 以测试账号调用个人中心。
     *
     * @param method 请求方法
     * @param path 接口路径
     * @param credentials 会话凭据
     * @param body JSON 请求体
     * @return 原始响应
     */
    private HttpResponse<String> me(String method, String path, String credentials, String body) throws Exception {
        String site = credentials.startsWith(BLOG_COOKIE) ? BLOG : credentials.startsWith(ADMIN_COOKIE) ? ADMIN : PHONE;
        return request(method, path, site, credentials, "GET".equals(method) ? null : "801", body);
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

    /**
     * 三端只能更新本人，未提交字段保留，清空字段在第二次读取仍为空。
     *
     * @param site 访问端
     */
    @ParameterizedTest
    @ValueSource(strings = {BLOG, ADMIN, PHONE})
    void updatesProfile(String site) throws Exception {
        String session = login(site, 801);
        String picture = "https://blog.test/api/blog/display-images/1";
        String body = mapper.writeValueAsString(Map.of("avatar", picture, "nickname", "  " + "名".repeat(64),
                "intro", "介".repeat(500)));
        json(request("PATCH", "/me", site, session, null, body), 400);
        json(request("PATCH", "/me", site, session, "802", body), 409, "SESSION_ACCOUNT_CHANGED");
        JsonNode profile = json(me("PATCH", "/me", session, body), 200);
        assertThat(profile.path("nickname").asString()).isEqualTo("名".repeat(64));
        assertThat(profile.path("intro").asString()).hasSize(500);
        assertThat(profile.path("avatar").asString()).isEqualTo(picture);
        assertThat(profile.has("passwordHash")).isFalse();
        json(me("PATCH", "/me", session, "{\"avatar\":null,\"intro\":\"   \"}"), 200);
        for (int read = 0; read < 2; read++) {
            JsonNode user = json(me("GET", "/me", session, null), 200).path("user");
            assertThat(user.path("nickname")).isEqualTo(profile.path("nickname"));
            assertThat(user.path("avatar").isNull() && user.path("intro").isNull()).isTrue();
        }
        json(me("GET", BINDINGS, session, null), 200);
        bind(801, "GITHUB", "one");
        json(me("DELETE", BINDINGS + "/GITHUB", session, null), 200);
        json(me("GET", "/me", session, null), 401);
    }

    /**
     * 个人中心不开放管理字段，不能提交私有图或其他账号的展示图。
     */
    @Test
    void rejectsInvalidProfile() throws Exception {
        String session = login(BLOG, 801);
        for (String body : List.of("{}", "{\"nickname\":null}", "{\"nickname\":\"  \"}", "{\"intro\":123}",
                "{\"nickname\":\"" + "字".repeat(65) + "\"}", "{\"intro\":\"" + "字".repeat(501) + "\"}",
                "{\"userId\":\"802\"}", "{\"status\":0}", "{\"roleIds\":[]}", "{\"emailCode\":\"123456\"}",
                "{\"email\":\" \"}", "{\"email\":null}", "{\"email\":\"bad\"}", "{\"avatar\":\"file:///x\"}",
                "{\"avatar\":\"https://blog.test/api/admin/files/1/content\"}")) {
            json(me("PATCH", "/me", session, body), 400);
        }
        for (int fileId : List.of(2, 3, 4)) {
            json(me("PATCH", "/me", session,
                    "{\"avatar\":\"https://blog.test/api/blog/display-images/" + fileId + "\"}"),
                    fileId == 2 ? 403 : 404);
        }
        json(me("PATCH", "/me", session, "{\"avatar\":\"https://ext.test/avatar\"}"), 200);
        json(request("PATCH", "/me", ADMIN, session, "801", EMAIL), 401);
        json(request("PATCH", "/me", "https://bad.test", session, "801", EMAIL), 403);
        json(request("PATCH", "/me", BLOG, null, "801", EMAIL), 401);
    }

    /**
     * 首次绑定也需本人码。发信失败保留旧码，跨端使用后仅退订原地址。
     */
    @Test
    void changesEmailOnce() throws Exception {
        String blog = login(BLOG, 801);
        String phone = login(PHONE, 801);
        String admin = login(ADMIN, 801);
        String original = "{\"email\":\" READER@example.test \"}";
        json(me("POST", CHANGE, blog, original), 400);
        json(me("PATCH", "/me", blog, original), 200);
        jdbc.update("UPDATE sys_user SET email='next@example.test' WHERE user_id=802");
        json(me("POST", CHANGE, admin, EMAIL), 409, "UNIQUE_CONFLICT");
        jdbc.update("UPDATE sys_user SET email=NULL WHERE user_id=802");
        json(request("PATCH", "/me", BLOG, login(BLOG, 802), "802", EMAIL), 400, "EMAIL_CODE_INVALID");
        jdbc.update("""
                INSERT INTO blog_rss_subscription(user_id,email,status,verified_at)
                VALUES(801,'reader@example.test',1,CURRENT_TIMESTAMP)
                """);
        captchaService.sendChangeCode(false, 801, 801, "next@example.test");
        json(me("PATCH", "/me", blog, change(mailCode)), 400, "EMAIL_CODE_INVALID");
        json(me("POST", CHANGE, phone, EMAIL), 200);
        String body = change(mailCode);
        json(request("PATCH", "/me", BLOG, login(BLOG, 802), "802", body), 400, "EMAIL_CODE_INVALID");
        json(me("PATCH", "/me", admin, body.replace("next@", "other@")), 400, "EMAIL_CODE_INVALID");
        json(me("PATCH", "/me", admin, body.replace("\"" + mailCode + "\"", "123456")), 400, "EMAIL_CODE_INVALID");
        doThrow(new MailSendException("private")).when(sender).send(any(SimpleMailMessage.class));
        json(me("POST", CHANGE, admin, EMAIL), 503);
        json(me("POST", CHANGE, blog, EMAIL), 429);
        json(me("PATCH", "/me", blog, body), 200);
        assertThat(json(me("GET", "/me", phone, null), 200).path("user").path("email").asString())
                .isEqualTo("next@example.test");
        assertThat(jdbc.queryForObject("""
                SELECT COUNT(*) FROM blog_rss_subscription WHERE user_id=801 AND status=2
                    AND verified_at IS NULL AND unsubscribe_time IS NOT NULL
                """, Integer.class)).isOne();
        jdbc.update("UPDATE sys_user SET email=NULL WHERE user_id=801");
        json(me("PATCH", "/me", blog, body), 400, "EMAIL_CODE_INVALID");
    }

    /**
     * 订阅更新失败应回滚邮箱和资料，已消费的码不能再用。
     */
    @Test
    void rollsBackEmail() throws Exception {
        String session = login(BLOG, 801);
        jdbc.execute("""
                INSERT INTO blog_rss_subscription(user_id,email,status) VALUES(801,'reader@example.test',0);
                ALTER TABLE blog_rss_subscription ADD CONSTRAINT fail_change CHECK(status<>2)
                """);
        json(me("POST", CHANGE, session, EMAIL), 200);
        String body = change(mailCode);
        try {
            json(me("PATCH", "/me", session, body), 400);
        } finally {
            jdbc.execute("ALTER TABLE blog_rss_subscription DROP CONSTRAINT fail_change");
        }
        assertThat(json(me("GET", "/me", session, null), 200).path("user").path("email").asString())
                .isEqualTo("reader@example.test");
        json(me("PATCH", "/me", session, body), 400, "EMAIL_CODE_INVALID");
        jdbc.update("UPDATE sys_user SET email=NULL WHERE user_id=801");
        json(me("POST", CHANGE, session, EMAIL), 200);
        json(me("PATCH", "/me", session, change(mailCode)), 200);
    }

    /**
     * 保留验证码开头的零。
     *
     * @param code 邮件替身收到的验证码
     * @return 换绑表单
     */
    private String change(String code) {
        return mapper.writeValueAsString(Map.of("email", "next@example.test", "emailCode", code));
    }

    /**
     * 只有原密码正确且新密码在字符、字节限制内才提交，随后注销全部终端。
     */
    @Test
    void updatesPassword() throws Exception {
        String phone = login(PHONE, 801);
        String blog = login(BLOG, 801);
        String admin = login(ADMIN, 801);
        for (String password : List.of("1234567", "a".repeat(65), "中".repeat(25))) {
            json(me("PUT", PASSWORD, phone, mapper.writeValueAsString(
                    Map.of("currentPassword", " test 123 ", "newPassword", password))), 400);
        }
        json(me("PUT", PASSWORD, admin, "{\"newPassword\":\"12345678\"}"), 400);
        json(me("DELETE", PASSWORD, admin, "{\"currentPassword\":\"test 123\"}"), 401, "AUTH_FAILED");
        json(me("DELETE", PASSWORD, admin, null), 400);
        String password = " " + "a".repeat(58) + "中".repeat(4) + " ";
        json(me("PUT", PASSWORD, phone, mapper.writeValueAsString(
                Map.of("currentPassword", " test 123 ", "newPassword", password))), 200);
        for (String session : List.of(blog, phone, admin)) {
            json(me("GET", "/me", session, null), 401);
        }
        String hash = jdbc.queryForObject("SELECT password_hash FROM sys_user WHERE user_id=801", String.class);
        assertThat(new BCryptPasswordEncoder().matches(password, hash)).isTrue();
        await().untilAsserted(() -> assertThat(jdbc.queryForObject("""
                SELECT COUNT(*) FROM sys_operation_log WHERE operation_target='me:password'
                    AND user_id=801 AND target_id=801 AND operation_data='{}' AND result=1
                """, Integer.class)).isOne());
    }

    /**
     * 邮箱和关闭的平台不能兜底，回滚后会话和密码均保留。
     */
    @Test
    void protectsLastMethod() throws Exception {
        String blog = login(BLOG, 801);
        bind(801, "QQ", "one");
        json(me("DELETE", PASSWORD, blog, CLEAR), 409, "LAST_LOGIN_METHOD");
        assertThat(json(me("GET", "/me", blog, null), 200).path("user").path("hasPassword").asBoolean()).isTrue();
        bind(801, "GITHUB", "one");
        json(me("DELETE", PASSWORD, blog, CLEAR), 200);
        json(me("GET", "/me", blog, null), 401);
        String admin = login(ADMIN, 801);
        json(me("DELETE", PASSWORD, admin, CLEAR), 409, "PASSWORD_NOT_SET");
        json(me("DELETE", BINDINGS + "/GITHUB", admin, null), 409, "LAST_LOGIN_METHOD");
        json(me("PUT", PASSWORD, admin, "{\"newPassword\":\"12345678\"}"), 403, "REAUTH_REQUIRED");
        json(me("DELETE", BINDINGS + "/QQ", admin, null), 200);
    }

    /**
     * 最近登录只认当前令牌，撤销管理入口后个人中心也不能再写。
     */
    @Test
    void checksRecentAuthentication() throws Exception {
        String blog = login(BLOG, 801);
        expireAuthentication(blog);
        String phone = login(PHONE, 801);
        json(me("DELETE", PASSWORD, blog, CLEAR), 403, "REAUTH_REQUIRED");
        json(me("DELETE", BINDINGS + "/GITHUB", blog, null), 403, "REAUTH_REQUIRED");
        json(me("POST", AUTHORIZE, blog, BIND), 403, "REAUTH_REQUIRED");
        jdbc.update("UPDATE sys_permission SET status=0 WHERE permission_id=1");
        json(me("GET", BINDINGS, phone, null), 403);
        json(me("PATCH", "/me", phone, EMAIL), 403);
        json(me("GET", "/me", blog, null), 200);
    }

    /**
     * 授权发起和回调之间需要保留的浏览器信息。
     */
    @Data
    private static final class AuthorizationFlow {

        /**
         * 临时浏览器 Cookie
         */
        @ToString.Exclude
        private final String browser;

        /**
         * 本次授权的状态值
         */
        @ToString.Exclude
        private final String state;
    }

    /**
     * 匿名请求发起登录，已登录请求发起绑定。
     *
     * @param site 网页来源
     * @param session 原会话，登录时为空
     * @return 浏览器临时凭据和状态
     */
    private AuthorizationFlow start(String site, String session) throws Exception {
        HttpResponse<String> response = request("POST", AUTHORIZE, site, session, session == null ? null : "801",
                session == null ? LOGIN : BIND);
        JsonNode data = json(response, 200);
        assertThat(data.path("expiresIn").asInt()).isEqualTo(300);
        String header = response.headers().firstValue("Set-Cookie").orElseThrow();
        assertThat(header).startsWith(BROWSER).contains("Secure", "HttpOnly", "SameSite=Lax", "Path=/");
        return new AuthorizationFlow(header.split(";")[0], data.path("authorizationUrl").asString().split("state=")[1]);
    }

    /**
     * 模拟跨站回调，核对跳转只含本站允许的片段。
     *
     * @param flow 原授权
     * @param query 查询串其余字段
     * @return 完成页地址
     */
    private String callback(AuthorizationFlow flow, String query) throws Exception {
        HttpResponse<String> response = request("GET", CALLBACK + flow.getState() + query,
                null, flow.getBrowser(), null, null);
        assertThat(response.statusCode()).isEqualTo(303);
        assertThat(response.headers().firstValue("Referrer-Policy")).contains("no-referrer");
        assertThat(response.headers().firstValue("Set-Cookie")).isEmpty();
        return response.headers().firstValue("Location").orElseThrow();
    }

    /**
     * 由完成页从片段提取票据，不向后端回传操作或身份。
     *
     * @param flow 原授权
     * @param site 原站点
     * @param operation 预期操作
     * @param code 平台替身授权码
     * @return 兑换请求体
     */
    private String ticket(AuthorizationFlow flow, String site, String operation, String code) throws Exception {
        String location = callback(flow, "&code=" + code + "&iss=https%3A%2F%2Fgithub.com%2Flogin%2Foauth");
        assertThat(location).startsWith(site + "/oauth/complete#ticket=").endsWith("&operation=" + operation);
        return mapper.writeValueAsString(Map.of("ticket", location.split("ticket=")[1].split("&")[0]));
    }

    /**
     * 回到原站点后才附带正式会话。
     *
     * @param flow 浏览器凭据
     * @param site 发起站点
     * @param session 绑定会话
     * @param body 兑换表单
     * @return 兑换结果
     */
    private HttpResponse<String> exchange(AuthorizationFlow flow, String site, String session, String body) throws Exception {
        String cookies = session == null ? flow.getBrowser() : flow.getBrowser() + "; " + session;
        return request("POST", EXCHANGE, site, cookies, session == null ? null : "801", body);
    }

    /**
     * 拒绝关闭的平台、越权来源、手机绑定及缺失或不匹配的预期账号。
     */
    @Test
    void restrictsWebAuthorization() throws Exception {
        String session = login(BLOG, 801);
        String phone = login(PHONE, 801);
        JsonNode providers = json(request("GET", OAUTH + "providers", ADMIN, null, null, null), 200);
        assertThat(providers.size()).isEqualTo(2);
        assertThat(providers.get(0).size()).isEqualTo(2);
        assertThat(providers.get(0).path("displayName").asString()).isEqualTo("GitHub");
        json(request("GET", OAUTH + "providers", null, null, null, null), 403);
        json(request("POST", AUTHORIZE, PHONE, phone, "801", BIND), 403);
        json(request("POST", AUTHORIZE, BLOG, session, null, BIND), 400);
        json(request("POST", AUTHORIZE, BLOG, session, "802", BIND), 409, "SESSION_ACCOUNT_CHANGED");
        json(request("POST", AUTHORIZE, BLOG, null, null, BIND), 401);
        json(request("POST", AUTHORIZE, BLOG, null, null, "{\"operation\":\"OTHER\"}"), 400);
        json(request("POST", OAUTH + "QQ/authorize", BLOG, null, null, LOGIN), 400);
    }

    /**
     * 错误平台、跨浏览器、重复参数和伪造签发方均不能兑换，取消和平台错误不转发原文。
     */
    @Test
    void validatesCallback() throws Exception {
        AuthorizationFlow flow = start(BLOG, null);
        String path = CALLBACK + flow.getState();
        json(request("GET", path + "&code=test", null, BROWSER + "c".repeat(64), null, null), 400);
        json(request("GET", path.replace("GITHUB", "GITEE") + "&code=x", null, flow.getBrowser(), null, null), 400);
        for (String query : List.of("", "&code=", "&code=1&error=deny", "&code=1&code=2", "&state=x&code=1",
                "&code=x&operation=BIND", "&code=x&redirect_uri=https://bad.test")) {
            json(request("GET", path + query, null, flow.getBrowser(), null, null), 400);
        }
        assertThat(callback(flow, "&error=access_denied&error_description=private"))
                .isEqualTo(BLOG + "/oauth/complete#error=OAUTH_DENIED");
        json(request("GET", path + "&code=next", null, flow.getBrowser(), null, null), 400);
        AuthorizationFlow invalid = start(ADMIN, null);
        json(request("GET", CALLBACK + invalid.getState() + "&code=x&iss=https://bad.test",
                null, invalid.getBrowser(), null, null), 400);
        assertThat(callback(start(ADMIN, null), "&code=failed"))
                .isEqualTo(ADMIN + "/oauth/complete#error=OAUTH_FAILED");
        assertThat(callback(start(BLOG, null), "&code=unknown"))
                .isEqualTo(BLOG + "/oauth/complete#error=OAUTH_NOT_BOUND");
        assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM sys_user", Integer.class)).isEqualTo(4);
    }

    /**
     * 验证两类凭据的期限，过期后拒绝回调或兑换。
     */
    @Test
    void expiresStateAndTicket() throws Exception {
        bind(801, "GITHUB", "one");
        AuthorizationFlow flow = start(BLOG, null);
        String key = redis.keys("drifting-leaves:oauth:state:*").iterator().next();
        assertThat(redis.getExpire(key)).isBetween(295L, 300L);
        redis.expire(key, Duration.ZERO);
        json(request("GET", CALLBACK + flow.getState() + "&code=one", null, flow.getBrowser(), null, null), 400);
        flow = start(ADMIN, null);
        String body = ticket(flow, ADMIN, "LOGIN", "one");
        key = redis.keys("drifting-leaves:oauth:ticket:*").iterator().next();
        assertThat(redis.getExpire(key)).isBetween(55L, 60L);
        redis.expire(key, Duration.ZERO);
        json(exchange(flow, ADMIN, null, body), 400);
    }

    /**
     * 两站恢复各自菜单，跨站、跨浏览器、重放和并发重复兑换不签发第二份会话。
     *
     * @param site 原站点
     */
    @ParameterizedTest
    @ValueSource(strings = {BLOG, ADMIN})
    void logsInOnce(String site) throws Exception {
        bind(801, "GITHUB", "one");
        AuthorizationFlow flow = start(site, null);
        String body = ticket(flow, site, "LOGIN", "one");
        json(exchange(flow, site.equals(BLOG) ? ADMIN : BLOG, null, body), 400);
        json(exchange(start(site, null), site, null, body), 400);
        try (ExecutorService pool = Executors.newVirtualThreadPerTaskExecutor()) {
            Callable<HttpResponse<String>> call = () -> exchange(flow, site, null, body);
            Future<HttpResponse<String>> first = pool.submit(call);
            Future<HttpResponse<String>> second = pool.submit(call);
            assertThat(List.of(first.get().statusCode(), second.get().statusCode()))
                    .containsExactlyInAnyOrder(200, 400);
            HttpResponse<String> response = first.get().statusCode() == 200 ? first.get() : second.get();
            String cookie = response.headers().firstValue("Set-Cookie").orElseThrow();
            assertThat(cookie).startsWith(site.equals(BLOG) ? BLOG_COOKIE : ADMIN_COOKIE)
                    .contains("SameSite=Strict", "Secure", "HttpOnly");
            JsonNode data = json(response, 200);
            assertThat(data.size()).isEqualTo(2);
            assertThat(data.path("session").has("token")).isFalse();
            JsonNode account = data.path("session").path("account");
            assertThat(account.path("menus").isEmpty()).isEqualTo(site.equals(BLOG));
            assertThat(account.path("user").path("userId").asString()).isEqualTo("801");
            json(me("GET", "/me", cookie.split(";")[0], null), 200);
        }
        json(exchange(flow, site, null, body), 400);
    }

    /**
     * 回调成功后仍要复查绑定、启用状态和后台入口，不能登录后来接手同一身份的账号。
     */
    @Test
    void rechecksLoginTarget() throws Exception {
        bind(801, "GITHUB", "one");
        bind(803, "GITHUB", "disabled");
        AuthorizationFlow flow = start(ADMIN, null);
        String body = ticket(flow, ADMIN, "LOGIN", "one");
        jdbc.execute("DELETE FROM sys_user_oauth WHERE user_id=801");
        bind(802, "GITHUB", "one");
        json(exchange(flow, ADMIN, null, body), 409, "OAUTH_NOT_BOUND");
        flow = start(ADMIN, null);
        json(exchange(flow, ADMIN, null, ticket(flow, ADMIN, "LOGIN", "one")), 403);
        flow = start(BLOG, null);
        json(exchange(flow, BLOG, null, ticket(flow, BLOG, "LOGIN", "disabled")), 403);
    }

    /**
     * 只有平台会话能首次设密，原密码字段显式为空仍拒绝。
     */
    @Test
    void setsInitialPassword() throws Exception {
        bind(804, "GITHUB", "new");
        AuthorizationFlow flow = start(BLOG, null);
        HttpResponse<String> result = exchange(flow, BLOG, null, ticket(flow, BLOG, "LOGIN", "new"));
        json(result, 200);
        String cookie = result.headers().firstValue("Set-Cookie").orElseThrow().split(";")[0];
        for (String value : List.of("null", "\"12345678\"")) {
            json(request("PUT", PASSWORD, BLOG, cookie, "804",
                    "{\"newPassword\":\"12345678\",\"currentPassword\":" + value + "}"), 400);
        }
        json(request("PUT", PASSWORD, BLOG, cookie, "804", "{\"newPassword\":\"12345678\"}"), 200);
        json(me("GET", "/me", cookie, null), 401);
    }

    /**
     * 兑换才保存绑定，重复绑定保留时间，平台和本站账号两个方向都禁止冲突。
     */
    @Test
    void bindsOnlyOriginalSession() throws Exception {
        String session = login(ADMIN, 801);
        AuthorizationFlow flow = start(ADMIN, session);
        String body = ticket(flow, ADMIN, "BIND", "one");
        assertThat(json(me("GET", BINDINGS, session, null), 200).isEmpty()).isTrue();
        HttpResponse<String> response = exchange(flow, ADMIN, session, body);
        JsonNode data = json(response, 200);
        assertThat(response.headers().firstValue("Set-Cookie")).isEmpty();
        assertThat(data.has("session")).isFalse();
        JsonNode binding = data.path("binding");
        assertThat(binding.size()).isEqualTo(2);
        assertThat(binding.path("source").asString()).isEqualTo("GITHUB");
        assertThat(binding.path("createTime").isString()).isTrue();
        assertThat(json(me("GET", BINDINGS, session, null), 200).get(0)).isEqualTo(binding);
        json(exchange(flow, ADMIN, session, body), 400);
        flow = start(ADMIN, session);
        assertThat(json(exchange(flow, ADMIN, session, ticket(flow, ADMIN, "BIND", "one")), 200)
                .path("binding")).isEqualTo(binding);
        flow = start(ADMIN, session);
        json(exchange(flow, ADMIN, session, ticket(flow, ADMIN, "BIND", "two")), 409, "OAUTH_BIND_CONFLICT");
        jdbc.execute("UPDATE sys_user_oauth SET user_id=802");
        flow = start(ADMIN, session);
        json(exchange(flow, ADMIN, session, ticket(flow, ADMIN, "BIND", "one")), 409, "OAUTH_BIND_CONFLICT");
        await().untilAsserted(() -> assertThat(jdbc.queryForObject("""
                SELECT COUNT(*) FROM sys_operation_log WHERE user_id=801 AND operation_target='me:oauth'
                    AND target_id=801 AND operation_data='{}' AND operation_type='grant' AND result=1
                """, Integer.class)).isGreaterThanOrEqualTo(2));
    }

    /**
     * 绑定不能跨账号、换令牌或超过认证窗口，登录票据也不能覆盖中途登录的新账号。
     */
    @Test
    void refusesAccountChanges() throws Exception {
        String session = login(BLOG, 801);
        for (String replacement : List.of(login(BLOG, 801), login(BLOG, 802))) {
            AuthorizationFlow flow = start(BLOG, session);
            json(exchange(flow, BLOG, replacement, ticket(flow, BLOG, "BIND", "one")),
                    409, "SESSION_ACCOUNT_CHANGED");
        }
        AuthorizationFlow flow = start(BLOG, session);
        String body = ticket(flow, BLOG, "BIND", "one");
        json(request("POST", EXCHANGE, BLOG, flow.getBrowser() + "; " + session, null, body), 400);
        flow = start(BLOG, session);
        body = ticket(flow, BLOG, "BIND", "one");
        expireAuthentication(session);
        json(exchange(flow, BLOG, session, body), 403, "REAUTH_REQUIRED");
        assertThat(json(me("GET", BINDINGS, session, null), 200).isEmpty()).isTrue();
        bind(801, "GITHUB", "one");
        flow = start(BLOG, null);
        json(exchange(flow, BLOG, login(BLOG, 802), ticket(flow, BLOG, "LOGIN", "one")),
                409, "SESSION_ACCOUNT_CHANGED");
    }

    /**
     * 外层事务回滚后保留密码、绑定和会话，提交前也不能提前注销。
     */
    @Test
    void rollsBackCredentials() throws Exception {
        String session = login(BLOG, 801);
        String token = session.substring(BLOG_COOKIE.length());
        bind(801, "GITHUB", "one");
        SaTokenContextMockUtil.setMockContext(() -> {
            StpUtil.setTokenValueToStorage(token);
            transactionTemplate.executeWithoutResult(status -> {
                accountService.clearPassword(" test 123 ");
                assertThat(StpUtil.getLoginIdByToken(token)).isNotNull();
                status.setRollbackOnly();
            });
            transactionTemplate.executeWithoutResult(status -> {
                oAuthService.unbindPlatform("GITHUB");
                assertThat(StpUtil.getLoginIdByToken(token)).isNotNull();
                status.setRollbackOnly();
            });
        });
        assertThat(json(me("GET", BINDINGS, session, null), 200).size()).isOne();
        assertThat(json(me("GET", "/me", session, null), 200).path("user").path("hasPassword").asBoolean()).isTrue();
    }

    /**
     * 解绑已删除关联但未提交，另一端先提交清密。解绑必须复查看到新结果并回滚。
     */
    @Test
    void racesPasswordAndBinding() throws Exception {
        String admin = login(ADMIN, 801);
        String phone = login(PHONE, 801);
        bind(801, "GITHUB", "one");
        RemovalOrder.deleted = new CountDownLatch(1);
        RemovalOrder.cleared = new CountDownLatch(1);
        jdbc.execute("""
                CREATE TRIGGER pause_removal AFTER DELETE ON sys_user_oauth FOR EACH ROW
                    CALL "com.xuan.controller.auth.PersonalCenterApiTest$RemovalOrder"
                """);
        try (ExecutorService pool = Executors.newVirtualThreadPerTaskExecutor()) {
            Future<HttpResponse<String>> removal = pool.submit(() -> me("DELETE", BINDINGS + "/GITHUB", admin, null));
            try {
                assertThat(RemovalOrder.deleted.await(10, TimeUnit.SECONDS)).isTrue();
                json(me("DELETE", PASSWORD, phone, CLEAR), 200);
            } finally {
                RemovalOrder.cleared.countDown();
            }
            json(removal.get(), 409, "LAST_LOGIN_METHOD");
        } finally {
            jdbc.execute("DROP TRIGGER pause_removal");
        }
        assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM sys_user_oauth WHERE user_id=801", Integer.class)).isOne();
        assertThat(jdbc.queryForObject("SELECT password_hash FROM sys_user WHERE user_id=801", String.class)).isNull();
        json(me("GET", "/me", admin, null), 401);
    }

    /**
     * 只控制两个 H2 测试事务的先后次序，不依赖休眠。
     */
    public static class RemovalOrder implements Trigger {

        private static CountDownLatch deleted;
        private static CountDownLatch cleared;

        /**
         * 保留未提交的删除，等另一端完成清密再让解绑继续。
         *
         * @param connection 解绑事务的连接
         * @param oldRow 原绑定行
         * @param newRow 删除后为空
         */
        @Override
        public void fire(Connection connection, Object[] oldRow, Object[] newRow) throws SQLException {
            deleted.countDown();
            try {
                if (!cleared.await(10, TimeUnit.SECONDS)) {
                    throw new SQLException("清密未完成");
                }
            } catch (InterruptedException ex) {
                Thread.currentThread().interrupt();
                throw new SQLException(ex);
            }
        }
    }

    /**
     * 两个独立授权并发争用同一平台，不能写入两个不同身份。
     */
    @Test
    void racesBindings() throws Exception {
        String session = login(BLOG, 801);
        AuthorizationFlow first = start(BLOG, session);
        AuthorizationFlow second = start(BLOG, session);
        String one = ticket(first, BLOG, "BIND", "one");
        String two = ticket(second, BLOG, "BIND", "two");
        try (ExecutorService pool = Executors.newVirtualThreadPerTaskExecutor()) {
            Future<HttpResponse<String>> left = pool.submit(() -> exchange(first, BLOG, session, one));
            Future<HttpResponse<String>> right = pool.submit(() -> exchange(second, BLOG, session, two));
            assertThat(List.of(left.get().statusCode(), right.get().statusCode())).containsExactlyInAnyOrder(200, 409);
            json(left.get().statusCode() == 409 ? left.get() : right.get(), 409, "OAUTH_BIND_CONFLICT");
        }
        assertThat(json(me("GET", BINDINGS, session, null), 200).size()).isOne();
    }

    /**
     * 预检允许两站编辑资料和向子路径发送 DELETE 请求体，不给第三方网页开放凭据。
     */
    @Test
    void checksPreflight() throws Exception {
        for (String site : List.of(BLOG, ADMIN, "https://bad.test")) {
            for (String path : List.of("/me", PASSWORD, BINDINGS + "/GITHUB")) {
                HttpRequest request = HttpRequest.newBuilder(URI.create("http://127.0.0.1:" + port + "/api" + path))
                        .header("Origin", site)
                        .header("Access-Control-Request-Method", path.equals("/me") ? "PATCH" : "DELETE")
                        .header("Access-Control-Request-Headers", "Content-Type, X-Expected-User-Id")
                        .method("OPTIONS", HttpRequest.BodyPublishers.noBody()).build();
                HttpResponse<String> response = http.send(request, HttpResponse.BodyHandlers.ofString());
                if (site.equals("https://bad.test")) {
                    assertThat(response.statusCode()).isEqualTo(403);
                } else {
                    assertThat(response.statusCode()).isEqualTo(200);
                    assertThat(response.headers().firstValue("Access-Control-Allow-Origin")).contains(site);
                }
            }
        }
    }

    /**
     * Gitee 不接受 GitHub 签发方。正常回调可以绑定，撤销原会话后不能继续兑换。
     */
    @Test
    void validatesGiteeAndRevocation() throws Exception {
        String session = login(BLOG, 801);
        for (boolean invalid : List.of(true, false)) {
            HttpResponse<String> response = me("POST", OAUTH + "GITEE/authorize", session, BIND);
            String url = json(response, 200).path("authorizationUrl").asString();
            String browser = response.headers().firstValue("Set-Cookie").orElseThrow().split(";")[0];
            String path = OAUTH + "GITEE/callback?state=" + url.split("state=")[1] + "&code=gitee";
            if (invalid) {
                json(request("GET", path + "&iss=https://github.com/login/oauth", null, browser, null, null), 400);
            } else {
                response = request("GET", path, null, browser, null, null);
                assertThat(response.statusCode()).isEqualTo(303);
                String location = response.headers().firstValue("Location").orElseThrow();
                String body = mapper.writeValueAsString(Map.of("ticket", location.split("ticket=")[1].split("&")[0]));
                json(me("POST", "/auth/logout", session, null), 200);
                json(request("POST", EXCHANGE, BLOG, browser + "; " + session, "801", body), 401);
                assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM sys_user_oauth", Integer.class)).isZero();
            }
        }
    }

    /**
     * 并发重复绑定同一身份应返回同一记录，不能刷新最初的绑定时间。
     */
    @Test
    void repeatsSameIdentityConcurrently() throws Exception {
        String session = login(BLOG, 801);
        AuthorizationFlow first = start(BLOG, session);
        AuthorizationFlow second = start(BLOG, session);
        String one = ticket(first, BLOG, "BIND", "same");
        String two = ticket(second, BLOG, "BIND", "same");
        try (ExecutorService pool = Executors.newVirtualThreadPerTaskExecutor()) {
            Future<HttpResponse<String>> left = pool.submit(() -> exchange(first, BLOG, session, one));
            Future<HttpResponse<String>> right = pool.submit(() -> exchange(second, BLOG, session, two));
            assertThat(json(left.get(), 200)).isEqualTo(json(right.get(), 200));
        }
        assertThat(json(me("GET", BINDINGS, session, null), 200).size()).isOne();
    }
}
