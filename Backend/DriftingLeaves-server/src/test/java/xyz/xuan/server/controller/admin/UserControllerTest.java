package xyz.xuan.server.controller.admin;

import com.aliyun.oss.model.GeneratePresignedUrlRequest;
import lombok.RequiredArgsConstructor;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.test.context.jdbc.Sql;
import org.springframework.test.context.jdbc.SqlMergeMode;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;
import tools.jackson.databind.json.JsonMapper;
import xyz.xuan.pojo.entity.FriendLink;
import xyz.xuan.pojo.entity.OperationLog;
import xyz.xuan.pojo.entity.PageView;
import xyz.xuan.pojo.entity.User;
import xyz.xuan.server.AuthorizationTestSupport;
import xyz.xuan.server.service.ArticleLikeService;
import xyz.xuan.server.service.FriendLinkService;
import xyz.xuan.server.service.OperationLogService;
import xyz.xuan.server.service.PageViewService;
import xyz.xuan.server.service.SubscriptionService;
import xyz.xuan.server.service.UserOauthService;
import xyz.xuan.server.service.UserRoleService;
import xyz.xuan.server.service.UserService;

import java.net.URI;
import java.util.Collections;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.contains;
import static org.hamcrest.Matchers.nullValue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * 后台用户管理、两端会话和角色关联测试
 */
@Transactional(propagation = Propagation.NOT_SUPPORTED)
@SqlMergeMode(SqlMergeMode.MergeMode.MERGE)
@Sql(scripts = {"/authorization.sql", "/file-record.sql", "/user-management.sql"}, statements = "SET DB_CLOSE_DELAY -1")
@Sql(statements = "SET DB_CLOSE_DELAY 0", executionPhase = Sql.ExecutionPhase.AFTER_TEST_METHOD)
@RequiredArgsConstructor(onConstructor_ = @Autowired)
class UserControllerTest extends AuthorizationTestSupport {

    private static final String USERS = "/admin/users";
    private static final String NEW_USER = """
            {"username":" 叶_zhou-1 ","nickname":" 小叶 ","email":"ye@example.com","password":" password ",
             "avatar":"avatar/river.png","intro":"记录四季","status":0,"roleIds":[1],"emailVerifiedTime":"2026-01-01 00:00:00"}
            """;

    private final MockMvc mockMvc;
    private final UserService userService;
    private final UserRoleService userRoleService;
    private final OperationLogService operationLogService;
    private final UserOauthService userOauthService;
    private final ArticleLikeService articleLikeService;
    private final SubscriptionService subscriptionService;
    private final FriendLinkService friendLinkService;
    private final PageViewService pageViewService;
    private String admin;

    /**
     * 创建管理员会话并模拟 OSS 签名
     *
     * @throws Exception 登录失败
     */
    @BeforeEach
    void loginAdmin() throws Exception {
        admin = loginAndGetAuthorizationHeader(mockMvc, "/admin/auth/login", "admin");
        when(ossClient.generatePresignedUrl(any(GeneratePresignedUrlRequest.class))).thenAnswer(invocation -> {
            GeneratePresignedUrlRequest request = invocation.getArgument(0);
            return URI.create("https://img.example.com/" + request.getKey()).toURL();
        });
    }

