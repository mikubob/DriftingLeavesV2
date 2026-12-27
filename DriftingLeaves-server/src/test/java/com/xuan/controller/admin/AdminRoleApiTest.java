package com.xuan.controller.admin;

import com.xuan.security.SecurityConst;
import com.xuan.security.authorization.AdminGuard;
import com.xuan.service.system.IMenuService;
import com.xuan.service.system.IPermissionService;
import com.xuan.service.system.IRoleService;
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
import org.springframework.core.io.ClassPathResource;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.jdbc.core.JdbcTemplate;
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
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.TimeoutException;
import java.util.concurrent.atomic.AtomicLong;
import java.util.stream.LongStream;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.awaitility.Awaitility.await;
import static org.mockito.Mockito.verifyNoInteractions;

/**
 * 通过真实 HTTP 登录管理网页和 Android，验证角色分权、关联、并发保护及会话失效。
 */
@EnabledIfEnvironmentVariable(named = "TEST_REDIS_PORT", matches = "[0-9]+")
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT, properties = {
        "app.sites.blog-base-url=https://blog.test", "app.sites.admin-base-url=https://admin.test",
        "app.registration-role-code=public_reader", "app.database-zone=Asia/Shanghai", "spring.cache.type=redis",
        "spring.mail.host=localhost", "app.mail-from=no-reply@example.test",
        "spring.data.redis.host=127.0.0.1", "spring.data.redis.port=${TEST_REDIS_PORT}",
        "spring.data.redis.password=", "spring.data.redis.database=0",
        "spring.datasource.url=jdbc:h2:mem:roles;MODE=MySQL", "spring.datasource.username=sa",
        "spring.datasource.driver-class-name=org.h2.Driver", "spring.datasource.password=",
        "spring.datasource.druid.validation-query=SELECT 1"
})
class AdminRoleApiTest {

    private static final String ADMIN = "https://admin.test";
    private static final String PHONE = "android";
    private static final String BLOG = "https://blog.test";
    private static final String COOKIE = "__Host-dl-admin-session=";
    private static final String BLOG_COOKIE = "__Host-dl-blog-session=";
    private static final String EXPECTED = "X-Expected-User-Id";
    private static final String ROOT = "/admin/roles";
    private static final String STATUS = ROOT + "/status";
    private static final String CREATE = """
            {"roleCode":"note_2","roleName":" 笔记编辑 "}
            """;
    private static final String EDIT = """
            {"roleName":"校对","description":" 新说明 "}
            """;
    private static final String GRANT = """
            {"permissionIds":["12","1","10"],"menuIds":["1012"]}
            """;
    private static final String CLEAR = """
            {"permissionIds":[],"menuIds":[]}
            """;
    private static final String HIDE = """
            {"ids":["2","3"],"status":0}
            """;
    private static final AtomicLong USER_IDS = new AtomicLong(35000);

    @LocalServerPort private int port;
    @Autowired private JdbcTemplate jdbc;
    @Autowired private AdminGuard adminGuard;
    @Autowired private StringRedisTemplate redis;
    @Autowired private IRoleService roles;
    @Autowired private IPermissionService permissions;
    @Autowired private IMenuService menus;
    @Autowired private TransactionTemplate transaction;
    @Autowired private JsonMapper mapper;
    @MockitoBean private JavaMailSender sender;
    private final HttpClient http = HttpClient.newBuilder().version(HttpClient.Version.HTTP_1_1).build();
    private final long userId = USER_IDS.addAndGet(3);
    private final long readerId = userId + 1;
    private final long adminId = userId + 2;

    /**
     * 从初始化脚本提取角色、权限、菜单和授权关系，使用独立测试账号。
     *
     * @param jdbc 测试内存库
     */
    @BeforeAll
    static void createTables(@Autowired JdbcTemplate jdbc) throws Exception {
        jdbc.execute("""
                CREATE TABLE sys_user(user_id BIGINT PRIMARY KEY, username VARCHAR_IGNORECASE, nickname VARCHAR,
                    password_hash VARCHAR(60), email VARCHAR(254), avatar VARCHAR, intro VARCHAR, status INT,
                    last_login_ip VARCHAR, last_login_location VARCHAR, last_login_time TIMESTAMP(3),
                    create_time TIMESTAMP DEFAULT '2026-10-01 08:30:00', update_time TIMESTAMP DEFAULT CURRENT_TIMESTAMP);
                CREATE TABLE sys_role(role_id BIGINT AUTO_INCREMENT PRIMARY KEY, role_code VARCHAR(64),
                    role_name VARCHAR(64), description VARCHAR(255), data_scope VARCHAR DEFAULT 'SELF', status INT DEFAULT 1,
                    create_time TIMESTAMP(3) DEFAULT '2026-10-01 08:30:00', update_time TIMESTAMP(3) DEFAULT CURRENT_TIMESTAMP);
                CREATE UNIQUE INDEX uk_role_code ON sys_role(role_code);
                CREATE TABLE sys_user_role(user_id BIGINT, role_id BIGINT);
                CREATE TABLE sys_permission(permission_id BIGINT AUTO_INCREMENT PRIMARY KEY,
                    permission_code VARCHAR(100), permission_name VARCHAR(64), module VARCHAR(32),
                    description VARCHAR(255), status INT DEFAULT 1, create_time TIMESTAMP(3) DEFAULT '2026-10-01 08:30:00',
                    update_time TIMESTAMP(3) DEFAULT CURRENT_TIMESTAMP);
                CREATE UNIQUE INDEX uk_permission_code ON sys_permission(permission_code);
                CREATE TABLE delete_guard(id BIGINT REFERENCES sys_role(role_id));
                CREATE TABLE sys_role_permission(role_id BIGINT, permission_id BIGINT, PRIMARY KEY(role_id,permission_id));
                CREATE TABLE sys_role_menu(role_id BIGINT, menu_id BIGINT, PRIMARY KEY(role_id,menu_id));
                CREATE TABLE sys_menu(menu_id BIGINT PRIMARY KEY, parent_id BIGINT, menu_type CHAR, menu_code VARCHAR,
                    menu_name VARCHAR, route_name VARCHAR, path VARCHAR, component VARCHAR, icon VARCHAR,
                    permission_id BIGINT, sort_order INT, is_visible INT DEFAULT 1, keep_alive INT DEFAULT 0, status INT DEFAULT 1,
                    create_time TIMESTAMP DEFAULT '2026-10-01 08:30:00', update_time TIMESTAMP DEFAULT CURRENT_TIMESTAMP);
                CREATE TABLE sys_operation_log(log_id BIGINT AUTO_INCREMENT PRIMARY KEY, user_id BIGINT,
                    operation_target VARCHAR, operation_type VARCHAR, target_id BIGINT, permission_code VARCHAR,
                    operation_data VARCHAR, result INT, error_message VARCHAR, ip_address VARCHAR, operation_time TIMESTAMP);
                """);
        String sql = new ClassPathResource("sql/drifting_leaves_v2.sql").getContentAsString(StandardCharsets.UTF_8);
        int start = sql.indexOf("INSERT INTO sys_role ");
        jdbc.execute(sql.substring(start, sql.indexOf(';', start)));
        jdbc.execute(sql.substring(sql.indexOf("INSERT INTO sys_permission "), sql.indexOf("INSERT INTO blog_site_config ")));
        for (String table : List.of("role", "permission", "menu", "role_permission", "role_menu")) {
            // 错开示例角色主键，把原来的 1、2、3 留给自定义角色。
            if (table.startsWith("role")) {
                jdbc.update("UPDATE sys_" + table + " SET role_id=role_id+40");
            }
            jdbc.execute("CREATE TABLE seed_" + table + " AS SELECT * FROM sys_" + table);
        }
        jdbc.execute("ALTER TABLE sys_role ALTER COLUMN role_id RESTART WITH 100");
    }

