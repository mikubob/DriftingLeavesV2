package xyz.xuan.server.config;

import cn.dev33.satoken.SaManager;
import cn.dev33.satoken.annotation.SaCheckLogin;
import cn.dev33.satoken.annotation.SaCheckPermission;
import cn.dev33.satoken.dao.SaTokenDao;
import cn.dev33.satoken.dao.SaTokenDaoDefaultImpl;
import cn.dev33.satoken.stp.StpUtil;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentMatchers;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.context.TestComponent;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Import;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.data.redis.core.script.RedisScript;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.context.jdbc.Sql;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RestController;
import tools.jackson.databind.json.JsonMapper;
import xyz.xuan.pojo.dto.PasswordLoginDTO;
import xyz.xuan.pojo.entity.LoginLog;
import xyz.xuan.pojo.entity.RoleMenu;
import xyz.xuan.pojo.entity.RolePermission;
import xyz.xuan.pojo.entity.User;
import xyz.xuan.pojo.vo.LoginTokenVO;
import xyz.xuan.server.service.LoginLogService;
import xyz.xuan.server.service.RoleMenuService;
import xyz.xuan.server.service.RolePermissionService;
import xyz.xuan.server.service.UserService;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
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
@SpringBootTest(properties = {
        "spring.datasource.type=org.springframework.jdbc.datasource.DriverManagerDataSource",
        "spring.datasource.url=jdbc:h2:mem:authorization;MODE=MySQL",
        "spring.datasource.username=sa",
        "spring.datasource.password=",
        "spring.data.redis.host=127.0.0.1",
        "spring.data.redis.port=1",
        "app.oss.endpoint=https://oss.example.com",
        "app.oss.region=cn-hangzhou",
        "app.oss.bucket=test-bucket",
        "app.oss.access-key-id=test",
        "app.oss.access-key-secret=test"
})
@Transactional
@AutoConfigureMockMvc
@Import(SaTokenConfigTest.ProbeController.class)
@Sql("/authorization.sql")
class SaTokenConfigTest {

    @MockitoBean
    private StringRedisTemplate stringRedisTemplate;

    private SaTokenDao originalSaTokenDao;

    /**
     * 使用内存会话和模拟的限流计数，避免连接外部 Redis
     */
    @BeforeEach
    void useMemorySessions() {
        when(stringRedisTemplate.execute(ArgumentMatchers.<RedisScript<Long>>any(), anyList(), eq("60")))
                .thenReturn(1L);
        originalSaTokenDao = SaManager.getSaTokenDao();
        SaManager.setSaTokenDao(new SaTokenDaoDefaultImpl());
    }

    /**
     * 恢复测试前的会话存储，避免影响其他测试
     */
    @AfterEach
    void restoreSessions() {
        SaManager.setSaTokenDao(originalSaTokenDao);
    }

    /**
     * 验证账号去除首尾空白，密码保持原值，打印登录对象时不暴露凭据
     */
    @Test
    void verifyLoginCredentials() {
        PasswordLoginDTO passwordLoginDTO = new PasswordLoginDTO();
        passwordLoginDTO.setAccount("  author  ");
        passwordLoginDTO.setPassword(" password ");
        assertThat(passwordLoginDTO.getAccount()).isEqualTo("author");
        assertThat(passwordLoginDTO.getPassword()).isEqualTo(" password ");
        assertThat(passwordLoginDTO.toString()).doesNotContain(passwordLoginDTO.getPassword());

        LoginTokenVO loginTokenVO = new LoginTokenVO("test-token", 7200);
        assertThat(loginTokenVO.toString()).doesNotContain(loginTokenVO.getToken());
    }

    /**
     * 验证指定账号的授权范围、启停状态和跨角色去重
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
     * 防止非标准登录标识被转换为有效的管理员 ID
     */
    @Test
    void rejectInvalidLoginIds() {
        for (Object loginId : List.of(0L, -7L, "07", "7xyz", "7.5", "18446744073709551623")) {
            List<String> permissions = StpUtil.getPermissionList(loginId);
            assertThat(permissions).as("登录标识 %s", loginId).isEmpty();
        }
    }