    /**
     * 验证初始状态、作者授权、两端会话和停用后的重新登录
     *
     * @throws Exception 请求失败
     */
    @Test
    void createAndDisableAuthor() throws Exception {
        String response = submit(post(USERS), admin, NEW_USER)
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data").isNumber())
                .andReturn().getResponse().getContentAsString();
        Long userId = JsonMapper.shared().readTree(response).get("data").asLong();
        String path = USERS + "/" + userId;
        mockMvc.perform(get(path).header("Authorization", admin))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.username").value("叶_zhou-1"))
                .andExpect(jsonPath("$.data.nickname").value("小叶"))
                .andExpect(jsonPath("$.data.avatarUrl").value("https://img.example.com/avatar/river.png"))
                .andExpect(jsonPath("$.data.emailVerifiedTime").value(nullValue()))
                .andExpect(jsonPath("$.data.status").value(1))
                .andExpect(jsonPath("$.data.roleIds").isEmpty())
                .andExpect(jsonPath("$.data.passwordHash").doesNotHaveJsonPath())
                .andExpect(jsonPath("$.data.password").doesNotHaveJsonPath());
        mockMvc.perform(buildLoginRequest("/admin/auth/login", "叶_zhou-1", " password "))
                .andExpect(status().isForbidden());
        submit(put(path + "/roles"), admin, "{\"roleIds\":[2,2,3]}").andExpect(status().isOk());
        String author = loginAndGetAuthorizationHeader(mockMvc, "/admin/auth/login", "叶_zhou-1");
        String blog = loginAndGetAuthorizationHeader(mockMvc, "/auth/login", "叶_zhou-1");
        mockMvc.perform(get("/admin/me").header("Authorization", author))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.roles", contains("AUTHOR")));
        mockMvc.perform(get("/admin/probe").header("Authorization", author)).andExpect(status().isOk());
        mockMvc.perform(buildLoginRequest("/auth/login", "ye@example.com", " password "))
                .andExpect(status().isUnauthorized());

        submit(put(path + "/status"), admin, "{\"status\":0}").andExpect(status().isOk());
        mockMvc.perform(get("/admin/me").header("Authorization", author)).andExpect(status().isUnauthorized());
        mockMvc.perform(get("/blog/probe").header("Authorization", blog)).andExpect(status().isUnauthorized());
        mockMvc.perform(buildLoginRequest("/admin/auth/login", "叶_zhou-1", " password "))
                .andExpect(status().isForbidden());
        submit(put(path + "/status"), admin, "{\"status\":1}").andExpect(status().isOk());
        mockMvc.perform(get("/admin/me").header("Authorization", author)).andExpect(status().isUnauthorized());
        loginAndGetAuthorizationHeader(mockMvc, "/admin/auth/login", "叶_zhou-1");

        List<OperationLog> logs = operationLogService.lambdaQuery().orderByAsc(OperationLog::getId).list();
        assertThat(logs).extracting(OperationLog::getAction).containsExactly("新增", "设置角色", "启停", "启停");
        assertThat(logs).extracting(OperationLog::getTargetId)
                .containsExactly(null, userId.toString(), userId.toString(), userId.toString());
    }