    /**
     * 操作者、普通读者、受保护的管理员分别登录，避免测试依赖管理员特例。
     */
    @BeforeEach
    void prepare() {
        redis.delete(redis.keys("drifting-leaves:rate-limit:*AuthController*"));
        jdbc.execute("DELETE FROM delete_guard; DELETE FROM sys_user_role; DELETE FROM sys_user");
        for (String table : List.of("role", "permission", "menu", "role_permission", "role_menu")) {
            jdbc.execute("DELETE FROM sys_" + table + "; INSERT INTO sys_" + table + " SELECT * FROM seed_" + table);
        }
        jdbc.execute("""
                INSERT INTO sys_role(role_id,role_code,role_name,description,status) VALUES
                    (1,'operator','操作者',null,1),(2,'note_reader','笔记读者','只读',1),(3,'inactive','备用',null,0);
                INSERT INTO sys_role_permission SELECT 1, permission_id FROM sys_permission;
                INSERT INTO sys_role_permission VALUES(2,1),(2,10),(2,12),(3,1);
                INSERT INTO sys_role_menu VALUES(2,100),(2,110),(2,1012),(3,100);
                """);
        String hash = new BCryptPasswordEncoder(4).encode("test1234");
        for (long id : List.of(userId, readerId, adminId)) {
            jdbc.update("INSERT INTO sys_user(user_id,username,nickname,password_hash,status) VALUES(?,?,?,?,1)",
                    id, "user" + id, "测试账号", hash);
        }
        jdbc.update("INSERT INTO sys_user_role VALUES(?,1),(?,2),(?,41)", userId, readerId, adminId);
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
     * 在两端核对六项操作、响应形状及筛选顺序。
     *
     * @param client 登录终端
     */
    @ParameterizedTest
    @ValueSource(strings = {ADMIN, PHONE})
    void managesRoles(String client) throws Exception {
        Session session = login(client);
        JsonNode list = get(session, ROOT);
        assertThat(list.size()).isEqualTo(6);
        assertThat(list.at("/0/roleId").stringValue()).isEqualTo("1");
        assertThat(list.at("/5/roleCode").stringValue()).isEqualTo("member");
        assertThat(list.at("/1/createTime").asString()).isEqualTo("2026-10-01 08:30");
        assertThat(list.get(1).size()).isEqualTo(8);
        assertThat(list.get(1).has("permissionIds")).isFalse();
        assertThat(list.get(1).has("menuIds")).isFalse();
        assertThat(get(session, ROOT + "?keyword=_&status=1").get(0)).isEqualTo(list.get(1));
        assertThat(get(session, ROOT + "?keyword=%25").isEmpty()).isTrue();
        assertThat(get(session, ROOT + "?keyword=读者&status=0").isEmpty()).isTrue();

        // 1. 新角色默认启用、本人范围且无授权。列表不加载两个授权数组。
        JsonNode created = write(session, "POST", ROOT, CREATE);
        String id = created.path("roleId").stringValue();
        String path = ROOT + "/" + id;
        assertThat(created.path("roleName").asString()).isEqualTo("笔记编辑");
        assertThat(created.path("dataScope").asString()).isEqualTo("SELF");
        assertThat(created.path("status").asInt()).isOne();
        assertThat(created.path("description").isNull()).isTrue();
        assertThat(created.path("permissionIds").toString()).isEqualTo("[]");
        assertThat(created.path("menuIds").toString()).isEqualTo("[]");
        assertThat(get(session, path)).isEqualTo(created);
        assertThat(get(session, ROOT + "?keyword=%20note_%20&status=1").size()).isEqualTo(2);

        // 2. 仅授权时自动补齐父链，改资料或显式清空说明均保留原授权。
        JsonNode granted = write(session, "PATCH", path, GRANT);
        assertThat(granted.path("permissionIds").toString()).isEqualTo("[\"1\",\"10\",\"12\"]");
        assertThat(granted.path("menuIds").toString()).isEqualTo("[\"100\",\"110\",\"1012\"]");
        assertThat(granted.path("roleName")).isEqualTo(created.path("roleName"));
        JsonNode edited = write(session, "PATCH", path, EDIT);
        assertThat(edited.path("roleCode").asString()).isEqualTo("note_2");
        assertThat(edited.path("description").asString()).isEqualTo("新说明");
        assertThat(edited.path("createTime")).isEqualTo(created.path("createTime"));
        JsonNode scoped = write(session, "PATCH", path, "{\"dataScope\":\"ALL\"}");
        assertThat(scoped.path("description")).isEqualTo(edited.path("description"));
        JsonNode cleared = write(session, "PATCH", path, "{\"description\":null}");
        assertThat(cleared.path("description").isNull()).isTrue();
        assertThat(cleared.path("dataScope").asString()).isEqualTo("ALL");
        assertThat(cleared.path("menuIds")).isEqualTo(granted.path("menuIds"));
        assertThat(cleared.path("permissionIds")).isEqualTo(granted.path("permissionIds"));

        // 3. 批量启停保留关系，删除清理关联并记录所选目标。
        assertThat(write(session, "PUT", STATUS, HIDE).isNull()).isTrue();
        assertThat(get(session, ROOT + "?status=0").size()).isEqualTo(2);
        assertThat(get(session, ROOT + "/2").path("menuIds")).isEqualTo(granted.path("menuIds"));
        assertThat(write(session, "DELETE", ROOT + "?ids=3,2", null).isNull()).isTrue();
        write(session, "DELETE", ROOT + "?ids=" + id, null);
        assertThat(get(session, ROOT).size()).isEqualTo(4);
        await().untilAsserted(() -> assertThat(jdbc.queryForObject("""
                SELECT operation_data FROM sys_operation_log WHERE user_id=? AND operation_type='batch-delete'
                    AND operation_target='sys:role' AND permission_code='sys:role:delete' AND result=1
                """, String.class, userId)).contains("\"ids\":[\"3\",\"2\"]", "\"count\":2"));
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
                new Operation("GET", ROOT + "/2", null, "query"),
                new Operation("POST", ROOT, CREATE, "create"),
                new Operation("PATCH", ROOT + "/2", EDIT, "update"),
                new Operation("PATCH", ROOT + "/2", CLEAR, "grant"),
                new Operation("PUT", STATUS, HIDE, "update"),
                new Operation("DELETE", ROOT + "?ids=2", null, "delete"));
        for (Operation op : operations) {
            if (!"GET".equals(op.method())) {
                check(authenticated(session, op.method(), op.path(), op.body()), 400);
                check(request(session, op.method(), op.path(), op.body()).setHeader(EXPECTED, "1"),
                        409, "SESSION_ACCOUNT_CHANGED");
            }
            jdbc.update("UPDATE sys_permission SET status=CASE WHEN permission_code=? THEN 0 ELSE 1 END",
                    "sys:role:" + op.permission());
            check(request(session, op.method(), op.path(), op.body()), 403, "FORBIDDEN");
        }
        jdbc.update("UPDATE sys_permission SET status=CASE WHEN permission_code='admin:access' THEN 0 ELSE 1 END");
        for (Operation op : operations) {
            check(request(session, op.method(), op.path(), op.body()), 403);
        }
        check(builder(ROOT), 401);
    }

