package xyz.xuan.server.config;

import cn.dev33.satoken.SaManager;
import cn.dev33.satoken.stp.StpUtil;
import com.aliyun.oss.OSS;
import com.aliyun.oss.model.GeneratePresignedUrlRequest;
import lombok.RequiredArgsConstructor;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentMatchers;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.data.redis.core.script.RedisScript;
import org.springframework.test.context.jdbc.Sql;
import org.springframework.test.web.servlet.MockMvc;
import tools.jackson.databind.json.JsonMapper;
import xyz.xuan.pojo.dto.PasswordLoginDTO;
import xyz.xuan.pojo.entity.LoginLog;
import xyz.xuan.pojo.entity.RoleMenu;
import xyz.xuan.pojo.entity.RolePermission;
import xyz.xuan.pojo.entity.User;
import xyz.xuan.server.AuthorizationTestSupport;
import xyz.xuan.server.properties.OssProperties;
import xyz.xuan.server.service.LoginLogService;
import xyz.xuan.server.service.RoleMenuService;
import xyz.xuan.server.service.RolePermissionService;
import xyz.xuan.server.service.UserService;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.AdditionalAnswers.delegatesTo;
import static org.mockito.ArgumentMatchers.anyList;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * Sa-Token 会话隔离与授权测试
 */
@Sql("/authorization.sql")
@RequiredArgsConstructor(onConstructor_ = @Autowired)
class SaTokenConfigTest extends AuthorizationTestSupport {

    private final MockMvc mockMvc;
    private final OssProperties ossProperties;
    private final LoginLogService loginLogService;
    private final UserService userService;
    private final RoleMenuService roleMenuService;
    private final RolePermissionService rolePermissionService;

    /**
     * 验证登录账号去除首尾空白，密码保留原值
     */
    @Test
    void verifyLoginCredentials() {
        PasswordLoginDTO passwordLoginDTO = new PasswordLoginDTO();
        passwordLoginDTO.setAccount("  author  ");
        passwordLoginDTO.setPassword(" password ");
        assertThat(passwordLoginDTO.getAccount()).isEqualTo("author");
        assertThat(passwordLoginDTO.getPassword()).isEqualTo(" password ");
    }

    /**
     * 验证多角色权限合并去重，停用账号无有效授权
     */
    @Test
    void queryAccountGrants() {
        for (Object loginId : List.of(7L, "7")) {
            List<String> roles = StpUtil.getRoleList(loginId);
            List<String> permissions = StpUtil.getPermissionList(loginId);
            assertThat(roles).containsExactlyInAnyOrder("ADMIN", "AUTHOR");
            assertThat(permissions).containsExactlyInAnyOrder("admin:access", "article:edit");
        }

        List<String> disabledRoles = StpUtil.getRoleList(8L);
        List<String> disabledPermissions = StpUtil.getPermissionList("8");
        List<String> readerPermissions = StpUtil.getPermissionList(9L);
        assertThat(disabledRoles).isEmpty();
        assertThat(disabledPermissions).isEmpty();
        assertThat(readerPermissions).isEmpty();
    }

    /**
     * 验证无效登录标识无法获得权限
     */
    @Test
    void rejectInvalidLoginIds() {
        for (Object loginId : List.of(0L, -7L, "07", "7xyz", "7.5", "18446744073709551623")) {
            List<String> permissions = StpUtil.getPermissionList(loginId);
            assertThat(permissions).as("登录标识 %s", loginId).isEmpty();
        }
    }

    /**
     * 验证个人资料和头像的缓存策略
     *
     * @throws Exception 模拟请求失败
     */
    @Test
    @Sql({"/authorization.sql", "/file-record.sql"})
    void preventProfileCaching() throws Exception {
        String authorization = loginAndGetAuthorizationHeader(mockMvc, "/auth/login", "reader");
        OSS signer = new OssConfig(ossProperties).ossClient();
        try {
            when(ossClient.generatePresignedUrl(ArgumentMatchers.any(GeneratePresignedUrlRequest.class)))
                    .thenAnswer(delegatesTo(signer));
            String response = mockMvc.perform(get("/me").header("Authorization", authorization))
                    .andExpect(status().isOk())
                    .andExpect(header().string("Cache-Control", "no-store"))
                    .andReturn()
                    .getResponse()
                    .getContentAsString();
            String avatarUrl = JsonMapper.shared().readTree(response).at("/data/avatar").asString();
            assertThat(avatarUrl).contains("response-cache-control=no-store");
        } finally {
            signer.shutdown();
        }
    }

