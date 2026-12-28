package com.xuan.controller.admin;

import com.xuan.annotation.OperationLog;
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
import org.springframework.mail.javamail.JavaMailSender;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.transaction.support.TransactionTemplate;
import org.springframework.web.method.HandlerMethod;
import org.springframework.web.servlet.mvc.method.annotation.RequestMappingHandlerMapping;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.concurrent.atomic.AtomicLong;
import java.util.stream.Collectors;
import java.util.stream.LongStream;

import static org.assertj.core.api.Assertions.assertThat;
import static org.awaitility.Awaitility.await;

/**
 * 通过真实 HTTP 登录管理网页和 Android，验证操作日志查询、清理和异步审计。
 */
@EnabledIfEnvironmentVariable(named = "TEST_REDIS_PORT", matches = "[0-9]+")
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT, properties = {
        "app.sites.blog-base-url=https://blog.test", "app.sites.admin-base-url=https://admin.test",
        "app.registration-role-code=member", "app.database-zone=Asia/Shanghai", "spring.cache.type=redis",
        "spring.mail.host=localhost", "app.mail-from=no-reply@example.test",
        "spring.data.redis.host=127.0.0.1", "spring.data.redis.port=${TEST_REDIS_PORT}",
        "spring.data.redis.password=", "spring.data.redis.database=0",
        "spring.datasource.url=jdbc:h2:mem:logs;MODE=MySQL", "spring.datasource.username=sa",
        "spring.datasource.driver-class-name=org.h2.Driver", "spring.datasource.password=",
        "spring.datasource.druid.validation-query=SELECT 1"
})
class AdminLogApiTest {

    private static final String ADMIN = "https://admin.test";
    private static final String PHONE = "android";
    private static final String BLOG = "https://blog.test";
    private static final String COOKIE = "__Host-dl-admin-session=";
    private static final String BLOG_COOKIE = "__Host-dl-blog-session=";
    private static final String EXPECTED = "X-Expected-User-Id";
    private static final String ROOT = "/admin/logs";
    private static final String TYPES = ROOT + "/types";
    private static final String DELETE = ROOT + "?ids=";
    private static final AtomicLong USERS = new AtomicLong(58000);
    private static final String FIRST = "2026-12-27 00:00";
    private static final String LAST = "2026-12-27 00:01";

    @LocalServerPort private int port;
    @Autowired private JdbcTemplate jdbc;
    @Autowired private StringRedisTemplate redis;
    @Autowired private TransactionTemplate transaction;
    @Autowired private JsonMapper mapper;
    @MockitoBean private JavaMailSender sender;
    private final HttpClient http = HttpClient.newBuilder().version(HttpClient.Version.HTTP_1_1).build();
    private final long userId = USERS.incrementAndGet();

    /**
     * 复用角色测试的授权种子，另加一张用于阻止清理的临时引用表。
     *
     * @param jdbc 日志测试专用内存库
     */
    @BeforeAll
    static void createTables(@Autowired JdbcTemplate jdbc) throws Exception {
        AdminRoleApiTest.createTables(jdbc);
        jdbc.execute("CREATE TABLE log_guard(id BIGINT REFERENCES sys_operation_log(log_id))");
    }

    /**
     * 每个用例使用单独的操作者，按权限码分配入口、查询和清理权限。
     */
    @BeforeEach
    void prepare() {
        redis.delete(redis.keys("drifting-leaves:rate-limit:*AuthController*"));
        redis.delete(redis.keys("drifting-leaves:rate-limit:auth:*"));
        jdbc.execute("""
                DELETE FROM log_guard; DELETE FROM sys_operation_log;
                DELETE FROM sys_user_role; DELETE FROM sys_role_permission; DELETE FROM sys_role;
                UPDATE sys_permission SET status=1;
                INSERT INTO sys_role(role_id,role_code,role_name,data_scope) VALUES
                    (1,'audit','日志管理','ALL'),(2,'self','本人','SELF');
                INSERT INTO sys_role_permission SELECT 1,permission_id FROM sys_permission
                    WHERE permission_code IN ('admin:access','sys:log:query','sys:log:delete');
                """);
        jdbc.update("INSERT INTO sys_user(user_id,username,nickname,password_hash,status) VALUES(?,?,?,?,1)",
                userId, "user" + userId, "日志管理", new BCryptPasswordEncoder(4).encode("test1234"));
        jdbc.update("INSERT INTO sys_user_role VALUES(?,1),(?,2)", userId, userId);
        jdbc.update("""
                INSERT INTO sys_operation_log(log_id,user_id,operation_target,operation_type,target_id,
                    permission_code,operation_data,result,error_message,ip_address,operation_time) VALUES
                (7,?,'sys:user','revoke-mobile',96,'sys:user:update','{}',0,'HTTP_404','127.0.0.1','2026-12-27 00:00:00.000'),
                (8,?,'sys:user','revoke-all',96,'sys:user:update','{}',1,NULL,'127.0.0.1','2026-12-27 00:00:00.000'),
                (9,NULL,'sys:user','batch-delete',NULL,'sys:user:delete',
                    '{"ids":["96","97"],"operatorId":"97","count":2}',1,NULL,'::1','2026-12-27 00:01:00.000')
                """, userId, userId);
    }

