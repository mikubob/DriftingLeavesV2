package com.xuan.security.authorization;

import cn.dev33.satoken.annotation.SaCheckLogin;
import cn.dev33.satoken.annotation.SaCheckPermission;
import cn.dev33.satoken.annotation.SaCheckRole;
import cn.dev33.satoken.context.mock.SaTokenContextMockUtil;
import cn.dev33.satoken.exception.NotPermissionException;
import cn.dev33.satoken.filter.SaTokenContextFilterForJakartaServlet;
import cn.dev33.satoken.stp.StpUtil;
import cn.dev33.satoken.stp.parameter.SaLoginParameter;
import com.xuan.annotation.RateLimit;
import com.xuan.mapper.system.UserMapper;
import com.xuan.security.cache.SaTokenGrantCache;
import com.xuan.security.model.Grants;
import jakarta.servlet.http.Cookie;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.context.annotation.Import;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.bean.override.mockito.MockitoSpyBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.RequestPostProcessor;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.TransactionDefinition;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionTemplate;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.context.WebApplicationContext;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.clearInvocations;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.util.List;

/**
 * 使用独立 Redis 和 H2 验证真实会话、路径拦截、注解与数据库授权的组合行为。
 */
@EnabledIfEnvironmentVariable(named = "TEST_REDIS_PORT", matches = "[0-9]+")
@SpringBootTest(properties = {
        "app.sites.blog-base-url=https://blog.test",
        "spring.data.redis.host=127.0.0.1", "spring.data.redis.port=${TEST_REDIS_PORT}",
        "spring.data.redis.password=", "spring.data.redis.database=0",
        "spring.datasource.url=jdbc:h2:mem:authorization;MODE=MySQL",
        "spring.datasource.driver-class-name=org.h2.Driver", "spring.datasource.username=sa",
        "spring.datasource.password=", "spring.datasource.druid.validation-query=SELECT 1"
})
@Import({SaTokenAuthorizationTest.Probe.class, SaTokenAuthorizationTest.LoginProbe.class})
@Transactional
class SaTokenAuthorizationTest {

    private MockMvc mockMvc;
    @Autowired private JdbcTemplate jdbcTemplate;
    @Autowired private SaTokenGrantCache satokenGrantCache;
    @MockitoSpyBean private UserMapper userMapper;
    @Autowired private PlatformTransactionManager platformTransactionManager;

    /**
     * 提交前及回滚后令牌仍有效，提交仅撤销指定账号。
     */
    @Test
    void revokesOnlyAffectedAccountsAfterCommit() {
        String first = token(101);
        String other = token(102);
        TransactionTemplate transaction = new TransactionTemplate(platformTransactionManager);
        transaction.setPropagationBehavior(TransactionDefinition.PROPAGATION_REQUIRES_NEW);
        transaction.executeWithoutResult(status -> {
            satokenGrantCache.revokeAfterCommit(List.of(101L));
            assertThat(StpUtil.getLoginIdByToken(first)).isNotNull();
            status.setRollbackOnly();
        });
        assertThat(StpUtil.getLoginIdByToken(first)).isNotNull();
        transaction.executeWithoutResult(status -> satokenGrantCache.revokeAfterCommit(List.of(101L, 101L)));
        assertThat(StpUtil.getLoginIdByToken(first)).isNull();
        assertThat(StpUtil.getLoginIdByToken(other)).isNotNull();
    }

    /**
     * 建表一次，每个测试对授权关系的改动在结束时回滚。
     *
     * @param jdbcTemplate 授权测试的内存库访问对象
     */
    @BeforeAll
    static void createTables(@Autowired JdbcTemplate jdbcTemplate) {
        jdbcTemplate.execute("""
                CREATE TABLE sys_user(user_id BIGINT, status INT);
                CREATE TABLE sys_role(role_id BIGINT, role_code VARCHAR, data_scope VARCHAR, status INT);
                CREATE TABLE sys_user_role(user_id BIGINT, role_id BIGINT);
                CREATE TABLE sys_permission(permission_id BIGINT, permission_code VARCHAR, status INT);
                CREATE TABLE sys_role_permission(role_id BIGINT, permission_id BIGINT);
                """);
    }