    /**
     * 博客会话、终端混用和裸令牌均不能操作角色。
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
    }

    /**
     * 按实际提交字段分权，清空说明、空数组及未改变值也不能绕过检查。
     */
    @Test
    void checksPatchPermissionsSeparately() throws Exception {
        Session operator = login(ADMIN);
        String path = ROOT + "/2";
        String mixed = "{\"description\":null,\"permissionIds\":[],\"menuIds\":[]}";

        // 1. 先撤掉分配权限的能力。可以修改资料，但不能把授权一起改了。
        jdbc.update("DELETE FROM sys_role_permission WHERE role_id=1 AND permission_id=94");
        JsonNode edited = write(operator, "PATCH", path, EDIT);
        check(request(operator, "PATCH", path, GRANT), 403);
        check(request(operator, "PATCH", path, mixed), 403);
        assertThat(get(operator, path)).isEqualTo(edited);

        // 2. 再撤掉修改资料的权限，只保留授权能力。这时连清空说明也不允许。
        jdbc.update("UPDATE sys_role_permission SET permission_id=94 WHERE role_id=1 AND permission_id=92");
        for (String body : List.of(EDIT, mixed, "{\"description\":null}", "{\"dataScope\":\"SELF\"}", "{\"status\":1}")) {
            check(request(operator, "PATCH", path, body), 403);
        }
        assertThat(write(operator, "PATCH", path, CLEAR).path("description").asString()).isEqualTo("新说明");

        // 3. 两项权限都撤掉时请求应被拒绝，补齐后才能同时清空说明和授权。
        jdbc.update("DELETE FROM sys_role_permission WHERE role_id=1 AND permission_id=94");
        check(request(operator, "PATCH", path, mixed), 403);
        jdbc.update("INSERT INTO sys_role_permission VALUES(1,92),(1,94)");
        JsonNode result = write(operator, "PATCH", path, mixed);
        assertThat(result.path("description").isNull()).isTrue();
        assertThat(result.path("menuIds").isEmpty()).isTrue();

        // 4. 一次请求做了两件事，日志里要能查到两项权限。
        await().untilAsserted(() -> assertThat(jdbc.queryForObject("""
                SELECT operation_data FROM sys_operation_log WHERE user_id=? AND operation_type='grant'
                    AND result=1 AND operation_data LIKE '%permissionCodes%'
                """, String.class, userId)).contains("sys:role:update", "sys:role:grant", "\"description\":null")
                .doesNotContain("roleName"));
    }