    /**
     * 验证博客与后台会话隔离，退出一端不影响另一端
     *
     * @throws Exception 模拟请求失败
     */
    @Test
    void isolateTokens() throws Exception {
        assertThat(StpUtil.getLoginType()).isEqualTo("blog");
        String authorBlogHeader = loginAndGetAuthorizationHeader(mockMvc, "/auth/login", "author");
        String authorAdminHeader = loginAndGetAuthorizationHeader(mockMvc, "/admin/auth/login", " author@example.com ");
        String administratorHeader = loginAndGetAuthorizationHeader(mockMvc, "/admin/auth/login", "admin");
        String readerAdminHeader = "Bearer " + SaManager.getStpLogic("admin").createLoginSession(9L);

        mockMvc.perform(get("/admin/me"))
                .andExpect(header().string("Cache-Control", "no-store"))
                .andExpect(status().isUnauthorized());
        mockMvc.perform(get("/me"))
                .andExpect(status().isUnauthorized());
        mockMvc.perform(get("/blog/probe").header("Authorization", authorBlogHeader))
                .andExpect(status().isOk());
        mockMvc.perform(get("/blog/probe").header("Authorization", authorAdminHeader))
                .andExpect(status().isUnauthorized());
        mockMvc.perform(get("/admin/probe").header("Authorization", administratorHeader))
                .andExpect(status().isOk());
        mockMvc.perform(get("/admin/me").header("Authorization", readerAdminHeader))
                .andExpect(status().isForbidden());
        mockMvc.perform(get("/me").header("Authorization", authorAdminHeader))
                .andExpect(status().isUnauthorized());
        mockMvc.perform(get("/admin/me").header("Authorization", authorBlogHeader))
                .andExpect(status().isUnauthorized());
        mockMvc.perform(post("/auth/logout").header("Authorization", authorAdminHeader))
                .andExpect(status().isUnauthorized());
        mockMvc.perform(post("/admin/auth/logout").header("Authorization", authorBlogHeader))
                .andExpect(status().isUnauthorized());
        mockMvc.perform(post("/admin/auth/logout").header("Authorization", readerAdminHeader))
                .andExpect(status().isOk());

        mockMvc.perform(get("/admin/me").header("Authorization", authorAdminHeader))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.id").value(10))
                .andExpect(jsonPath("$.data.hasPassword").value(1))
                .andExpect(jsonPath("$.data.sources[0]").value("GITHUB"))
                .andExpect(jsonPath("$.data.password").doesNotHaveJsonPath())
                .andExpect(jsonPath("$.data.passwordHash").doesNotHaveJsonPath())
                .andExpect(jsonPath("$.data.token").doesNotHaveJsonPath());
        mockMvc.perform(get("/admin/routes").header("Authorization", authorAdminHeader))
                .andExpect(status().isOk())
                .andExpect(header().string("Cache-Control", "no-store"))
                .andExpect(jsonPath("$.data.length()").value(2))
                .andExpect(jsonPath("$.data[0].id").value(1))
                .andExpect(jsonPath("$.data[1].children[0].id").value(31))
                .andExpect(jsonPath("$.data[1].children[1].parentId").value(3))
                .andExpect(jsonPath("$.data[1].children[1].hideInMenu").value(1));

        String secondAuthorAdminHeader = loginAndGetAuthorizationHeader(mockMvc, "/admin/auth/login", "author");
        mockMvc.perform(post("/admin/auth/logout").header("Authorization", authorAdminHeader))
                .andExpect(status().isOk());
        mockMvc.perform(get("/admin/me").header("Authorization", authorAdminHeader))
                .andExpect(status().isUnauthorized());
        mockMvc.perform(get("/me").header("Authorization", authorBlogHeader))
                .andExpect(status().isOk());
        mockMvc.perform(post("/auth/logout").header("Authorization", authorBlogHeader))
                .andExpect(status().isOk());
        mockMvc.perform(get("/me").header("Authorization", authorBlogHeader))
                .andExpect(status().isUnauthorized());
        mockMvc.perform(get("/admin/me").header("Authorization", secondAuthorAdminHeader))
                .andExpect(status().isOk());
    }