    /**
     * 装配鉴权过滤器并恢复账号与角色授权关系。
     *
     * @param context 测试应用上下文
     */
    @BeforeEach
    void prepare(@Autowired WebApplicationContext context) {
        mockMvc = MockMvcBuilders.webAppContextSetup(context)
                .addFilters(new SaTokenContextFilterForJakartaServlet()).build();
        jdbcTemplate.execute("""
                INSERT INTO sys_user VALUES(101,1),(102,1),(103,1);
                INSERT INTO sys_role VALUES(1,'author','SELF',1),(2,'reviewer','ALL',1),(3,'member','SELF',1);
                INSERT INTO sys_user_role VALUES(101,1),(101,2),(102,3);
                INSERT INTO sys_permission VALUES(1,'admin:access',1),(12,'blog:article:update',1);
                INSERT INTO sys_role_permission VALUES(1,12),(2,1);
                """);
    }

    /**
     * 在测试上下文直接建立会话，无需开放测试登录接口。
     *
     * @param userId 测试账号 ID
     * @return 测试账号的会话令牌
     */
    private String token(long userId) {
        return SaTokenContextMockUtil.setMockContext(() -> StpUtil.createLoginSession(userId,
                new SaLoginParameter().setDeviceType(userId == 101 ? "android" : "blog")));
    }

    /**
     * 博客会话只能由对应来源的 Cookie 提供。
     *
     * @param token 当前博客会话的登录凭据
     * @return 携带博客来源和会话的请求处理器
     */
    private RequestPostProcessor blog(String token) {
        return request -> {
            request.addHeader("Origin", "https://blog.test");
            request.setCookies(new Cookie("__Host-dl-blog-session", token));
            return request;
        };
    }

    /**
     * 同一账号的会话共享限流额度，不同账号相互独立。
     */
    @Test
    void sharesQuotaAcrossSessionsButSeparatesAccounts() throws Exception {
        String first = token(101);
        String second = token(101);
        assertThat(second).isNotEqualTo(first);
        mockMvc.perform(get("/quota").header("Authorization", "Bearer " + first)).andExpect(status().isOk());
        // 更换令牌和 IP 后仍是同一账号，不能重新获得额度。
        mockMvc.perform(get("/quota").header("Authorization", "Bearer " + second).with(request -> {
            request.setRemoteAddr("192.0.2.1");
            return request;
        })).andExpect(status().isTooManyRequests()).andExpect(header().exists("Retry-After"));
        mockMvc.perform(get("/quota").with(blog(token(102)))).andExpect(status().isOk());
    }

    /**
     * 匿名请求按来源IP限流，避免不同访客共用账号额度。
     */
    @Test
    void fallsBackToIpForAnonymousVisitors() throws Exception {
        mockMvc.perform(get("/quota")).andExpect(status().isOk());
        mockMvc.perform(get("/quota")).andExpect(status().isTooManyRequests());
        mockMvc.perform(get("/quota").with(request -> {
            request.setRemoteAddr("192.0.2.2");
            return request;
        })).andExpect(status().isOk());
    }

    /**
     * 公开路由允许匿名访问，受保护路由分别检查登录、角色和权限。
     */
    @Test
    void separatesPublicAndProtectedRoutes() throws Exception {
        // 1. 存活检查允许匿名访问，取图、发码、登录之外的认证接口仍受保护。
        mockMvc.perform(get("/health")).andExpect(status().isOk());
        mockMvc.perform(post("/auth/logout")).andExpect(status().isUnauthorized());

        // 2. 后台入口、本人账号与控制器注解均应拒绝匿名访问。
        for (String path : new String[]{"/admin/categories", "/admin/tags", "/admin/probe", "/admin/article",
                "/me", "/probe/me", "/profile", "/edit"}) {
            mockMvc.perform(get(path)).andExpect(status().isUnauthorized())
                    .andExpect(jsonPath("$.code").value("UNAUTHORIZED"));
        }

        // 3. 普通会员可以访问登录接口，但没有后台入口和作者角色。
        String member = token(102);
        mockMvc.perform(get("/probe/me").with(blog(member))).andExpect(status().isOk());
        mockMvc.perform(get("/admin/probe").with(blog(member))).andExpect(status().isForbidden());
        mockMvc.perform(get("/admin/article").with(blog(member))).andExpect(status().isForbidden())
                .andExpect(jsonPath("$.code").value("FORBIDDEN"));
        mockMvc.perform(get("/author").with(blog(member))).andExpect(status().isForbidden());
    }