    /**
     * 校验角色码、唯一索引及可选字段，拒绝未声明的属性和类型转换。
     */
    @Test
    void validatesFormsAndUniqueCode() throws Exception {
        Session session = login(ADMIN);
        String path = ROOT + "/2";
        for (String code : List.of("", "A", "_x", "x-y", "1x", "中文", " x", "x ", "x".repeat(65))) {
            check(request(session, "POST", ROOT, CREATE.replace("note_2", code)), 400);
        }
        for (String body : List.of("{}", "{\"roleName\":\"x\"}", "{\"roleCode\":\"x\"}",
                CREATE.replace("\"note_2\"", "true"), CREATE.replace("}", ",\"permissionIds\":[],\"menuIds\":[]}"))) {
            check(request(session, "POST", ROOT, body), 400);
        }
        String full = CREATE.replace("note_2", "x".repeat(64))
                .replace("}", ",\"description\":\" \",\"status\":0,\"dataScope\":\"ALL\"}");
        JsonNode created = write(session, "POST", ROOT, full);
        assertThat(created.path("description").isNull()).isTrue();
        assertThat(created.path("status").asInt()).isZero();
        assertThat(created.path("dataScope").asString()).isEqualTo("ALL");
        assertThat(check(request(session, "POST", ROOT, full), 409, "UNIQUE_CONFLICT")
                .at("/errors/0/field").stringValue()).isEqualTo("roleCode");
        for (String field : List.of("\"roleName\":null", "\"roleName\":true", "\"roleName\":\" \"",
                "\"roleName\":\"" + "a".repeat(65) + "\"", "\"description\":\"" + "a".repeat(256) + "\"",
                "\"description\":1", "\"status\":2", "\"status\":null", "\"status\":\"0\"", "\"status\":0.5",
                "\"dataScope\":null", "\"dataScope\":\"all\"", "\"dataScope\":\"OTHER\"")) {
            String name = field.startsWith("\"roleName\"") ? "" : "\"roleName\":\"x\",";
            check(request(session, "POST", ROOT, "{\"roleCode\":\"new\"," + name + field + "}"), 400);
            check(request(session, "PATCH", path, "{" + field + "}"), 400);
        }
        for (String body : List.of("{}", "{\"roleCode\":\"note_reader\"}", "{\"roleId\":\"2\"}",
                "{\"descriptionSubmitted\":true}", "{\"unknown\":false}", "{\"updateTime\":null}")) {
            check(request(session, "PATCH", path, body), 400);
        }
        for (String query : List.of("keyword=%20", "keyword=" + "a".repeat(65), "status=2", "status=false")) {
            check(request(session, "GET", ROOT + "?" + query, null), 400);
        }
        for (String id : List.of("0", "01", "-1", "9223372036854775808")) {
            check(request(session, "GET", ROOT + "/" + id, null), 400);
            check(request(session, "PATCH", ROOT + "/" + id, EDIT), 400);
        }
        check(request(session, "GET", ROOT + "/999", null), 404);
        check(request(session, "PATCH", ROOT + "/999", EDIT), 404);
        assertThat(get(session, path).path("description").asString()).isEqualTo("只读");
    }

    /**
     * 单独提交一组、非字符串主键、重复主键和非法数组均须整体拒绝。
     */
    @Test
    void validatesGrantArrays() throws Exception {
        Session operator = login(PHONE);
        String path = ROOT + "/2";
        JsonNode original = get(operator, path);
        for (String key : List.of("permissionIds", "menuIds")) {
            check(request(operator, "PATCH", path, "{\"" + key + "\":[]}"), 400);
            for (String ids : List.of("null", "{}", "\"1\"", "[1]", "[null]", "[\"0\"]", "[\"01\"]",
                    "[\"1\",\"1\"]", "[\"-1\"]", "[\"9223372036854775808\"]")) {
                check(request(operator, "PATCH", path, CLEAR.replace(key + "\":[]", key + "\":" + ids)), 400);
            }
        }
        assertThat(get(operator, path)).isEqualTo(original);
    }

    /**
     * 两组授权各自允许 1000 个不同的启用项，不能沿用普通批量 100 项的限制。
     */
    @Test
    void supportsLargeGrantSets() throws Exception {
        Session session = login(ADMIN);
        jdbc.execute("""
                INSERT INTO sys_permission(permission_id,permission_code)
                    SELECT x, CONCAT('test:read:p',x) FROM SYSTEM_RANGE(3000,4000);
                INSERT INTO sys_menu(menu_id,menu_type,permission_id)
                    SELECT x,'M',x FROM SYSTEM_RANGE(3000,4000);
                """);
        List<String> ids = LongStream.range(3000, 4000).mapToObj(Long::toString).toList();
        List<String> many = LongStream.rangeClosed(3000, 4000).mapToObj(Long::toString).toList();
        String path = ROOT + "/2";
        JsonNode role = write(session, "PATCH", path, grantBody(ids, ids));
        assertThat(role.path("menuIds").size()).isEqualTo(1000);
        assertThat(role.path("permissionIds").size()).isEqualTo(1000);
        check(request(session, "PATCH", path, grantBody(many, ids)), 400);
        check(request(session, "PATCH", path, grantBody(ids, many)), 400);
        assertThat(get(session, path)).isEqualTo(role);
    }

    /**
     * 组装完整授权表单。
     *
     * @param permissions 本次提交的权限 ID
     * @param menus 本次提交的菜单 ID
     * @return 请求体
     */
    private String grantBody(List<String> permissions, List<String> menus) {
        return mapper.writeValueAsString(Map.of("permissionIds", permissions, "menuIds", menus));
    }

    /**
     * 页面和按钮必须同时具备本次显式授权，逐层验证缺失、停用、错误类型及环。
     */
    @Test
    void checksFullMenuPathBeforeWriting() throws Exception {
        Session session = login(ADMIN);
        String path = ROOT + "/2";
        JsonNode before = get(session, path);
        String mixed = GRANT.replace("{", "{\"roleName\":\"不能生效\",");
        check(request(session, "PATCH", path, mixed.replace("\"10\"", "\"11\"")), 400);
        check(request(session, "PATCH", path, mixed.replace("\"12\"", "\"11\"")), 400);
        check(request(session, "PATCH", path, mixed.replace("\"12\"", "\"99999\"")), 404);
        check(request(session, "PATCH", path, mixed.replace("1012", "99999")), 404);
        jdbc.update("UPDATE sys_permission SET status=0 WHERE permission_id=10");
        check(request(session, "PATCH", path, mixed), 400);
        jdbc.update("UPDATE sys_permission SET status=1 WHERE permission_id=10");
        for (int id : List.of(100, 110, 1012)) {
            jdbc.update("UPDATE sys_menu SET status=0 WHERE menu_id=?", id);
            check(request(session, "PATCH", path, mixed), 400);
            jdbc.update("UPDATE sys_menu SET status=1 WHERE menu_id=?", id);
        }
        jdbc.update("UPDATE sys_menu SET parent_id=100 WHERE menu_id=1012");
        check(request(session, "PATCH", path, mixed), 400);
        jdbc.update("UPDATE sys_menu SET parent_id=110 WHERE menu_id=1012");
        jdbc.update("UPDATE sys_menu SET parent_id=99999 WHERE menu_id=100");
        check(request(session, "PATCH", path, mixed), 404);
        jdbc.update("UPDATE sys_menu SET parent_id=100 WHERE menu_id=100");
        check(request(session, "PATCH", path, mixed), 409);
        assertThat(get(session, path)).isEqualTo(before);
        jdbc.update("UPDATE sys_menu SET parent_id=200 WHERE menu_id=100");
        JsonNode granted = write(session, "PATCH", path, GRANT.replace("\"1012\"", "\"1012\",\"110\""));
        assertThat(granted.path("menuIds").toString()).isEqualTo("[\"100\",\"110\",\"200\",\"1012\"]");
    }

