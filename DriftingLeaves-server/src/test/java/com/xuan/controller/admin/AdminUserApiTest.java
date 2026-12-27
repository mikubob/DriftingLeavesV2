package com.xuan.controller.admin;

import cn.dev33.satoken.context.mock.SaTokenContextMockUtil;
import cn.dev33.satoken.stp.StpUtil;
import cn.hutool.crypto.digest.DigestUtil;
import com.xuan.entity.SysOperationLog;
import com.xuan.service.auth.ISessionService;
import com.xuan.service.system.IOperationLogService;
import com.xuan.service.system.IRoleService;
import com.xuan.service.system.IUserService;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.system.CapturedOutput;
import org.springframework.boot.test.system.OutputCaptureExtension;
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
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.TimeoutException;
import java.util.concurrent.atomic.AtomicLong;
import java.util.stream.Collectors;
import java.util.stream.LongStream;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.awaitility.Awaitility.await;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.doAnswer;
import static org.mockito.Mockito.doThrow;

/**
 * 通过真实 HTTP 登录管理网页和 Android，验证账号资料、角色分配、换绑、批量操作、设备会话及并发保护。
 */
@EnabledIfEnvironmentVariable(named = "TEST_REDIS_PORT", matches = "[0-9]+")
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT, properties = {
        "app.sites.blog-base-url=https://blog.test", "app.sites.admin-base-url=https://admin.test",
        "app.registration-role-code=member", "app.database-zone=Asia/Shanghai", "spring.cache.type=redis",
        "spring.mail.host=localhost", "app.mail-from=no-reply@example.test",
        "spring.data.redis.host=127.0.0.1", "spring.data.redis.port=${TEST_REDIS_PORT}",
        "spring.data.redis.password=", "spring.data.redis.database=0",
        "spring.datasource.url=jdbc:h2:mem:users;MODE=MySQL", "spring.datasource.username=sa",
        "spring.datasource.driver-class-name=org.h2.Driver", "spring.datasource.password=",
        "spring.datasource.druid.validation-query=SELECT 1"
})
class AdminUserApiTest {

    private static final String ADMIN = "https://admin.test";
    private static final String PHONE = "android";
    private static final String BLOG = "https://blog.test";
    private static final String COOKIE = "__Host-dl-admin-session=";
    private static final String BLOG_COOKIE = "__Host-dl-blog-session=";
    private static final String EXPECTED = "X-Expected-User-Id";
    private static final String ROOT = "/admin/users";
    private static final String STATUS = ROOT + "/status";
    private static final String DELETE = ROOT + "?ids=";
    private static final String CREATE = """
            {"username":"New_01","password":" 123456 ","nickname":" 新账号 "}
            """.strip();
    private static final String CLEAR = "{\"roleIds\":[]}";
    private static final String EMAIL = "{\"email\":\" Next@Example.Test \"}";
    private static final AtomicLong USER_IDS = new AtomicLong(45000);

    @LocalServerPort private int port;
    @Autowired private JdbcTemplate jdbc;
    @Autowired private StringRedisTemplate redis;
    @Autowired private IRoleService roles;
    @Autowired private IUserService users;
    @Autowired private ISessionService sessions;
    @Autowired private IOperationLogService logs;
    @Autowired private TransactionTemplate transaction;
    @Autowired private JsonMapper mapper;
    @MockitoBean private JavaMailSender sender;
    private final HttpClient http = HttpClient.newBuilder().version(HttpClient.Version.HTTP_1_1).build();
    private final long userId = USER_IDS.addAndGet(3);
    private final long readerId = userId + 1;
    private final long adminId = userId + 2;
    private final String path = ROOT + "/" + readerId;
    private final String mobile = path + "/mobile-sessions";
    private final String allSessions = path + "/sessions";
    private final List<String> codes = new ArrayList<>();

    /**
     * 复用 B03 的授权种子，补充账号唯一键、订阅和文件引用约束。
     *
     * @param jdbc 测试内存库
     */
    @BeforeAll
    static void createTables(@Autowired JdbcTemplate jdbc) throws Exception {
        AdminRoleApiTest.createTables(jdbc);
        jdbc.execute("""
                ALTER TABLE sys_user ALTER COLUMN user_id BIGINT AUTO_INCREMENT;
                CREATE UNIQUE INDEX uk_user_username ON sys_user(username);
                CREATE UNIQUE INDEX uk_user_email ON sys_user(email);
                ALTER TABLE sys_user_role ADD UNIQUE(user_id,role_id);
                CREATE TABLE blog_rss_subscription(subscription_id BIGINT AUTO_INCREMENT PRIMARY KEY,
                    user_id BIGINT UNIQUE, email VARCHAR, status INT, verified_at TIMESTAMP, subscribe_time TIMESTAMP,
                    unsubscribe_time TIMESTAMP, create_time TIMESTAMP, update_time TIMESTAMP);
                CREATE TABLE blog_file(file_id BIGINT PRIMARY KEY, uploader_id BIGINT, object_key VARCHAR,
                    mime_type VARCHAR, bucket VARCHAR, storage_type VARCHAR);
                CREATE TABLE blog_file_reference(source_type VARCHAR, source_key VARCHAR, file_id BIGINT,
                    PRIMARY KEY(source_type,source_key,file_id));
                CREATE TABLE blog_file_deletion(file_id BIGINT PRIMARY KEY, uploader_id BIGINT NOT NULL, object_key VARCHAR);
                CREATE TABLE blog_article(article_id BIGINT PRIMARY KEY, author_id BIGINT, status INT, deleted_at TIMESTAMP);
                CREATE TABLE blog_comment(user_id BIGINT, parent_id BIGINT, status INT);
                CREATE TABLE blog_message(user_id BIGINT, parent_id BIGINT, status INT, is_secret INT);
                CREATE TABLE sys_user_oauth(user_id BIGINT, source VARCHAR);
                CREATE TABLE blog_article_like(article_id BIGINT, user_id BIGINT, PRIMARY KEY(article_id,user_id));
                CREATE TABLE blog_friend_link_quota(user_id BIGINT PRIMARY KEY, submission_count INT);
                CREATE TABLE blog_friend_link(link_id BIGINT PRIMARY KEY, applicant_id BIGINT UNIQUE, status INT);
                CREATE TABLE blog_page_view(view_id BIGINT PRIMARY KEY, visitor_id BIGINT, user_id BIGINT, page_path VARCHAR);
                """);
    }