    /**
     * 验证个人资料与私有头像都禁止缓存，仅在本地生成签名
     *
     * @param mockMvc 模拟请求客户端
     * @throws Exception 模拟请求失败
     */
    @Test
    @Sql(scripts = "/authorization.sql", statements = "UPDATE `user` SET avatar = 'avatar.jpg' WHERE id = 10")
    void preventProfileCaching(@Autowired MockMvc mockMvc) throws Exception {
        String authorization = loginAndGetAuthorizationHeader(mockMvc, "/auth/login", "author");
        String response = mockMvc.perform(get("/me").header("Authorization", authorization))
                .andExpect(status().isOk())
                .andExpect(header().string("Cache-Control", "no-store"))
                .andReturn().getResponse().getContentAsString();
        String avatarUrl = JsonMapper.shared().readTree(response).at("/data/avatar").asString();
        assertThat(avatarUrl).contains("response-cache-control=no-store");
    }

    /**
     * 使用内存会话验证跨端访问、权限和独立退出
     *
     * @param mockMvc 模拟请求客户端
     * @throws Exception 模拟请求失败
     */
    @Test
    void isolateTokens(@Autowired MockMvc mockMvc) throws Exception {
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
                .andExpect(jsonPath("$.data.passwordHash").doesNotExist());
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
     * 验证认证失败不更新最近登录时间，成功后账号与日志使用同一登录时间
     *
     * @param mockMvc         模拟请求客户端
     * @param loginLogService 登录日志服务
     * @param userService     用户服务
     * @throws Exception 模拟请求失败
     */
    @Test
    void verifyLoginLogs(@Autowired MockMvc mockMvc, @Autowired LoginLogService loginLogService,
                         @Autowired UserService userService) throws Exception {
        mockMvc.perform(buildLoginRequest("/auth/login", "reader", "汉".repeat(25)))
                .andExpect(status().isBadRequest());
        mockMvc.perform(buildLoginRequest("/auth/login", "reader@example.com", " password "))
                .andExpect(status().isUnauthorized());
        mockMvc.perform(buildLoginRequest("/auth/login", "reader", "password"))
                .andExpect(status().isUnauthorized());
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
     * @param mockMvc 模拟请求客户端
     * @throws Exception 模拟请求失败
     */
    @Test
    void rejectExcessiveLogins(@Autowired MockMvc mockMvc) throws Exception {
        when(stringRedisTemplate.execute(ArgumentMatchers.<RedisScript<Long>>any(), anyList(), eq("60")))
                .thenReturn(11L);
        mockMvc.perform(buildLoginRequest("/auth/login", "reader", " password "))
                .andExpect(status().isTooManyRequests());
        mockMvc.perform(buildLoginRequest("/admin/auth/login", "admin", " password "))
                .andExpect(status().isTooManyRequests());
    }

    /**
     * 用原令牌验证菜单停用只隐藏路由分支，停用动作权限立即禁止访问
     *
     * @param mockMvc 模拟请求客户端
     * @throws Exception 模拟请求失败
     */
    @Test
    @Sql({"/authorization.sql", "/menu-permission.sql"})
    void applyMenuAndPermissionChangesImmediately(@Autowired MockMvc mockMvc) throws Exception {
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
     * @param mockMvc 模拟请求客户端
     * @throws Exception 模拟请求失败
     */
    @Test
    @Sql({"/authorization.sql", "/menu-permission.sql"})
    void filterMenuByTitleAndStatus(@Autowired MockMvc mockMvc) throws Exception {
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
     * 验证空白筛选只需列表权限，实际筛选只需搜索权限
     *
     * @param mockMvc 模拟请求客户端
     * @throws Exception 模拟请求失败
     */
    @Test
    @Sql({"/authorization.sql", "/menu-permission.sql"})
    void separateListAndSearchPermissions(@Autowired MockMvc mockMvc) throws Exception {
        String author = loginAndGetAuthorizationHeader(mockMvc, "/admin/auth/login", "author");
        mockMvc.perform(get("/admin/menus").param("keyword", "  ").header("Authorization", author))
                .andExpect(status().isOk());
        mockMvc.perform(get("/admin/menus").param("isDisable", "0").header("Authorization", author))
                .andExpect(status().isForbidden());
        mockMvc.perform(get("/admin/permissions").param("menuId", " ").param("pageNum", "1")
                        .header("Authorization", author))
                .andExpect(status().isForbidden());
        mockMvc.perform(get("/admin/permissions").param("menuId", "31").param("keyword", " article ")
                        .param("pageSize", "1").param("pageNum", "2").header("Authorization", author))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.total").value(2))
                .andExpect(jsonPath("$.data.rows[0].id").value(3))
                .andExpect(jsonPath("$.data.rows[0].menuId").value(31));
    }

    /**
     * 验证菜单引用限制、权限批量去重和关联授权清理
     *
     * @param mockMvc               模拟请求客户端
     * @param roleMenuService       角色菜单关联服务
     * @param rolePermissionService 角色权限关联服务
     * @throws Exception 模拟请求失败
     */
    @Test
    @Sql({"/authorization.sql", "/menu-permission.sql"})
    void deleteMenusAndPermissions(@Autowired MockMvc mockMvc, @Autowired RoleMenuService roleMenuService,
                                   @Autowired RolePermissionService rolePermissionService) throws Exception {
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
     * @param mockMvc 模拟请求客户端
     * @throws Exception 模拟请求失败
     */
    @Test
    @Sql({"/authorization.sql", "/menu-permission.sql"})
    void editMenuAndClearLink(@Autowired MockMvc mockMvc) throws Exception {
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
                .andReturn().getResponse().getContentAsString();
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
     * @param mockMvc 模拟请求客户端
     * @throws Exception 模拟请求失败
     */
    @Test
    @Sql({"/authorization.sql", "/menu-permission.sql"})
    void rejectInvalidMenuAndPermissionParameters(@Autowired MockMvc mockMvc) throws Exception {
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

    /**
     * 构造两端通用的密码登录请求
     *
     * @param path     登录接口路径
     * @param account  登录账号
     * @param password 本站密码
     * @return 登录请求构造器
     */
    private MockHttpServletRequestBuilder buildLoginRequest(String path, String account, String password) {
        return post(path).contentType("application/json").content("""
                {"account":"%s","password":"%s"}
                """.formatted(account, password));
    }

    /**
     * 使用测试账号登录并获取认证请求头
     *
     * @param mockMvc 模拟请求客户端
     * @param path    登录接口路径
     * @param account 登录账号
     * @return 带 Bearer 前缀的令牌
     * @throws Exception 模拟请求失败
     */
    private String loginAndGetAuthorizationHeader(MockMvc mockMvc, String path, String account) throws Exception {
        String response = mockMvc.perform(buildLoginRequest(path, account, " password "))
                .andExpect(status().isOk())
                .andExpect(header().string("Cache-Control", "no-store"))
                .andExpect(jsonPath("$.data.token").isNotEmpty())
                .andExpect(jsonPath("$.data.expiresIn").isNumber())
                .andReturn().getResponse().getContentAsString();
        return "Bearer " + JsonMapper.shared().readTree(response).at("/data/token").asString();
    }

    /**
     * 为会话和权限注解提供独立的测试接口
     */
    @TestComponent
    @RestController
    static class ProbeController {

        /**
         * 验证未指定登录类型时使用博客会话
         */
        @GetMapping("/blog/probe")
        @SaCheckLogin
        void checkBlogLogin() {
        }

        /**
         * 验证后台操作权限只使用后台会话
         */
        @GetMapping("/admin/probe")
        @SaCheckPermission(type = "admin", value = "article:edit")
        void checkAdminPermission() {
        }
    }
}