    /**
     * 修改资料无需重交停用项。允许只授接口权限，不额外授予菜单或后台入口。
     */
    @Test
    void keepsStoredGrantsAndAllowsApiOnly() throws Exception {
        Session session = login(ADMIN);
        String path = ROOT + "/2";
        write(session, "PUT", "/admin/menus/status", "{\"ids\":[\"110\"],\"status\":0}");
        jdbc.update("UPDATE sys_permission SET status=0 WHERE permission_id=10");
        JsonNode role = write(session, "PATCH", path, EDIT);
        assertThat(role.path("permissionIds").toString()).isEqualTo("[\"1\",\"10\",\"12\"]");
        assertThat(role.path("menuIds").toString()).isEqualTo("[\"100\",\"110\",\"1012\"]");
        JsonNode only = write(session, "PATCH", path, grantBody(List.of("12"), List.of()));
        assertThat(only.path("permissionIds").toString()).isEqualTo("[\"12\"]");
        assertThat(only.path("menuIds").isEmpty()).isTrue();
        JsonNode me = get(login(BLOG, readerId), "/me");
        assertThat(me.path("permissionCodes").toString()).isEqualTo("[\"blog:article:update\"]");
        assertThat(me.path("menus").isEmpty()).isTrue();
    }

    /**
     * 名称和主键均可替换，旧角色与其他角色一样允许删除，也不会因重名得到授权。
     */
    @Test
    void replacesLegacyRolesWithoutPrivileges() throws Exception {
        // 1. 先改掉三个初始角色码，确认查询和编辑不依赖这些名字。
        jdbc.update("UPDATE sys_role SET role_code=CONCAT('custom_',role_id) WHERE role_id IN (41,42,43)");
        Session operator = login(ADMIN);
        for (int id : List.of(41, 42, 43)) {
            String path = ROOT + "/" + id;
            JsonNode role = get(operator, path);
            String body = mapper.writeValueAsString(Map.of("permissionIds", role.get("permissionIds"),
                    "menuIds", role.get("menuIds")));
            assertThat(write(operator, "PATCH", path, body)).isEqualTo(role);
            assertThat(write(operator, "PATCH", path, EDIT).path("roleCode")).isEqualTo(role.path("roleCode"));
        }

        // 2. 让另一个角色接手全部管理权限，再删掉原来的三个角色。
        jdbc.update("UPDATE sys_role SET data_scope='ALL' WHERE role_id=1");
        jdbc.update("UPDATE sys_role SET role_code=CASE role_id WHEN 41 THEN 'admin' WHEN 42 THEN 'author' "
                + "ELSE 'member' END WHERE role_id IN (41,42,43)");
        write(operator, "DELETE", ROOT + "?ids=41,42,43", null);

        // 3. 用原来的名字重新创建角色，检查新角色没有继承旧权限。
        for (String code : List.of("admin", "author", "member")) {
            String id = write(operator, "POST", ROOT, CREATE.replace("note_2", code)).path("roleId").asString();
            jdbc.update("INSERT INTO sys_user_role VALUES(?,?)", adminId, Long.valueOf(id));
        }
        JsonNode me = get(login(BLOG, adminId), "/me");
        assertThat(me.path("roleCodes").size()).isEqualTo(3);
        assertThat(me.path("permissionCodes").isEmpty()).isTrue();
        check(request(operator, "DELETE", ROOT + "?ids=1,2", null), 409, "LAST_ADMIN");
        get(operator, ROOT + "/2");
    }

    /**
     * 同一账号的两个角色可补足全部能力，不能跨账号合并或使用 SELF 补齐。
     */
    @Test
    void combinesAllGrantsOnlyWithinOneAccount() throws Exception {
        Session operator = login(PHONE);

        // 1. 把 sys:role:grant 交给另一个账号。两人合起来才有全部权限，检查应当失败。
        jdbc.update("UPDATE sys_role SET data_scope='ALL' WHERE role_id=2");
        jdbc.update("UPDATE sys_role_permission SET role_id=2 WHERE role_id=41 AND permission_id=94");
        check(request(operator, "PUT", STATUS, HIDE), 409, "LAST_ADMIN");
        check(request(operator, "POST", ROOT, CREATE), 409, "LAST_ADMIN");

        // 2. 让同一账号同时拥有两个角色，这次可以通过。
        jdbc.update("INSERT INTO sys_user_role VALUES(?,2)", adminId);
        write(operator, "POST", ROOT, CREATE);

        // 3. 如果补上的权限只限本人，或者对应角色被删，管理权限就又不完整了。
        check(request(operator, "PATCH", ROOT + "/2", "{\"dataScope\":\"SELF\"}"), 409, "LAST_ADMIN");
        check(request(operator, "DELETE", ROOT + "?ids=2,3", null), 409, "LAST_ADMIN");
        assertThat(get(operator, ROOT + "/2").path("dataScope").asString()).isEqualTo("ALL");
    }