    /**
     * 关闭当前测试使用的 HTTP 客户端。
     */
    @AfterEach
    void close() {
        http.close();
    }

    /**
     * 两端均能查看所有类型及已删除账号的操作，列表和详情严格区分返回字段。
     *
     * @param client 登录终端
     */
    @ParameterizedTest
    @ValueSource(strings = {ADMIN, PHONE})
    void readsTypesAndHistory(String client) throws Exception {
        AdminTestSession session = login(client);
        List<String> codes = new ArrayList<>();
        for (JsonNode type : get(session, TYPES)) {
            assertThat(type.size()).isEqualTo(2);
            assertThat(type.path("label").stringValue()).isNotBlank();
            codes.add(type.path("code").stringValue());
        }
        assertThat(codes).containsExactlyInAnyOrder("create", "update", "grant", "email-change-code",
                "revoke-mobile", "revoke-all", "delete", "status", "sort-order", "batch-status",
                "batch-delete", "batch-sort-order");

        JsonNode row = get(session, ROOT + "?operationType=batch-delete&operationTarget=sys:user").at("/records/0");
        assertThat(row.size()).isEqualTo(11);
        assertThat(row.path("logId").stringValue()).isEqualTo("9");
        assertThat(row.path("userId").isNull()).isTrue();
        assertThat(row.path("targetId").isNull()).isTrue();
        assertThat(row.path("selectedCount").stringValue()).isEqualTo("2");
        assertThat(row.path("operationTime").stringValue()).isEqualTo(LAST);
        assertThat(row.has("operationData")).isFalse();
        JsonNode detail = get(session, ROOT + "/9");
        assertThat(detail.size()).isEqualTo(11);
        assertThat(detail.has("selectedCount")).isFalse();
        assertThat(detail.path("operationData")).isEqualTo(mapper.readTree("""
                {"ids":["96","97"],"count":"2","operatorId":"97"}
                """));
        assertThat(detail.path("userId").isNull()).isTrue();
        check(request(session, "GET", ROOT + "/6"), 404, "NOT_FOUND");
    }

    /**
     * 所有条件取交集，数据库在上海时区，起点计入、终点排除，同毫秒按 ID 倒序。
     */
    @Test
    void filtersAndPaginates() throws Exception {
        AdminTestSession session = login(ADMIN);
        String range = "?begin=" + FIRST + "&end=" + LAST;
        String query = range + "&userId=" + userId + "&targetId=96&operationType=revoke-mobile&operationTarget=sys:user&result=0";
        JsonNode page = get(session, ROOT + query);
        assertThat(page.path("total").stringValue()).isEqualTo("1");
        assertThat(page.at("/records/0")).isEqualTo(mapper.readTree("""
                {"logId":"7","userId":"%d","operationType":"revoke-mobile","operationTarget":"sys:user",
                 "targetId":"96","permissionCode":"sys:user:update","selectedCount":null,"result":0,
                 "errorMessage":"HTTP_404","ipAddress":"127.0.0.1","operationTime":"%s"}
                """.formatted(userId, FIRST)));
        for (String change : List.of("userId=1", "targetId=9", "operationType=history", "operationTarget=sys:menu", "result=1")) {
            String filter = change.substring(0, change.indexOf('='));
            String noMatch = query.replaceFirst(filter + "=[^&]+", change);
            assertThat(get(session, ROOT + noMatch).path("records").isEmpty()).as(change).isTrue();
        }
        JsonNode first = get(session, ROOT + range + "&pageSize=1");
        assertThat(first.path("totalPages").stringValue()).isEqualTo("2");
        assertThat(first.at("/records/0/logId").stringValue()).isEqualTo("8");
        assertThat(get(session, ROOT + range + "&pageSize=1&page=2").at("/records/0/logId").stringValue()).isEqualTo("7");
        assertThat(get(session, ROOT + range + "&pageSize=100&page=100000").path("records").isEmpty()).isTrue();
        assertThat(get(session, ROOT + "?end=" + FIRST).path("total").stringValue()).isEqualTo("0");
        assertThat(get(session, ROOT + "?begin=" + LAST + "&operationTarget=sys:user").path("total").stringValue()).isEqualTo("1");

        // 只显示到分钟，数据库仍按毫秒筛选和排序，不能漏掉结束前的最后一毫秒。
        jdbc.update("UPDATE sys_operation_log SET operation_time='2026-12-27 00:00:59.999' WHERE log_id=7");
        JsonNode records = get(session, ROOT + range).path("records");
        assertThat(records.size()).isEqualTo(2);
        assertThat(records.at("/0/logId").stringValue()).isEqualTo("7");
        assertThat(records.at("/0/operationTime").stringValue()).isEqualTo(FIRST);
    }

