package com.xuan.controller.admin;

import com.xuan.constant.SecurityConst;
import com.xuan.exception.AuthException;
import com.xuan.security.SaTokenAuthorization;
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
import java.util.concurrent.atomic.AtomicLong;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.awaitility.Awaitility.await;
import static org.mockito.Mockito.verifyNoInteractions;

/**
 * 通过真实 HTTP 登录管理网页和 Android，验证权限字典、管理员保护和会话失效。
 */
@EnabledIfEnvironmentVariable(named = "TEST_REDIS_PORT", matches = "[0-9]+")
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT, properties = {
        "app.sites.blog-base-url=https://blog.test", "app.sites.admin-base-url=https://admin.test",
        "app.database-zone=Asia/Shanghai", "spring.cache.type=redis",
        "spring.mail.host=localhost", "app.mail-from=no-reply@example.test",
        "spring.data.redis.host=127.0.0.1", "spring.data.redis.port=${TEST_REDIS_PORT}",
        "spring.data.redis.password=", "spring.data.redis.database=0",
        "spring.datasource.url=jdbc:h2:mem:permissions;MODE=MySQL", "spring.datasource.username=sa",
        "spring.datasource.driver-class-name=org.h2.Driver", "spring.datasource.password=",
        "spring.datasource.druid.validation-query=SELECT 1"
})
class AdminPermissionApiTest {

    private static final String ADMIN = "https://admin.test";
    private static final String PHONE = "android";
    private static final String BLOG = "https://blog.test";
    private static final String COOKIE = "__Host-dl-admin-session=";
    private static final String BLOG_COOKIE = "__Host-dl-blog-session=";
    private static final String EXPECTED = "X-Expected-User-Id";
    private static final String ROOT = "/admin/permissions";
    private static final String STATUS = ROOT + "/status";
    private static final String CREATE = """
            {"permissionCode":"ext:note:readOwn","permissionName":" 私有笔记 ","module":"ext","description":" 用途 ","status":1}
            """;
    private static final String EDIT = """
            {"permissionName":"笔记查询","module":"notes","description":null,"status":0}
            """;
    private static final String HIDE = """
            {"ids":["1","2"],"status":0}
            """;
    private static final AtomicLong USER_IDS = new AtomicLong(15000);

    @LocalServerPort private int port;
    @Autowired private JdbcTemplate jdbc;
    @Autowired private SaTokenAuthorization saTokenAuthorization;
    @Autowired private StringRedisTemplate redis;
    @Autowired private IPermissionService permissions;
    @Autowired private TransactionTemplate transaction;
    @Autowired private JsonMapper mapper;
    @MockitoBean private JavaMailSender sender;
    private final HttpClient http = HttpClient.newBuilder().version(HttpClient.Version.HTTP_1_1).build();
    private final long userId = USER_IDS.addAndGet(3);
    private final long readerId = userId + 1;
    private final long adminId = userId + 2;