    /**
     * 验证认证结果、登录日志与最近登录时间的一致性
     *
     * @throws Exception 模拟请求失败
     */
    @Test
    void verifyLoginLogs() throws Exception {
        mockMvc.perform(buildLoginRequest("/auth/login", "reader", "汉".repeat(21)))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.msg").value("请求参数错误"))
                .andExpect(jsonPath("$.data").isEmpty());
        mockMvc.perform(buildLoginRequest("/auth/login", "reader@example.com", " password "))
                .andExpect(status().isUnauthorized());
        mockMvc.perform(buildLoginRequest("/auth/login", "reader", "password"))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.msg").value("账号或密码错误"))
                .andExpect(jsonPath("$.data").isEmpty());
        mockMvc.perform(buildLoginRequest("/auth/login", "disabled", " password "))
                .andExpect(status().isForbidden());
        mockMvc.perform(buildLoginRequest("/admin/auth/login", "reader", " password "))
                .andExpect(status().isForbidden());
        mockMvc.perform(buildLoginRequest("/auth/login", "no_password", " password "))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.msg").value("账号或密码错误"));
        User readerBeforeLogin = userService.getById(9L);
        assertThat(readerBeforeLogin.getLastLoginTime()).isNull();
        String readerBlogHeader = loginAndGetAuthorizationHeader(mockMvc, "/auth/login", "reader");
        mockMvc.perform(get("/me").header("Authorization", readerBlogHeader))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.roles[0]").value("USER"))
                .andExpect(jsonPath("$.data.password").doesNotHaveJsonPath())
                .andExpect(jsonPath("$.data.passwordHash").doesNotHaveJsonPath())
                .andExpect(jsonPath("$.data.token").doesNotHaveJsonPath())
                .andExpect(jsonPath("$.data.permissions").isEmpty());

        List<LoginLog> loginLogs = loginLogService.lambdaQuery()
                .orderByAsc(LoginLog::getId)
                .list();
        assertThat(loginLogs).hasSize(6);
        assertThat(loginLogs.getFirst().getUserId()).isNull();
        assertThat(loginLogs.getFirst().getLoginMethod()).isEqualTo("EMAIL");
        assertThat(loginLogs.get(2).getFailureReason()).isEqualTo("账号已停用");
        assertThat(loginLogs.get(3).getLoginEntry()).isEqualTo("ADMIN");
        assertThat(loginLogs.get(3).getSuccess()).isZero();
        assertThat(loginLogs.get(4).getUserId()).isEqualTo(11L);
        assertThat(loginLogs.get(4).getSuccess()).isZero();
        assertThat(loginLogs.getLast().getLoginEntry()).isEqualTo("BLOG");
        assertThat(loginLogs.getLast().getSuccess()).isOne();
        User readerAfterLogin = userService.getById(9L);
        assertThat(readerAfterLogin.getLastLoginTime()).isEqualTo(loginLogs.getLast().getLoginTime());
    }

    /**
     * 验证博客和后台登录请求超限时均返回 429
     *
     * @throws Exception 模拟请求失败
     */
    @Test
    void rejectExcessiveLogins() throws Exception {
        when(stringRedisTemplate.execute(ArgumentMatchers.<RedisScript<Long>>any(), anyList(), eq("60")))
                .thenReturn(11L);
        mockMvc.perform(buildLoginRequest("/auth/login", "reader", " password "))
                .andExpect(status().isTooManyRequests());
        mockMvc.perform(buildLoginRequest("/admin/auth/login", "admin", " password "))
                .andExpect(status().isTooManyRequests());
    }