    /**
     * 分页、ID、精确匹配码、结果和时间格式错误时不能退化成无条件查询。
     */
    @Test
    void rejectsInvalidQueries() throws Exception {
        AdminTestSession session = login(PHONE);
        for (String query : List.of("page=0", "page=100001", "pageSize=0", "pageSize=101", "userId=01",
                "targetId=9223372036854775808", "operationType=" + "a".repeat(33), "operationTarget=" + "x".repeat(101),
                "operationType=%25", "operationTarget=", "result=2", "result=01", "result=", "begin=2026-12-26",
                "end=2026-02-29 00:00", "end=2026-12-26 25:00", "begin=2026-12-26T16:00:00.000Z",
                "begin=", "begin=" + FIRST + "&end=" + FIRST, "begin=" + LAST + "&end=" + FIRST)) {
            check(request(session, "GET", ROOT + "?" + query), 400);
        }
        for (String id : List.of("0", "-1", "01", "9223372036854775808")) {
            check(request(session, "GET", ROOT + "/" + id), 400);
        }
    }

    /**
     * 默认每页十条，超过前端安全整数范围的日志和目标 ID 必须精确查询、回显和删除。
     */
    @Test
    void keepsLargeIdsAcrossPages() throws Exception {
        AdminTestSession session = login(ADMIN);
        jdbc.update("""
                INSERT INTO sys_operation_log(log_id,user_id,operation_target,operation_type,target_id,result,operation_time)
                SELECT 9007199254740992+x,?,'sys:role','history',9007199254740992+x,1,CURRENT_TIMESTAMP
                FROM SYSTEM_RANGE(1,11)
                """, userId);
        String query = ROOT + "?operationType=history";
        assertThat(get(session, query).path("records").size()).isEqualTo(10);
        String id = "9007199254740993";
        JsonNode last = get(session, query + "&page=2").at("/records/0");
        assertThat(last.path("logId").stringValue()).isEqualTo(id);
        assertThat(last.path("targetId").stringValue()).isEqualTo(id);
        assertThat(get(session, query + "&targetId=" + id).at("/records/0")).isEqualTo(last);
        check(request(session, "DELETE", DELETE + id), 200);
        check(request(session, "GET", ROOT + "/" + id), 404);
        assertThat(get(session, query).path("total").stringValue()).isEqualTo("10");
    }

    /**
     * 实际撤销一次手机登录，再从日志详情核对旧审计的目标和结果，不暴露摘要及登录凭据。
     */
    @Test
    void readsSessionAudit() throws Exception {
        jdbc.update("""
                INSERT INTO sys_role_permission SELECT 1,permission_id FROM sys_permission
                    WHERE permission_code='sys:user:update'
                """);
        AdminTestSession web = login(ADMIN);
        AdminTestSession phone = login(PHONE);
        String path = "/admin/users/" + userId + "/mobile-sessions";
        String digest = get(web, path).at("/0/sessionId").stringValue();
        check(request(web, "DELETE", path + "/" + digest), 200);
        check(request(phone, "GET", "/me"), 401);
        String query = ROOT + "?operationType=revoke-mobile&userId=" + userId + "&targetId=" + userId;
        await().untilAsserted(() -> assertThat(get(web, query).path("total").stringValue()).isEqualTo("1"));
        JsonNode detail = get(web, ROOT + "/" + get(web, query).at("/records/0/logId").stringValue());
        assertThat(detail.path("permissionCode").stringValue()).isEqualTo("sys:user:update");
        assertThat(detail.path("result").asInt()).isOne();
        assertThat(detail.path("operationData")).isEqualTo(mapper.readTree("{}"));
        assertThat(detail.toString()).doesNotContain(digest, phone.getToken(), web.getToken());
    }