    /**
     * 仅取初始化脚本的权限字典数据，使用独立账号和错开的主键验证保护规则。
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
                CREATE TABLE sys_role(role_id BIGINT PRIMARY KEY, role_code VARCHAR UNIQUE, data_scope VARCHAR, status INT);
                CREATE TABLE sys_user_role(user_id BIGINT, role_id BIGINT);
                CREATE TABLE sys_permission(permission_id BIGINT AUTO_INCREMENT PRIMARY KEY,
                    permission_code VARCHAR(100), permission_name VARCHAR(64), module VARCHAR(32),
                    description VARCHAR(255), status INT DEFAULT 1, create_time TIMESTAMP(3) DEFAULT '2026-10-01 08:30:00',
                    update_time TIMESTAMP(3) DEFAULT CURRENT_TIMESTAMP);
                CREATE UNIQUE INDEX uk_permission_code ON sys_permission(permission_code);
                CREATE TABLE delete_guard(id BIGINT REFERENCES sys_permission(permission_id));
                CREATE TABLE sys_role_permission(role_id BIGINT, permission_id BIGINT);
                CREATE TABLE sys_role_menu(role_id BIGINT, menu_id BIGINT);
                CREATE TABLE sys_menu(menu_id BIGINT, parent_id BIGINT, menu_type CHAR, menu_code VARCHAR,
                    menu_name VARCHAR, route_name VARCHAR, path VARCHAR, component VARCHAR, icon VARCHAR,
                    permission_id BIGINT, sort_order INT, is_visible INT, keep_alive INT DEFAULT 0, status INT,
                    create_time TIMESTAMP DEFAULT '2026-10-01 08:30:00', update_time TIMESTAMP DEFAULT CURRENT_TIMESTAMP);
                CREATE TABLE sys_operation_log(log_id BIGINT AUTO_INCREMENT PRIMARY KEY, user_id BIGINT,
                    operation_target VARCHAR, operation_type VARCHAR, target_id BIGINT, permission_code VARCHAR,
                    operation_data VARCHAR, result INT, error_message VARCHAR, ip_address VARCHAR, operation_time TIMESTAMP);
                INSERT INTO sys_role VALUES(41,'maintainer_7','ALL',1),(42,'operator','SELF',1),(43,'reader','SELF',1);
                """);
        String sql = new ClassPathResource("sql/drifting_leaves_v2.sql").getContentAsString(StandardCharsets.UTF_8);
        int start = sql.indexOf("INSERT INTO sys_permission ");
        jdbc.execute(sql.substring(start, sql.indexOf(';', start)));
        jdbc.update("UPDATE sys_permission SET permission_id=permission_id+1000");
        jdbc.execute("CREATE TABLE seed_permission AS SELECT * FROM sys_permission");
    }

    /**
     * 操作者与受保护的管理员使用不同角色，另设一个只获授权限的账号。
     */
    @BeforeEach
    void prepare() {
        redis.delete(redis.keys("drifting-leaves:rate-limit:*AuthController*"));
        jdbc.execute("""
                DELETE FROM delete_guard;
                DELETE FROM sys_menu;
                DELETE FROM sys_role_permission;
                DELETE FROM sys_user_role;
                DELETE FROM sys_user;
                UPDATE sys_role SET status=1, data_scope='ALL' WHERE role_id=41;
                DELETE FROM sys_permission;
                INSERT INTO sys_permission SELECT * FROM seed_permission;
                INSERT INTO sys_role_permission SELECT 41, permission_id FROM sys_permission;
                INSERT INTO sys_role_permission SELECT 42, permission_id FROM sys_permission;
                INSERT INTO sys_role_permission SELECT 43, permission_id FROM sys_permission
                    WHERE permission_code='admin:access';
                INSERT INTO sys_permission(permission_id,permission_code,permission_name,module)
                    VALUES(1,'ext:note:edit','编辑_笔记','ext'),(2,'ext:note:save','保存笔记','ext');
                INSERT INTO sys_role_permission VALUES(43,1);
                """);
        String hash = new BCryptPasswordEncoder(4).encode("test1234");
        for (long id : List.of(userId, readerId, adminId)) {
            jdbc.update("INSERT INTO sys_user(user_id,username,nickname,password_hash,status) VALUES(?,?,?,?,1)",
                    id, "user" + id, "测试账号", hash);
        }
        jdbc.update("INSERT INTO sys_user_role VALUES(?,42),(?,43),(?,41)", userId, readerId, adminId);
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
     * 逐码核对原始种子与保护边界，权限主键已错开，扩展权限不参与。
     */
    @Test
    void matchesSeedPermissions() {
        // 1. 从初始化脚本读出权限码，逐项核对防删清单，避免数量相同但内容有误。
        List<String> seeds = jdbc.queryForList("SELECT permission_code FROM seed_permission", String.class);
        assertThat(SecurityConst.FIXED_PERMISSIONS).hasSize(86).containsExactlyInAnyOrderElementsOf(seeds);

        // 2. 单独列出管理所需的权限，防止误把删除用户等操作也设成必需项。
        assertThat(SecurityConst.RECOVERY_PERMISSIONS).containsExactlyInAnyOrder(
                "admin:access", "sys:user:query", "sys:user:create", "sys:user:update", "sys:user:assignRole",
                "sys:role:query", "sys:role:create", "sys:role:update", "sys:role:delete", "sys:role:grant",
                "sys:menu:query", "sys:menu:create", "sys:menu:update", "sys:menu:delete",
                "sys:permission:query", "sys:permission:create", "sys:permission:update", "sys:permission:delete");

        // 3. 注册允许的权限和管理必需权限不能重叠，两组都要能在字典里找到。
        assertThat(SecurityConst.REGISTRATION_PERMISSIONS).hasSize(7)
                .doesNotContainAnyElementsOf(SecurityConst.RECOVERY_PERMISSIONS);
        assertThat(seeds).containsAll(SecurityConst.RECOVERY_PERMISSIONS)
                .containsAll(SecurityConst.REGISTRATION_PERMISSIONS);
    }

    /**
     * 配置留空时，即使存在安全的同名角色也不能自动选用。
     *
     * @param roles 测试使用的角色服务
     */
    @Test
    void leavesRegistrationClosedByDefault(@Autowired IRoleService roles) {
        transaction.executeWithoutResult(status -> {
            jdbc.update("INSERT INTO sys_role VALUES(90,'member','SELF',1)");
            assertThat(roles.selectRegistrationRole()).isNull();
            status.setRollbackOnly();
        });
    }

    /**
     * 内置权限按码防删。必需项被直接移除时，其他授权写入也不能按残缺字典放行。
     */
    @Test
    void rejectsIncompleteRecoveryDictionary() throws Exception {
        AdminTestSession operator = login(ADMIN);

        // 1. 内置权限不能删。和扩展权限一起删时，扩展权限也要保留。
        check(request(operator, "DELETE", ROOT + "?ids=" + idOf("blog:message:deleteOwn"), null), 409);
        check(request(operator, "DELETE", ROOT + "?ids=2," + idOf("sys:role:grant"), null), 409, "LAST_ADMIN");
        assertThat(idOf("ext:note:save")).isEqualTo("2");

        // 2. 直接从字典移除一项，模拟数据缺失。即使修改其他权限也要被拦住。
        jdbc.update("DELETE FROM sys_permission WHERE permission_code='sys:role:grant'");
        check(request(operator, "POST", ROOT, CREATE), 409, "LAST_ADMIN");
        check(request(operator, "PUT", STATUS, HIDE), 409, "LAST_ADMIN");
        assertThat(get(operator, ROOT + "?module=ext&status=1").size()).isEqualTo(2);
    }

    /**
     * 入口缺失时 HTTP 鉴权会先拒绝请求，直接核验事务保护仍能独立拒绝残缺字典。
     *
     * @param empty 是否清空整个字典
     */
    @ParameterizedTest
    @ValueSource(booleans = {false, true})
    void rejectsMissingEntryOrEmptyDictionary(boolean empty) {
        transaction.executeWithoutResult(status -> {
            if (empty) {
                jdbc.update("DELETE FROM sys_permission");
            } else {
                jdbc.update("DELETE FROM sys_permission WHERE permission_code='admin:access'");
            }
            assertThatThrownBy(saTokenAuthorization::checkLastAdmin)
                    .isInstanceOfSatisfying(AuthException.class,
                            error -> assertThat(error.getCode()).isEqualTo(AuthException.Code.LAST_ADMIN));
            status.setRollbackOnly();
        });
    }

    /**
     * 必需项停用时禁止无关写入，允许同一批操作重新启用并恢复完整授权。
     */
    @Test
    void allowsRepairOnlyWhenRecoveryIsComplete() throws Exception {
        AdminTestSession operator = login(ADMIN);
        String id = idOf("sys:role:grant");

        // 1. 模拟管理权限已被停用，验证无关的批量修改会回滚。
        jdbc.update("UPDATE sys_permission SET status=0 WHERE permission_id=?", id);
        check(request(operator, "PUT", STATUS, HIDE), 409, "LAST_ADMIN");
        assertThat(get(operator, ROOT + "?module=ext&status=1").size()).isEqualTo(2);

        // 2. 重新启用缺少的那一项后，管理员权限恢复完整，这次应允许提交。
        write(operator, "PUT", STATUS, mapper.writeValueAsString(Map.of("ids", List.of(id), "status", 1)));
        assertThat(jdbc.queryForObject("SELECT status FROM sys_permission WHERE permission_id=?", Integer.class, id))
                .isOne();
    }

    /**
     * 验证两端共用的列表、创建、完整编辑、批量启停及删除。
     *
     * @param client 登录终端
     */
    @ParameterizedTest
    @ValueSource(strings = {ADMIN, PHONE})
    void managesPermissions(String client) throws Exception {
        AdminTestSession session = login(client);
        JsonNode original = get(session, ROOT + "?module=ext");
        assertThat(original.size()).isEqualTo(2);
        assertThat(original.at("/0/permissionId").stringValue()).isEqualTo("1");
        assertThat(original.at("/1/permissionId").stringValue()).isEqualTo("2");
        assertThat(original.at("/0/createTime").asString()).isEqualTo("2026-10-01 08:30");
        assertThat(get(session, ROOT + "?keyword=_").size()).isOne();
        assertThat(get(session, ROOT + "?keyword=%25").isEmpty()).isTrue();
        assertThat(get(session, ROOT + "?id=999").isEmpty()).isTrue();

        // 1. 字典项单独创建，不自动授予任一角色。
        JsonNode created = write(session, "POST", ROOT, CREATE);
        String id = created.path("permissionId").stringValue();
        assertThat(id).matches("[1-9][0-9]{0,18}");
        assertThat(created.path("permissionName").asString()).isEqualTo("私有笔记");
        assertThat(created.path("description").asString()).isEqualTo("用途");
        assertThat(created.path("updateTime").asString()).matches("[0-9]{4}-[0-9]{2}-[0-9]{2} [0-9]{2}:[0-9]{2}");
        assertThat(get(session, ROOT + "?keyword=readOwn&module=ext&status=1&id=" + id).get(0)).isEqualTo(created);
        assertThat(get(session, ROOT + "?keyword=笔记&status=0").isEmpty()).isTrue();
        assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM sys_role_permission WHERE permission_id=?",
                Integer.class, id)).isZero();