    /**
     * 编辑菜单时校验父菜单，缺失的菜单不能更新
     *
     * @throws Exception 请求失败
     */
    @Test
    @Sql({"/authorization.sql", "/menu-permission.sql"})
    void updateMenuWithParent() throws Exception {
        String admin = loginAndGetAuthorizationHeader(mockMvc, "/admin/auth/login", "admin");
        String menu = """
                {"title":"文章","path":"/articles","parentId":3,"affix":0,"hideInMenu":0,
                 "hideInBreadcrumb":0,"hideChildrenInMenu":0,"keepAlive":0,"orderNum":1}
                """;
        mockMvc.perform(put("/admin/menus/31").header("Authorization", admin)
                        .contentType("application/json").content(menu))
                .andExpect(status().isOk());
        mockMvc.perform(get("/admin/menus/31").header("Authorization", admin))
                .andExpect(jsonPath("$.data.title").value("文章"));
        mockMvc.perform(put("/admin/menus/999").header("Authorization", admin)
                        .contentType("application/json").content(menu))
                .andExpect(status().isNotFound());
    }

    /**
     * 权限可移至启用菜单，不能移至停用菜单
     *
     * @throws Exception 请求失败
     */
    @Test
    @Sql({"/authorization.sql", "/menu-permission.sql"})
    void updatePermissionMenu() throws Exception {
        String admin = loginAndGetAuthorizationHeader(mockMvc, "/admin/auth/login", "admin");
        String permission = """
                {"menuId":%d,"permissionKey":"article:edit","permissionDesc":"编辑文章"}
                """;
        mockMvc.perform(put("/admin/permissions/2").header("Authorization", admin)
                        .contentType("application/json").content(permission.formatted(3)))
                .andExpect(status().isOk());
        mockMvc.perform(put("/admin/permissions/2").header("Authorization", admin)
                        .contentType("application/json").content(permission.formatted(4)))
                .andExpect(status().isConflict());
        mockMvc.perform(get("/admin/permissions/2").header("Authorization", admin))
                .andExpect(jsonPath("$.data.menuId").value(3));
        mockMvc.perform(put("/admin/permissions/999").header("Authorization", admin)
                        .contentType("application/json").content(permission.formatted(3)))
                .andExpect(status().isNotFound());
    }

    /**
     * 验证菜单和动作权限的启停对已有会话立即生效
     *
     * @throws Exception 模拟请求失败
     */
    @Test
    @Sql({"/authorization.sql", "/menu-permission.sql"})
    void applyMenuAndPermissionChangesImmediately() throws Exception {
        String admin = loginAndGetAuthorizationHeader(mockMvc, "/admin/auth/login", "admin");
        String author = loginAndGetAuthorizationHeader(mockMvc, "/admin/auth/login", "author");
        mockMvc.perform(put("/admin/menus/3/status").header("Authorization", admin)
                        .contentType("application/json").content("{\"isDisable\":1}"))
                .andExpect(status().isOk());
        mockMvc.perform(get("/admin/routes").header("Authorization", author))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.length()").value(1))
                .andExpect(jsonPath("$.data[0].id").value(1));
        mockMvc.perform(get("/admin/menus").param("keyword", " comment ").param("isDisable", "0")
                        .header("Authorization", admin))
                .andExpect(jsonPath("$.data.length()").value(1))
                .andExpect(jsonPath("$.data[0].isDisable").value(1))
                .andExpect(jsonPath("$.data[0].children.length()").value(1))
                .andExpect(jsonPath("$.data[0].children[0].id").value(32));
        mockMvc.perform(get("/admin/probe").header("Authorization", author))
                .andExpect(status().isOk());
        mockMvc.perform(put("/admin/permissions/2/status").header("Authorization", admin)
                        .contentType("application/json").content("{\"status\":0}"))
                .andExpect(status().isOk());
        mockMvc.perform(get("/admin/probe").header("Authorization", author))
                .andExpect(status().isForbidden());
        mockMvc.perform(put("/admin/permissions/2/status").header("Authorization", admin)
                        .contentType("application/json").content("{\"status\":1}"))
                .andExpect(status().isOk());
        mockMvc.perform(get("/admin/probe").header("Authorization", author))
                .andExpect(status().isOk());
    }