    /**
     * 已移除的旧地址不能命中现有控制器。
     */
    @Test
    void legacyPathsHaveNoController() throws Exception {
        for (String path : new String[]{"/article/auth/me", "/blog/comment/auth/me", "/sys/users",
                "/menu/list", "/role/list", "/permission/list", "/admin/admin/login", "/admin/admin/sendCode"}) {
            mockMvc.perform(get(path)).andExpect(status().isNotFound());
        }
    }

    /**
     * 来源或预期账号存在歧义时拒绝请求。
     */
    @Test
    void rejectsAmbiguousOriginsAndExpectedAccounts() throws Exception {
        String member = token(102);
        Cookie cookie = new Cookie("__Host-dl-blog-session", member);
        mockMvc.perform(get("/probe/me").cookie(cookie).header("Origin", "https://blog.test", "https://blog.test"))
                .andExpect(status().isForbidden());
        mockMvc.perform(get("/probe/me").cookie(cookie).header("Referer", "https://user@blog.test/"))
                .andExpect(status().isForbidden());
        mockMvc.perform(get("/probe/me").cookie(cookie).header("Referer", "https://BLOG.test:443/profile"))
                .andExpect(status().isOk());
        mockMvc.perform(post("/auth/logout").cookie(cookie).header("Referer", "https://blog.test/profile")
                        .header("X-Expected-User-Id", "102"))
                .andExpect(status().isForbidden());
        mockMvc.perform(post("/auth/logout").with(blog(member)).header("X-Expected-User-Id", "102", "102"))
                .andExpect(status().isBadRequest());
        mockMvc.perform(get("/probe/me").with(blog(member))).andExpect(status().isOk());
    }

    /**
     * 无论请求成功还是被拒绝，都要清理当前请求的会话上下文。
     */
    @Test
    void clearsSessionAfterSuccessfulAndRejectedRequests() throws Exception {
        String member = token(102);
        mockMvc.perform(get("/probe/me").with(blog(member))).andExpect(status().isOk())
                .andExpect(header().string("Cache-Control", "no-store"));
        mockMvc.perform(get("/probe/me")).andExpect(status().isUnauthorized());
        mockMvc.perform(post("/auth/logout").with(blog(member)).header("X-Expected-User-Id", "103"))
                .andExpect(status().isConflict());
        mockMvc.perform(get("/probe/me")).andExpect(status().isUnauthorized());
    }

    /**
     * 授权变化后重新读取权限，各权限独立计算数据范围。
     */
    @Test
    void refreshesGrantsAndKeepsDataScopeSpecificToEachPermission() throws Exception {
        // 1. 另一个角色的后台入口权限不能扩大文章编辑范围。
        String author = token(101);
        mockMvc.perform(get("/author").header("Authorization", "Bearer " + author)).andExpect(status().isOk());
        mockMvc.perform(get("/admin/article").header("Authorization", "Bearer " + author)).andExpect(content().string("SELF"));
        // 2. 为同一操作授予更大范围，原令牌在下一次请求即可使用。
        jdbcTemplate.update("INSERT INTO sys_role_permission VALUES(2,12)");
        mockMvc.perform(get("/admin/article").header("Authorization", "Bearer " + author)).andExpect(content().string("ALL"));
        // 3. 依次停用权限、停用角色和撤销后台入口权限。
        jdbcTemplate.update("UPDATE sys_permission SET status=0 WHERE permission_id=12");
        mockMvc.perform(get("/admin/article").header("Authorization", "Bearer " + author)).andExpect(status().isForbidden());
        jdbcTemplate.update("UPDATE sys_role SET status=0 WHERE role_id=1");
        mockMvc.perform(get("/author").header("Authorization", "Bearer " + author)).andExpect(status().isForbidden());
        jdbcTemplate.update("DELETE FROM sys_role_permission WHERE permission_id=1");
        mockMvc.perform(get("/admin/probe").header("Authorization", "Bearer " + author)).andExpect(status().isForbidden());
    }