    /**
     * 快照中即使有嵌套敏感值、恶意数组项或 SQL 异常，也只能返回允许展示的业务字段。
     */
    @Test
    void filtersSensitiveSnapshotFields() throws Exception {
        AdminTestSession session = login(ADMIN);
        jdbc.update("""
                UPDATE sys_operation_log SET operation_type='grant',operation_data=?,
                    error_message='SQLException password=secret' WHERE log_id=7
                """, """
                {"password":"secret","token":"secret","authorization":"secret","fileContent":"secret",
                 "permissionCodes":["sys:user:update","sys:user:assignRole","secret"],
                 "patchDTO":{"emailCode":"secret","passwordHash":"secret","accessKey":"secret","status":1,
                    "roleIds":["1","9007199254740993"],"avatar":"secret","description":"secret"},
                 "createDTO":{"status":{"token":"secret"},"roleIds":["1",{"key":"secret"}]},
                 "ids":["5","secret"],"operatorId":"secret","count":"secret","cookie":"secret"}
                """);
        JsonNode detail = get(session, ROOT + "/7");
        assertThat(detail.path("errorMessage").isNull()).isTrue();
        assertThat(detail.path("operationData")).isEqualTo(mapper.readTree("""
                {"permissionCodes":["sys:user:update","sys:user:assignRole"],
                 "patchDTO":{"status":1,"roleIds":["1","9007199254740993"]}}
                """));
        assertThat(get(session, ROOT).toString()).doesNotContain("secret", "SQLException", "operationData");
        jdbc.update("UPDATE sys_operation_log SET operation_target='sys:menu', operation_data=? WHERE log_id=8",
                """
                {"orderDTO":{"parentId":null,"secret":"secret"},"ids":["7","8"],"count":99}
                """);
        assertThat(get(session, ROOT + "/8").path("operationData")).isEqualTo(mapper.readTree("""
                {"orderDTO":{"parentId":null},"ids":["7","8"],"count":"2"}
                """));
    }

    /**
     * 审核和封禁日志沿用写入时的分组名，只回显当前目标允许的状态，不返回正文、地址或其他表单。
     */
    @Test
    void displaysOnlyMatchingReviewAndBlockFields() throws Exception {
        AdminTestSession session = login(ADMIN);
        String updateSnapshot = """
                UPDATE sys_operation_log SET operation_target=?,operation_type='status',operation_data=?
                WHERE log_id=7
                """;
        String snapshot = """
                {"reviewStatusDTO":{"status":2,"content":"隐私正文"},
                 "visitorBlockDTO":{"isBlocked":0,"ipAddress":"127.0.0.1"}}
                """;

        // 1. 评论和留言复用审核表单，均不允许显示封禁信息。
        for (String target : List.of("blog:comment", "blog:message")) {
            jdbc.update(updateSnapshot, target, snapshot);
            assertThat(get(session, ROOT + "/7").path("operationData")).isEqualTo(mapper.readTree("""
                    {"reviewStatusDTO":{"status":2}}
                    """));
        }

        // 2. 解封值 0 也必须展示，其他业务和错误类型不得进入详情。
        jdbc.update(updateSnapshot, "blog:visitor", snapshot);
        assertThat(get(session, ROOT + "/7").path("operationData")).isEqualTo(mapper.readTree("""
                {"visitorBlockDTO":{"isBlocked":0}}
                """));
        jdbc.update(updateSnapshot, "sys:user", snapshot);
        assertThat(get(session, ROOT + "/7").path("operationData")).isEqualTo(mapper.readTree("{}"));
        jdbc.update(updateSnapshot, "blog:visitor", """
                {"visitorBlockDTO":{"isBlocked":"1"}}
                """);
        assertThat(get(session, ROOT + "/7").path("operationData")).isEqualTo(mapper.readTree("{}"));
        jdbc.update(updateSnapshot, "blog:message", """
                {"reviewStatusDTO":{"status":{"content":"隐私正文"}}}
                """);
        assertThat(get(session, ROOT + "/7").path("operationData")).isEqualTo(mapper.readTree("{}"));
    }

    /**
     * 审计表单必须声明固定分组，防止重命名控制器参数后新旧快照不一致。
     *
     * @param requestMappingHandlerMapping 当前应用的请求映射
     */
    @Test
    void requiresExplicitAuditFormKeys(@Autowired RequestMappingHandlerMapping requestMappingHandlerMapping) {
        int auditedForms = 0;
        for (HandlerMethod handler : requestMappingHandlerMapping.getHandlerMethods().values()) {
            OperationLog audit = handler.getMethodAnnotation(OperationLog.class);
            if (audit != null && audit.fields().length > 0) {
                assertThat(audit.fieldsKey()).as(handler.toString()).isNotBlank();
                auditedForms++;
            }
        }
        assertThat(auditedForms).isPositive();
    }

