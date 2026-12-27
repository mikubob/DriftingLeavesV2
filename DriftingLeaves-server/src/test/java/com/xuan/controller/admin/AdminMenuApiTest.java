package com.xuan.controller.admin;

import com.xuan.dto.system.MenuUpdateDTO;
import com.xuan.service.system.IMenuService;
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
import tools.jackson.databind.node.ObjectNode;

import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.TimeoutException;
import java.util.concurrent.atomic.AtomicLong;
import java.util.stream.IntStream;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.awaitility.Awaitility.await;
import static org.mockito.Mockito.verifyNoInteractions;

/**
 * 通过真实 HTTP 登录管理网页和 Android，验证菜单维护、同级排序和账号授权树。
 */
@EnabledIfEnvironmentVariable(named = "TEST_REDIS_PORT", matches = "[0-9]+")
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT, properties = {
        "app.sites.blog-base-url=https://blog.test", "app.sites.admin-base-url=https://admin.test",
        "app.database-zone=Asia/Shanghai", "spring.cache.type=redis",
        "spring.mail.host=localhost", "app.mail-from=no-reply@example.test",
        "spring.data.redis.host=127.0.0.1", "spring.data.redis.port=${TEST_REDIS_PORT}",
        "spring.data.redis.password=", "spring.data.redis.database=0",
        "spring.datasource.url=jdbc:h2:mem:menus;MODE=MySQL", "spring.datasource.username=sa",
        "spring.datasource.driver-class-name=org.h2.Driver", "spring.datasource.password=",
        "spring.datasource.druid.validation-query=SELECT 1"
})
class AdminMenuApiTest {

    private static final String ADMIN = "https://admin.test";
    private static final String PHONE = "android";
    private static final String BLOG = "https://blog.test";
    private static final String COOKIE = "__Host-dl-admin-session=";
    private static final String BLOG_COOKIE = "__Host-dl-blog-session=";
    private static final String EXPECTED = "X-Expected-User-Id";
    private static final String ROOT = "/admin/menus";
    private static final String STATUS = ROOT + "/status";
    private static final String ORDER = ROOT + "/order";
    private static final String DIRECTORY = """
            {"parentId":null,"menuName":"目录","menuType":"D","routeName":"Notes","path":"/notes",
             "component":"Layout","icon":"folder","permissionId":null,"sortOrder":8,"isVisible":1,"keepAlive":0,"status":1}
            """;
    private static final String PAGE = """
            {"parentId":"1","menuName":" 笔记 ","menuType":"M","routeName":"Note","path":"/notes/list",
             "component":"content/article/index","icon":"document","permissionId":"1",
             "sortOrder":-1,"isVisible":1,"keepAlive":1,"status":1}
            """;
    private static final String BUTTON = """
            {"parentId":"2","menuName":"编辑","menuType":"B","routeName":null,"path":null,
             "component":null,"icon":null,"permissionId":"2","sortOrder":0,"isVisible":0,"keepAlive":0,"status":1}
            """;
    private static final String CREATE = createForm("note", PAGE);
    private static final String HIDE = "{\"ids\":[\"1\",\"4\"],\"status\":0}";
    private static final String ROOT_ORDER = "{\"parentId\":null,\"ids\":[\"5\",\"4\",\"1\"]}";
    private static final String CHILD_ORDER = "{\"parentId\":\"1\",\"ids\":[\"6\",\"2\"]}";
    private static final AtomicLong USER_IDS = new AtomicLong(25000);