    /**
     * 手动录入的通配符不能扩大操作权限，也不能代替合法角色。
     */
    @Test
    void ignoresWildcardGrants() throws Exception {
        String token = token(101);
        jdbcTemplate.update("INSERT INTO sys_permission VALUES(99,'*',1)");
        jdbcTemplate.update("INSERT INTO sys_role_permission VALUES(2,99)");
        jdbcTemplate.update("UPDATE sys_role SET role_code='*' WHERE role_id=1");
        mockMvc.perform(get("/admin/article").header("Authorization", "Bearer " + token)).andExpect(status().isForbidden());
        mockMvc.perform(get("/author").header("Authorization", "Bearer " + token)).andExpect(status().isForbidden());
        mockMvc.perform(get("/admin/probe").header("Authorization", "Bearer " + token)).andExpect(status().isOk());
    }

    /**
     * 未分配权限时仍能识别启用的账号和角色。
     */
    @Test
    void keepsEnabledAccountsAndRolesWithoutPermissions() {
        // 1. 没有角色时仍有一行账号记录，空权限不能被解释为账号停用。
        token(103);
        Grants guest = SaTokenContextMockUtil.setMockContext(() -> satokenGrantCache.get(103));
        assertThat(guest.isEnabled()).isTrue();
        assertThat(guest.getRoles()).isEmpty();
        assertThat(guest.getPermissions()).isEmpty();

        // 2. 无权限角色保留角色码，停用的角色和权限都不能授予操作范围。
        jdbcTemplate.update("INSERT INTO sys_user_role VALUES(102,2)");
        jdbcTemplate.update("UPDATE sys_role SET status=0 WHERE role_id=2");
        jdbcTemplate.update("INSERT INTO sys_role_permission VALUES(3,12)");
        jdbcTemplate.update("UPDATE sys_permission SET status=0 WHERE permission_id=12");
        token(102);
        Grants member = SaTokenContextMockUtil.setMockContext(() -> satokenGrantCache.get(102));
        assertThat(member.isEnabled()).isTrue();
        assertThat(member.getRoles()).containsExactly("member");
        assertThat(member.getPermissions()).isEmpty();
    }

    /**
     * 未分配角色的账号也要检查启停状态。
     */
    @Test
    void checksAccountStatusEvenWithoutRoles() throws Exception {
        // 1. 没有角色的启用账号可以通过方法级和类级登录校验。
        String token = token(103);
        mockMvc.perform(get("/probe/me").with(blog(token))).andExpect(status().isOk());
        mockMvc.perform(get("/profile").with(blog(token))).andExpect(status().isOk());

        // 2. 停用后继续拒绝已有令牌的访问，但允许用户退出。
        jdbcTemplate.update("UPDATE sys_user SET status=0 WHERE user_id=103");
        mockMvc.perform(get("/profile").with(blog(token))).andExpect(status().isForbidden());
        mockMvc.perform(get("/probe/me").with(blog(token))).andExpect(status().isForbidden());
        mockMvc.perform(get("/me").with(blog(token))).andExpect(status().isForbidden());
        mockMvc.perform(post("/auth/logout").with(blog(token)).header("X-Expected-User-Id", "103"))
                .andExpect(status().isOk());
        mockMvc.perform(get("/probe/me").with(blog(token))).andExpect(status().isUnauthorized());
    }

    /**
     * 同一请求重复鉴权只读一次授权信息，查询不延长会话有效期。
     */
    @Test
    void readsOncePerRequestWithoutExtendingLogin() throws Exception {
        String token = token(101);
        long remaining = StpUtil.getTokenTimeout(token);
        clearInvocations(userMapper);
        mockMvc.perform(get("/admin/article").header("Authorization", "Bearer " + token)).andExpect(status().isOk());
        verify(userMapper).listGrants(101);
        jdbcTemplate.update("UPDATE sys_role SET status=0 WHERE role_id=1");
        mockMvc.perform(get("/admin/article").header("Authorization", "Bearer " + token)).andExpect(status().isForbidden());
        verify(userMapper, times(2)).listGrants(101);
        assertThat(StpUtil.getTokenTimeout(token)).isPositive().isLessThanOrEqualTo(remaining);
    }