    /**
     * 验证列表权限支持浏览和搜索，角色、状态和文本条件按交集筛选
     *
     * @throws Exception 请求失败
     */
    @Test
    @Sql(statements = "INSERT INTO role_permission (role_id, permission_id) VALUES (2, 21)")
    void searchUsers() throws Exception {
        mockMvc.perform(get(USERS).header("Authorization", admin).param("pageNum", "2").param("pageSize", "2"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.total").value(5))
                .andExpect(jsonPath("$.data.rows[0].id").value(9))
                .andExpect(jsonPath("$.data.rows[0].avatarUrl").value("https://img.example.com/avatar/a.png"))
                .andExpect(jsonPath("$.data.rows[0].passwordHash").doesNotHaveJsonPath())
                .andExpect(jsonPath("$.data.rows[0].roleIds").doesNotHaveJsonPath());
        String author = loginAndGetAuthorizationHeader(mockMvc, "/admin/auth/login", "author");
        mockMvc.perform(get(USERS).header("Authorization", author).param("keyword", "  ").param("pageSize", "1"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.total").value(5))
                .andExpect(jsonPath("$.data.rows[0].avatarUrl").value(nullValue()));
        mockMvc.perform(get(USERS).header("Authorization", author).param("roleId", "3")
                        .param("keyword", " @example.com ").param("status", "1"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.total").value(1))
                .andExpect(jsonPath("$.data.rows[0].id").value(9));
        mockMvc.perform(get(USERS).header("Authorization", author).param("status", "0"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.rows[0].id").value(8));
        mockMvc.perform(get(USERS).header("Authorization", author).param("roleId", "1"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.total").value(2));
        for (String keyword : List.of("作者", "author")) {
            mockMvc.perform(get(USERS).header("Authorization", author).param("keyword", keyword))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.data.rows[0].id").value(10));
        }
        mockMvc.perform(get(USERS).header("Authorization", author).param("roleId", "999"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.rows").isEmpty());
        mockMvc.perform(get(USERS + "/10").header("Authorization", author)).andExpect(status().isForbidden());
        submit(post(USERS), author, NEW_USER).andExpect(status().isForbidden());
        submit(put(USERS + "/10/roles"), author, "{\"roleIds\":[2]}").andExpect(status().isForbidden());
    }

    /**
     * 验证缺少用户列表权限时不能浏览或筛选
     *
     * @throws Exception 请求失败
     */
    @Test
    void rejectUsersWithoutListPermission() throws Exception {
        String author = loginAndGetAuthorizationHeader(mockMvc, "/admin/auth/login", "author");
        mockMvc.perform(get(USERS).header("Authorization", author)).andExpect(status().isForbidden());
        mockMvc.perform(get(USERS).header("Authorization", author).param("roleId", "2"))
                .andExpect(status().isForbidden());
    }

    /**
     * 验证编辑资料保留授权、密码和未变更邮箱的验证时间，换绑后撤销邮箱登录
     *
     * @throws Exception 请求失败
     */
    @Test
    void editUser() throws Exception {
        String path = USERS + "/10";
        String body = """
                {"username":"author","nickname":"叶舟","email":"author@example.com","avatar":"avatar/river.png",
                 "intro":"简介","password":"different","status":0,"roleIds":[1]}
                """;
        submit(put(path), admin, body).andExpect(status().isOk());
        mockMvc.perform(get(path).header("Authorization", admin))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.emailVerifiedTime").isNotEmpty())
                .andExpect(jsonPath("$.data.roleIds", contains(2)))
                .andExpect(jsonPath("$.data.status").value(1));
        loginAndGetAuthorizationHeader(mockMvc, "/admin/auth/login", "author@example.com");
        submit(put(path), admin, body.replace("author@example.com", "reader@EXAMPLE.COM"))
                .andExpect(status().isConflict());
        submit(put(path), admin, body.replace("author@example.com", "new@example.com")).andExpect(status().isOk());
        mockMvc.perform(buildLoginRequest("/auth/login", "new@example.com", " password "))
                .andExpect(status().isUnauthorized());
        submit(put(path), admin, """
                {"username":"author","nickname":"叶舟","email":null,"avatar":null,"intro":null}
                """).andExpect(status().isOk());
        User user = userService.getById(10L);
        assertThat(user.getEmail()).isNull();
        assertThat(user.getEmailVerifiedTime()).isNull();
        assertThat(user.getAvatar()).isNull();
        assertThat(user.getIntro()).isNull();
        loginAndGetAuthorizationHeader(mockMvc, "/admin/auth/login", "author");
    }

    /**
     * 验证头像按登记用途校验，原头像删除后仍可保存其他资料
     *
     * @throws Exception 请求失败
     */
    @Test
    @Sql(statements = "DELETE FROM `file` WHERE id = 801")
    void preserveDeletedAvatarKey() throws Exception {
        String path = USERS + "/9";
        String body = """
                {"username":"reader","nickname":"读者","avatar":"avatar/a.png"}
                """;
        submit(put(path), admin, body).andExpect(status().isOk());
        mockMvc.perform(get(path).header("Authorization", admin))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.avatar").value("avatar/a.png"))
                .andExpect(jsonPath("$.data.avatarUrl").value(nullValue()));
        submit(post(USERS), admin, NEW_USER.replace("avatar/river.png", "site/c.png"))
                .andExpect(status().isNotFound());
        submit(put(path), admin, body.replace("a.png", "missing.png")).andExpect(status().isNotFound());
    }

    /**
     * 验证分配、撤销分别鉴权，混合变更须同时具备两项权限
     *
     * @throws Exception 请求失败
     */
    @Test
    @Sql(statements = "INSERT INTO role_permission (role_id, permission_id) VALUES (2, 26)")
    void assignUserRoles() throws Exception {
        String author = loginAndGetAuthorizationHeader(mockMvc, "/admin/auth/login", "author");
        String path = USERS + "/9/roles";
        String roles = "{\"roleIds\":[2,3,4,2]}";
        submit(put(path), author, "{\"roleIds\":[2]}").andExpect(status().isForbidden());
        submit(put(path), author, roles).andExpect(status().isOk());
        submit(put(path), author, roles).andExpect(status().isOk());
        submit(put(path), author, "{\"roleIds\":[]}").andExpect(status().isForbidden());
        submit(put(path), admin, "{\"roleIds\":[999]}").andExpect(status().isNotFound());
        mockMvc.perform(get(USERS + "/9").header("Authorization", admin))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.roleIds", contains(2, 3, 4)));
        String reader = loginAndGetAuthorizationHeader(mockMvc, "/admin/auth/login", "reader");
        submit(put(path), admin, "{\"roleIds\":[]}").andExpect(status().isOk());
        mockMvc.perform(get("/admin/me").header("Authorization", reader)).andExpect(status().isForbidden());
        mockMvc.perform(get(USERS + "/9").header("Authorization", admin))
                .andExpect(jsonPath("$.data.roleIds").isEmpty());
        String repeatedIds = String.join(",", Collections.nCopies(101, "2"));
        submit(put(path), author, "{\"roleIds\":[" + repeatedIds + "]}").andExpect(status().isOk());
        mockMvc.perform(get("/admin/me").header("Authorization", reader)).andExpect(status().isOk());
    }

    /**
     * 验证仅有撤销权限时不能同时新增关联
     *
     * @throws Exception 请求失败
     */
    @Test
    @Sql(statements = "INSERT INTO role_permission (role_id, permission_id) VALUES (2, 27)")
    void revokeUserRoles() throws Exception {
        String author = loginAndGetAuthorizationHeader(mockMvc, "/admin/auth/login", "author");
        String path = USERS + "/9/roles";
        submit(put(path), author, "{\"roleIds\":[2]}").andExpect(status().isForbidden());
        submit(put(path), author, "{\"roleIds\":[4]}").andExpect(status().isOk());
        mockMvc.perform(get(USERS + "/9").header("Authorization", admin))
                .andExpect(jsonPath("$.data.roleIds", contains(4)));
    }

    /**
     * 本人停用账号后两端会话失效，操作日志保留执行人
     *
     * @throws Exception 请求失败
     */
    @Test
    void disableOwnAccount() throws Exception {
        String blog = loginAndGetAuthorizationHeader(mockMvc, "/auth/login", "admin");
        submit(put(USERS + "/7/status"), admin, "{\"status\":0}").andExpect(status().isOk());

        mockMvc.perform(get("/admin/me").header("Authorization", admin)).andExpect(status().isUnauthorized());
        mockMvc.perform(get("/me").header("Authorization", blog)).andExpect(status().isUnauthorized());
        mockMvc.perform(buildLoginRequest("/admin/auth/login", "admin", " password "))
                .andExpect(status().isForbidden());
        List<OperationLog> logs = operationLogService.list();
        OperationLog log = logs.getFirst();
        assertThat(log.getUserId()).isEqualTo(7L);
        assertThat(log.getSuccess()).isOne();
    }

    /**
     * 最后一个账号可以删除本人，事务提交后两端会话均失效
     *
     * @throws Exception 请求失败
     */
    @Test
    void deleteLastAccount() throws Exception {
        String blog = loginAndGetAuthorizationHeader(mockMvc, "/auth/login", "admin");
        submit(delete(USERS), admin, "{\"ids\":[8,9,10,11]}").andExpect(status().isOk());
        long remainingUsers = userService.count();
        assertThat(remainingUsers).isOne();
        submit(delete(USERS), admin, "{\"ids\":[7]}").andExpect(status().isOk());

        long userCount = userService.count();
        long assignmentCount = userRoleService.count();
        assertThat(userCount).isZero();
        assertThat(assignmentCount).isZero();
        mockMvc.perform(get("/admin/me").header("Authorization", admin)).andExpect(status().isUnauthorized());
        mockMvc.perform(get("/me").header("Authorization", blog)).andExpect(status().isUnauthorized());
        List<OperationLog> logs = operationLogService.list();
        assertThat(logs).extracting(OperationLog::getUserId).containsExactly(7L, 7L);
    }

    /**
     * 清空本人角色后失去后台入口，博客会话仍可使用
     *
     * @throws Exception 请求失败
     */
    @Test
    void clearOwnRoles() throws Exception {
        String blog = loginAndGetAuthorizationHeader(mockMvc, "/auth/login", "admin");
        submit(put(USERS + "/7/roles"), admin, "{\"roleIds\":[]}").andExpect(status().isOk());
        mockMvc.perform(get("/admin/me").header("Authorization", admin)).andExpect(status().isForbidden());
        mockMvc.perform(get("/me").header("Authorization", blog))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.roles").isEmpty())
                .andExpect(jsonPath("$.data.permissions").isEmpty());
    }

    /**
     * 授予和撤销预置角色只校验实际增减所需的操作权限
     *
     * @throws Exception 请求失败
     */
    @Test
    @Sql(statements = "INSERT INTO role_permission (role_id, permission_id) VALUES (2, 26)")
    void assignAndRevokeOwnRole() throws Exception {
        String author = loginAndGetAuthorizationHeader(mockMvc, "/admin/auth/login", "author");
        String path = USERS + "/10/roles";
        mockMvc.perform(get(USERS).header("Authorization", author)).andExpect(status().isForbidden());
        submit(put(path), author, "{\"roleIds\":[1,2]}").andExpect(status().isOk());
        mockMvc.perform(get(USERS).header("Authorization", author)).andExpect(status().isOk());
        submit(put(path), author, "{\"roleIds\":[2]}").andExpect(status().isOk());
        mockMvc.perform(get(USERS).header("Authorization", author)).andExpect(status().isForbidden());
    }

    /**
     * 验证回收站文章、评论和留言分别阻止整批删除
     *
     * @throws Exception 请求失败
     */
    @Test
    @Sql(statements = {
            "INSERT INTO article VALUES (8, CURRENT_TIMESTAMP)",
            "INSERT INTO article_comment VALUES (9)",
            "INSERT INTO guestbook_message VALUES (11)"
    })
    void rejectUsersWithContent() throws Exception {
        for (Long userId : List.of(8L, 9L, 11L)) {
            submit(delete(USERS), admin, "{\"ids\":[10," + userId + "]}").andExpect(status().isConflict());
            User user = userService.getById(userId);
            assertThat(user).isNotNull();
        }
        mockMvc.perform(get(USERS + "/10").header("Authorization", admin))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.roleIds", contains(2)));
        long bindings = userOauthService.count();
        assertThat(bindings).isOne();
    }

    /**
     * 验证删除时清理关联、保留匿名历史、注销会话并跳过缺失项
     *
     * @throws Exception 请求失败
     */
    @Test
    void deleteUsers() throws Exception {
        String author = loginAndGetAuthorizationHeader(mockMvc, "/admin/auth/login", "author");
        String blog = loginAndGetAuthorizationHeader(mockMvc, "/auth/login", "author");
        String ids = "{\"ids\":[10,9,10,999]}";
        submit(delete(USERS), admin, ids).andExpect(status().isOk());
        submit(delete(USERS), admin, ids).andExpect(status().isOk());
        mockMvc.perform(get("/admin/me").header("Authorization", author)).andExpect(status().isUnauthorized());
        mockMvc.perform(get("/blog/probe").header("Authorization", blog)).andExpect(status().isUnauthorized());
        mockMvc.perform(get(USERS + "/9").header("Authorization", admin)).andExpect(status().isNotFound());
        mockMvc.perform(get(USERS + "/10").header("Authorization", admin)).andExpect(status().isNotFound());
        long bindings = userOauthService.count();
        long likes = articleLikeService.count();
        long subscriptions = subscriptionService.count();
        List<Long> roles = userRoleService.getRoleIdsByUserId(10L);
        assertThat(roles).isEmpty();
        assertThat(bindings).isZero();
        assertThat(likes).isZero();
        assertThat(subscriptions).isZero();
        assertHistoryUserId(null);
    }

    /**
     * 用访问记录写入冲突验证已执行的删除和匿名化全部回滚
     *
     * @throws Exception 请求失败
     */
    @Test
    @Sql(statements = "ALTER TABLE page_view ALTER COLUMN user_id SET NOT NULL")
    void rollBackFailedDeletion() throws Exception {
        String author = loginAndGetAuthorizationHeader(mockMvc, "/admin/auth/login", "author");
        submit(delete(USERS), admin, "{\"ids\":[10]}").andExpect(status().isConflict());
        mockMvc.perform(get("/admin/me").header("Authorization", author))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.sources", contains("GITHUB")))
                .andExpect(jsonPath("$.data.roles", contains("AUTHOR")));
        long likes = articleLikeService.count();
        long subscriptions = subscriptionService.count();
        assertThat(likes).isOne();
        assertThat(subscriptions).isOne();
        assertHistoryUserId(10L);
        List<OperationLog> logs = operationLogService.list();
        assertThat(logs).extracting(OperationLog::getSuccess).containsExactly(0);
    }

    /**
     * 校验友链和访问记录仍存在及其用户关联
     *
     * @param expectedUserId 预期用户 ID，删除成功后为空
     */
    private void assertHistoryUserId(Long expectedUserId) {
        FriendLink friendLink = friendLinkService.lambdaQuery()
                .select(FriendLink::getId, FriendLink::getUserId)
                .one();
        PageView pageView = pageViewService.lambdaQuery()
                .select(PageView::getId, PageView::getUserId)
                .one();
        assertThat(friendLink.getUserId()).isEqualTo(expectedUserId);
        assertThat(pageView.getUserId()).isEqualTo(expectedUserId);
    }

    /**
     * 验证账号格式、密码边界和用户名及邮箱的唯一性
     *
     * @throws Exception 请求失败
     */
    @Test
    void validateUser() throws Exception {
        submit(post(USERS), admin, """
                {"username":"test","nickname":"用户"}
                """).andExpect(status().isBadRequest());
        for (String username : List.of("a@b", "a b", " ", "a".repeat(65))) {
            submit(post(USERS), admin, NEW_USER.replace("叶_zhou-1", username)).andExpect(status().isBadRequest());
        }
        for (String password : List.of("1234567", "a".repeat(21), "密".repeat(21), "        ")) {
            submit(post(USERS), admin, NEW_USER.replace(" password ", password)).andExpect(status().isBadRequest());
        }
        submit(post(USERS), admin, NEW_USER.replace("ye@example.com", "invalid")).andExpect(status().isBadRequest());
        submit(post(USERS), admin, NEW_USER.replace("叶_zhou-1", "ADMIN")).andExpect(status().isConflict());
        submit(post(USERS), admin, NEW_USER.replace("ye@example.com", "READER@example.com"))
                .andExpect(status().isConflict());
        String password = "密".repeat(20);
        submit(post(USERS), admin, NEW_USER.replace(" password ", password)).andExpect(status().isOk());
        mockMvc.perform(buildLoginRequest("/auth/login", "叶_zhou-1", password)).andExpect(status().isOk());
        mockMvc.perform(buildLoginRequest("/admin/auth/login", "admin", "a".repeat(21)))
                .andExpect(status().isBadRequest());
    }

    /**
     * 验证查询、启停和批量参数校验及缺失目标的响应
     *
     * @throws Exception 请求失败
     */
    @Test
    void validateUserRequests() throws Exception {
        mockMvc.perform(get(USERS).header("Authorization", admin).param("status", "2")).andExpect(status().isBadRequest());
        mockMvc.perform(get(USERS).header("Authorization", admin).param("roleId", "0")).andExpect(status().isBadRequest());
        mockMvc.perform(get(USERS + "/0").header("Authorization", admin)).andExpect(status().isBadRequest());
        submit(put(USERS + "/9/status"), admin, "{\"status\":-1}").andExpect(status().isBadRequest());
        submit(put(USERS + "/999/status"), admin, "{\"status\":1}").andExpect(status().isNotFound());
        submit(put(USERS + "/999"), admin, NEW_USER).andExpect(status().isNotFound());
        submit(put(USERS + "/999/roles"), admin, "{\"roleIds\":[]}").andExpect(status().isNotFound());
        for (String body : List.of("{}", "{\"roleIds\":[0]}", "{\"roleIds\":[null]}", "{\"roleIds\":[\"2\"]}")) {
            submit(put(USERS + "/9/roles"), admin, body).andExpect(status().isBadRequest());
        }
        submit(delete(USERS), admin, "{\"ids\":[]}").andExpect(status().isBadRequest());
        String repeatedIds = String.join(",", Collections.nCopies(101, "9"));
        submit(delete(USERS), admin, "{\"ids\":[" + repeatedIds + "]}").andExpect(status().isBadRequest());
    }

    /**
     * 提交后台用户管理请求
     *
     * @param request       请求构造器
     * @param authorization 认证请求头
     * @param body          JSON 请求体
     * @return 响应断言入口
     * @throws Exception 请求失败
     */
    private ResultActions submit(MockHttpServletRequestBuilder request, String authorization, String body) throws Exception {
        return mockMvc.perform(request.header("Authorization", authorization).contentType("application/json").content(body));
    }
}