        // 2. 编辑保留权限码，清空说明，按新资料和状态查询。
        JsonNode updated = write(session, "PUT", ROOT + "/" + id, EDIT);
        assertThat(updated.path("permissionCode")).isEqualTo(created.path("permissionCode"));
        assertThat(updated.path("createTime")).isEqualTo(created.path("createTime"));
        assertThat(updated.path("description").isNull()).isTrue();
        assertThat(get(session, ROOT + "?module=notes&keyword=查询&status=0").get(0)).isEqualTo(updated);
        assertThat(write(session, "PUT", STATUS, HIDE).isNull()).isTrue();
        assertThat(get(session, ROOT + "?module=ext&status=0").size()).isEqualTo(2);
        write(session, "PUT", STATUS, HIDE.replace(":0", ":1"));
        assertThat(get(session, ROOT + "?status=0").size()).isOne();

        // 3. 查询串支持单删、批删，日志记录完整的批量目标。
        assertThat(write(session, "DELETE", ROOT + "?ids=" + id, null).isNull()).isTrue();
        assertThat(write(session, "DELETE", ROOT + "?ids=2,1", null).isNull()).isTrue();
        assertThat(get(session, ROOT + "?module=ext").isEmpty()).isTrue();
        assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM sys_role_permission WHERE permission_id=1",
                Integer.class)).isZero();
        await().untilAsserted(() -> assertThat(jdbc.queryForObject("""
                SELECT operation_data FROM sys_operation_log WHERE user_id=? AND operation_type='batch-delete'
                    AND operation_target='sys:permission' AND permission_code='sys:permission:delete' AND result=1
                """, String.class, userId)).contains("\"ids\":[\"2\",\"1\"]", "\"count\":2"));
    }

    /**
     * 逐个撤销操作权限和后台入口，缺少任何一项必须拒绝访问。
     *
     * @param client 登录终端
     */
    @ParameterizedTest
    @ValueSource(strings = {ADMIN, PHONE})
    void checksEntryOperationAndExpectedAccount(String client) throws Exception {
        AdminTestSession session = login(client, adminId);
        List<AdminTestOperation> operations = List.of(
                new AdminTestOperation("GET", ROOT, null, "query"),
                new AdminTestOperation("POST", ROOT, CREATE, "create"),
                new AdminTestOperation("PUT", ROOT + "/1", EDIT, "update"),
                new AdminTestOperation("PUT", STATUS, HIDE, "update"),
                new AdminTestOperation("DELETE", ROOT + "?ids=1", null, "delete"));
        for (AdminTestOperation op : operations) {
            if (!"GET".equals(op.getMethod())) {
                check(authenticated(session, op.getMethod(), op.getPath(), op.getBody()), 400);
                check(request(session, op.getMethod(), op.getPath(), op.getBody()).setHeader(EXPECTED, "1"),
                        409, "SESSION_ACCOUNT_CHANGED");
            }
            jdbc.update("UPDATE sys_permission SET status=CASE WHEN permission_code=? THEN 0 ELSE 1 END",
                    "sys:permission:" + op.getPermission());
            check(request(session, op.getMethod(), op.getPath(), op.getBody()), 403, "FORBIDDEN");
        }
        jdbc.update("UPDATE sys_permission SET status=CASE WHEN permission_code='admin:access' THEN 0 ELSE 1 END");
        for (AdminTestOperation op : operations) {
            check(request(session, op.getMethod(), op.getPath(), op.getBody()), 403);
        }
        check(builder(ROOT), 401);
        assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM sys_operation_log WHERE user_id=?",
                Integer.class, adminId)).isZero();
    }

    /**
     * 博客会话和跨端混用的凭据不能访问后台字典。
     */
    @Test
    void isolatesClients() throws Exception {
        AdminTestSession web = login(ADMIN);
        AdminTestSession phone = login(PHONE);
        AdminTestSession blog = login(BLOG);
        check(request(blog, "GET", ROOT, null), 403);
        check(builder(ROOT).header("Authorization", "Bearer " + web.getToken()), 401);
        check(builder(ROOT).header("Origin", ADMIN).header("Cookie", COOKIE + phone.getToken()), 401);
        check(request(phone, "GET", ROOT, null).header("Cookie", COOKIE + web.getToken()), 403);
    }

    /**
     * 拒绝修改权限码、重复创建、非法格式和不完整的表单。
     */
    @Test
    void validatesFormsAndUniqueIndex() throws Exception {
        AdminTestSession session = login(ADMIN);
        check(request(session, "PUT", ROOT + "/1", CREATE), 400);
        check(request(session, "PUT", ROOT + "/01", EDIT), 400);
        check(request(session, "PUT", ROOT + "/999", EDIT), 404);
        for (String code : List.of("x", "a:b", "a:b:c:d", "a::x", "a:b:*", "a:b:读", "a:b:" + "x".repeat(97))) {
            check(request(session, "POST", ROOT, CREATE.replace("ext:note:readOwn", code)), 400);
        }
        for (String body : List.of(EDIT.replace("笔记查询", " "), EDIT.replace("笔记查询", "a".repeat(65)),
                EDIT.replace("notes", ""), EDIT.replace("notes", "m".repeat(33)), EDIT.replace("\"notes\"", "true"),
                EDIT.replace("null", "\"" + "a".repeat(256) + "\""), EDIT.replace("\"description\":null,", ""),
                EDIT.replace(",\"status\":0", ""), EDIT.replace(":0", ":1.5"), EDIT.replace(":0", ":\"1\""),
                EDIT.replace(":0", ":2"), EDIT.replace("null", "42"))) {
            check(request(session, "PUT", ROOT + "/1", body), 400);
        }
        for (String query : List.of("id=0", "id=01", "id=9223372036854775808", "status=2", "module=中文")) {
            check(request(session, "GET", ROOT + "?" + query, null), 400);
        }
        JsonNode duplicate = check(request(session, "POST", ROOT, CREATE.replace("ext:note:readOwn", "admin:access")),
                409, "UNIQUE_CONFLICT");
        assertThat(duplicate.at("/errors/0/field").asString()).isEqualTo("permissionCode");
        assertThat(get(session, ROOT + "?id=1").at("/0/permissionCode").asString()).isEqualTo("ext:note:edit");
    }

    /**
     * 校验查询串与 JSON 批量边界，缺失目标、受保护权限和停用菜单引用都不得造成部分写入。
     */
    @Test
    void validatesBatchBeforeWriting() throws Exception {
        AdminTestSession session = login(PHONE);
        String many = String.join(",", java.util.stream.LongStream.rangeClosed(1, 101)
                .mapToObj(Long::toString).toList());
        for (String ids : List.of("", "0", "1,1", "01", "2,", "1,,2", "-1", "9223372036854775808", many)) {
            check(request(session, "DELETE", ROOT + "?ids=" + ids, null), 400);
            String body = mapper.writeValueAsString(Map.of("ids", ids.split(",", -1), "status", 0));
            check(request(session, "PUT", STATUS, body), 400);
        }
        for (String body : List.of(HIDE.replace("\"1\"", "1"), HIDE.replace(":0", ":true"),
                HIDE.replace(":0", ":2"), HIDE.replace(":0", ":\"0\""), "{\"ids\":[],\"status\":1}")) {
            check(request(session, "PUT", STATUS, body), 400);
        }
        check(request(session, "DELETE", ROOT, null), 400);
        check(request(session, "DELETE", ROOT + "?ids=1,999", null), 404);
        check(request(session, "PUT", STATUS, HIDE.replace("\"2\"", "\"999\"")), 404);
        check(request(session, "DELETE", ROOT + "?ids=1," + idOf("blog:message:deleteOwn"), null), 409);
        jdbc.update("INSERT INTO sys_menu(menu_id,permission_id,status) VALUES(10,2,0)");
        check(request(session, "DELETE", ROOT + "?ids=1,2", null), 409);
        assertThat(get(session, ROOT + "?module=ext&status=1").size()).isEqualTo(2);
        assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM sys_role_permission WHERE permission_id=1",
                Integer.class)).isOne();
    }

    /**
     * 对入口及全部必要权限逐项模拟撤权，整批回滚时保留资料、原授权和登录态。
     */
    @Test
    void protectsRequiredGrantsAndRollsBack() throws Exception {
        AdminTestSession session = login(ADMIN);
        AdminTestSession reader = login(PHONE, readerId);
        String entry = idOf("admin:access");
        JsonNode before = get(session, ROOT + "?id=" + entry);
        check(request(session, "PUT", ROOT + "/" + entry, EDIT), 409, "LAST_ADMIN");
        check(request(session, "PUT", ROOT + "/" + idOf("sys:user:assignRole"), EDIT), 409, "LAST_ADMIN");
        assertThat(get(session, ROOT + "?id=" + entry)).isEqualTo(before);
        assertThat(SecurityConst.RECOVERY_PERMISSIONS).hasSize(18);
        for (String code : SecurityConst.RECOVERY_PERMISSIONS) {
            check(request(session, "PUT", STATUS, HIDE.replace("\"2\"", "\"" + idOf(code) + "\"")), 409, "LAST_ADMIN");
        }
        assertThat(get(session, ROOT + "?status=0").isEmpty()).isTrue();
        get(reader, "/me");
        await().untilAsserted(() -> assertThat(jdbc.queryForObject("""
                SELECT COUNT(*) FROM sys_operation_log WHERE user_id=? AND result=0 AND error_message='LAST_ADMIN'
                """, Integer.class, userId)).isEqualTo(20));
    }

    /**
     * 即使操作者有另一角色授予的同名权限，仍要逐账号核对 ALL 范围。
     */
    @Test
    void checksDatabaseInsteadOfCachedGrants() throws Exception {
        AdminTestSession session = login(PHONE);
        jdbc.update("UPDATE sys_role SET data_scope='SELF' WHERE role_id=41");
        check(request(session, "PUT", STATUS, HIDE), 409, "LAST_ADMIN");
        jdbc.update("UPDATE sys_role SET data_scope='ALL', status=0 WHERE role_id=41");
        check(request(session, "PUT", STATUS, HIDE), 409, "LAST_ADMIN");
        jdbc.update("UPDATE sys_role SET status=1");
        jdbc.update("UPDATE sys_user SET status=0 WHERE user_id=?", adminId);
        check(request(session, "PUT", STATUS, HIDE), 409, "LAST_ADMIN");
        jdbc.update("UPDATE sys_user SET status=1");
        jdbc.update("INSERT INTO sys_user_role VALUES(?,42)", adminId);
        jdbc.update("DELETE FROM sys_role_permission WHERE role_id=41 AND permission_id=?", idOf("sys:role:grant"));
        check(request(session, "DELETE", ROOT + "?ids=1", null), 409, "LAST_ADMIN");
        assertThat(get(session, ROOT + "?module=ext&status=1").size()).isEqualTo(2);
        assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM sys_role_permission WHERE permission_id=1",
                Integer.class)).isOne();
    }

    /**
     * 根据权限码查询当前测试库中的权限ID。
     *
     * @param code 权限码
     * @return 权限 ID 的字符串形式
     */
    private String idOf(String code) {
        return jdbc.queryForObject("SELECT permission_id FROM sys_permission WHERE permission_code=?", String.class, code);
    }

    /**
     * 修改资料和重复启用不影响会话，启停及删除在提交后同时注销受影响账号的多端会话。
     */
    @Test
    void revokesOnlyChangedGrants() throws Exception {
        AdminTestSession operator = login(ADMIN);
        AdminTestSession web = login(ADMIN, readerId);
        AdminTestSession phone = login(PHONE, readerId);
        write(operator, "PUT", ROOT + "/1", EDIT.replace(":0", ":1"));
        write(operator, "PUT", STATUS, HIDE.replace(":0", ":1"));
        get(web, "/me");
        get(phone, "/me");

        write(operator, "PUT", ROOT + "/1", EDIT);
        check(request(web, "GET", "/me", null), 401);
        check(request(phone, "GET", "/me", null), 401);
        AdminTestSession disabled = login(PHONE, readerId);
        assertThat(get(disabled, "/me").path("permissionCodes").toString()).doesNotContain("ext:note:edit");
        write(operator, "PUT", STATUS, HIDE.replace(":0", ":1"));
        check(request(disabled, "GET", "/me", null), 401);
        AdminTestSession enabled = login(ADMIN, readerId);
        assertThat(get(enabled, "/me").path("permissionCodes").toString()).contains("ext:note:edit");
        write(operator, "DELETE", ROOT + "?ids=1", null);
        check(request(enabled, "GET", "/me", null), 401);
        get(operator, ROOT);
    }

    /**
     * 同一批中已停用的权限不应导致无关账号退出，停用角色也不产生有效授权。
     */
    @Test
    void excludesUnchangedAndInactiveGrants() throws Exception {
        jdbc.update("UPDATE sys_permission SET status=0 WHERE permission_id=1");
        jdbc.execute("""
                INSERT INTO sys_role VALUES(44,'inactive','ALL',0);
                INSERT INTO sys_role_permission VALUES(44,2);
                """);
        jdbc.update("INSERT INTO sys_user_role VALUES(?,44)", readerId);
        AdminTestSession operator = login(ADMIN);
        AdminTestSession reader = login(PHONE, readerId);
        write(operator, "PUT", STATUS, HIDE);
        write(operator, "DELETE", ROOT + "?ids=1,2", null);
        get(reader, "/me");
        assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM sys_role_permission WHERE permission_id IN (1,2)",
                Integer.class)).isZero();
    }

    /**
     * 操作者停用自己获授的非必要权限后，原令牌失效，审计仍能定位本人。
     */
    @Test
    void auditsSelfRevocation() throws Exception {
        AdminTestSession session = login(PHONE);
        String id = idOf("sys:user:delete");
        write(session, "PUT", STATUS, "{\"ids\":[\"" + id + "\"],\"status\":0}");
        check(request(session, "GET", ROOT, null), 401);
        await().untilAsserted(() -> assertThat(jdbc.queryForObject("""
                SELECT COUNT(*) FROM sys_operation_log WHERE user_id=? AND target_id=? AND result=1
                    AND permission_code='sys:permission:update'
                """, Integer.class, userId, id)).isOne());
    }

    /** 重复保存原值应回显同一权限，若在更新前已被另一事务删除则返回 404。 */
    @Test
    void distinguishesUnchangedPermissionFromConcurrentDeletion() throws Exception {
        AdminTestSession operator = login(ADMIN);
        jdbc.update("""
                INSERT INTO sys_permission(permission_id,permission_code,permission_name,module)
                VALUES(802,'ext:note:other','并发删除','ext')
                """);
        String path = ROOT + "/802";
        write(operator, "PUT", path, EDIT);
        assertThat(write(operator, "PUT", path, EDIT).path("permissionId").stringValue()).isEqualTo("802");
        jdbc.execute("CREATE TRIGGER delete_permission_before_update BEFORE UPDATE ON sys_permission CALL \""
                + ConcurrentDeleteTrigger.class.getName() + "\"");
        try {
            check(request(operator, "PUT", path, EDIT), 404, "NOT_FOUND");
        } finally {
            jdbc.execute("DROP TRIGGER delete_permission_before_update");
        }
    }

    /**
     * 核对后另一个事务先删除第二个权限，当前请求返回 404，保留第一项及其关联和会话。
     */
    @Test
    void rollsBackConcurrentPermissionDeletion() throws Exception {
        AdminTestSession operator = login(ADMIN);
        AdminTestSession reader = login(PHONE, readerId);
        jdbc.update("""
                INSERT INTO sys_permission(permission_id,permission_code,permission_name,module)
                VALUES(802,'ext:note:other','并发删除','ext')
                """);
        jdbc.execute("CREATE TRIGGER delete_permission_before_batch BEFORE DELETE ON sys_permission CALL \""
                + ConcurrentDeleteTrigger.class.getName() + "\"");
        try {
            check(request(operator, "DELETE", ROOT + "?ids=1,802", null), 404, "NOT_FOUND");
            assertThat(jdbc.queryForList("SELECT permission_id FROM sys_permission WHERE permission_id IN (1,802)",
                    Long.class)).containsExactly(1L);
            assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM sys_role_permission WHERE role_id=43 AND permission_id=1",
                    Integer.class)).isOne();
            get(reader, "/me");
        } finally {
            jdbc.execute("DROP TRIGGER delete_permission_before_batch");
        }
    }

    /**
     * 外层事务主动回滚和关系删除后的数据库异常均不应误注销。
     */
    @Test
    void rollbackKeepsSessionsAndRelations() throws Exception {
        AdminTestSession operator = login(ADMIN);
        AdminTestSession reader = login(PHONE, readerId);
        transaction.executeWithoutResult(status -> {
            permissions.batchUpdatePermissionStatus(List.of(1L), 0);
            assertThat(jdbc.queryForObject("SELECT status FROM sys_permission WHERE permission_id=1",
                    Integer.class)).isZero();
            status.setRollbackOnly();
        });
        jdbc.update("INSERT INTO delete_guard VALUES(2)");
        check(request(operator, "DELETE", ROOT + "?ids=1,2", null), 400);
        assertThat(get(operator, ROOT + "?module=ext&status=1").size()).isEqualTo(2);
        assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM sys_role_permission WHERE permission_id=1",
                Integer.class)).isOne();
        get(reader, "/me");
    }

    /**
     * 唯一提供完整授权的角色停用后，字典修改应整批回滚。
     */
    @Test
    void rejectsChangesAfterAdminDisabled() throws Exception {
        AdminTestSession session = login(ADMIN);
        jdbc.update("UPDATE sys_role SET status=0 WHERE role_id=41");
        check(request(session, "PUT", STATUS, HIDE), 409, "LAST_ADMIN");
        assertThat(get(session, ROOT + "?module=ext&status=1").size()).isEqualTo(2);
    }

    /**
     * 从独立 Redis 读取图形码答案，通过登录接口取得当前终端凭据。
     *
     * @param client 站点来源或移动端标记
     * @return 登录响应中的账号 ID 和会话凭据
     */
    private AdminTestSession login(String client) throws Exception {
        return login(client, userId);
    }

    /**
     * 指定账号登录，核对变更只影响获授对应权限的用户。
     *
     * @param client 站点来源或移动端标记
     * @param userId 测试账号 ID
     * @return 登录成功后的终端会话
     */
    private AdminTestSession login(String client, long userId) throws Exception {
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
    private HttpRequest.Builder request(AdminTestSession session, String method, String path, String body) {
        HttpRequest.Builder request = authenticated(session, method, path, body);
        return "GET".equals(method) ? request : request.header(EXPECTED, session.getAccountId());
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