    /**
     * 混合快照中账号和角色各自只展示本业务授权码，审核、封禁和未知目标不能带出通用状态表单。
     */
    @Test
    void restrictsGrantPermissionsAndStatusByTarget() throws Exception {
        AdminTestSession session = login(ADMIN);
        String updateSnapshot = """
                UPDATE sys_operation_log SET operation_target=?, operation_data=? WHERE log_id=7
                """;
        String snapshot = """
                {"permissionCodes":["sys:user:update","sys:role:update","sys:user:assignRole","sys:role:grant"],
                 "statusDTO":{"status":1},"visitorBlockDTO":{"isBlocked":0},"reviewStatusDTO":{"status":2}}
                """;

        // 1. 两种授权操作的权限码不能互相借用。
        jdbc.update(updateSnapshot, "sys:user", snapshot);
        assertThat(get(session, ROOT + "/7").path("operationData")).isEqualTo(mapper.readTree("""
                {"permissionCodes":["sys:user:update","sys:user:assignRole"],"statusDTO":{"status":1}}
                """));
        jdbc.update(updateSnapshot, "sys:role", snapshot);
        assertThat(get(session, ROOT + "/7").path("operationData")).isEqualTo(mapper.readTree("""
                {"permissionCodes":["sys:role:update","sys:role:grant"],"statusDTO":{"status":1}}
                """));

        // 2. 通用状态是合法整数，也不能替代其他业务自己的状态字段。
        jdbc.update(updateSnapshot, "blog:visitor", snapshot);
        assertThat(get(session, ROOT + "/7").path("operationData")).isEqualTo(mapper.readTree("""
                {"visitorBlockDTO":{"isBlocked":0}}
                """));
        jdbc.update(updateSnapshot, "blog:comment", snapshot);
        assertThat(get(session, ROOT + "/7").path("operationData")).isEqualTo(mapper.readTree("""
                {"reviewStatusDTO":{"status":2}}
                """));
        for (String target : List.of("blog:tag", "me:oauth", "unknown:target")) {
            jdbc.update(updateSnapshot, target, snapshot);
            assertThat(get(session, ROOT + "/7").path("operationData")).as(target).isEqualTo(mapper.readTree("{}"));
        }

        // 3. 个人中心没有批量操作，错误快照中的 ID 也不能作为选中数量或详情返回。
        jdbc.update(updateSnapshot, "me:profile", """
                {"ids":["1","2"],"permissionCodes":["sys:user:update"]}
                """);
        assertThat(get(session, ROOT + "/7").path("operationData")).isEqualTo(mapper.readTree("{}"));
        assertThat(get(session, ROOT + "?operationTarget=me:profile").at("/records/0/selectedCount").isNull()).isTrue();
    }

    /**
     * 不同业务共用整数状态字段。只省略超出业务范围的值，保留同一张表单里的其他合法字段。
     */
    @Test
    void filtersOutOfRangeAuditValues() throws Exception {
        AdminTestSession session = login(ADMIN);
        String updateSnapshot = """
                UPDATE sys_operation_log SET operation_target=?, operation_data=? WHERE log_id=7
                """;
        String invalidStatuses = """
                {"visitorBlockDTO":{"isBlocked":9},"reviewStatusDTO":{"status":0},"statusDTO":{"status":-1}}
                """;
        for (String target : List.of("blog:visitor", "blog:comment", "blog:message", "sys:menu", "blog:link")) {
            jdbc.update(updateSnapshot, target, invalidStatuses);
            assertThat(get(session, ROOT + "/7").path("operationData")).as(target).isEqualTo(mapper.readTree("{}"));
        }

        // 文章编辑可保留草稿。批量发布、订阅激活都不接受 0，友链可以重新待审。
        String zeroStatus = """
                {"statusDTO":{"status":0},"form":{"status":0,"visibility":3}}
                """;
        jdbc.update(updateSnapshot, "blog:article", zeroStatus);
        assertThat(get(session, ROOT + "/7").path("operationData")).isEqualTo(mapper.readTree("""
                {"form":{"status":0}}
                """));
        jdbc.update(updateSnapshot, "blog:rss", zeroStatus);
        assertThat(get(session, ROOT + "/7").path("operationData")).isEqualTo(mapper.readTree("{}"));
        jdbc.update(updateSnapshot, "blog:link", zeroStatus);
        assertThat(get(session, ROOT + "/7").path("operationData")).isEqualTo(mapper.readTree("""
                {"statusDTO":{"status":0},"form":{"status":0}}
                """));

        // 二值开关只接受 0 和 1，排序值按表单约定允许负数。
        jdbc.update(updateSnapshot, "sys:menu", """
                {"statusDTO":{"status":2},"updateDTO":{"isVisible":2,"keepAlive":-1,"status":0,"sortOrder":-1}}
                """);
        assertThat(get(session, ROOT + "/7").path("operationData")).isEqualTo(mapper.readTree("""
                {"updateDTO":{"status":0,"sortOrder":-1}}
                """));
    }