    /**
     * 两个账号都能独立恢复管理时，并发撤权只能有一笔提交。
     */
    @Test
    void serializesCrossRevocation() throws Exception {
        // 1. 给第二个账号配齐管理权限，让两个账号都能独立管理。
        jdbc.update("UPDATE sys_role SET data_scope='ALL', status=1 WHERE role_id=3");
        jdbc.update("INSERT INTO sys_role_permission SELECT 3, permission_id FROM sys_permission WHERE permission_id<>1");
        jdbc.update("INSERT INTO sys_user_role VALUES(?,3)", readerId);
        Session operator = login(PHONE);

        // 2. 第一笔先停用角色 41，暂不提交。另一笔想停用剩下的管理角色，只能等锁。
        try (ExecutorService executor = Executors.newSingleThreadExecutor()) {
            Future<JsonNode> pending = transaction.execute(status -> {
                roles.batchUpdateStatus(List.of(41L), 0);
                Future<JsonNode> future = executor.submit(() ->
                        check(request(operator, "PUT", STATUS, HIDE), 409, "LAST_ADMIN"));
                assertThatThrownBy(() -> future.get(200, TimeUnit.MILLISECONDS)).isInstanceOf(TimeoutException.class);
                return future;
            });
            pending.get(5, TimeUnit.SECONDS);
        }

        // 3. 第一笔提交后，第二笔应被拒绝，角色 3 仍然启用。
        assertThat(get(operator, ROOT + "/41").path("status").asInt()).isZero();
        assertThat(get(operator, ROOT + "/3").path("status").asInt()).isOne();
    }

    /**
     * 检查注册时只选配置指定的安全角色。
     */
    @Test
    void selectsOnlySafeRegistrationRole() {
        transaction.executeWithoutResult(status -> {
            // 1. 配置指定的是 public_reader。只有 member 时不能自动选它。
            assertThat(roles.selectRegistrationRoleForUpdate()).isNull();
            jdbc.update("UPDATE sys_role SET role_code='public_reader' WHERE role_id=43");
            List<String> codes = jdbc.queryForList("""
                    SELECT p.permission_code FROM sys_permission p
                    JOIN sys_role_permission rp ON rp.permission_id=p.permission_id WHERE rp.role_id=43
                    """, String.class);
            assertThat(codes).containsExactlyInAnyOrderElementsOf(SecurityConst.REGISTRATION_PERMISSIONS);
            assertThat(roles.selectRegistrationRoleForUpdate()).isEqualTo(43L);

            // 2. 依次尝试停用、放宽到 ALL、分配菜单，每次都应拒绝。
            jdbc.update("UPDATE sys_role SET status=0 WHERE role_id=43");
            assertThat(roles.selectRegistrationRoleForUpdate()).isNull();
            jdbc.update("UPDATE sys_role SET status=1, data_scope='ALL' WHERE role_id=43");
            assertThat(roles.selectRegistrationRoleForUpdate()).isNull();
            jdbc.update("UPDATE sys_role SET data_scope='SELF' WHERE role_id=43");
            jdbc.update("INSERT INTO sys_role_menu VALUES(43,100)");
            assertThat(roles.selectRegistrationRoleForUpdate()).isNull();
            jdbc.update("DELETE FROM sys_role_menu WHERE role_id=43");

            // 3. 依次加入后台入口、角色授权、文章查询和不存在的权限。把权限停用也不能绕过检查。
            for (long id : List.of(1L, 94L, 10L, 999L)) {
                jdbc.update("INSERT INTO sys_role_permission VALUES(43,?)", id);
                assertThat(roles.selectRegistrationRoleForUpdate()).isNull();
                jdbc.update("UPDATE sys_permission SET status=0 WHERE permission_id=?", id);
                assertThat(roles.selectRegistrationRoleForUpdate()).isNull();
                jdbc.update("DELETE FROM sys_role_permission WHERE role_id=43 AND permission_id=?", id);
            }

            // 4. 清掉不允许的关联后可以选中，删除角色后又应返回空。
            assertThat(roles.selectRegistrationRoleForUpdate()).isEqualTo(43L);
            jdbc.update("DELETE FROM sys_role WHERE role_id=43");
            assertThat(roles.selectRegistrationRoleForUpdate()).isNull();
        });
    }

    /**
     * 候选检查须等待授权写入提交，随后拒绝刚刚获得后台权限的角色。
     */
    @Test
    void rechecksRegistrationAfterConcurrentGrant() throws Exception {
        jdbc.update("UPDATE sys_role SET role_code='public_reader' WHERE role_id=43");
        try (ExecutorService executor = Executors.newSingleThreadExecutor()) {
            Future<Long> pending = transaction.execute(status -> {
                // 1. 在第一笔事务中给注册角色加上后台入口，暂时不提交。
                adminGuard.lockRecoveryPermissions();
                jdbc.update("INSERT INTO sys_role_permission VALUES(43,1)");

                // 2. 另开事务检查注册角色。此时应该等待，不能按修改前的权限选中它。
                Future<Long> future = executor.submit(() ->
                        transaction.execute(tx -> roles.selectRegistrationRoleForUpdate()));
                assertThatThrownBy(() -> future.get(200, TimeUnit.MILLISECONDS)).isInstanceOf(TimeoutException.class);
                return future;
            });

            // 3. 等第一笔提交后再查，刚获得后台权限的角色不能用于注册。
            assertThat(pending.get(5, TimeUnit.SECONDS)).isNull();
        }
    }

    /**
     * 批量目标数量为 1～100，重复、未知及非法主键均不得造成部分写入。
     */
    @Test
    void checksBatchBoundaries() throws Exception {
        Session operator = login(PHONE);
        jdbc.execute("""
                INSERT INTO sys_role(role_id,role_code,role_name)
                    SELECT x, CONCAT('test_',x), '测试' FROM SYSTEM_RANGE(1000,1100)
                """);
        List<String> ids = LongStream.range(1000, 1100).mapToObj(Long::toString).toList();
        String csv = String.join(",", ids);
        for (String invalid : List.of("", "1,1", "0", "-1", "01", "2,", "2,,3", "9223372036854775808", csv + ",1100")) {
            check(request(operator, "DELETE", ROOT + "?ids=" + invalid, null), 400);
            String body = mapper.writeValueAsString(Map.of("ids", invalid.split(",", -1), "status", 0));
            check(request(operator, "PUT", STATUS, body), 400);
        }
        for (String body : List.of(HIDE.replace("\"2\"", "2"), HIDE.replace(":0", ":true"),
                HIDE.replace(":0", ":2"), HIDE.replace(":0", ":\"0\""), "{\"ids\":[],\"status\":1}")) {
            check(request(operator, "PUT", STATUS, body), 400);
        }
        check(request(operator, "DELETE", ROOT, null), 400);
        check(request(operator, "DELETE", ROOT + "?ids=2,999", null), 404);
        check(request(operator, "PUT", STATUS, HIDE.replace("\"3\"", "\"999\"")), 404);
        assertThat(get(operator, ROOT + "/2").path("status").asInt()).isOne();
        write(operator, "PUT", STATUS, mapper.writeValueAsString(Map.of("ids", ids, "status", 0)));
        assertThat(get(operator, ROOT + "?keyword=test_&status=0").size()).isEqualTo(100);
        write(operator, "DELETE", ROOT + "?ids=" + csv, null);
        assertThat(get(operator, ROOT + "?keyword=test_").size()).isOne();
    }