    /**
     * 数据库直接修改授权后，不同终端的后续请求都能读取新结果。
     */
    @Test
    void reloadsDirectChangesAcrossDevices() throws Exception {
        String first = token(101);
        String second = token(101);
        // 直接改库后两端下一请求都不能沿用旧权限，登录态仍然有效。
        jdbcTemplate.update("DELETE FROM sys_role_permission WHERE permission_id=12");
        for (String token : new String[]{first, second}) {
            mockMvc.perform(get("/admin/article").header("Authorization", "Bearer " + token)).andExpect(status().isForbidden());
            mockMvc.perform(get("/probe/me").header("Authorization", "Bearer " + token)).andExpect(status().isOk());
        }

        // 停用账号后撤销全部终端的登录态。
        jdbcTemplate.update("UPDATE sys_user SET status=0 WHERE user_id=101");
        SaTokenContextMockUtil.setMockContext(() -> satokenGrantCache.revokeAccount(101));
        for (String token : new String[]{first, second}) {
            mockMvc.perform(get("/probe/me").header("Authorization", "Bearer " + token)).andExpect(status().isUnauthorized());
        }
        assertThatThrownBy(() -> token(101)).isInstanceOf(NotPermissionException.class);
        assertThat(StpUtil.getTokenValueListByLoginId(101L)).isEmpty();
    }

    /**
     * 同一权限取角色并集，多项权限再取交集，已限定本人也不能跳过后续权限。
     */
    @Test
    void intersectsRequiredScopes() throws Exception {
        String token = token(101);
        String path = "/admin/intersection";
        mockMvc.perform(get(path).header("Authorization", "Bearer " + token)).andExpect(status().isForbidden());
        jdbcTemplate.update("INSERT INTO sys_permission VALUES(14,'blog:article:publish',1)");
        jdbcTemplate.update("INSERT INTO sys_role_permission VALUES(2,14)");
        mockMvc.perform(get(path).header("Authorization", "Bearer " + token)).andExpect(content().string("SELF"));
        jdbcTemplate.update("INSERT INTO sys_role_permission VALUES(2,12)");
        mockMvc.perform(get(path).header("Authorization", "Bearer " + token)).andExpect(content().string("ALL"));
        jdbcTemplate.update("UPDATE sys_role_permission SET role_id=1 WHERE permission_id=14");
        mockMvc.perform(get(path).header("Authorization", "Bearer " + token)).andExpect(content().string("SELF"));
    }

    /**
     * 验证控制器类上的登录注解同样会检查账号状态。
     */
    @TestConfiguration(proxyBeanMethods = false)
    @RestController
    @SaCheckLogin
    static class LoginProbe {
        /**
         * 验证控制器类上的登录注解对当前请求生效。
         */
        @GetMapping("/profile")
        public void profile() {
        }
    }

    /**
     * 仅在测试上下文注册，用于触发不同层级的访问规则。
     */
    @TestConfiguration(proxyBeanMethods = false)
    @RestController
    static class Probe {
        @Autowired private SaTokenAuthorization satokenAuthorization;

        /**
         * 触发按用户限流的测试入口。
         */
        @GetMapping("/quota")
        @RateLimit(type = RateLimit.Type.USER, tokens = 1, burstCapacity = 1, timeWindow = 30)
        public void quota() {
        }

        /**
         * 单独验证后台路径的入口权限。
         */
        @GetMapping("/admin/probe")
        public void route() {
        }

        /**
         * 验证方法上的登录检查。
         */
        @GetMapping("/probe/me")
        @SaCheckLogin
        public void me() {
        }

        /**
         * 验证当前账号是否拥有指定角色。
         */
        @GetMapping("/author")
        @SaCheckRole("author")
        public void author() {
        }

        /**
         * 计算编辑和发布权限共同允许的数据范围。
         *
         * @return 两项权限的数据范围交集
         */
        @GetMapping("/admin/intersection")
        public String intersection() {
            return satokenAuthorization.dataScope("blog:article:update", "blog:article:publish").name();
        }

        /**
         * 查询当前账号的文章编辑范围。
         *
         * @return 当前账号的文章编辑范围
         */
        @GetMapping({"/admin/article", "/edit"})
        @SaCheckPermission("blog:article:update")
        public String edit() {
            return satokenAuthorization.dataScope("blog:article:update").name();
        }
    }
}