    /**
     * 独立的操作账号、普通读者和恢复账号，邮件只投递给测试替身。
     */
    @BeforeEach
    void prepare() {
        redis.delete(redis.keys("drifting-leaves:rate-limit:*Controller*"));
        redis.delete(redis.keys("drifting-leaves:rate-limit:auth:*"));
        redis.delete(redis.keys("drifting-leaves:email-code:*"));
        jdbc.execute("""
                DELETE FROM sys_user_role; DELETE FROM sys_user; DELETE FROM blog_rss_subscription;
                DELETE FROM blog_file_reference; DELETE FROM blog_file;
                DELETE FROM blog_file_deletion; DELETE FROM blog_article; DELETE FROM blog_comment; DELETE FROM blog_message;
                DELETE FROM sys_user_oauth; DELETE FROM blog_article_like; DELETE FROM blog_friend_link_quota;
                DELETE FROM blog_friend_link; DELETE FROM blog_page_view;
                """);
        for (String table : List.of("role", "permission", "role_permission", "role_menu")) {
            jdbc.execute("DELETE FROM sys_" + table + "; INSERT INTO sys_" + table + " SELECT * FROM seed_" + table);
        }
        jdbc.execute("""
                INSERT INTO sys_role(role_id,role_code,role_name,status) VALUES
                    (1,'operator','操作者',1),(2,'reader','读者',1),(3,'inactive','停用',0);
                INSERT INTO sys_role_permission SELECT 1, permission_id FROM sys_permission;
                INSERT INTO sys_role_permission VALUES(2,1);
                """);
        String hash = new BCryptPasswordEncoder(4).encode("test1234");
        for (long id : List.of(userId, readerId, adminId)) {
            jdbc.update("INSERT INTO sys_user(user_id,username,nickname,password_hash,status) VALUES(?,?,?,?,1)",
                    id, "user" + id, "测试账号", hash);
        }
        jdbc.update("INSERT INTO sys_user_role VALUES(?,1),(?,2),(?,41)", userId, readerId, adminId);
        jdbc.update("UPDATE sys_user SET email='old@example.test' WHERE user_id=?", readerId);
        doAnswer(call -> {
            SimpleMailMessage message = call.getArgument(0);
            assertThat(message.getTo()).containsExactly("next@example.test");
            assertThat(message.getSubject()).contains("换绑");
            codes.add(message.getText().replaceAll(".* ([0-9]{6})，.*", "$1"));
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
     * 记录需要逐项核对权限的后台请求。
     *
     * @param method HTTP 方法
     * @param path 接口路径
     * @param body 请求体
     * @param permission 操作所需的权限码
     */
    private record Operation(String method, String path, String body, String permission) {
    }

    /**
     * 拥有管理能力的账号也须逐项具有权限。写请求先核对预期账号。
     *
     * @param client 登录终端
     */
    @ParameterizedTest
    @ValueSource(strings = {ADMIN, PHONE})
    void checksEntryOperationAndExpectedAccount(String client) throws Exception {
        Session session = login(client, adminId);
        List<Operation> operations = List.of(
                new Operation("GET", ROOT, null, "query"),
                new Operation("POST", ROOT, CREATE, "create"),
                new Operation("PATCH", path, "{\"status\":1}", "update"),
                new Operation("PATCH", path, CLEAR, "assignRole"),
                new Operation("PUT", STATUS, statusBody(0, readerId), "update"),
                new Operation("DELETE", DELETE + readerId, null, "delete"),
                new Operation("GET", mobile, null, "update"),
                new Operation("DELETE", mobile + "/" + "a".repeat(64), null, "update"),
                new Operation("DELETE", allSessions, null, "update"),
                new Operation("POST", path + "/email-change-code", EMAIL, "update"));
        for (Operation op : operations) {
            if (!"GET".equals(op.method())) {
                check(authenticated(session, op.method(), op.path(), op.body()), 400);
                check(request(session, op.method(), op.path(), op.body()).setHeader(EXPECTED, "1"),
                        409, "SESSION_ACCOUNT_CHANGED");
            }
            jdbc.update("UPDATE sys_permission SET status=CASE WHEN permission_code=? THEN 0 ELSE 1 END",
                    "sys:user:" + op.permission());
            check(request(session, op.method(), op.path(), op.body()), 403, "FORBIDDEN");
        }
        jdbc.update("UPDATE sys_permission SET status=CASE WHEN permission_code='admin:access' THEN 0 ELSE 1 END");
        for (Operation op : operations) {
            check(request(session, op.method(), op.path(), op.body()), 403);
        }
        check(builder(ROOT), 401);
    }

    /**
     * 博客会话、终端混用和裸令牌均不能操作账号。
     */
    @Test
    void isolatesClients() throws Exception {
        Session web = login(ADMIN);
        Session phone = login(PHONE);
        Session blog = login(BLOG);
        check(request(blog, "GET", ROOT, null), 403);
        check(builder(ROOT).header("Authorization", "Bearer " + web.token()), 401);
        check(builder(ROOT).header("Origin", ADMIN).header("Cookie", COOKIE + phone.token()), 401);
        check(builder(ROOT).header("Authorization", phone.token()), 401);
        check(request(phone, "GET", ROOT, null).header("Cookie", COOKIE + web.token()), 403);
        for (Session session : List.of(blog, phone)) {
            HttpRequest.Builder status = request(session, "PUT", STATUS, statusBody(0, readerId));
            HttpRequest.Builder delete = request(session, "DELETE", DELETE + readerId, null);
            if (session == phone) {
                status.header("Cookie", COOKIE + web.token());
                delete.header("Cookie", COOKIE + web.token());
            }
            check(status, 403);
            check(delete, 403);
        }
        check(builder(DELETE + readerId).DELETE(), 401);
        check(builder(STATUS).PUT(HttpRequest.BodyPublishers.noBody()), 401);
    }

    /**
     * 双端核对四个入口、返回字段、密码和资料的显式清空。
     *
     * @param client 登录终端
     */
    @ParameterizedTest
    @ValueSource(strings = {ADMIN, PHONE})
    void managesAccounts(String client) throws Exception {
        // 1. 后台新建账号默认启用。即使配置了注册角色，这里也不自动分配。
        Session session = login(client);
        JsonNode created = write(session, "POST", ROOT, CREATE);
        String id = created.path("userId").stringValue();
        assertThat(created.size()).isEqualTo(15);
        assertThat(created.path("username").asString()).isEqualTo("New_01");
        assertThat(created.path("nickname").asString()).isEqualTo("新账号");
        assertThat(created.path("status").asInt()).isOne();
        assertThat(created.path("hasPassword").isBoolean()).isTrue();
        assertThat(created.path("hasPassword").asBoolean()).isTrue();
        assertThat(created.path("lastLoginTime").isNull()).isTrue();
        assertThat(created.path("createTime").asString()).matches("[0-9]{4}-[0-9]{2}-[0-9]{2} [0-9]{2}:[0-9]{2}");
        assertThat(created.path("roleIds").toString()).isEqualTo("[]");
        assertThat(created.path("roles").toString()).isEqualTo("[]");
        assertThat(created.toString()).doesNotContain("password", "123456 ", "token", "emailCode", "$2a$");
        assertThat(get(session, ROOT + "?id=" + id).at("/records/0")).isEqualTo(created);

        // 2. 密码首尾的空格属于密码本身，去掉后应该匹配失败。
        String hash = jdbc.queryForObject("SELECT password_hash FROM sys_user WHERE user_id=?", String.class, id);
        BCryptPasswordEncoder encoder = new BCryptPasswordEncoder();
        assertThat(encoder.matches(" 123456 ", hash)).isTrue();
        assertThat(encoder.matches("123456", hash)).isFalse();

        // 3. 一次提交资料和角色。故意倒着传角色 ID，返回时应按 ID 排序。
        String target = ROOT + "/" + id;
        JsonNode edited = write(session, "PATCH", target, """
                {"intro":" 说明 ","avatar":"https://img.test/me.png","status":0,"roleIds":["42","2"]}
                """);
        assertThat(edited.path("roleIds").toString()).isEqualTo("[\"2\",\"42\"]");
        assertThat(edited.at("/roles/0/roleId").stringValue()).isEqualTo("2");
        assertThat(edited.at("/roles/0").size()).isEqualTo(4);
        assertThat(edited.path("status").asInt()).isZero();
        assertThat(edited.path("intro").asString()).isEqualTo("说明");

        // 4. 清空头像和简介时省略角色列表，原来的角色应该保留。
        JsonNode cleared = write(session, "PATCH", target, "{\"intro\":null,\"avatar\":\"  \"}");
        assertThat(cleared.path("avatar").isNull()).isTrue();
        assertThat(cleared.path("intro").isNull()).isTrue();
        assertThat(cleared.path("roles")).isEqualTo(edited.path("roles"));

        // 5. 用邮件替身收到的验证码换绑，再传空数组清空角色。
        assertThat(write(session, "POST", target + "/email-change-code", EMAIL).isNull()).isTrue();
        JsonNode changed = write(session, "PATCH", target, changeBody(codes.getFirst()));
        assertThat(changed.path("email").asString()).isEqualTo("next@example.test");
        assertThat(changed.toString()).doesNotContain("emailCode", "token", "passwordHash");
        assertThat(write(session, "PATCH", target, CLEAR).path("roles").isEmpty()).isTrue();

        // 6. 等日志写完，核对操作需要的权限，并确认没有记下密码或验证码。
        await().untilAsserted(() -> {
            List<String> logs = jdbc.queryForList("SELECT operation_data FROM sys_operation_log WHERE user_id=?",
                    String.class, userId);
            assertThat(logs).hasSize(6);
            assertThat(logs.toString()).contains("sys:user:assignRole", "sys:user:update", "\"roleIds\":[]")
                    .doesNotContain("password", "emailCode", "example.test", "123456 ", hash, session.token());
        });
    }

    /**
     * 字面筛选、分页、停用角色和登录资料均通过同一列表回显。
     */
    @Test
    void pagesByUser() throws Exception {
        Session session = login(ADMIN);
        jdbc.update("INSERT INTO sys_user_role VALUES(?,3),(?,42),(?,2)", readerId, readerId, userId);
        jdbc.update("""
                UPDATE sys_user SET nickname='百分%_号',password_hash=NULL,last_login_ip='127.0.0.1',
                    last_login_location='本地',last_login_time='2026-12-01 08:00:00.123' WHERE user_id=?
                """, readerId);
        JsonNode page = get(session, ROOT + "?roleId=2&pageSize=1&page=2");
        assertThat(page.path("total").stringValue()).isEqualTo("2");
        assertThat(page.path("totalPages").stringValue()).isEqualTo("2");
        JsonNode row = page.at("/records/0");
        assertThat(row.path("userId").stringValue()).isEqualTo(String.valueOf(readerId));
        assertThat(row.path("roleIds").toString()).isEqualTo("[\"2\",\"3\",\"42\"]");
        assertThat(row.at("/roles/1/status").asInt()).isZero();
        assertThat(row.path("lastLoginIp").asString()).isEqualTo("127.0.0.1");
        assertThat(row.path("lastLoginLocation").asString()).isEqualTo("本地");
        assertThat(row.path("lastLoginTime").asString()).isEqualTo("2026-12-01 08:00");
        assertThat(row.path("hasPassword").asBoolean()).isFalse();
        for (String keyword : List.of("%25", "_", "百分", "OLD@", "USER" + readerId)) {
            assertThat(get(session, ROOT + "?keyword=" + keyword).path("total").asString()).isEqualTo("1");
        }
        assertThat(get(session, ROOT + "?status=0&roleId=2&id=" + readerId).path("records").isEmpty()).isTrue();
        assertThat(get(session, ROOT + "?page=100000").path("records").isEmpty()).isTrue();
        assertThat(write(session, "PATCH", path, "{\"nickname\":\"新昵称\"}").path("roles")).isEqualTo(row.path("roles"));
        for (String query : List.of("page=0", "pageSize=101", "status=2", "id=01", "roleId=0", "keyword=%20")) {
            check(request(session, "GET", ROOT + "?" + query, null), 400);
        }
    }

    /**
     * 构造换绑请求，验证码保留前导零。
     *
     * @param code 换绑邮箱验证码
     * @return 包含新邮箱和验证码的请求体
     */
    private String changeBody(String code) {
        return mapper.writeValueAsString(Map.of("email", "next@example.test", "emailCode", code));
    }

    /**
     * 按提交字段独立鉴权，混合越权不能先落资料、消费验证码或创建账号。
     */
    @Test
    void checksSubmittedPermissions() throws Exception {
        Session session = login(ADMIN);
        String mixed = "{\"nickname\":\"禁止写入\",\"roleIds\":[]}";
        String create = CREATE.replace("}", ",\"roleIds\":[]}");
        String unchanged = "{\"roleIds\":[\"2\"]}";
        write(session, "POST", path + "/email-change-code", EMAIL);
        jdbc.update("DELETE FROM sys_role_permission WHERE role_id=1 AND permission_id=83");
        check(request(session, "POST", ROOT, create), 403);
        for (String body : List.of(CLEAR, mixed, unchanged, changeBody(codes.getFirst()).replace("}", ",\"roleIds\":[]}"))) {
            check(request(session, "PATCH", path, body), 403);
        }
        JsonNode edited = write(session, "PATCH", path, changeBody(codes.getFirst()));
        assertThat(edited.path("nickname").asString()).isEqualTo("测试账号");
        assertThat(edited.path("email").asString()).isEqualTo("next@example.test");
        assertThat(get(session, ROOT).path("total").asString()).isEqualTo("3");
        jdbc.update("UPDATE sys_role_permission SET permission_id=83 WHERE role_id=1 AND permission_id=82");
        for (String body : List.of(mixed, "{\"status\":1}", "{\"intro\":null}", "{\"avatar\":null}", EMAIL)) {
            check(request(session, "PATCH", path, body), 403);
        }
        assertThat(write(session, "PATCH", path, CLEAR).path("roles").isEmpty()).isTrue();
        assertThat(write(session, "POST", ROOT, create).path("roleIds").isEmpty()).isTrue();
        await().untilAsserted(() -> assertThat(jdbc.queryForObject("""
                SELECT operation_data FROM sys_operation_log WHERE user_id=? AND operation_type='create' AND result=1
                """, String.class, userId)).contains("sys:user:create", "sys:user:assignRole", "\"roleIds\":[]"));
    }

    /**
     * 新增拒绝类型转换和只读字段，密码按码点与 UTF-8 字节分别检查。
     */
    @Test
    void checksCreateFormAndConflicts() throws Exception {
        Session session = login(PHONE);
        for (String body : List.of("{}", CREATE.replace("New_01", "ab"), CREATE.replace("New_01", "a-b"),
                CREATE.replace("\"New_01\"", "123"), CREATE.replace("\" 123456 \"", "12345678"),
                CREATE.replace(" 123456 ", "1234567"), CREATE.replace(" 123456 ", "a".repeat(65)),
                CREATE.replace(" 123456 ", "中".repeat(25)), CREATE.replace("新账号", " "),
                CREATE.replace("}", ",\"emailCode\":\"123456\"}"), CREATE.replace("}", ",\"status\":null}"))) {
            check(request(session, "POST", ROOT, body), 400);
        }
        String valid = CREATE.replace(" 123456 ", "中".repeat(24))
                .replace("}", ",\"email\":\" New@Example.Test \",\"roleIds\":[\"2\"],\"status\":0}");
        JsonNode created = write(session, "POST", ROOT, valid);
        assertThat(created.path("email").asString()).isEqualTo("new@example.test");
        assertThat(created.path("status").asInt()).isZero();
        assertThat(created.path("roleIds").toString()).isEqualTo("[\"2\"]");
        check(request(session, "POST", ROOT, CREATE.replace("New_01", "new_01")), 409, "UNIQUE_CONFLICT");
        check(request(session, "POST", ROOT, valid.replace("New_01", "New_02")), 409, "UNIQUE_CONFLICT");
        String taken = "{\"email\":\" NEW@example.test \"}";
        check(request(session, "POST", path + "/email-change-code", taken), 409, "UNIQUE_CONFLICT");
        check(request(session, "PATCH", path, taken), 409, "UNIQUE_CONFLICT");
        assertThat(codes).isEmpty();
    }

    /**
     * 部分更新不接受未声明字段、内部标记和非法空值。
     */
    @Test
    void checksPatchForm() throws Exception {
        Session session = login(ADMIN);
        for (String field : List.of("username", "password", "userId", "passwordHash", "roleId", "roles",
                "createTime", "emailSubmitted", "avatarSubmitted", "introSubmitted", "unknown")) {
            check(request(session, "PATCH", path, "{\"status\":1,\"" + field + "\":true}"), 400);
        }
        for (String body : List.of("{}", "{\"status\":\"1\"}", "{\"status\":2}", "{\"status\":null}",
                "{\"nickname\":null}", "{\"nickname\":\" \"}", "{\"avatar\":1}", "{\"intro\":false}",
                "{\"email\":\"invalid\"}", "{\"email\":null}", "{\"email\":\" \"}", "{\"emailCode\":\"123456\"}",
                "{\"nickname\":\"" + "a".repeat(65) + "\"}", "{\"intro\":\"" + "中".repeat(501) + "\"}")) {
            check(request(session, "PATCH", path, body), 400);
        }
        for (String id : List.of("0", "01", "9223372036854775808")) {
            check(request(session, "PATCH", ROOT + "/" + id, CLEAR), 400);
        }
        check(request(session, "PATCH", ROOT + "/999999", CLEAR), 404);
        check(request(session, "POST", ROOT + "/999999/email-change-code", EMAIL), 404);
        check(request(session, "POST", path + "/email-change-code", "{\"email\":\"old@example.test\"}"), 400);
        check(request(session, "POST", path + "/email-change-code", EMAIL.replace("}", ",\"purpose\":\"LOGIN\"}")), 400);
        assertThat(codes).isEmpty();
    }

    /**
     * 角色 ID 必须是不同的正整数字符串，最多一次分配 100 个启用角色。
     */
    @Test
    void checksRoleSets() throws Exception {
        Session session = login(ADMIN);
        for (String ids : List.of("null", "1", "[1]", "[null]", "[\"0\"]", "[\"01\"]", "[\"1\",\"1\"]",
                "[\"9223372036854775808\"]", "[\"2\",\"3\"]")) {
            check(request(session, "PATCH", path, "{\"status\":0,\"roleIds\":" + ids + "}"), 400);
        }
        check(request(session, "POST", ROOT, CREATE.replace("}", ",\"roleIds\":[\"99999\"]}")), 404);
        check(request(session, "PATCH", path, "{\"roleIds\":[\"2\",\"99999\"]}"), 404);
        List<String> ids = LongStream.range(100, 201).mapToObj(Long::toString).toList();
        for (String id : ids) {
            jdbc.update("INSERT INTO sys_role(role_id,role_code,role_name) VALUES(?,?,?)", id, "test" + id, id);
        }
        check(request(session, "PATCH", path, mapper.writeValueAsString(Map.of("roleIds", ids))), 400);
        assertThat(get(session, ROOT + "?id=" + readerId).at("/records/0/status").asInt()).isOne();
        String body = mapper.writeValueAsString(Map.of("roleIds", ids.subList(0, 100)));
        assertThat(write(session, "PATCH", path, body).path("roles").size()).isEqualTo(100);
        assertThat(write(session, "PATCH", path, CLEAR).path("roleIds").isEmpty()).isTrue();
    }

    /**
     * 注册、登录、本人、其他操作者、目标或地址的码均不能用于本次换绑。
     */
    @Test
    void isolatesAndConsumesCodes() throws Exception {
        Session web = login(ADMIN);
        Session mobile = login(PHONE);
        Session other = login(PHONE, adminId);

        // 1. 给同一邮箱准备其他用途的验证码，确认它们都不能用于后台换绑。
        String suffix = ":" + DigestUtil.sha256Hex("next@example.test");
        String prefix = "drifting-leaves:email-code:";
        for (String purpose : List.of("REGISTER", "BLOG_LOGIN", "ADMIN_LOGIN", "SELF_CHANGE:" + userId + ":" + readerId)) {
            redis.opsForValue().set(prefix + purpose + suffix, "001234");
        }
        for (String body : List.of(EMAIL, changeBody("001234"), changeBody("x"), changeBody(""),
                changeBody("001234").replace("\"001234\"", "null"), changeBody("001234").replace("\"001234\"", "123456"))) {
            check(request(web, "PATCH", path, body), 400, "EMAIL_CODE_INVALID");
        }

        // 2. 在网页上申请换绑码。换操作人、目标账号或邮箱，原码都不能用。
        write(web, "POST", path + "/email-change-code", EMAIL);
        String code = codes.getFirst();
        String key = prefix + "ADMIN_CHANGE:" + userId + ":" + readerId + suffix;
        assertThat(redis.getExpire(key)).isBetween(290L, 300L);
        check(request(other, "PATCH", path, changeBody(code)), 400, "EMAIL_CODE_INVALID");
        check(request(web, "PATCH", ROOT + "/" + userId, changeBody(code)), 400, "EMAIL_CODE_INVALID");
        check(request(web, "PATCH", path, changeBody(code).replace("next@", "wrong@")), 400, "EMAIL_CODE_INVALID");

        // 3. 同一操作人可以在手机上完成换绑，这次只用掉换绑码，登录码仍然保留。
        write(mobile, "PATCH", path, changeBody(code));
        assertThat(redis.hasKey(key)).isFalse();
        assertThat(redis.hasKey(prefix + "ADMIN_LOGIN" + suffix)).isTrue();

        // 4. 把邮箱改回旧地址再试，确保失败是因为验证码已用过。最后再模拟过期。
        jdbc.update("UPDATE sys_user SET email='old@example.test' WHERE user_id=?", readerId);
        check(request(web, "PATCH", path, changeBody(code)), 400, "EMAIL_CODE_INVALID");
        write(web, "POST", path + "/email-change-code", EMAIL);
        redis.delete(key);
        check(request(web, "PATCH", path, changeBody(codes.getLast())), 400, "EMAIL_CODE_INVALID");
    }

    /**
     * 发送失败不替换可用的旧码，换绑和登录共用邮箱发送额度。
     */
    @Test
    void preservesPreviousCodeOnMailFailure() throws Exception {
        Session session = login(ADMIN);
        write(session, "POST", path + "/email-change-code", EMAIL);
        doThrow(new MailSendException("private")).when(sender).send(any(SimpleMailMessage.class));
        for (int i = 0; i < 2; i++) {
            JsonNode error = check(request(session, "POST", path + "/email-change-code", EMAIL), 503, "SERVICE_UNAVAILABLE");
            assertThat(error.toString()).doesNotContain("private", "example.test");
        }
        check(request(session, "POST", path + "/email-change-code", EMAIL), 429);
        write(session, "PATCH", path, changeBody(codes.getFirst()));
    }

    /**
     * 换绑只终止本账号旧地址的待验证或有效订阅，旧票据不能重新激活。
     *
     * @param status 原订阅状态
     */
    @ParameterizedTest
    @ValueSource(ints = {0, 1, 2})
    void invalidatesOldSubscription(int status) throws Exception {
        Session session = login(PHONE);
        subscription(status);
        String same = "{\"email\":\" OLD@Example.Test \"}";
        write(session, "PATCH", path, same);
        assertThat(subscriptionStatus()).isEqualTo(status);
        write(session, "POST", path + "/email-change-code", EMAIL);
        write(session, "PATCH", path, changeBody(codes.getFirst()));
        assertThat(subscriptionStatus()).isEqualTo(2);
        assertThat(jdbc.queryForObject("SELECT unsubscribe_time IS NOT NULL FROM blog_rss_subscription WHERE user_id=?",
                Boolean.class, readerId)).isTrue();
        assertThat(jdbc.queryForObject("SELECT verified_at IS NULL FROM blog_rss_subscription WHERE user_id=?",
                Boolean.class, readerId)).isEqualTo(status != 2);
        assertThat(jdbc.update("""
                UPDATE blog_rss_subscription SET status=1 WHERE user_id=? AND status=0 AND email='old@example.test'
                """, readerId)).isZero();
        assertThat(jdbc.queryForObject("SELECT status FROM blog_rss_subscription WHERE user_id=?", Integer.class, userId)).isOne();
    }

    /**
     * 退订失败时，检查换绑、角色修改和登录状态是否一起恢复。
     */
    @Test
    void rollsBackEmailAndRoles() throws Exception {
        Session operator = login(ADMIN);
        Session web = login(ADMIN, readerId);
        Session phone = login(PHONE, readerId);

        // 1. 让读者保留一条有效订阅，同时提交昵称、角色和邮箱变更。
        subscription(1);
        write(operator, "POST", path + "/email-change-code", EMAIL);
        String body = changeBody(codes.getFirst()).replace("}", ",\"nickname\":\"修改\",\"roleIds\":[]}");

        // 2. 临时加一条数据库约束，让退订这一步失败，检查前面的修改是否一起撤销。
        jdbc.execute("ALTER TABLE blog_rss_subscription ADD CONSTRAINT keep_active CHECK(status<>2)");
        try {
            check(request(operator, "PATCH", path, body), 400);
        } finally {
            jdbc.execute("ALTER TABLE blog_rss_subscription DROP CONSTRAINT keep_active");
        }

        // 3. 账号资料、角色和订阅都应恢复。
        JsonNode row = get(operator, ROOT + "?id=" + readerId).at("/records/0");
        assertThat(row.path("email").asString()).isEqualTo("old@example.test");
        assertThat(row.path("nickname").asString()).isEqualTo("测试账号");
        assertThat(row.path("roleIds").toString()).isEqualTo("[\"2\"]");
        assertThat(subscriptionStatus()).isOne();

        // 4. 已用的验证码不会随数据库一起恢复，但两个终端都应该保持登录。
        check(request(operator, "PATCH", path, body), 400, "EMAIL_CODE_INVALID");
        get(web, "/me");
        get(phone, "/me");
    }

    /**
     * 建立本账号原订阅和不受本次操作影响的另一账号订阅。
     *
     * @param status 原订阅状态
     */
    private void subscription(int status) {
        jdbc.update("""
                INSERT INTO blog_rss_subscription(user_id,email,status,verified_at,unsubscribe_time) VALUES
                (?,'old@example.test',?,CASE WHEN ?=0 THEN NULL ELSE CURRENT_TIMESTAMP END,
                    CASE WHEN ?=2 THEN CURRENT_TIMESTAMP ELSE NULL END),
                (?,'other@example.test',1,CURRENT_TIMESTAMP,NULL)
                """, readerId, status, status, status, userId);
    }

    /**
     * @return 目标账号订阅状态
     */
    private int subscriptionStatus() {
        return jdbc.queryForObject("SELECT status FROM blog_rss_subscription WHERE user_id=?", Integer.class, readerId);
    }

    /**
     * 公开头像按上传人及分区校验，外链和清空释放旧引用。
     */
    @Test
    void maintainsAvatarReferences() throws Exception {
        Session session = login(ADMIN);
        jdbc.update("""
                INSERT INTO blog_file(file_id,uploader_id,object_key,mime_type) VALUES
                (1,?,'public/images/a.png','image/png'),(2,?,'private/b.png','image/png'),
                (3,?,'public/images/c.png','image/png'),(4,?,'public/images/d.txt','text/plain')
                """, userId, userId, readerId, userId);
        String picture = "{\"avatar\":\"https://blog.test/api/blog/display-images/1\"}";
        write(session, "PATCH", path, picture);
        for (String url : List.of("javascript:alert(1)", "/a.png", "https://a:b@img.test/a", "https://a.test/api/admin/files/1/content",
                "https://img.test/" + "a".repeat(2048))) {
            check(request(session, "PATCH", path, mapper.writeValueAsString(Map.of("avatar", url))), 400);
        }
        for (int id : List.of(2, 3, 4, 99)) {
            check(request(session, "PATCH", path, picture.replace("/1", "/" + id)), 404);
        }
        assertThat(jdbc.queryForObject("""
                SELECT file_id FROM blog_file_reference WHERE source_type='USER_AVATAR' AND source_key=?
                """, Long.class, String.valueOf(readerId))).isEqualTo(1);
        write(session, "PATCH", path, "{\"avatar\":null}");
        assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM blog_file_reference", Integer.class)).isZero();
        check(request(session, "POST", ROOT, CREATE.replace("}", ",\"avatar\":\"data:bad\"}")), 400);
        assertThat(get(session, ROOT).path("total").asString()).isEqualTo("3");
    }

    /**
     * 角色顺序、资料和失败写入保留会话，有效角色或状态改变后只注销目标账号的多端会话。
     */
    @Test
    void revokesOnlyAffectedSessions() throws Exception {
        Session operator = login(ADMIN);
        jdbc.update("INSERT INTO sys_user_role VALUES(?,42)", readerId);
        for (String body : List.of(CLEAR, "{\"status\":0}")) {
            if (body.equals("{\"status\":0}")) {
                write(operator, "PATCH", path, "{\"roleIds\":[\"2\",\"42\"]}");
            }
            List<Session> clients = List.of(login(ADMIN, readerId), login(PHONE, readerId), login(BLOG, readerId));
            write(operator, "PATCH", path, "{\"roleIds\":[\"42\",\"2\"],\"status\":1,\"intro\":\"简介\"}");
            for (Session client : clients) {
                get(client, "/me");
            }
            write(operator, "PATCH", path, body);
            for (Session client : clients) {
                check(request(client, "GET", "/me", null), 401);
            }
            get(operator, "/me");
        }
    }

    /**
     * 操作者撤销本人角色后，会话已失效，异步审计仍能还原操作者与目标。
     */
    @Test
    void auditsSelfRevocation() throws Exception {
        Session operator = login(PHONE);
        write(operator, "PATCH", ROOT + "/" + userId, CLEAR);
        check(request(operator, "GET", "/me", null), 401);
        await().untilAsserted(() -> assertThat(jdbc.queryForObject("""
                SELECT operation_data FROM sys_operation_log WHERE user_id=? AND target_id=? AND result=1
                    AND operation_type='grant' AND permission_code='sys:user:assignRole'
                """, String.class, userId, userId)).contains("\"roleIds\":[]").doesNotContain("status", "token"));
    }

    /**
     * 同一账号两个 ALL 角色可以合并，撤掉其中一个或停用该账号均须整次回滚。
     */
    @Test
    void protectsCombinedLastAdmin() throws Exception {
        Session operator = login(ADMIN);
        Session admin = login(PHONE, adminId);

        // 1. 把分配用户角色的权限从角色 41 移到角色 2，让同一账号靠两个角色补齐权限。
        jdbc.execute("""
                UPDATE sys_role SET data_scope='ALL' WHERE role_id=2;
                INSERT INTO sys_role_permission VALUES(2,83);
                DELETE FROM sys_role_permission WHERE role_id=41 AND permission_id=83;
                """);
        jdbc.update("INSERT INTO sys_user_role VALUES(?,2)", adminId);
        String target = ROOT + "/" + adminId;
        write(operator, "PATCH", target, "{\"nickname\":\"完整授权\"}");

        // 2. 清空角色、停用账号或移除关键角色都会让系统失去最后一个管理员。
        for (String body : List.of(CLEAR, "{\"status\":0}", "{\"nickname\":\"不应写入\",\"roleIds\":[\"41\"]}")) {
            check(request(operator, "PATCH", target, body), 409, "LAST_ADMIN");
        }

        // 3. 失败后再查账号，确认昵称、角色、状态和登录都保留。
        JsonNode row = get(operator, ROOT + "?id=" + adminId).at("/records/0");
        assertThat(row.path("nickname").asString()).isEqualTo("完整授权");
        assertThat(row.path("roleIds").toString()).isEqualTo("[\"2\",\"41\"]");
        assertThat(row.path("status").asInt()).isOne();
        get(admin, "/me");
    }

    /**
     * B03 停用替代角色提交后，等待同一组恢复权限锁的 B04 不能再移除剩余管理员。
     */
    @Test
    void serializesRoleAndUserChanges() throws Exception {
        Session session = login(ADMIN);

        // 1. 给角色 2 配齐管理权限，让读者暂时也能管理系统。
        jdbc.execute("""
                UPDATE sys_role SET data_scope='ALL' WHERE role_id=2;
                DELETE FROM sys_role_permission WHERE role_id=2;
                INSERT INTO sys_role_permission SELECT 2,permission_id FROM sys_permission;
                """);

        // 2. 先停用角色 2，等另一笔请求开始清空原管理员的角色后再提交。
        try (ExecutorService executor = Executors.newSingleThreadExecutor()) {
            Future<JsonNode> pending = transaction.execute(status -> {
                roles.changeStatus(List.of(2L), 0);
                Future<JsonNode> future = executor.submit(() ->
                        check(request(session, "PATCH", ROOT + "/" + adminId, CLEAR),
                                409, "LAST_ADMIN"));
                assertThatThrownBy(() -> future.get(200, TimeUnit.MILLISECONDS)).isInstanceOf(TimeoutException.class);
                return future;
            });
            pending.get(5, TimeUnit.SECONDS);
        }

        // 3. 后一个请求必须看到角色 2 已停用，因此不能再撤掉角色 41。
        assertThat(get(session, ROOT + "?id=" + adminId).at("/records/0/roleIds").toString()).isEqualTo("[\"41\"]");
    }

    /**
     * 两个并发请求分别停用和撤权时，只有一个请求可成功。
     */
    @Test
    void keepsOneAdminOnConcurrentChanges() throws Exception {
        Session session = login(ADMIN);

        // 1. 两个账号都能管理系统，分别发起停用和撤权请求。
        jdbc.update("INSERT INTO sys_user_role VALUES(?,41)", readerId);
        try (ExecutorService executor = Executors.newFixedThreadPool(2)) {
            Future<HttpResponse<String>> disable = executor.submit(() ->
                    http.send(request(session, "PATCH", path, "{\"status\":0}").build(),
                            HttpResponse.BodyHandlers.ofString()));
            Future<HttpResponse<String>> revoke = executor.submit(() ->
                    http.send(request(session, "PATCH", ROOT + "/" + adminId, CLEAR).build(),
                            HttpResponse.BodyHandlers.ofString()));

            // 2. 谁先完成都可以，但只能成功一笔，另一笔必须返回 LAST_ADMIN。
            List<HttpResponse<String>> responses = List.of(
                    disable.get(5, TimeUnit.SECONDS), revoke.get(5, TimeUnit.SECONDS));
            assertThat(responses).extracting(HttpResponse::statusCode).containsExactlyInAnyOrder(200, 409);
            assertThat(responses.stream().filter(r -> r.statusCode() == 409).findFirst().orElseThrow().body())
                    .contains("LAST_ADMIN");
        }

        // 3. 再查数据库，确认确实只剩一个启用的管理员。
        assertThat(jdbc.queryForObject("""
                SELECT COUNT(*) FROM sys_user u JOIN sys_user_role ur ON ur.user_id=u.user_id
                WHERE u.status=1 AND ur.role_id=41
                """, Integer.class)).isOne();
    }

    /**
     * 相邻的大主键必须精确筛选，账号及角色 ID 均按十进制字符串往返。
     */
    @Test
    void matchesLargeIdsExactly() throws Exception {
        Session session = login(ADMIN);
        long first = 9007199254740992L;
        for (long id : List.of(first, first + 1)) {
            jdbc.update("INSERT INTO sys_user(user_id,username,nickname,status) VALUES(?,?,?,1)", id, "u" + id, "大主键");
            jdbc.update("INSERT INTO sys_role(role_id,role_code,role_name) VALUES(?,?,?)", id, "r" + id, "大主键");
            jdbc.update("INSERT INTO sys_user_role VALUES(?,?)", id, id);
        }
        JsonNode found = get(session, ROOT + "?id=" + first + "&roleId=" + first);
        assertThat(found.path("total").stringValue()).isEqualTo("1");
        assertThat(found.at("/records/0/roleIds/0").stringValue()).isEqualTo(String.valueOf(first));
        assertThat(get(session, ROOT + "?id=" + first + "&roleId=" + (first + 1)).path("records").isEmpty()).isTrue();
        JsonNode next = write(session, "PATCH", ROOT + "/" + (first + 1), CLEAR);
        assertThat(next.path("userId").stringValue()).isEqualTo(String.valueOf(first + 1));
    }

    /**
     * 验证失败不删补发的新码，但须受邮箱校验额度限制。
     */
    @Test
    void limitsVerificationAndKeepsNewCode() throws Exception {
        Session operator = login(PHONE);
        String key = "drifting-leaves:email-code:ADMIN_CHANGE:" + userId + ":" + readerId + ":"
                + DigestUtil.sha256Hex("next@example.test");
        redis.opsForValue().set(key, "000001");
        write(operator, "POST", path + "/email-change-code", EMAIL);
        String code = codes.getFirst();
        String wrong = "000001".equals(code) ? "000002" : "000001";
        for (int i = 0; i < 10; i++) {
            check(request(operator, "PATCH", path, changeBody(wrong)), 400, "EMAIL_CODE_INVALID");
        }
        check(request(operator, "PATCH", path, changeBody(code)), 429);
        assertThat(redis.opsForValue().get(key)).isEqualTo(code);
    }

    /**
     * 创建后可直接使用原始密码和大小写不同的登录名登录，无角色账号没有后台入口。
     */
    @Test
    void signsInWithCreatedPassword() throws Exception {
        Session operator = login(ADMIN);
        String id = write(operator, "POST", ROOT, CREATE).path("userId").stringValue();
        for (String client : List.of(BLOG, ADMIN)) {
            String captcha = check(builder("/auth/captcha?type=image").header("Origin", client), 200, "OK")
                    .at("/data/captchaId").asString();
            String answer = redis.opsForValue().get("drifting-leaves:captcha:" + captcha);
            HttpRequest.Builder login = builder("/auth/login").header("Origin", client)
                    .header("X-Captcha-Id", captcha).header("X-Captcha-Code", answer.substring(answer.lastIndexOf(':') + 1))
                    .header("Content-Type", "application/json").POST(HttpRequest.BodyPublishers.ofString("""
                            {"username":"new_01","password":" 123456 "}
                            """));
            if (client.equals(BLOG)) {
                assertThat(check(login, 200, "OK").at("/data/account/user/userId").stringValue()).isEqualTo(id);
            } else {
                check(login, 403);
            }
        }
    }

    /**
     * 按契约发送字符串主键，保留选中顺序。
     *
     * @param status 目标账号状态
     * @param ids 选中的账号 ID
     * @return 批量启停请求体
     */
    private String statusBody(int status, long... ids) {
        return mapper.writeValueAsString(Map.of("ids", LongStream.of(ids).mapToObj(Long::toString).toList(),
                "status", status));
    }

    /**
     * 两端均可直接批量启停和删除，重提原值不写库，缺失目标整批失败。
     *
     * @param client 登录终端
     */
    @ParameterizedTest
    @ValueSource(strings = {ADMIN, PHONE})
    void managesBatch(String client) throws Exception {
        Session operator = login(client);
        Session reader = login(BLOG, readerId);
        jdbc.update("UPDATE sys_user SET update_time='2020-01-01', status=0 WHERE user_id=?", readerId);
        jdbc.update("UPDATE sys_role SET data_scope='ALL' WHERE role_id=1");
        check(request(operator, "PUT", STATUS, statusBody(0, adminId, 900000)), 404, "NOT_FOUND");
        check(request(operator, "DELETE", DELETE + readerId + ",900000", null), 404, "NOT_FOUND");
        assertThat(jdbc.queryForObject("SELECT status FROM sys_user WHERE user_id=?", Integer.class, adminId)).isOne();
        assertThat(write(operator, "PUT", STATUS, statusBody(0, adminId, readerId)).isNull()).isTrue();
        assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM sys_user WHERE status=0", Integer.class)).isEqualTo(2);
        assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM sys_user WHERE update_time='2020-01-01'", Integer.class)).isOne();
        assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM sys_user_role", Integer.class)).isEqualTo(3);
        assertThat(write(operator, "PUT", STATUS, statusBody(1, readerId, adminId)).isNull()).isTrue();
        check(request(reader, "GET", "/me", null), 401);
        Session active = login(PHONE, adminId);
        write(operator, "PUT", STATUS, statusBody(1, readerId, adminId));
        get(active, "/me");
        String targets = DELETE + adminId + "," + readerId;
        assertThat(write(operator, "DELETE", targets, null).isNull()).isTrue();
        check(request(operator, "DELETE", targets, null), 404);
        check(request(active, "GET", "/me", null), 401);
        get(operator, "/me");
        assertThat(jdbc.queryForList("SELECT user_id FROM sys_user", Long.class)).containsExactly(userId);
        await().untilAsserted(() -> assertThat(jdbc.queryForObject("""
                SELECT operation_data FROM sys_operation_log WHERE user_id=? AND operation_type='batch-delete'
                AND operation_target='sys:user' AND permission_code='sys:user:delete' AND result=1 AND target_id IS NULL
                """, String.class, userId)).isEqualTo("{\"ids\":[\"" + adminId + "\",\"" + readerId + "\"],\"count\":2}"));
    }

    /**
     * 两种入口均限制 1～100 个不重复正整数主键，状态仅接受 JSON 整数。
     */
    @Test
    void checksBatchForm() throws Exception {
        Session operator = login(ADMIN);
        check(request(operator, "DELETE", ROOT, null), 400);
        for (String bad : List.of("", "0", "-1", "01", "1.2", "9223372036854775808", "x", "1,", "1,,2", "1,1")) {
            check(request(operator, "DELETE", DELETE + bad, null), 400);
            String body = mapper.writeValueAsString(Map.of("ids", bad.split(",", -1), "status", 0));
            check(request(operator, "PUT", STATUS, body), 400);
        }
        for (String ids : List.of("null", "[]", "[1]", "[null]", "\"1\"", "[\"1\",true]")) {
            check(request(operator, "PUT", STATUS, "{\"ids\":" + ids + ",\"status\":0}"), 400);
        }
        for (String status : List.of("null", "2", "-1", "\"1\"", "1.0", "true", "1,\"roleIds\":[]")) {
            check(request(operator, "PUT", STATUS, "{\"ids\":[\"1\"],\"status\":" + status + "}"), 400);
        }
        check(request(operator, "PUT", STATUS, "{\"ids\":[\"1\"]}"), 400);
        long[] ids = LongStream.range(9007199254740992L, 9007199254741092L).toArray();
        String query = DELETE + LongStream.of(ids).mapToObj(Long::toString).collect(Collectors.joining(","));
        check(request(operator, "DELETE", query + ",1", null), 400);
        check(request(operator, "PUT", STATUS, statusBody(1, LongStream.concat(LongStream.of(ids),
                LongStream.of(1)).toArray())), 400);
        for (long id : ids) {
            jdbc.update("INSERT INTO sys_user(user_id,username,status) VALUES(?,?,1)", id, "large" + id);
        }
        write(operator, "PUT", STATUS, statusBody(0, ids));
        assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM sys_user WHERE status=0", Integer.class)).isEqualTo(100);
        write(operator, "DELETE", query, null);
        assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM sys_user", Integer.class)).isEqualTo(3);
    }

    /**
     * 任一目标有内容归属就拒绝整批删除，停用仍可执行且保留全部关联。
     *
     * @param insert 仅属于第二个目标的归属记录
     */
    @ParameterizedTest
    @ValueSource(strings = {
            "INSERT INTO blog_article VALUES(1,?,0,NULL)",
            "INSERT INTO blog_article VALUES(1,?,1,CURRENT_TIMESTAMP)",
            "INSERT INTO blog_file(file_id,uploader_id) VALUES(1,?)",
            "INSERT INTO blog_comment VALUES(?,NULL,0)",
            "INSERT INTO blog_comment VALUES(?,10,2)",
            "INSERT INTO blog_message VALUES(?,NULL,2,1)",
            "INSERT INTO blog_message VALUES(?,10,0,1)"
    })
    void refusesOwnedContent(String insert) throws Exception {
        Session operator = login(ADMIN);
        Session reader = login(BLOG, readerId);
        jdbc.update(insert, readerId);
        jdbc.update("INSERT INTO sys_user_oauth VALUES(?,'test')", userId);
        String targets = DELETE + userId + "," + readerId;
        check(request(operator, "DELETE", targets, null), 409, "CONFLICT");
        get(reader, "/me");
        get(operator, "/me");
        write(operator, "PUT", STATUS, statusBody(0, readerId));
        check(request(reader, "GET", "/me", null), 401);
        check(request(operator, "DELETE", targets, null), 409, "CONFLICT");
        assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM sys_user_role", Integer.class)).isEqualTo(3);
        assertThat(jdbc.queryForObject("SELECT user_id FROM sys_user_oauth", Long.class)).isEqualTo(userId);
        assertThat(jdbc.queryForObject("SELECT email FROM sys_user WHERE user_id=?", String.class, readerId))
                .isEqualTo("old@example.test");
        await().untilAsserted(() -> assertThat(jdbc.queryForObject("""
                SELECT COUNT(*) FROM sys_operation_log WHERE user_id=? AND operation_type='batch-delete'
                    AND error_message='HTTP_409' AND result=0
                """, Integer.class, userId)).isEqualTo(2));
    }

    /**
     * 删除账号只清专属数据，保留其他账号、共享文件、清理任务、访客和操作目标快照。
     */
    @Test
    void clearsOnlyUserRelations() throws Exception {
        // 1. 给两个账号准备相似的数据，让它们使用同一张头像，方便检查是否误删。
        Session operator = login(PHONE);
        jdbc.update("INSERT INTO blog_article VALUES(7,?,1,NULL)", userId);
        jdbc.update("INSERT INTO blog_file(file_id,uploader_id) VALUES(8,?)", userId);
        jdbc.update("INSERT INTO blog_file_deletion VALUES(9,?,'pending')", readerId);
        for (long id : List.of(userId, readerId)) {
            jdbc.update("INSERT INTO sys_user_oauth VALUES(?,'one'),(?,'two')", id, id);
            jdbc.update("INSERT INTO blog_article_like VALUES(7,?)", id);
            jdbc.update("INSERT INTO blog_rss_subscription(user_id,status) VALUES(?,2)", id);
            jdbc.update("INSERT INTO blog_friend_link_quota VALUES(?,2)", id);
            jdbc.update("INSERT INTO blog_friend_link VALUES(?,?,1)", id, id);
            jdbc.update("INSERT INTO blog_file_reference VALUES('USER_AVATAR',?,8)", Long.toString(id));
            jdbc.update("INSERT INTO blog_page_view VALUES(?,77,?,'/test')", id, id);
            jdbc.update("""
                    INSERT INTO sys_operation_log(user_id,operation_type,target_id,operation_data,result)
                    VALUES(?,'history',?,'snapshot',1)
                    """, id, readerId);
        }

        // 2. 再用同一个 ID 建一条文章图片引用，检查清理头像时是否区分来源。
        jdbc.update("INSERT INTO blog_file_reference VALUES('ARTICLE',?,8)", Long.toString(readerId));
        jdbc.update("INSERT INTO blog_page_view VALUES(1,88,NULL,'/other')");

        // 3. 只删除读者，另一个账号的绑定、点赞、订阅和申请次数都要保留。
        assertThat(write(operator, "DELETE", DELETE + readerId, null).isNull()).isTrue();
        for (String table : List.of("sys_user", "sys_user_role", "sys_user_oauth", "blog_article_like",
                "blog_rss_subscription", "blog_friend_link_quota")) {
            assertThat(jdbc.queryForList("SELECT DISTINCT user_id FROM " + table, Long.class))
                    .as(table).contains(userId).doesNotContain(readerId);
        }

        // 4. 友链、文件和清理任务都保留，只解除读者与友链、头像的关联。
        assertThat(jdbc.queryForList("SELECT applicant_id FROM blog_friend_link WHERE status=1 ORDER BY link_id",
                Long.class)).containsExactly(userId, null);
        assertThat(jdbc.queryForObject("SELECT uploader_id FROM blog_file WHERE file_id=8", Long.class)).isEqualTo(userId);
        assertThat(jdbc.queryForObject("SELECT uploader_id FROM blog_file_deletion WHERE object_key='pending'",
                Long.class)).isEqualTo(readerId);
        assertThat(jdbc.queryForList("SELECT CONCAT(source_type,source_key) FROM blog_file_reference WHERE file_id=8",
                String.class)).containsExactlyInAnyOrder("USER_AVATAR" + userId, "ARTICLE" + readerId);

        // 5. 历史记录仍在，已删除账号的用户 ID 应为空，原有匿名记录不变。
        assertThat(jdbc.queryForList("SELECT user_id FROM blog_page_view WHERE visitor_id=77 AND page_path='/test' ORDER BY view_id",
                Long.class)).containsExactly(userId, null);
        assertThat(jdbc.queryForObject("SELECT visitor_id FROM blog_page_view WHERE user_id IS NULL AND view_id=1",
                Long.class)).isEqualTo(88L);
        assertThat(jdbc.queryForList("""
                SELECT user_id FROM sys_operation_log WHERE target_id=? AND operation_type='history'
                    AND operation_data='snapshot' AND result=1 ORDER BY log_id
                """, Long.class, readerId)).containsExactly(userId, null);

        // 6. 本次删除是由另一个账号操作的，新的日志仍要记下操作人。
        await().untilAsserted(() -> assertThat(jdbc.queryForObject("""
                SELECT user_id FROM sys_operation_log WHERE operation_type='delete' AND target_id=? AND result=1
                """, Long.class, readerId)).isEqualTo(userId));
    }

    /**
     * 操作者在批次中时仍按最后管理员规则执行，成功后全部终端退出。
     *
     * @param delete 是否删除账号
     */
    @ParameterizedTest
    @ValueSource(booleans = {false, true})
    void auditsSelfOperation(boolean delete) throws Exception {
        List<Session> clients = List.of(login(ADMIN), login(PHONE), login(BLOG), login(BLOG, readerId));
        if (delete) {
            write(clients.getFirst(), "DELETE", DELETE + readerId + "," + userId, null);
        } else {
            write(clients.get(1), "PUT", STATUS, statusBody(0, readerId, userId));
        }
        for (Session client : clients) {
            check(request(client, "GET", "/me", null), 401);
        }
        String type = delete ? "batch-delete" : "batch-status";
        await().untilAsserted(() -> {
            Map<String, Object> row = jdbc.queryForMap("""
                    SELECT user_id,operation_data FROM sys_operation_log WHERE operation_type=? AND result=1
                        AND permission_code=? AND operation_data LIKE ?
                    """, type, delete ? "sys:user:delete" : "sys:user:update", "%\"" + userId + "\"%");
            assertThat(row.get("user_id")).isEqualTo(delete ? null : userId);
            String snapshot = row.get("operation_data").toString();
            assertThat(snapshot).contains("\"ids\":[\"" + readerId + "\",\"" + userId + "\"]", "\"count\":2",
                    delete ? "\"operatorId\":\"" + userId + "\"" : "\"status\":0")
                    .doesNotContain("password", "token", "email", "nickname", "cookie", clients.getFirst().token());
        });
    }

    /**
     * 同账号可组合多个角色，剩余两个账号分别具备部分能力时，整批启停或删除都须回滚。
     */
    @Test
    void protectsRecoveryAcrossBatch() throws Exception {
        Session operator = login(ADMIN);
        Session admin = login(PHONE, adminId);
        jdbc.execute("""
                UPDATE sys_role SET data_scope='ALL' WHERE role_id IN (1,2);
                DELETE FROM sys_role_permission WHERE role_id IN (1,41) AND permission_id=83;
                INSERT INTO sys_role_permission VALUES(2,83);
                """);
        jdbc.update("INSERT INTO sys_user_role VALUES(?,2)", adminId);
        jdbc.update("INSERT INTO sys_user(user_id,username,status) VALUES(999,'second',1)");
        jdbc.update("INSERT INTO sys_user_role VALUES(999,41),(999,2)");
        write(operator, "PUT", STATUS, statusBody(0, 999));
        write(operator, "PUT", STATUS, statusBody(1, 999));
        check(request(operator, "PUT", STATUS, statusBody(0, 999, adminId)), 409, "LAST_ADMIN");
        check(request(operator, "DELETE", DELETE + adminId + ",999", null), 409, "LAST_ADMIN");
        assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM sys_user WHERE status=1", Integer.class)).isEqualTo(4);
        assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM sys_user_role", Integer.class)).isEqualTo(6);
        get(admin, "/me");
        await().untilAsserted(() -> assertThat(jdbc.queryForObject("""
                SELECT COUNT(*) FROM sys_operation_log WHERE user_id=? AND result=0 AND error_message='LAST_ADMIN'
                """, Integer.class, userId)).isEqualTo(2));
    }

    /**
     * 同一组恢复权限锁串行化停用和删除，后执行的一方必须看到另一方提交后的授权。
     */
    @Test
    void serializesDisableAndDelete() throws Exception {
        Session operator = login(ADMIN);

        // 1. 先准备两个管理员，停用其中一个，暂时不提交。
        jdbc.update("INSERT INTO sys_user_role VALUES(?,41)", readerId);
        try (ExecutorService executor = Executors.newSingleThreadExecutor()) {
            Future<JsonNode> pending = transaction.execute(status -> {
                users.changeStatus(List.of(readerId), 0);
                Future<JsonNode> future = executor.submit(() ->
                        check(request(operator, "DELETE", DELETE + adminId, null),
                                409, "LAST_ADMIN"));

                // 2. 确认删除另一个管理员的请求已经在等锁，再让停用操作提交。
                awaitBlockedWriter();
                return future;
            });
            pending.get(5, TimeUnit.SECONDS);
        }

        // 3. 停用成功后，删除请求应被拒绝，剩下的管理员还在。
        assertThat(jdbc.queryForObject("SELECT status FROM sys_user WHERE user_id=?", Integer.class, adminId)).isOne();
    }

    /**
     * 外层事务回滚时，已执行的关联清理和已登记的会话撤销均不能生效。
     */
    @Test
    void rollsBackAccountCleanup() throws Exception {
        Session reader = login(PHONE, readerId);
        jdbc.update("INSERT INTO blog_page_view VALUES(1,33,?,'/test')", readerId);
        jdbc.update("INSERT INTO blog_friend_link VALUES(1,?,0)", readerId);
        jdbc.update("INSERT INTO blog_file_reference VALUES('USER_AVATAR',?,42)", Long.toString(readerId));

        // 1. 在同一个事务里停用并删除账号，确认此时引用已清理，再主动回滚。
        transaction.executeWithoutResult(status -> {
            users.changeStatus(List.of(readerId), 0);
            users.delete(List.of(readerId));
            assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM sys_user WHERE user_id=?", Integer.class, readerId)).isZero();
            assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM blog_file_reference", Integer.class)).isZero();
            assertThat(jdbc.queryForObject("SELECT user_id FROM blog_page_view", Long.class)).isNull();
            status.setRollbackOnly();
        });

        // 2. 回滚后原会话仍能使用，浏览记录、友链和头像也应重新关联到账号。
        get(reader, "/me");
        assertThat(jdbc.queryForObject("SELECT user_id FROM blog_page_view", Long.class)).isEqualTo(readerId);
        assertThat(jdbc.queryForObject("SELECT applicant_id FROM blog_friend_link", Long.class)).isEqualTo(readerId);
        assertThat(jdbc.queryForObject("SELECT source_key FROM blog_file_reference", String.class))
                .isEqualTo(Long.toString(readerId));
    }

    /**
     * 异步任务在删除事务提交前入队，不能把先前采集的账号 ID 写回历史。
     */
    @Test
    void detachesPendingAudit() {
        transaction.executeWithoutResult(status -> {
            // 1. 删除账号但先不提交，模拟此时才开始保存的操作日志。
            users.delete(List.of(readerId));
            logs.saveLogAsync(SysOperationLog.builder().userId(readerId).operationTarget("sys:user")
                    .operationType("update").targetId(userId).operationData("{}").result(1).build());

            // 2. 确认写日志的线程正在等账号锁，不能提前写入旧的用户 ID。
            awaitBlockedWriter();
            assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM sys_operation_log WHERE target_id=?",
                    Integer.class, userId)).isZero();
        });

        // 3. 删除提交后日志仍要保存，但操作人 ID 应该为空。
        await().untilAsserted(() -> assertThat(jdbc.queryForObject("""
                SELECT COUNT(*) FROM sys_operation_log WHERE user_id IS NULL AND target_id=? AND result=1
                    AND operation_type='update' AND operation_data='{}'
                """, Integer.class, userId)).isOne());
    }

    /**
     * 两端都能只凭入口和修改权限管理设备。撤销一台后，其余手机和两站网页仍能访问本人资料。
     *
     * @param client 操作者使用的终端
     */
    @ParameterizedTest
    @ValueSource(strings = {ADMIN, PHONE})
    void managesMobileSessions(String client) throws Exception {
        // 1. 仅授予入口和账号修改权限。目标只有网页在线时，手机列表为空。
        jdbc.update("UPDATE sys_role SET data_scope='ALL' WHERE role_id=1");
        jdbc.update("""
                DELETE FROM sys_role_permission WHERE role_id=1 AND permission_id NOT IN
                (SELECT permission_id FROM sys_permission WHERE permission_code IN ('admin:access','sys:user:update'))
                """);
        Session operator = login(client);
        Session other = login(PHONE, adminId);
        Session web = login(ADMIN, readerId);
        Session blog = login(BLOG, readerId);
        assertThat(get(operator, mobile).isEmpty()).isTrue();

        // 2. 同一账号连续登录两次，时间和摘要各自独立。反复查看不会续期，摘要不能用来登录。
        ZoneId zone = ZoneId.of("Asia/Shanghai");
        LocalDateTime beforeLogin = LocalDateTime.now(zone).truncatedTo(ChronoUnit.MINUTES);
        Session first = login(PHONE, readerId);
        JsonNode initial = get(operator, mobile).get(0);
        String sessionId = initial.path("sessionId").stringValue();
        assertThat(sessionId).matches("[a-f0-9]{64}").isNotEqualTo(first.token());
        check(builder("/me").header("Authorization", "Bearer " + sessionId), 401);
        check(builder("/me").header("Origin", ADMIN).header("Cookie", COOKIE + sessionId), 401);
        Session second = login(PHONE, readerId);
        JsonNode list = get(operator, mobile);
        assertThat(list.isArray()).isTrue();
        assertThat(list.size()).isEqualTo(2);
        assertThat(list.get(1)).isEqualTo(initial);
        assertThat(list.get(0).path("sessionId").stringValue()).isNotEqualTo(sessionId);
        assertThat(list.toString()).doesNotContain(first.token(), second.token(), web.token(), blog.token(), other.token());
        DateTimeFormatter format = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm");
        for (JsonNode item : list) {
            assertThat(item.size()).isEqualTo(3);
            String login = item.path("authenticatedAt").stringValue();
            String expiry = item.path("expiresAt").stringValue();
            LocalDateTime authenticatedAt = LocalDateTime.parse(login, format);
            assertThat(authenticatedAt).isBetween(beforeLogin, LocalDateTime.now(zone));
            assertThat(LocalDateTime.parse(expiry, format)).isEqualTo(authenticatedAt.plusDays(7));
        }
        assertThat(get(operator, mobile)).isEqualTo(list);

        // 3. 按旧摘要撤销第一台。旧凭据和旧摘要都失效，不能影响新登录的手机。
        String selected = mobile + "/" + sessionId;
        assertThat(write(operator, "DELETE", selected, null).isNull()).isTrue();
        check(request(first, "GET", "/me", null), 401);
        check(request(operator, "DELETE", selected, null), 404, "NOT_FOUND");
        JsonNode remaining = get(operator, mobile);
        assertThat(remaining.size()).isOne();
        assertThat(remaining.get(0)).isEqualTo(list.get(0));
        for (Session session : List.of(second, web, blog, other, operator)) {
            get(session, "/me");
        }

        // 4. 撤销全部会话覆盖该账号的所有终端，重复操作仍成功。重新登录不受影响。
        Session third = login(PHONE, readerId);
        assertThat(write(operator, "DELETE", allSessions, null).isNull()).isTrue();
        for (Session session : List.of(second, third, web, blog)) {
            check(request(session, "GET", "/me", null), 401);
        }
        assertThat(get(operator, mobile).isEmpty()).isTrue();
        assertThat(write(operator, "DELETE", allSessions, null).isNull()).isTrue();
        get(other, "/me");
        get(login(PHONE, readerId), "/me");
    }

    /**
     * 博客身份、混合凭据和匿名请求都不能查看或撤销真实存在的手机会话。
     */
    @Test
    void isolatesSessionClients() throws Exception {
        Session operator = login(ADMIN, adminId);
        Session blog = login(BLOG, adminId);
        Session phone = login(PHONE, readerId);
        String selected = mobile + "/" + get(operator, mobile).get(0).path("sessionId").stringValue();
        for (String url : List.of(mobile, selected, allSessions)) {
            String method = url.equals(mobile) ? "GET" : "DELETE";
            check(builder(url).method(method, HttpRequest.BodyPublishers.noBody()), 401);
            check(request(blog, method, url, null), 403);
            check(request(operator, method, url, null).header("Authorization", "Bearer " + phone.token()), 403);
        }
        get(phone, "/me");
    }

    /**
     * 账号主键、摘要格式和会话归属分别检查，不能用其他账号的摘要或网页令牌的摘要注销。
     */
    @Test
    void checksSessionTargets() throws Exception {
        Session operator = login(ADMIN, adminId);
        Session web = login(ADMIN, readerId);
        Session blog = login(BLOG, readerId);
        Session phone = login(PHONE, readerId);
        Session other = login(PHONE);
        String sessionId = get(operator, mobile).get(0).path("sessionId").stringValue();
        for (String id : List.of("0", "01", "-1", "9223372036854775808", "999999")) {
            int status = id.equals("999999") ? 404 : 400;
            String target = ROOT + "/" + id;
            check(request(operator, "GET", target + "/mobile-sessions", null), status);
            check(request(operator, "DELETE", target + "/mobile-sessions/" + sessionId, null), status);
            check(request(operator, "DELETE", target + "/sessions", null), status);
        }
        for (String invalid : List.of("a".repeat(63), "a".repeat(65), "A".repeat(64), "g".repeat(64))) {
            check(request(operator, "DELETE", mobile + "/" + invalid, null), 400, "VALIDATION_ERROR");
        }
        for (Session session : List.of(other, web, blog)) {
            String digest = DigestUtil.sha256Hex(session.token());
            check(request(operator, "DELETE", mobile + "/" + digest, null), 404, "NOT_FOUND");
            get(session, "/me");
        }
        get(phone, "/me");
    }

    /**
     * 令牌先过期时，账号的其他会话仍在，残留的终端记录不能再查看或撤销。
     */
    @Test
    void skipsExpiredAndLoggedOutSessions() throws Exception {
        Session operator = login(ADMIN, adminId);
        Session phone = login(PHONE, readerId);
        String selected = mobile + "/" + get(operator, mobile).get(0).path("sessionId").stringValue();
        Session second = login(PHONE, readerId);
        String key = StpUtil.getStpLogic().splicingKeyTokenValue(phone.token());
        redis.expire(key, 1, TimeUnit.MILLISECONDS);
        await().until(() -> !redis.hasKey(key));
        check(request(phone, "GET", "/me", null), 401);
        assertThat(get(operator, mobile).size()).isOne();
        check(request(operator, "DELETE", selected, null), 404);
        write(second, "POST", "/auth/logout", "{}");
        assertThat(get(operator, mobile).isEmpty()).isTrue();
    }

    /**
     * 账号停用后残存的令牌不属于有效手机会话，仍可对该账号执行全部注销。
     */
    @Test
    void clearsDisabledAccountSessions() throws Exception {
        Session operator = login(PHONE, adminId);
        Session phone = login(PHONE, readerId);
        String selected = mobile + "/" + get(operator, mobile).get(0).path("sessionId").stringValue();
        jdbc.update("UPDATE sys_user SET status=0 WHERE user_id=?", readerId);
        assertThat(get(operator, mobile).isEmpty()).isTrue();
        check(request(operator, "DELETE", selected, null), 404);
        write(operator, "DELETE", allSessions, null);
        jdbc.update("UPDATE sys_user SET status=1 WHERE user_id=?", readerId);
        check(request(phone, "GET", "/me", null), 401);
    }

    /**
     * 入口和修改权限取交集，任一项仅限本人时，持有其他账号的有效摘要也不能扩大范围。
     *
     * @param permission 由另一个 ALL 角色额外授予的权限
     */
    @ParameterizedTest
    @ValueSource(strings = {"admin:access", "sys:user:update"})
    void limitsSessionScope(String permission) throws Exception {
        jdbc.update("UPDATE sys_role SET data_scope='ALL', status=1 WHERE role_id=3");
        jdbc.update("INSERT INTO sys_role_permission SELECT 3, permission_id FROM sys_permission WHERE permission_code=?",
                permission);
        jdbc.update("INSERT INTO sys_user_role VALUES(?,3)", userId);
        Session operator = login(PHONE);
        Session phone = login(PHONE, readerId);
        String selected = mobile + "/" + get(login(ADMIN, adminId), mobile).get(0).path("sessionId").stringValue();
        check(request(operator, "GET", mobile, null), 404);
        check(request(operator, "DELETE", selected, null), 404);
        check(request(operator, "DELETE", allSessions, null), 404);
        get(phone, "/me");
    }

    /**
     * 本人退出后仍按操作前的身份审计，成功和失败都不记录令牌或请求中的摘要。
     *
     * @param output 本次测试期间的应用日志
     */
    @Test
    @ExtendWith(OutputCaptureExtension.class)
    void auditsSelfLogout(CapturedOutput output) throws Exception {
        Session web = login(ADMIN);
        Session phone = login(PHONE);
        String own = ROOT + "/" + userId;
        String list = own + "/mobile-sessions";
        String sessionId = get(phone, list).get(0).path("sessionId").stringValue();
        String selected = list + "/" + sessionId;
        // 即使误把登录令牌当成摘要提交，校验失败也不能回显令牌或撤销会话。
        JsonNode invalid = check(request(web, "DELETE", list + "/" + phone.token(), null), 400, "VALIDATION_ERROR");
        assertThat(invalid.toString()).doesNotContain(phone.token());
        assertThat(write(phone, "DELETE", selected, null).isNull()).isTrue();
        check(request(phone, "GET", "/me", null), 401);
        check(request(web, "DELETE", selected, null), 404);
        assertThat(write(web, "DELETE", own + "/sessions", null).isNull()).isTrue();
        check(request(web, "GET", "/me", null), 401);
        await().untilAsserted(() -> assertThat(jdbc.queryForList("""
                SELECT CONCAT(operation_type,':',result,':',COALESCE(error_message,''),':',operation_data)
                FROM sys_operation_log WHERE user_id=? AND target_id=? AND operation_target='sys:user'
                    AND permission_code='sys:user:update'
                """, String.class, userId, userId)).containsExactlyInAnyOrder(
                "revoke-mobile:1::{}", "revoke-mobile:0:HTTP_404:{}", "revoke-all:1::{}"));
        assertThat(output.getAll()).doesNotContain(web.token(), phone.token(), sessionId);
    }

    /**
     * 单台和全部撤销都要等外层事务提交，回滚后所有原凭据应继续有效。
     */
    @Test
    void rollsBackSessionRevocation() throws Exception {
        Session operator = login(ADMIN, adminId);
        Session phone = login(PHONE, readerId);
        Session web = login(ADMIN, readerId);
        String sessionId = get(operator, mobile).get(0).path("sessionId").stringValue();
        SaTokenContextMockUtil.setMockContext(() -> {
            StpUtil.setTokenValueToStorage(operator.token());
            transaction.executeWithoutResult(status -> {
                sessions.revokeMobile(readerId, sessionId);
                sessions.revokeAll(readerId);
                assertThat(StpUtil.getLoginIdByToken(phone.token())).isNotNull();
                status.setRollbackOnly();
            });
        });
        get(phone, "/me");
        get(web, "/me");
    }

    /**
     * 撤销请求等待授权锁期间收回修改权限，拿到锁后必须重新查库，不能继续注销。
     *
     * @param single 是否只撤销一台手机
     */
    @ParameterizedTest
    @ValueSource(booleans = {true, false})
    void rechecksSessionPermission(boolean single) throws Exception {
        Session operator = login(ADMIN, adminId);
        Session phone = login(PHONE, readerId);
        String selected = mobile + "/" + get(operator, mobile).get(0).path("sessionId").stringValue();
        try (ExecutorService executor = Executors.newSingleThreadExecutor()) {
            Future<JsonNode> pending = transaction.execute(status -> {
                jdbc.update("UPDATE sys_permission SET status=0 WHERE permission_code='sys:user:update'");
                Future<JsonNode> future = executor.submit(() ->
                        check(request(operator, "DELETE", single ? selected : allSessions,
                                null), 403, "FORBIDDEN"));
                awaitBlockedWriter();
                return future;
            });
            pending.get(5, TimeUnit.SECONDS);
        }
        get(phone, "/me");
    }

    /**
     * 等另一个连接确实被锁挡住，再让当前事务提交。
     */
    private void awaitBlockedWriter() {
        await().pollInSameThread().atMost(1500, TimeUnit.MILLISECONDS).until(() -> jdbc.queryForObject(
                "SELECT COUNT(*) FROM INFORMATION_SCHEMA.SESSIONS WHERE BLOCKER_ID IS NOT NULL", Integer.class) > 0);
    }

    /**
     * 保存本次测试登录取得的终端凭据和账号信息。
     *
     * @param client 站点来源或移动端标记
     * @param token 当前终端的登录凭据
     * @param accountId 当前账号 ID
     */
    private record Session(String client, String token, String accountId) {
    }

    /**
     * 从独立 Redis 读取图形码答案，通过登录接口取得当前终端凭据。
     *
     * @param client 站点来源或移动端标记
     * @return 登录响应中的账号 ID 和会话凭据
     */
    private Session login(String client) throws Exception {
        return login(client, userId);
    }

    /**
     * 指定账号登录，核对变更只影响获授对应权限的用户。
     *
     * @param client 站点来源或移动端标记
     * @param userId 测试账号 ID
     * @return 登录成功后的终端会话
     */
    private Session login(String client, long userId) throws Exception {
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
            return new Session(client, data.path("token").stringValue(), accountId);
        }
        String cookie = response.headers().firstValue("Set-Cookie").orElseThrow();
        String prefix = ADMIN.equals(client) ? COOKIE : BLOG_COOKIE;
        assertThat(cookie).startsWith(prefix);
        assertThat(data.has("token")).isFalse();
        return new Session(client, cookie.substring(prefix.length(), cookie.indexOf(';')), accountId);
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
    private HttpRequest.Builder authenticated(Session session, String method, String path, String body) {
        HttpRequest.Builder request = builder(path);
        if (PHONE.equals(session.client())) {
            request.header("Authorization", "Bearer " + session.token());
        } else {
            String prefix = ADMIN.equals(session.client()) ? COOKIE : BLOG_COOKIE;
            request.header("Origin", session.client()).header("Cookie", prefix + session.token());
        }
        if ("DELETE".equals(method)) {
            request.DELETE();
        } else if (body != null) {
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
    private HttpRequest.Builder request(Session session, String method, String path, String body) {
        HttpRequest.Builder request = authenticated(session, method, path, body);
        return "GET".equals(method) ? request : request.header(EXPECTED, session.accountId());
    }

    /**
     * 查询指定资源，核对成功响应并取出业务数据。
     *
     * @param session 当前登录会话
     * @param path 接口路径
     * @return 响应中的业务数据
     */
    private JsonNode get(Session session, String path) throws Exception {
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
    private JsonNode write(Session session, String method, String path, String body) throws Exception {
        return check(request(session, method, path, body), "POST".equals(method) && ROOT.equals(path) ? 201 : 200, "OK").path("data");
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
        if (status == 200 || status == 201) {
            assertThat(response.headers().firstValue("Cache-Control")).contains("no-store");
            assertThat(response.headers().firstValue("Location")).isEmpty();
            assertThat(result.path("errors").isEmpty()).isTrue();
        } else {
            assertThat(result.path("data").isNull()).isTrue();
        }
        return result;
    }
}