    /**
     * 空快照、残缺 JSON 和非对象数据不应让整个列表或详情报错。
     */
    @Test
    void handlesUnreadableSnapshots() throws Exception {
        AdminTestSession session = login(PHONE);
        for (String snapshot : new String[]{null, "", "{secret", "[1,2]", "null", "42"}) {
            jdbc.update("UPDATE sys_operation_log SET operation_data=? WHERE log_id=7", snapshot);
            assertThat(get(session, ROOT + "/7").path("operationData")).isEqualTo(mapper.readTree("{}"));
            assertThat(get(session, ROOT + "?result=0&userId=" + userId).at("/records/0/selectedCount").isNull()).isTrue();
        }
    }

    /**
     * 选中数量只由有效的字符串 ID 数组得出，数字 ID、单独的计数和非法数组都不能作为操作目标。
     */
    @Test
    void requiresStringIdsForBatchCounts() throws Exception {
        AdminTestSession session = login(ADMIN);
        for (String data : new String[]{
                """
                {"count":3}
                """, """
                {"ids":["9",7],"operatorId":7,"count":2,"patchDTO":{"roleIds":[7]}}
                """, """
                {"ids":["9223372036854775808"],"count":1}
                """}) {
            jdbc.update("UPDATE sys_operation_log SET operation_data=? WHERE log_id=7", data);
            assertThat(get(session, ROOT + "?result=0").at("/records/0/selectedCount").isNull()).isTrue();
            assertThat(get(session, ROOT + "/7").path("operationData")).isEqualTo(mapper.readTree("{}"));
        }
    }

    /**
     * 菜单的父节点和权限在表单快照中是整数，详情按接口约定输出字符串，保留大 ID 精度。
     */
    @Test
    void displaysMenuFormIds() throws Exception {
        AdminTestSession session = login(PHONE);
        jdbc.update("UPDATE sys_operation_log SET operation_target='sys:menu', operation_data=? WHERE log_id=8",
                """
                {"updateDTO":{"parentId":9007199254740993,"permissionId":9}}
                """);
        assertThat(get(session, ROOT + "/8").path("operationData")).isEqualTo(mapper.readTree("""
                {"updateDTO":{"parentId":"9007199254740993","permissionId":"9"}}
                """));
    }

    /**
     * 读写权限独立，缺少预期账号或换号时不清理，两端都不能绕过后台入口。
     *
     * @param client 登录终端
     */
    @ParameterizedTest
    @ValueSource(strings = {ADMIN, PHONE})
    void requiresPermissionAndExpectedUser(String client) throws Exception {
        AdminTestSession session = login(client);
        check(authenticated(session, "DELETE", DELETE + "7"), 400);
        check(request(session, "DELETE", DELETE + "7").setHeader(EXPECTED, "1"), 409, "SESSION_ACCOUNT_CHANGED");
        jdbc.update("UPDATE sys_permission SET status=0 WHERE permission_code='sys:log:delete'");
        get(session, ROOT + "/7");
        check(request(session, "DELETE", DELETE + "7"), 403);
        jdbc.update("UPDATE sys_permission SET status=CASE WHEN permission_code='admin:access' THEN 0 ELSE 1 END");
        for (String path : List.of(TYPES, ROOT, ROOT + "/7")) {
            check(request(session, "GET", path), 403);
        }
        check(request(session, "DELETE", DELETE + "7"), 403);
        jdbc.update("UPDATE sys_permission SET status=CASE WHEN permission_code='sys:log:query' THEN 0 ELSE 1 END");
        for (String path : List.of(TYPES, ROOT, ROOT + "/7")) {
            check(request(session, "GET", path), 403);
        }
        check(request(session, "DELETE", DELETE + "7"), 200, "OK");
        assertThat(remaining()).containsExactly(8L, 9L);
    }