    /**
     * 验证菜单标题匹配、仅按状态筛选和空结果
     *
     * @throws Exception 模拟请求失败
     */
    @Test
    @Sql({"/authorization.sql", "/menu-permission.sql"})
    void filterMenuByTitleAndStatus() throws Exception {
        String admin = loginAndGetAuthorizationHeader(mockMvc, "/admin/auth/login", "admin");
        mockMvc.perform(get("/admin/menus").param("keyword", "内容").header("Authorization", admin))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.length()").value(1))
                .andExpect(jsonPath("$.data[0].id").value(3))
                .andExpect(jsonPath("$.data[0].children").isEmpty());
        mockMvc.perform(get("/admin/menus").param("isDisable", "1").header("Authorization", admin))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.length()").value(1))
                .andExpect(jsonPath("$.data[0].id").value(4));
        mockMvc.perform(get("/admin/menus").param("keyword", "内容").param("isDisable", "1")
                        .header("Authorization", admin))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data").isEmpty());
    }

    /**
     * 验证菜单和动作权限的筛选与浏览各自共用列表权限
     *
     * @throws Exception 模拟请求失败
     */
    @Test
    @Sql({"/authorization.sql", "/menu-permission.sql"})
    void checkListPermissionsWithFilters() throws Exception {
        String author = loginAndGetAuthorizationHeader(mockMvc, "/admin/auth/login", "author");
        mockMvc.perform(get("/admin/menus").param("keyword", "  ").header("Authorization", author))
                .andExpect(status().isOk());
        mockMvc.perform(get("/admin/menus").param("isDisable", "0").header("Authorization", author))
                .andExpect(status().isOk());
        mockMvc.perform(get("/admin/permissions").param("menuId", " ").param("pageNum", "1")
                        .header("Authorization", author))
                .andExpect(status().isForbidden());
        mockMvc.perform(get("/admin/permissions").param("menuId", "31").header("Authorization", author))
                .andExpect(status().isForbidden());

        String admin = loginAndGetAuthorizationHeader(mockMvc, "/admin/auth/login", "admin");
        mockMvc.perform(get("/admin/permissions").param("menuId", "31").param("keyword", " article ")
                        .param("pageSize", "1").param("pageNum", "2").header("Authorization", admin))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.total").value(2))
                .andExpect(jsonPath("$.data.rows[0].id").value(3))
                .andExpect(jsonPath("$.data.rows[0].menuId").value(31));
    }

    /**
     * 验证菜单的删除限制及批量删除权限时的授权清理
     *
     * @throws Exception 模拟请求失败
     */
    @Test
    @Sql({"/authorization.sql", "/menu-permission.sql"})
    void deleteMenusAndPermissions() throws Exception {
        String admin = loginAndGetAuthorizationHeader(mockMvc, "/admin/auth/login", "admin");
        mockMvc.perform(delete("/admin/menus/3").header("Authorization", admin))
                .andExpect(status().isConflict());
        mockMvc.perform(delete("/admin/menus/31").header("Authorization", admin))
                .andExpect(status().isConflict());
        mockMvc.perform(delete("/admin/permissions").header("Authorization", admin)
                        .contentType("application/json").content("{\"ids\":[2,3,2,99]}"))
                .andExpect(status().isOk());
        mockMvc.perform(get("/admin/probe").header("Authorization", admin))
                .andExpect(status().isForbidden());
        mockMvc.perform(delete("/admin/menus/31").header("Authorization", admin))
                .andExpect(status().isOk());
        mockMvc.perform(get("/admin/menus/31").header("Authorization", admin))
                .andExpect(status().isNotFound());
        boolean hasMenuGrant = roleMenuService.lambdaQuery()
                .eq(RoleMenu::getMenuId, 31L)
                .exists();
        boolean hasPermissionGrant = rolePermissionService.lambdaQuery()
                .in(RolePermission::getPermissionId, 2L, 3L)
                .exists();
        assertThat(hasMenuGrant).isFalse();
        assertThat(hasPermissionGrant).isFalse();
    }