    /**
     * 最后管理员必须经启用角色获得全部 ALL 授权，SELF 无法补齐缺项。
     */
    @Test
    void protectsLastAdminAndRollsBackWholeBatch() throws Exception {
        jdbc.update("INSERT INTO sys_user_role VALUES(?,1)", adminId);
        Session operator = login(ADMIN);
        Session reader = login(PHONE, readerId);
        Session admin = login(ADMIN, adminId);
        String path = ROOT + "/41";
        JsonNode original = get(operator, path);

        // 1. 分别尝试批量停用、单独停用和缩小范围，三次都应被拒绝。
        check(request(operator, "PUT", STATUS, HIDE.replace("\"3\"", "\"41\"")), 409, "LAST_ADMIN");
        check(request(operator, "PATCH", path, "{\"status\":0}"), 409, "LAST_ADMIN");
        check(request(operator, "PATCH", path, "{\"dataScope\":\"SELF\"}"), 409, "LAST_ADMIN");

        // 2. 每次只撤掉一项管理权限，同时改角色名，验证两处修改会一起回滚。
        assertThat(SecurityConst.RECOVERY_PERMISSIONS).hasSize(18);
        for (String code : SecurityConst.RECOVERY_PERMISSIONS) {
            List<String> remaining = jdbc.queryForList(
                    "SELECT permission_id FROM sys_permission WHERE permission_code<>?", String.class, code);
            String patch = grantBody(remaining, List.of()).replace("{", "{\"roleName\":\"尝试撤权\",");
            check(request(operator, "PATCH", path, patch), 409, "LAST_ADMIN");
        }

        // 3. 确认两个角色都没被改动，原来的登录也仍然可用。
        assertThat(get(operator, path)).isEqualTo(original);
        assertThat(get(operator, ROOT + "/2").path("status").asInt()).isOne();
        get(admin, "/me");
        get(reader, "/me");

        // 4. 模拟管理员账号在库里被停用。再建空角色也不能恢复管理能力。
        jdbc.update("UPDATE sys_user SET status=0 WHERE user_id=?", adminId);
        check(request(operator, "POST", ROOT, CREATE), 409, "LAST_ADMIN");
        assertThat(get(operator, ROOT + "?keyword=note_2").isEmpty()).isTrue();

        // 5. 失败日志应有 22 条，包含最初的 3 次、逐项撤权的 18 次和最后 1 次新增。
        await().untilAsserted(() -> assertThat(jdbc.queryForObject("""
                SELECT COUNT(*) FROM sys_operation_log WHERE user_id=? AND result=0 AND error_message='LAST_ADMIN'
                """, Integer.class, userId)).isEqualTo(22));
    }

    /**
     * 资料、同一集合及重复启用不注销，菜单或权限实质变更后重新登录读取最新授权树。
     */
    @Test
    void refreshesTreeAndRevokesOnlyAffectedSessions() throws Exception {
        Session operator = login(ADMIN);
        Session web = login(ADMIN, readerId);
        Session phone = login(PHONE, readerId);
        Session blog = login(BLOG, readerId);
        String path = ROOT + "/2";
        write(operator, "PATCH", path, EDIT);
        write(operator, "PATCH", path, GRANT);
        write(operator, "PUT", STATUS, HIDE.replace(":0", ":1"));
        assertThat(get(phone, "/me").at("/menus/0/children/0/children/0/menuId").stringValue()).isEqualTo("1012");
        write(operator, "PATCH", path, GRANT.replace("\"1012\"", ""));
        for (Session session : List.of(web, phone, blog)) {
            check(request(session, "GET", "/me", null), 401);
        }
        Session again = login(PHONE, readerId);
        JsonNode me = get(again, "/me");
        assertThat(me.path("menus").isEmpty()).isTrue();
        assertThat(me.at("/dataScopes/blog:article:update").asString()).isEqualTo("SELF");
        write(operator, "PATCH", path, grantBody(List.of("1"), List.of()));
        check(request(again, "GET", "/me", null), 401);
        assertThat(get(login(ADMIN, readerId), "/me").path("permissionCodes").toString()).isEqualTo("[\"admin:access\"]");
        get(operator, ROOT);
    }

    /**
     * 多角色合并仅扩大同一项操作的范围，停用及重新启用应分别刷新角色和范围。
     */
    @Test
    void mergesScopesAcrossActiveRoles() throws Exception {
        jdbc.update("INSERT INTO sys_user_role VALUES(?,3)", readerId);
        Session operator = login(PHONE);
        Session reader = login(ADMIN, readerId);
        String path = ROOT + "/3";
        String body = grantBody(List.of("12"), List.of()).replace("{", "{\"dataScope\":\"ALL\",");
        write(operator, "PATCH", path, body);
        write(operator, "PUT", STATUS, "{\"ids\":[\"3\"],\"status\":0}");
        assertThat(get(reader, "/me").at("/dataScopes/blog:article:update").asString()).isEqualTo("SELF");
        write(operator, "PATCH", path, "{\"status\":1}");
        check(request(reader, "GET", "/me", null), 401);
        Session enabled = login(PHONE, readerId);
        JsonNode me = get(enabled, "/me");
        assertThat(me.at("/dataScopes/blog:article:update").asString()).isEqualTo("ALL");
        assertThat(me.at("/dataScopes/blog:article:query").asString()).isEqualTo("SELF");
        write(operator, "PATCH", path, "{\"dataScope\":\"SELF\"}");
        check(request(enabled, "GET", "/me", null), 401);
        Session limited = login(ADMIN, readerId);
        assertThat(get(limited, "/me").at("/dataScopes/blog:article:update").asString()).isEqualTo("SELF");
        write(operator, "PUT", STATUS, HIDE);
        check(request(limited, "GET", "/me", null), 401);
        Session blog = login(BLOG, readerId);
        assertThat(get(blog, "/me").path("roleCodes").isEmpty()).isTrue();
        write(operator, "PUT", STATUS, HIDE.replace(":0", ":1"));
        check(request(blog, "GET", "/me", null), 401);
        assertThat(get(login(ADMIN, readerId), "/me").path("roleCodes").size()).isEqualTo(2);
    }