    /**
     * 即便是本人记录，入口或所需操作中任一项仅限本人也不能放行。
     *
     * @param permission 降为本人范围的权限码
     */
    @ParameterizedTest
    @ValueSource(strings = {"admin:access", "sys:log:query", "sys:log:delete"})
    void requiresAllScope(String permission) throws Exception {
        AdminTestSession session = login(PHONE);
        jdbc.update("""
                UPDATE sys_role_permission SET role_id=2 WHERE role_id=1 AND permission_id IN
                    (SELECT permission_id FROM sys_permission WHERE permission_code=?)
                """, permission);
        if (!permission.equals("sys:log:delete")) {
            for (String path : List.of(TYPES, ROOT + "?userId=" + userId, ROOT + "/7")) {
                check(request(session, "GET", path), 403, "FORBIDDEN");
            }
        }
        if (!permission.equals("sys:log:query")) {
            check(request(session, "DELETE", DELETE + "7"), 403, "FORBIDDEN");
        }
        assertThat(remaining()).containsExactly(7L, 8L, 9L);
    }

    /**
     * 匿名、博客会话及混用的 Cookie 和 Bearer 均不能读取或清理日志。
     */
    @Test
    void isolatesClients() throws Exception {
        AdminTestSession web = login(ADMIN);
        AdminTestSession phone = login(PHONE);
        AdminTestSession blog = login(BLOG);
        for (String path : List.of(ROOT, TYPES, ROOT + "/7", DELETE + "7")) {
            String method = path.startsWith(DELETE) ? "DELETE" : "GET";
            check(builder(path).method(method, HttpRequest.BodyPublishers.noBody()), 401);
            check(request(blog, method, path), 403);
            check(request(web, method, path).header("Authorization", "Bearer " + phone.getToken()), 403);
        }
        assertThat(remaining()).containsExactly(7L, 8L, 9L);
    }

    /**
     * 清理后只留下未选记录，并可通过详情追溯单条、批量及失败的清理操作。
     *
     * @param client 登录终端
     */
    @ParameterizedTest
    @ValueSource(strings = {ADMIN, PHONE})
    void auditsCleanup(String client) throws Exception {
        AdminTestSession session = login(client);
        check(request(session, "DELETE", DELETE + "8,6"), 404, "NOT_FOUND");
        assertThat(remaining()).containsExactly(7L, 8L, 9L);
        assertThat(check(request(session, "DELETE", DELETE + "9,7"), 200, "OK").path("data").isNull()).isTrue();
        assertThat(remaining()).containsExactly(8L);
        check(request(session, "GET", ROOT + "/9"), 404);
        check(request(session, "DELETE", DELETE + "8"), 200);
        check(request(session, "DELETE", DELETE + "8"), 404);
        String query = ROOT + "?operationTarget=sys:log&userId=" + userId;
        await().untilAsserted(() -> assertThat(get(session, query).path("total").stringValue()).isEqualTo("4"));
        JsonNode batch = get(session, query + "&operationType=batch-delete&result=1").at("/records/0");
        assertThat(batch.path("selectedCount").stringValue()).isEqualTo("2");
        assertThat(batch.path("targetId").isNull()).isTrue();
        assertThat(batch.path("permissionCode").stringValue()).isEqualTo("sys:log:delete");
        JsonNode detail = get(session, ROOT + "/" + batch.path("logId").stringValue());
        assertThat(detail.path("operationData")).isEqualTo(mapper.readTree("""
                {"ids":["9","7"],"count":"2"}
                """));
        JsonNode single = get(session, query + "&operationType=delete&result=1").at("/records/0");
        assertThat(single.path("targetId").stringValue()).isEqualTo("8");
        assertThat(single.path("selectedCount").stringValue()).isEqualTo("1");
        assertThat(get(session, query + "&result=0").at("/records/0/errorMessage").stringValue()).isEqualTo("HTTP_404");
    }