    /**
     * 验证内嵌页地址、菜单启停和编辑时清空可选字段
     *
     * @throws Exception 模拟请求失败
     */
    @Test
    @Sql({"/authorization.sql", "/menu-permission.sql"})
    void editMenuAndClearLink() throws Exception {
        String admin = loginAndGetAuthorizationHeader(mockMvc, "/admin/auth/login", "admin");
        String menu = """
                {"title":"写作指引","path":"/guide","component":"Iframe","url":"https://example.com",
                 "affix":0,"hideInMenu":0,"hideInBreadcrumb":0,"hideChildrenInMenu":0,"keepAlive":1,"orderNum":7}
                """;
        mockMvc.perform(post("/admin/menus").header("Authorization", admin)
                        .contentType("application/json").content(menu.replace("https", "file")))
                .andExpect(status().isBadRequest());
        String response = mockMvc.perform(post("/admin/menus").header("Authorization", admin)
                        .contentType("application/json").content(menu))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data").isNumber())
                .andReturn()
                .getResponse()
                .getContentAsString();
        String path = "/admin/menus/" + JsonMapper.shared().readTree(response).at("/data").asLong();
        mockMvc.perform(put(path + "/status").header("Authorization", admin)
                        .contentType("application/json").content("{\"isDisable\":1}"))
                .andExpect(status().isOk());
        mockMvc.perform(get(path).header("Authorization", admin))
                .andExpect(jsonPath("$.data.url").value("https://example.com"))
                .andExpect(jsonPath("$.data.children").doesNotHaveJsonPath());
        mockMvc.perform(put(path).header("Authorization", admin).contentType("application/json")
                        .content(menu.replace("\"https://example.com\"", "null").replace("Iframe", "RouteView")))
                .andExpect(status().isOk());
        mockMvc.perform(get(path).header("Authorization", admin))
                .andExpect(jsonPath("$.data.url").isEmpty())
                .andExpect(jsonPath("$.data.isDisable").value(1));
    }

    /**
     * 验证路径、查询参数及 JSON 请求体的业务 ID 和状态类型
     *
     * @throws Exception 模拟请求失败
     */
    @Test
    @Sql({"/authorization.sql", "/menu-permission.sql"})
    void rejectInvalidMenuAndPermissionParameters() throws Exception {
        String admin = loginAndGetAuthorizationHeader(mockMvc, "/admin/auth/login", "admin");
        mockMvc.perform(put("/admin/permissions/99").header("Authorization", admin)
                        .contentType("application/json").content("""
                                {"menuId":31,"permissionKey":"article:read","permissionDesc":"阅读文章"}
                                """))
                .andExpect(status().isNotFound());
        mockMvc.perform(get("/admin/menus/0").header("Authorization", admin))
                .andExpect(status().isBadRequest());
        mockMvc.perform(get("/admin/permissions").param("menuId", "-1").header("Authorization", admin))
                .andExpect(status().isBadRequest());
        mockMvc.perform(get("/admin/permissions").param("menuId", "9223372036854775808")
                        .header("Authorization", admin))
                .andExpect(status().isBadRequest());
        mockMvc.perform(put("/admin/menus/3/status").header("Authorization", admin)
                        .contentType("application/json").content("{\"isDisable\":\"1\"}"))
                .andExpect(status().isBadRequest());
        mockMvc.perform(delete("/admin/permissions").header("Authorization", admin)
                        .contentType("application/json").content("{\"ids\":[\"2\"]}"))
                .andExpect(status().isBadRequest());
        mockMvc.perform(delete("/admin/permissions").header("Authorization", admin)
                        .contentType("application/json").content("{\"ids\":[2,0]}"))
                .andExpect(status().isBadRequest());
        mockMvc.perform(delete("/admin/permissions").header("Authorization", admin)
                        .contentType("application/json").content("{\"ids\":[2,null]}"))
                .andExpect(status().isBadRequest());
        mockMvc.perform(post("/admin/permissions").header("Authorization", admin)
                        .contentType("application/json").content("""
                                {"menuId":"31","permissionKey":"article:read","permissionDesc":"阅读文章"}
                                """))
                .andExpect(status().isBadRequest());
        mockMvc.perform(post("/admin/permissions").header("Authorization", admin)
                        .contentType("application/json").content("""
                                {"menuId":31,"permissionKey":"*","permissionDesc":"全部"}
                                """))
                .andExpect(status().isBadRequest());
    }
}
