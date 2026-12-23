package com.xuan;

import cn.dev33.satoken.annotation.SaCheckLogin;
import cn.dev33.satoken.annotation.SaCheckPermission;
import cn.dev33.satoken.annotation.SaCheckRole;
import cn.dev33.satoken.context.mock.SaTokenContextMockUtil;
import cn.dev33.satoken.exception.NotPermissionException;
import cn.dev33.satoken.filter.SaTokenContextFilterForJakartaServlet;
import cn.dev33.satoken.stp.StpUtil;
import com.xuan.annotation.RateLimit;
import com.xuan.security.authorization.SaTokenAuthorization;
import com.xuan.security.cache.SaTokenGrantCache;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.context.annotation.Import;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.TransactionDefinition;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionTemplate;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.context.WebApplicationContext;

import java.time.Duration;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

/** 使用独立 Redis 和 H2 验证真实会话、路径拦截、注解与数据库授权的组合行为。 */
@EnabledIfEnvironmentVariable(named = "TEST_REDIS_PORT", matches = "[0-9]+")
@SpringBootTest(properties = {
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
    @Autowired private StringRedisTemplate stringRedisTemplate;
    @Autowired private PlatformTransactionManager platformTransactionManager;

    /** 单独提交失效通知，外层测试事务仍会回滚测试数据。 */
    private void invalidate(long userId) {
        TransactionTemplate transaction = new TransactionTemplate(platformTransactionManager);
        transaction.setPropagationBehavior(TransactionDefinition.PROPAGATION_REQUIRES_NEW);
        transaction.executeWithoutResult(status -> satokenGrantCache.invalidateAfterCommit(List.of(userId)));
    }

    @Test
    void invalidatesOnlyAffectedAccountsAfterCommit() {
        token(101);
        token(102);
        String key = "drifting-leaves:grants:version:101";
        String otherKey = "drifting-leaves:grants:version:102";
        TransactionTemplate transaction = new TransactionTemplate(platformTransactionManager);
        transaction.setPropagationBehavior(TransactionDefinition.PROPAGATION_REQUIRES_NEW);

        // 1. 事务内不提前删除版本，回滚后原授权仍可使用。
        transaction.executeWithoutResult(status -> {
            satokenGrantCache.invalidateAfterCommit(List.of(101L));
            assertThat(stringRedisTemplate.hasKey(key)).isTrue();
            status.setRollbackOnly();
        });
        assertThat(stringRedisTemplate.hasKey(key)).isTrue();

        // 2. 提交后只删除目标账号的版本，不改变其他用户的缓存。
        transaction.executeWithoutResult(status -> satokenGrantCache.invalidateAfterCommit(List.of(101L, 101L)));
        assertThat(stringRedisTemplate.hasKey(key)).isFalse();
        assertThat(stringRedisTemplate.hasKey(otherKey)).isTrue();
    }

    /** 建表一次，每个测试对授权关系的改动在结束时回滚。 */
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

    /** 在测试上下文直接建立会话，无需开放测试登录接口。 */
    private String token(long userId) {
        return SaTokenContextMockUtil.setMockContext(() -> StpUtil.createLoginSession(userId));
    }

    @Test
    void sharesQuotaAcrossSessionsButSeparatesAccounts() throws Exception {
        String first = token(101);
        String second = token(101);
        assertThat(second).isNotEqualTo(first);
        mockMvc.perform(get("/quota").header("Authorization", first)).andExpect(status().isOk());
        // 更换令牌和 IP 后仍是同一账号，不能重新获得额度。
        mockMvc.perform(get("/quota").header("Authorization", second).with(request -> {
            request.setRemoteAddr("192.0.2.1");
            return request;
        })).andExpect(status().isTooManyRequests()).andExpect(header().exists("Retry-After"));
        mockMvc.perform(get("/quota").header("Authorization", token(102))).andExpect(status().isOk());
    }

    @Test
    void fallsBackToIpForAnonymousVisitors() throws Exception {
        mockMvc.perform(get("/quota")).andExpect(status().isOk());
        mockMvc.perform(get("/quota").header("Authorization", "invalid")).andExpect(status().isTooManyRequests());
        mockMvc.perform(get("/quota").with(request -> {
            request.setRemoteAddr("192.0.2.2");
            return request;
        })).andExpect(status().isOk());
    }

    @Test
    void separatesPublicAndProtectedRoutes() throws Exception {
        // 1. 前台公开页面、后台登录和验证码不要求提供令牌。
        mockMvc.perform(get("/article/list")).andExpect(status().isOk());
        mockMvc.perform(get("/admin/admin/login")).andExpect(status().isOk());
        mockMvc.perform(get("/admin/admin/sendCode")).andExpect(status().isOk());

        // 2. 路径和注解两种保护方式都应拒绝匿名请求。
        for (String path : new String[]{"/article/auth/me", "/blog/comment/auth/me", "/user/logout",
                "/admin/admin/logout", "/admin/article", "/menu/list", "/role/list", "/permission/list",
                "/sys/users", "/me", "/profile", "/edit"}) {
            mockMvc.perform(get(path)).andExpect(status().isUnauthorized())
                    .andExpect(jsonPath("$.code").value("UNAUTHORIZED"));
        }

        // 3. 普通会员可以访问本人信息并退出，但没有后台入口和作者角色。
        String member = token(102);
        mockMvc.perform(get("/article/auth/me").header("Authorization", member)).andExpect(status().isOk());
        mockMvc.perform(get("/admin/admin/logout").header("Authorization", member)).andExpect(status().isOk());
        mockMvc.perform(get("/sys/users").header("Authorization", member)).andExpect(status().isForbidden());
        mockMvc.perform(get("/admin/article").header("Authorization", member)).andExpect(status().isForbidden())
                .andExpect(jsonPath("$.code").value("FORBIDDEN"));
        mockMvc.perform(get("/author").header("Authorization", member)).andExpect(status().isForbidden());
    }

    @Test
    void refreshesGrantsAndKeepsDataScopeSpecificToEachPermission() throws Exception {
        // 1. 另一个角色的后台入口权限不能扩大文章编辑范围。
        String author = token(101);
        mockMvc.perform(get("/author").header("Authorization", author)).andExpect(status().isOk());
        mockMvc.perform(get("/admin/article").header("Authorization", author)).andExpect(content().string("SELF"));
        // 2. 为同一操作授予更大范围，原令牌在下一次请求即可使用。
        jdbcTemplate.update("INSERT INTO sys_role_permission VALUES(2,12)");
        invalidate(101);
        mockMvc.perform(get("/admin/article").header("Authorization", author)).andExpect(content().string("ALL"));
        // 3. 依次停用权限、停用角色和撤销后台入口权限。
        jdbcTemplate.update("UPDATE sys_permission SET status=0 WHERE permission_id=12");
        invalidate(101);
        mockMvc.perform(get("/admin/article").header("Authorization", author)).andExpect(status().isForbidden());
        jdbcTemplate.update("UPDATE sys_role SET status=0 WHERE role_id=1");
        invalidate(101);
        mockMvc.perform(get("/author").header("Authorization", author)).andExpect(status().isForbidden());
        jdbcTemplate.update("DELETE FROM sys_role_permission WHERE permission_id=1");
        invalidate(101);
        mockMvc.perform(get("/role/list").header("Authorization", author)).andExpect(status().isForbidden());
    }

    @Test
    void checksAccountStatusEvenWithoutRoles() throws Exception {
        // 1. 没有角色的启用账号可以通过方法级和类级登录校验。
        String token = token(103);
        mockMvc.perform(get("/me").header("Authorization", token)).andExpect(status().isOk());
        mockMvc.perform(get("/profile").header("Authorization", token)).andExpect(status().isOk());

        // 2. 停用后继续拒绝已有令牌的访问，但允许用户退出。
        jdbcTemplate.update("UPDATE sys_user SET status=0 WHERE user_id=103");
        invalidate(103);
        mockMvc.perform(get("/profile").header("Authorization", token)).andExpect(status().isForbidden());
        mockMvc.perform(get("/user/logout").header("Authorization", token)).andExpect(status().isOk());
        mockMvc.perform(get("/me").header("Authorization", token)).andExpect(status().isForbidden());
        mockMvc.perform(get("/article/auth/me").header("Authorization", token)).andExpect(status().isForbidden());
        mockMvc.perform(get("/me").header("Authorization", "invalid")).andExpect(status().isUnauthorized());
    }

    @Test
    void refreshesExpiredGrantsWithoutExtendingLogin() throws Exception {
        // 1. 模拟直接改库，手动让 Redis 版本到期，无需等待默认的五分钟。
        String token = token(101);
        long remaining = StpUtil.getTokenTimeout(token);
        jdbcTemplate.update("UPDATE sys_role SET status=0 WHERE role_id=1");
        String key = "drifting-leaves:grants:version:101";
        assertThat(stringRedisTemplate.expire(key, Duration.ZERO)).isTrue();

        // 2. 重新加载授权后角色不可用，但原令牌继续有效且没有续期。
        mockMvc.perform(get("/author").header("Authorization", token)).andExpect(status().isForbidden());
        assertThat(stringRedisTemplate.getExpire(key)).isPositive();
        assertThat(StpUtil.getTokenTimeout(token)).isPositive().isLessThanOrEqualTo(remaining);
    }

    @Test
    void sharesCachedGrantsAndRevokesAllDevices() throws Exception {
        // 1. 登录完成后立即检查缓存，首次请求前已加载权限。
        String first = token(101);
        String second = token(101);
        String key = "drifting-leaves:grants:version:101";
        assertThat(stringRedisTemplate.getExpire(key)).isPositive();

        // 2. 模拟直接修改数据库，确认连续请求读取的是共享会话。
        jdbcTemplate.update("DELETE FROM sys_role_permission WHERE permission_id=12");
        for (String token : new String[]{first, second}) {
            mockMvc.perform(get("/admin/article").header("Authorization", token)).andExpect(content().string("SELF"));
        }

        // 3. 授权失效后两个终端均失去操作权限，登录态仍然有效。
        invalidate(101);
        for (String token : new String[]{first, second}) {
            mockMvc.perform(get("/admin/article").header("Authorization", token)).andExpect(status().isForbidden());
            mockMvc.perform(get("/me").header("Authorization", token)).andExpect(status().isOk());
        }

        // 4. 停用账号后撤销全部终端的登录态。
        jdbcTemplate.update("UPDATE sys_user SET status=0 WHERE user_id=101");
        SaTokenContextMockUtil.setMockContext(() -> satokenGrantCache.revokeAccount(101));
        for (String token : new String[]{first, second}) {
            mockMvc.perform(get("/me").header("Authorization", token)).andExpect(status().isUnauthorized());
        }
        assertThatThrownBy(() -> token(101)).isInstanceOf(NotPermissionException.class);
        assertThat(StpUtil.getTokenValueListByLoginId(101L)).isEmpty();
    }

    /** 验证控制器类上的登录注解同样会检查账号状态。 */
    @TestConfiguration(proxyBeanMethods = false)
    @RestController
    @SaCheckLogin
    static class LoginProbe {
        @GetMapping("/profile")
        public void profile() {}
    }

    /** 仅在测试上下文注册，用于触发不同层级的访问规则。 */
    @TestConfiguration(proxyBeanMethods = false)
    @RestController
    static class Probe {
        @Autowired private SaTokenAuthorization satokenAuthorization;

        @GetMapping("/quota")
        @RateLimit(type = RateLimit.Type.USER, tokens = 1, burstCapacity = 1, timeWindow = 30)
        public void quota() {}

        @GetMapping({"/article/list", "/admin/admin/login", "/admin/admin/sendCode", "/sys/users",
                "/article/auth/me", "/blog/comment/auth/me",
                "/user/logout", "/admin/admin/logout", "/menu/list", "/role/list", "/permission/list"})
        public void route() {}

        @GetMapping("/me")
        @SaCheckLogin
        public void me() {}

        @GetMapping("/author")
        @SaCheckRole("author")
        public void author() {}

        @GetMapping({"/admin/article", "/edit"})
        @SaCheckPermission("blog:article:update")
        public String edit() {
            return satokenAuthorization.dataScope("blog:article:update").name();
        }
    }
}