    /**
     * 不允许无条件清空，重复、超限、错误 ID 或只传筛选条件均保留原记录。
     */
    @Test
    void validatesSelection() throws Exception {
        AdminTestSession session = login(ADMIN);
        String hundred = LongStream.range(101, 201).mapToObj(Long::toString).collect(Collectors.joining(","));
        check(request(session, "DELETE", ROOT), 400);
        check(request(session, "DELETE", ROOT + "?result=0"), 400);
        for (String ids : List.of("", "7,7", "7,0", "01", "7,", "7,,8", "-7", "9223372036854775808",
                "7&ids=07", "7&ids=7", "7&ids=0", hundred + ",7")) {
            check(request(session, "DELETE", DELETE + ids), 400);
        }
        jdbc.update("""
                INSERT INTO sys_operation_log(log_id,operation_target,operation_type,result,operation_time)
                SELECT x,'sys:role','update',1,CURRENT_TIMESTAMP FROM SYSTEM_RANGE(101,200)
                """);
        check(request(session, "DELETE", DELETE + hundred), 200);
        assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM sys_operation_log WHERE operation_target='sys:role'",
                Integer.class)).isZero();
        assertThat(remaining()).containsExactly(7L, 8L, 9L);

        // 分开传入的参数和逗号分隔的列表使用同一套校验，成功时只删除所选记录。
        check(request(session, "DELETE", DELETE + "7&ids=9"), 200);
        assertThat(remaining()).containsExactly(8L);
    }

    /**
     * 外键阻止删除时整批回滚，失败记录只能展示通用错误码。
     */
    @Test
    void rollsBackCleanup() throws Exception {
        AdminTestSession session = login(PHONE);
        jdbc.update("INSERT INTO log_guard VALUES(8)");
        check(request(session, "DELETE", DELETE + "7,8"), 400, "BAD_REQUEST");
        assertThat(remaining()).containsExactly(7L, 8L, 9L);
        await().untilAsserted(() -> assertThat(get(session, ROOT + "?operationTarget=sys:log&userId=" + userId)
                .at("/records/0/errorMessage").stringValue()).isEqualTo("INTERNAL_SERVER_ERROR"));
    }

    /**
     * 撤回清理权限后再请求删除，原日志必须保留。
     */
    @Test
    void rejectsDeletionAfterRevocation() throws Exception {
        AdminTestSession session = login(ADMIN);
        transaction.executeWithoutResult(status ->
                jdbc.update("UPDATE sys_permission SET status=0 WHERE permission_code='sys:log:delete'"));
        check(request(session, "DELETE", DELETE + "7"), 403, "FORBIDDEN");
        assertThat(remaining()).containsExactly(7L, 8L, 9L);
    }

    /**
     * 只让本次清理的异步插入失败，不能撤销已提交的删除或泄露会话。
     *
     * @param output 测试捕获的日志
     */
    @Test
    @ExtendWith(OutputCaptureExtension.class)
    void keepsBusinessResultOnAuditFailure(CapturedOutput output) throws Exception {
        AdminTestSession session = login(ADMIN);
        jdbc.execute("ALTER TABLE sys_operation_log ADD CONSTRAINT reject_audit CHECK (operation_target<>'sys:log' OR user_id<>"
                + userId + ")");
        try {
            check(request(session, "DELETE", DELETE + "7"), 200, "OK");
            await().untilAsserted(() -> assertThat(output.getAll()).contains("操作日志保存失败，目标=sys:log"));
            assertThat(remaining()).containsExactly(8L, 9L);
            assertThat(output.getAll()).doesNotContain(session.getToken());
        } finally {
            jdbc.execute("ALTER TABLE sys_operation_log DROP CONSTRAINT reject_audit");
        }
    }

    /**
     * 只核对测试准备的三条历史记录，排除清理操作新产生的审计。
     *
     * @return 仍存在的原始日志 ID
     */
    private List<Long> remaining() {
        return jdbc.queryForList("SELECT log_id FROM sys_operation_log WHERE log_id IN (7,8,9) ORDER BY log_id", Long.class);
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
        return HttpRequest.newBuilder(URI.create("http://127.0.0.1:" + port + "/api" + path.replace(" ", "%20")));
    }

    /**
     * 网页只带来源和 Cookie，手机只带登录签发的 Bearer。
     *
     * @param session 当前登录会话
     * @param method HTTP 方法
     * @param path 接口路径
     * @return 携带对应终端凭据的请求
     */
    private HttpRequest.Builder authenticated(AdminTestSession session, String method, String path) {
        HttpRequest.Builder request = builder(path);
        if (PHONE.equals(session.getClient())) {
            request.header("Authorization", "Bearer " + session.getToken());
        } else {
            String prefix = ADMIN.equals(session.getClient()) ? COOKIE : BLOG_COOKIE;
            request.header("Origin", session.getClient()).header("Cookie", prefix + session.getToken());
        }
        if ("DELETE".equals(method)) {
            request.DELETE();
        }
        return request;
    }

    /**
     * 受保护的写操作使用登录响应中的账号 ID。
     *
     * @param session 当前登录会话
     * @param method HTTP 方法
     * @param path 接口路径
     * @return 按读写要求设置请求头的请求
     */
    private HttpRequest.Builder request(AdminTestSession session, String method, String path) {
        HttpRequest.Builder request = authenticated(session, method, path);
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
        return check(request(session, "GET", path), 200, "OK").path("data");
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