    @LocalServerPort private int port;
    @Autowired private JdbcTemplate jdbc;
    @Autowired private StringRedisTemplate redis;
    @Autowired private IMenuService menus;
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
                CREATE TABLE sys_role_permission(role_id BIGINT, permission_id BIGINT);
                CREATE TABLE sys_role_menu(role_id BIGINT, menu_id BIGINT);
                CREATE TABLE sys_menu(menu_id BIGINT AUTO_INCREMENT PRIMARY KEY, parent_id BIGINT, menu_type CHAR, menu_code VARCHAR,
                    menu_name VARCHAR, route_name VARCHAR, path VARCHAR, component VARCHAR, icon VARCHAR,
                    permission_id BIGINT, sort_order INT, is_visible INT DEFAULT 1, keep_alive INT DEFAULT 0, status INT DEFAULT 1,
                    create_time TIMESTAMP DEFAULT '2026-10-01 08:30:00', update_time TIMESTAMP DEFAULT CURRENT_TIMESTAMP);
                CREATE UNIQUE INDEX uk_menu_code ON sys_menu(menu_code);
                CREATE UNIQUE INDEX uk_menu_path ON sys_menu(path);
                CREATE UNIQUE INDEX uk_menu_route_name ON sys_menu(route_name);
                CREATE TABLE delete_guard(id BIGINT REFERENCES sys_menu(menu_id));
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
     * 操作者和管理员使用不同角色，另一账号获授菜单但缺少按钮权限。
     */
    @BeforeEach
    void prepare() {
        redis.delete(redis.keys("drifting-leaves:rate-limit:*AuthController*"));
        jdbc.execute("""
                DELETE FROM delete_guard;
                DELETE FROM sys_role_menu;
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
                INSERT INTO sys_role_permission VALUES(42,1),(42,2),(43,1);
                INSERT INTO sys_menu(menu_id,parent_id,menu_code,menu_name,menu_type,route_name,path,component,
                    permission_id,sort_order,is_visible,status) VALUES
                    (1,null,'root','内容','D','Root','/root','Layout',null,10,1,1),
                    (2,1,'list','列表','M','List','/list','content/article/index',1,2,1,1),
                    (3,2,'edit','修改','B',null,null,null,2,0,0,1),
                    (4,null,'tools','工具','D','Tools','/tools','Layout',null,10,1,1),
                    (5,null,'hidden','停用','D','Hidden','/hidden','Layout',null,10,0,0),
                    (6,1,'read','阅读','M','Read','/read','content/tag/index',1,2,0,0);
                INSERT INTO sys_role_menu VALUES(42,1),(42,2),(42,3),(42,4),(42,6),(43,1),(43,2),(43,3);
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
     * 新增比编辑多提交一个固定编码。
     *
     * @param code 新菜单编码
     * @param form 待修改的菜单表单
     * @return 包含菜单编码的新增表单
     */
    private static String createForm(String code, String form) {
        return "{\"menuCode\":\"" + code + "\"," + form.substring(1);
    }

    /**
     * 两种终端通过相同的六个入口维护完整菜单。
     *
     * @param client 登录终端
     */
    @ParameterizedTest
    @ValueSource(strings = {ADMIN, PHONE})
    void managesMenus(String client) throws Exception {
        Session session = login(client);
        JsonNode tree = get(session, ROOT);
        assertThat(tree.size()).isEqualTo(3);
        assertThat(tree.at("/0/menuId").stringValue()).isEqualTo("1");
        assertThat(tree.at("/0/createTime").asString()).isEqualTo("2026-10-01 08:30");
        assertThat(tree.at("/0/children/0/menuId").stringValue()).isEqualTo("2");
        assertThat(tree.at("/0/children/0/children/0/permissionCode").asString()).isEqualTo("ext:note:save");
        assertThat(tree.at("/0/children/1/status").asInt()).isZero();
        assertThat(tree.at("/2/isVisible").asInt()).isZero();
        assertThat(get(session, ROOT + "?id=999").isEmpty()).isTrue();
        JsonNode one = get(session, ROOT + "?id=2");
        assertThat(one.size()).isOne();
        assertThat(one.at("/0/parentId").stringValue()).isEqualTo("1");
        assertThat(one.at("/0/children").isEmpty()).isTrue();

        // 1. 保存结果只有菜单资料，新增节点不自动授予角色。
        JsonNode created = write(session, "POST", ROOT, CREATE);
        String id = created.path("menuId").stringValue();
        assertThat(id).matches("[1-9][0-9]{0,18}");
        assertThat(created.path("menuName").asString()).isEqualTo("笔记");
        assertThat(created.path("permissionId").stringValue()).isEqualTo("1");
        assertThat(created.has("permissionCode")).isFalse();
        assertThat(created.has("children")).isFalse();
        assertThat(created.path("updateTime").asString()).matches("[0-9]{4}-[0-9]{2}-[0-9]{2} [0-9]{2}:[0-9]{2}");
        assertThat(get(session, ROOT).at("/0/children/0/menuId").asString()).isEqualTo(id);
        assertThat(get(session, "/me").path("menus").toString()).doesNotContain("\"menuCode\":\"note\"");
        JsonNode updated = write(session, "PUT", ROOT + "/" + id, DIRECTORY.replace("\"folder\"", "null"));
        assertThat(updated.path("menuCode").asString()).isEqualTo("note");
        assertThat(updated.path("parentId").isNull()).isTrue();
        assertThat(updated.path("permissionId").isNull()).isTrue();
        assertThat(updated.path("icon").isNull()).isTrue();
        assertThat(updated.path("createTime")).isEqualTo(created.path("createTime"));
        assertThat(updated.has("children")).isFalse();
        assertThat(write(session, "DELETE", ROOT + "?ids=" + id, null).isNull()).isTrue();

        // 2. 维护树保留停用节点，同级排序包含隐藏项。
        assertThat(write(session, "PUT", STATUS, HIDE).isNull()).isTrue();
        assertThat(get(session, ROOT).at("/0/status").asInt()).isZero();
        assertThat(write(session, "PUT", ORDER, ROOT_ORDER).isNull()).isTrue();
        assertThat(write(session, "PUT", ORDER, CHILD_ORDER).isNull()).isTrue();
        JsonNode sorted = get(session, ROOT);
        assertThat(sorted.at("/0/menuId").asString()).isEqualTo("5");
        assertThat(sorted.at("/0/sortOrder").asInt()).isZero();
        assertThat(sorted.at("/2/sortOrder").asInt()).isEqualTo(2);
        assertThat(sorted.at("/2/children/0/menuId").asString()).isEqualTo("6");
        assertThat(sorted.at("/2/children/1/sortOrder").asInt()).isOne();

        // 3. 清理两个角色的叶子菜单关联，权限字典和角色操作权限仍在。
        write(session, "DELETE", ROOT + "?ids=3,6", null);
        assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM sys_role_menu WHERE menu_id IN (3,6)",
                Integer.class)).isZero();
        assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM sys_role_permission WHERE permission_id=2",
                Integer.class)).isOne();
        assertThat(get(session, "/me").path("permissionCodes").toString()).contains("ext:note:save");
        await().untilAsserted(() -> assertThat(jdbc.queryForObject("""
                SELECT operation_data FROM sys_operation_log WHERE user_id=? AND operation_type='batch-sort-order'
                    AND operation_target='sys:menu' AND permission_code='sys:menu:update' AND result=1
                    AND operation_data LIKE '%"6","2"%'
                """, String.class, userId)).contains("\"parentId\":1", "\"count\":2"));
    }

    /**
     * 菜单修改跨端即时生效，隐藏按钮保留，缺少权限的节点和停用上级下的整条分支不返回。
     */
    @Test
    void refreshesGrantedTreeWithoutChangingPermissions() throws Exception {
        Session web = login(ADMIN);
        Session phone = login(PHONE);
        Session reader = login(PHONE, readerId);
        JsonNode before = get(phone, "/me");
        assertThat(before.at("/menus/0/children/0/children/0/isVisible").asInt()).isZero();
        assertThat(get(reader, "/me").at("/menus/0/children/0/children").isEmpty()).isTrue();
        write(web, "PUT", STATUS, HIDE);
        JsonNode hidden = get(phone, "/me");
        assertThat(hidden.path("menus").isEmpty()).isTrue();
        assertThat(hidden.path("permissionCodes")).isEqualTo(before.path("permissionCodes"));
        assertThat(get(phone, ROOT).at("/0/children/0/status").asInt()).isOne();
        write(web, "PUT", STATUS, HIDE.replace(":0", ":1"));
        write(phone, "PUT", ORDER, ROOT_ORDER);
        assertThat(get(web, "/me").at("/menus/0/menuId").asString()).isEqualTo("4");
        write(web, "PUT", ROOT + "/2", PAGE.replace("\"permissionId\":\"1\"", "\"permissionId\":\"2\""));
        assertThat(get(reader, "/me").at("/menus/0/children").isEmpty()).isTrue();
        assertThat(get(phone, "/me").at("/menus/1/children/0/menuName").asString()).isEqualTo("笔记");
        write(phone, "DELETE", ROOT + "?ids=3", null);
        assertThat(get(web, "/me").at("/menus/1/children/0/children").isEmpty()).isTrue();
        assertThat(get(web, "/me").path("permissionCodes")).isEqualTo(before.path("permissionCodes"));
    }

    /**
     * 完整表单必须包含所有可空列，ID、开关、排序值和文本严格区分 JSON 类型。
     */
    @Test
    void validatesCompleteForm() throws Exception {
        Session session = login(ADMIN);
        for (String id : List.of("0", "01", "9223372036854775808")) {
            check(request(session, "GET", ROOT + "?id=" + id, null), 400);
            check(request(session, "PUT", ROOT + "/" + id, PAGE), 400);
        }
        check(request(session, "PUT", ROOT + "/999", PAGE), 404);
        check(request(session, "PUT", ROOT + "/2", CREATE), 400);
        check(request(session, "POST", ROOT, PAGE), 400);
        for (String key : List.of("parentId", "menuName", "menuType", "routeName", "path", "component", "icon",
                "permissionId", "sortOrder", "isVisible", "keepAlive", "status")) {
            ObjectNode body = (ObjectNode) mapper.readTree(PAGE);
            body.remove(key);
            check(request(session, "PUT", ROOT + "/2", body.toString()), 400);
        }
        for (String invalid : List.of(CREATE.replace("\"note\"", "123"), CREATE.replace("\"note\"", "\"bad code\""),
                CREATE.replace(" 笔记 ", " "), CREATE.replace(" 笔记 ", "长".repeat(65)), CREATE.replace("\"M\"", "\"X\""),
                CREATE.replace("\"1\"", "1"), CREATE.replace("\"1\"", "\"01\""), CREATE.replace(":-1", ":2.5"),
                CREATE.replace(":-1", ":\"2\""), CREATE.replace(":1}", ":true}"), CREATE.replace(":1}", ":2}"),
                CREATE.replace("isVisible\":1", "isVisible\":2"), CREATE.replace("keepAlive\":1", "keepAlive\":-1"),
                CREATE.replace("Note", "1Note"), CREATE.replace("/notes/list", "//outside"),
                CREATE.replace("/notes/list", "https://other.test"), CREATE.replace("document", "unknown"),
                CREATE.replace("content/article/index", "unknown/index"), CREATE.replace("content/article/index", "Layout"))) {
            check(request(session, "POST", ROOT, invalid), 400);
        }
    }

    /**
     * 三个唯一索引分别定位冲突字段，更新失败时保留旧资料。
     */
    @Test
    void reportsUniqueConflicts() throws Exception {
        Session session = login(PHONE);
        for (Map.Entry<String, String> entry : Map.of(
                "menuCode", createForm("list", PAGE),
                "routeName", CREATE.replace("Note", "List"),
                "path", CREATE.replace("/notes/list", "/list")).entrySet()) {
            JsonNode result = check(request(session, "POST", ROOT, entry.getValue()), 409, "UNIQUE_CONFLICT");
            assertThat(result.at("/errors/0/field").asString()).isEqualTo(entry.getKey());
        }
        check(request(session, "PUT", ROOT + "/2", PAGE.replace("/notes/list", "/read")), 409, "UNIQUE_CONFLICT");
        assertThat(get(session, ROOT + "?id=2").at("/0/routeName").asString()).isEqualTo("List");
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
     * 逐个撤销操作权限和后台入口，缺少任何一项必须拒绝访问。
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
                new Operation("PUT", ROOT + "/4", DIRECTORY, "update"),
                new Operation("PUT", STATUS, HIDE, "update"),
                new Operation("PUT", ORDER, ROOT_ORDER, "update"),
                new Operation("DELETE", ROOT + "?ids=4", null, "delete"));
        for (Operation op : operations) {
            if (!"GET".equals(op.method())) {
                check(authenticated(session, op.method(), op.path(), op.body()), 400);
                check(request(session, op.method(), op.path(), op.body()).setHeader(EXPECTED, "1"),
                        409, "SESSION_ACCOUNT_CHANGED");
            }
            jdbc.update("UPDATE sys_permission SET status=CASE WHEN permission_code=? THEN 0 ELSE 1 END",
                    "sys:menu:" + op.permission());
            check(request(session, op.method(), op.path(), op.body()), 403, "FORBIDDEN");
        }
        jdbc.update("UPDATE sys_permission SET status=CASE WHEN permission_code='admin:access' THEN 0 ELSE 1 END");
        for (Operation op : operations) {
            check(request(session, op.method(), op.path(), op.body()), 403);
        }
        check(builder(ROOT), 401);
        assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM sys_operation_log WHERE user_id=?",
                Integer.class, adminId)).isZero();
    }

    /**
     * 博客会话和跨端混用的凭据不能访问后台菜单。
     */
    @Test
    void isolatesClients() throws Exception {
        Session web = login(ADMIN);
        Session phone = login(PHONE);
        Session blog = login(BLOG);
        check(request(blog, "GET", ROOT, null), 403);
        check(builder(ROOT).header("Authorization", "Bearer " + web.token()), 401);
        check(builder(ROOT).header("Origin", ADMIN).header("Cookie", COOKIE + phone.token()), 401);
        check(request(phone, "GET", ROOT, null).header("Cookie", COOKIE + web.token()), 403);
    }

    /**
     * 核对三类菜单各自的路由、权限、父级、缓存和可见性。
     */
    @Test
    void checksNodeTypesAndReferences() throws Exception {
        Session session = login(ADMIN);
        for (String invalid : List.of(DIRECTORY.replace("permissionId\":null", "permissionId\":\"1\""),
                DIRECTORY.replace("Layout", "content/tag/index"), DIRECTORY.replace("keepAlive\":0", "keepAlive\":1"),
                DIRECTORY.replace("parentId\":null", "parentId\":\"2\""), PAGE.replace("\"Note\"", "null"),
                PAGE.replace("\"/notes/list\"", "null"), PAGE.replace("\"content/article/index\"", "null"),
                PAGE.replace("permissionId\":\"1\"", "permissionId\":null"), parent(PAGE, "2"), parent(PAGE, "3"),
                parent(BUTTON, null), parent(BUTTON, "1"), parent(BUTTON, "3"),
                BUTTON.replace("isVisible\":0", "isVisible\":1"), BUTTON.replace("keepAlive\":0", "keepAlive\":1"),
                BUTTON.replace("routeName\":null", "routeName\":\"Add\""), BUTTON.replace("path\":null", "path\":\"/add\""),
                BUTTON.replace("component\":null", "component\":\"Layout\""),
                BUTTON.replace("permissionId\":\"2\"", "permissionId\":null"))) {
            check(request(session, "POST", ROOT, createForm("bad", invalid)), 400);
        }
        check(request(session, "POST", ROOT, createForm("bad", parent(PAGE, "999"))), 404);
        check(request(session, "POST", ROOT, CREATE.replace("permissionId\":\"1\"", "permissionId\":\"999\"")), 404);
        JsonNode page = write(session, "POST", ROOT, createForm("note", parent(PAGE, null)));
        String id = page.path("menuId").stringValue();
        JsonNode button = write(session, "POST", ROOT, createForm("note:edit", parent(BUTTON, id)));
        assertThat(button.path("parentId").stringValue()).isEqualTo(id);
        JsonNode moved = write(session, "PUT", ROOT + "/6", BUTTON);
        assertThat(moved.path("routeName").isNull()).isTrue();
        assertThat(moved.path("component").isNull()).isTrue();
        assertThat(moved.path("path").isNull()).isTrue();
    }

    /**
     * 目录移动先检查整条父链，变更类型不能破坏已有子节点。
     */
    @Test
    void rejectsCyclesAndIncompatibleChildren() throws Exception {
        Session session = login(PHONE);
        write(session, "PUT", ROOT + "/4", parent(DIRECTORY, "1"));
        write(session, "PUT", ROOT + "/5", parent(DIRECTORY.replace("Notes", "Leaf")
                .replace("/notes", "/leaf"), "4"));
        JsonNode before = get(session, ROOT);
        for (String id : List.of("1", "4", "5")) {
            check(request(session, "PUT", ROOT + "/1", parent(DIRECTORY, id)), 409);
        }
        check(request(session, "PUT", ROOT + "/1", parent(PAGE, null)), 409);
        check(request(session, "PUT", ROOT + "/2", DIRECTORY), 409);
        assertThat(get(session, ROOT)).isEqualTo(before);
    }

    /**
     * 按同一表单切换父节点，根级显式传 null。
     *
     * @param form 待修改的菜单表单
     * @param parentId 父菜单 ID，根级传 null
     * @return 切换父节点后的菜单表单
     */
    private String parent(String form, String parentId) {
        ObjectNode body = (ObjectNode) mapper.readTree(form);
        body.put("parentId", parentId);
        return body.toString();
    }

    /**
     * 非叶子、缺失记录和重复 ID 均整批拒绝，数据库删除异常还须回滚先清理的角色关联。
     */
    @Test
    void validatesAndRollsBackBatches() throws Exception {
        Session session = login(ADMIN);
        JsonNode before = get(session, ROOT);
        for (String ids : List.of("", "0", "1,1", "01", "2,", "1,,2", "-1", "9223372036854775808")) {
            check(request(session, "DELETE", ROOT + "?ids=" + ids, null), 400);
            String body = mapper.writeValueAsString(Map.of("ids", ids.split(",", -1), "status", 0));
            check(request(session, "PUT", STATUS, body), 400);
        }
        check(request(session, "PUT", STATUS, HIDE.replace("\"4\"", "\"999\"")), 404);
        check(request(session, "DELETE", ROOT + "?ids=3,999", null), 404);
        check(request(session, "DELETE", ROOT + "?ids=3,2", null), 409);
        check(request(session, "DELETE", ROOT + "?ids=4,1", null), 409);
        jdbc.update("INSERT INTO delete_guard VALUES(6)");
        check(request(session, "DELETE", ROOT + "?ids=3,6", null), 400);
        assertThat(get(session, ROOT)).isEqualTo(before);
        assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM sys_role_menu WHERE menu_id IN (3,6)",
                Integer.class)).isEqualTo(3);
    }

    /**
     * 同级排序拒绝漏项、多项、重复、跨级、错误类型和省略父级。
     */
    @Test
    void rejectsIncompleteOrders() throws Exception {
        Session session = login(PHONE);
        JsonNode before = get(session, ROOT);
        for (String invalid : List.of(ROOT_ORDER.replace("\"parentId\":null,", ""),
                ROOT_ORDER.replace("null", "0"), ROOT_ORDER.replace("\"5\",", ""),
                CHILD_ORDER.replace("\"6\"", "\"2\""), CHILD_ORDER.replace("\"6\"", "\"4\""),
                CHILD_ORDER.replace("\"6\"", "6"), CHILD_ORDER.replace("\"6\"", "\"6\",\"7\""),
                CHILD_ORDER.replace("\"6\",\"2\"", ""), CHILD_ORDER.replace("\"1\"", "\"01\""))) {
            check(request(session, "PUT", ORDER, invalid), 400);
        }
        check(request(session, "PUT", ORDER, CHILD_ORDER.replace("\"1\"", "\"999\"")), 404);
        assertThat(get(session, ROOT)).isEqualTo(before);
    }

    /**
     * 超过 100 项的完整排序不截断，普通启停和删除仍限制 100 项。
     */
    @Test
    void reordersLargeGroup() throws Exception {
        Session web = login(ADMIN);
        Session phone = login(PHONE);
        jdbc.update("""
                INSERT INTO sys_menu(menu_id,parent_id,menu_type,menu_code,menu_name,permission_id,sort_order,is_visible,status)
                SELECT x,4,'M',concat('page',x),'页面',1,9,mod(x,2),mod(x,2) FROM system_range(100,200)
                """);
        List<String> ids = IntStream.rangeClosed(100, 200).mapToObj(String::valueOf).toList();
        check(request(web, "DELETE", ROOT + "?ids=" + String.join(",", ids), null), 400);
        check(request(web, "PUT", STATUS, mapper.writeValueAsString(Map.of("ids", ids, "status", 0))), 400);
        for (List<String> order : List.of(ids, ids.reversed())) {
            write(phone, "PUT", ORDER, mapper.writeValueAsString(Map.of("parentId", "4", "ids", order)));
            JsonNode children = get(web, ROOT).at("/1/children");
            assertThat(children.size()).isEqualTo(101);
            for (int i = 0; i < order.size(); i++) {
                assertThat(children.get(i).path("menuId").stringValue()).isEqualTo(order.get(i));
                assertThat(children.get(i).path("sortOrder").asInt()).isEqualTo(i);
            }
        }
        List<String> batch = ids.subList(0, 100);
        write(web, "PUT", STATUS, mapper.writeValueAsString(Map.of("ids", batch, "status", 1)));
        write(phone, "DELETE", ROOT + "?ids=" + String.join(",", batch), null);
        assertThat(get(web, ROOT).at("/1/children").size()).isOne();
    }

    /**
     * B01 删除权限仍检查隐藏或停用菜单。删除按钮不影响权限，解除最后引用后才能删除字典项。
     */
    @Test
    void protectsPermissionUntilLastReferenceIsRemoved() throws Exception {
        Session session = login(ADMIN);
        String permission = "/admin/permissions?ids=2";
        write(session, "PUT", STATUS, "{\"ids\":[\"3\"],\"status\":0}");
        check(request(session, "DELETE", permission, null), 409);
        write(session, "DELETE", ROOT + "?ids=3", null);
        assertThat(get(session, "/me").path("permissionCodes").toString()).contains("ext:note:save");
        write(session, "DELETE", permission, null);
        check(request(session, "GET", ROOT, null), 401);
        check(request(login(PHONE), "POST", ROOT, createForm("new", BUTTON)), 404);
    }

    /**
     * 逐项回存建表脚本生成的目录、页面和按钮，防止组件、图标与初始化数据脱节。
     */
    @Test
    void acceptsSeedMenus() throws Exception {
        String sql = new ClassPathResource("sql/drifting_leaves_v2.sql").getContentAsString(StandardCharsets.UTF_8);
        jdbc.execute("""
                DELETE FROM sys_role_menu;
                DELETE FROM sys_menu;
                DELETE FROM sys_role_permission;
                DELETE FROM sys_permission;
                INSERT INTO sys_permission SELECT * FROM seed_permission;
                UPDATE sys_permission SET permission_id=permission_id-1000;
                INSERT INTO sys_role_permission SELECT 42, permission_id FROM sys_permission;
                """);
        int start = sql.indexOf("INSERT INTO sys_menu ");
        int end = sql.indexOf(';', sql.indexOf("FROM sys_permission p", start));
        jdbc.execute(sql.substring(start, end));
        Session session = login(ADMIN);
        List<JsonNode> pending = new ArrayList<>();
        get(session, ROOT).forEach(pending::add);
        assertThat(pending).hasSize(5);
        for (int i = 0; i < pending.size(); i++) {
            ObjectNode node = (ObjectNode) pending.get(i);
            node.path("children").forEach(pending::add);
            String menuId = node.remove("menuId").stringValue();
            for (String field : List.of("children", "permissionCode", "createTime", "updateTime", "menuCode")) {
                node.remove(field);
            }
            JsonNode saved = write(session, "PUT", ROOT + "/" + menuId, node.toString());
            assertThat(saved.path("menuId").stringValue()).isEqualTo(menuId);
        }
        assertThat(pending).hasSize(jdbc.queryForObject("SELECT COUNT(*) FROM sys_menu", Integer.class));
    }

    /**
     * 删除父级的事务先取得锁，等待中的新增必须重新核对父级，不能创建孤立页面。
     */
    @Test
    void rechecksParentAfterConcurrentDelete() throws Exception {
        Session session = login(ADMIN);
        try (ExecutorService executor = Executors.newSingleThreadExecutor()) {
            Future<JsonNode> pending = transaction.execute(status -> {
                menus.batchDeleteMenus(List.of(4L));
                Future<JsonNode> future = executor.submit(() ->
                        check(request(session, "POST", ROOT, parent(CREATE, "4")),
                                404, "NOT_FOUND"));
                assertThatThrownBy(() -> future.get(200, TimeUnit.MILLISECONDS)).isInstanceOf(TimeoutException.class);
                return future;
            });
            pending.get(5, TimeUnit.SECONDS);
        }
        assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM sys_menu WHERE parent_id=4", Integer.class)).isZero();
    }

    /**
     * 先移动一个目录，另一个事务必须按提交后的父链识别反向移动形成的环。
     */
    @Test
    void serializesConcurrentMoves() throws Exception {
        Session session = login(ADMIN);
        try (ExecutorService executor = Executors.newSingleThreadExecutor()) {
            Future<JsonNode> pending = transaction.execute(status -> {
                menus.updateMenu(4L, mapper.readValue(parent(DIRECTORY, "1"), MenuUpdateDTO.class));
                Future<JsonNode> future = executor.submit(() ->
                        check(request(session, "PUT", ROOT + "/1",
                                parent(DIRECTORY.replace("Notes", "Other").replace("/notes", "/other"), "4")), 409, "CONFLICT"));
                assertThatThrownBy(() -> future.get(200, TimeUnit.MILLISECONDS)).isInstanceOf(TimeoutException.class);
                return future;
            });
            pending.get(5, TimeUnit.SECONDS);
        }
        assertThat(get(session, ROOT + "?id=1").at("/0/parentId").isNull()).isTrue();
    }

    /**
     * 菜单修改尚未提交时并发删除新引用的权限，字典服务须等待并重新核对引用。
     */
    @Test
    void serializesPermissionDeletion() throws Exception {
        Session session = login(ADMIN);
        jdbc.update("INSERT INTO sys_permission(permission_id,permission_code,status) VALUES(7,'ext:note:new',0)");
        try (ExecutorService executor = Executors.newSingleThreadExecutor()) {
            Future<JsonNode> pending = transaction.execute(status -> {
                menus.updateMenu(3L, mapper.readValue(BUTTON.replace("permissionId\":\"2\"", "permissionId\":\"7\""),
                        MenuUpdateDTO.class));
                Future<JsonNode> future = executor.submit(() ->
                        check(request(session, "DELETE", "/admin/permissions?ids=7", null),
                                409, "CONFLICT"));
                assertThatThrownBy(() -> future.get(200, TimeUnit.MILLISECONDS)).isInstanceOf(TimeoutException.class);
                return future;
            });
            pending.get(5, TimeUnit.SECONDS);
        }
        assertThat(get(session, ROOT + "?id=3").at("/0/permissionCode").asString()).isEqualTo("ext:note:new");
        assertThat(get(session, "/me").at("/menus/0/children/0/children").isEmpty()).isTrue();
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