    /**
     * 仅删除已停用角色不注销，删除启用角色时撤销会话，三张关系表均清理。
     */
    @Test
    void deletesRelationsWithoutDeletingMasterData() throws Exception {
        jdbc.update("INSERT INTO sys_user_role VALUES(?,3)", readerId);
        Session operator = login(ADMIN);
        Session reader = login(PHONE, readerId);
        write(operator, "DELETE", ROOT + "?ids=3", null);
        get(reader, "/me");
        write(operator, "DELETE", ROOT + "?ids=2", null);
        check(request(reader, "GET", "/me", null), 401);
        for (String table : List.of("sys_role", "sys_user_role", "sys_role_permission", "sys_role_menu")) {
            assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM " + table + " WHERE role_id IN (2,3)",
                    Integer.class)).isZero();
        }
        assertThat(get(login(BLOG, readerId), "/me").path("roleCodes").isEmpty()).isTrue();
        assertThat(get(operator, "/admin/permissions?id=12").size()).isOne();
        assertThat(get(operator, "/admin/menus?id=1012").size()).isOne();
        assertThat(get(operator, ROOT + "/41").path("menuIds").isEmpty()).isFalse();
    }

    /**
     * 自撤授权的请求仍须记下实际操作者，省略的资料不应被记录为清空。
     */
    @Test
    void auditsSelfRevocation() throws Exception {
        Session operator = login(PHONE);
        write(operator, "PATCH", ROOT + "/1", GRANT);
        check(request(operator, "GET", ROOT, null), 401);
        await().untilAsserted(() -> assertThat(jdbc.queryForObject("""
                SELECT operation_data FROM sys_operation_log WHERE user_id=? AND target_id=1 AND result=1
                    AND operation_type='grant' AND permission_code='sys:role:grant'
                """, String.class, userId)).contains("\"permissionIds\":[\"12\",\"1\",\"10\"]", "\"menuIds\":[\"1012\"]")
                .doesNotContain("description", "roleName", "token"));
    }

    /**
     * 外层事务主动回滚以及删除被外键拦截时，全部关联和多端会话均保留。
     */
    @Test
    void rollbackKeepsRelationsAndSessions() throws Exception {
        Session operator = login(ADMIN);
        Session reader = login(PHONE, readerId);
        JsonNode before = get(operator, ROOT + "/2");
        transaction.executeWithoutResult(status -> {
            roles.batchUpdateStatus(List.of(2L), 0);
            assertThat(roles.getRoleById(2L).getStatus()).isZero();
            status.setRollbackOnly();
        });
        jdbc.update("INSERT INTO delete_guard VALUES(3)");
        check(request(operator, "DELETE", ROOT + "?ids=2,3", null), 400);
        assertThat(get(operator, ROOT + "/2")).isEqualTo(before);
        assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM sys_user_role WHERE user_id=? AND role_id=2",
                Integer.class, readerId)).isOne();
        get(reader, "/me");
    }

    /**
     * 等待恢复权限锁的批量写入不能沿用另一事务已撤销的必要权限。
     */
    @Test
    void checksAdminAfterConcurrentRevocation() throws Exception {
        Session operator = login(ADMIN);
        try (ExecutorService executor = Executors.newSingleThreadExecutor()) {
            Future<JsonNode> pending = transaction.execute(status -> {
                adminGuard.lockRecoveryPermissions();
                jdbc.update("DELETE FROM sys_role_permission WHERE role_id=41 AND permission_id=94");
                Future<JsonNode> future = executor.submit(() ->
                        check(request(operator, "PUT", STATUS, HIDE), 409, "LAST_ADMIN"));
                assertThatThrownBy(() -> future.get(200, TimeUnit.MILLISECONDS)).isInstanceOf(TimeoutException.class);
                return future;
            });
            pending.get(5, TimeUnit.SECONDS);
        }
        assertThat(get(operator, ROOT + "/2").path("status").asInt()).isOne();
    }

    /**
     * 字典或菜单先停用时，等待同一把锁的授权请求须重新检查启用状态。
     *
     * @param permission 是否停用权限，否时停用祖先菜单
     */
    @ParameterizedTest
    @ValueSource(booleans = {true, false})
    void rechecksConcurrentChanges(boolean permission) throws Exception {
        Session operator = login(ADMIN);
        String path = ROOT + "/3";
        JsonNode before = get(operator, path);
        try (ExecutorService executor = Executors.newSingleThreadExecutor()) {
            Future<JsonNode> pending = transaction.execute(status -> {
                if (permission) {
                    permissions.batchUpdateStatus(List.of(12L), 0);
                } else {
                    menus.batchUpdateStatus(List.of(110L), 0);
                }
                Future<JsonNode> future = executor.submit(() ->
                        check(request(operator, "PATCH", path, GRANT), 400, "BAD_REQUEST"));
                assertThatThrownBy(() -> future.get(200, TimeUnit.MILLISECONDS)).isInstanceOf(TimeoutException.class);
                return future;
            });
            pending.get(5, TimeUnit.SECONDS);
        }
        assertThat(get(login(ADMIN), path)).isEqualTo(before);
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
        return check(request(session, method, path, body), "POST".equals(method) ? 201 : 200, "OK").path("data");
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
