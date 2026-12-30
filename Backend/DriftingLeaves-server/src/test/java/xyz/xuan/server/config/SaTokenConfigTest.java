package xyz.xuan.server.config;

import cn.dev33.satoken.SaManager;
import cn.dev33.satoken.annotation.SaCheckLogin;
import cn.dev33.satoken.annotation.SaCheckPermission;
import cn.dev33.satoken.dao.SaTokenDaoDefaultImpl;
import cn.dev33.satoken.stp.StpLogic;
import cn.dev33.satoken.stp.StpUtil;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.context.TestComponent;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Import;
import org.springframework.test.context.jdbc.Sql;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RestController;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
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
        "spring.data.redis.port=1"
})
@Transactional
@AutoConfigureMockMvc
@Import(SaTokenConfigTest.ProbeController.class)
@Sql("/authorization.sql")
class SaTokenConfigTest {

    /**
     * 验证指定账号的授权范围、启停状态和跨角色去重
     */
    @Test
    void queryAccountGrants() {
        assertThat(StpUtil.getRoleList("7")).containsExactlyInAnyOrder("ADMIN", "EDITOR");
        assertThat(StpUtil.getPermissionList(7L)).containsExactlyInAnyOrder("admin:access", "article:edit");
        assertThat(StpUtil.getRoleList(8L)).isEmpty();
        assertThat(StpUtil.getPermissionList("8")).isEmpty();
        assertThat(StpUtil.getPermissionList("9")).containsExactly("article:edit");
        assertThat(StpUtil.getPermissionList("18446744073709551623")).isEmpty();
    }

    /**
     * 使用内存会话验证跨端访问、权限和独立退出
     *
     * @param mvc 模拟请求客户端
     * @throws Exception 模拟请求失败
     */
    @Test
    void isolateTokens(@Autowired MockMvc mvc) throws Exception {
        StpLogic admin = SaManager.getStpLogic("admin");
        assertThat(StpUtil.getLoginType()).isEqualTo("blog");
        var original = SaManager.getSaTokenDao();
        try {
            SaManager.setSaTokenDao(new SaTokenDaoDefaultImpl());
            String blogToken = StpUtil.createLoginSession(7L);
            String adminToken = admin.createLoginSession(7L);
            String deniedHeader = "Bearer " + admin.createLoginSession(9L);
            String blogHeader = "Bearer " + blogToken;
            String adminHeader = "Bearer " + adminToken;

            mvc.perform(post("/admin/auth/login")).andExpect(status().isOk());
            mvc.perform(post("/auth/login")).andExpect(status().isOk());
            mvc.perform(get("/admin/me")).andExpect(status().isUnauthorized());
            mvc.perform(get("/me")).andExpect(status().isUnauthorized());
            mvc.perform(get("/me").header("Authorization", blogHeader)).andExpect(status().isOk());
            mvc.perform(get("/blog/probe").header("Authorization", blogHeader)).andExpect(status().isOk());
            mvc.perform(get("/blog/probe").header("Authorization", adminHeader)).andExpect(status().isUnauthorized());
            mvc.perform(get("/admin/me").header("Authorization", adminHeader)).andExpect(status().isOk());
            mvc.perform(get("/admin/probe").header("Authorization", adminHeader)).andExpect(status().isOk());
            mvc.perform(get("/admin/me").header("Authorization", deniedHeader)).andExpect(status().isForbidden());
            mvc.perform(get("/me").header("Authorization", adminHeader)).andExpect(status().isUnauthorized());
            mvc.perform(get("/admin/me").header("Authorization", blogHeader)).andExpect(status().isUnauthorized());
            mvc.perform(post("/auth/logout").header("Authorization", adminHeader)).andExpect(status().isUnauthorized());
            mvc.perform(post("/admin/auth/logout").header("Authorization", blogHeader)).andExpect(status().isUnauthorized());
            mvc.perform(post("/auth/logout").header("Authorization", blogHeader)).andExpect(status().isOk());
            mvc.perform(post("/admin/auth/logout").header("Authorization", deniedHeader)).andExpect(status().isOk());

            admin.logoutByTokenValue(adminToken);
            mvc.perform(get("/admin/me").header("Authorization", adminHeader)).andExpect(status().isUnauthorized());
            mvc.perform(get("/me").header("Authorization", blogHeader)).andExpect(status().isOk());
            String nextAdminToken = admin.createLoginSession(7L);
            StpUtil.logoutByTokenValue(blogToken);
            mvc.perform(get("/me").header("Authorization", blogHeader)).andExpect(status().isUnauthorized());
            mvc.perform(get("/admin/me").header("Authorization", "Bearer " + nextAdminToken)).andExpect(status().isOk());
        } finally {
            SaManager.setSaTokenDao(original);
        }
    }

    /**
     * 仅在本测试中提供拦截器匹配路径
     */
    @TestComponent
    @RestController
    static class ProbeController {

        /** 验证两端登录和退出的访问规则 */
        @PostMapping({"/auth/login", "/admin/auth/login", "/auth/logout", "/admin/auth/logout"})
        void auth() {
        }

        /** 验证两端的身份校验 */
        @GetMapping({"/me", "/admin/me"})
        void profile() {
        }

        /** 验证默认登录注解使用博客会话 */
        @GetMapping("/blog/probe")
        @SaCheckLogin
        void blog() {
        }

        /** 验证后台动作权限使用后台会话 */
        @GetMapping("/admin/probe")
        @SaCheckPermission(type = "admin", value = "article:edit")
        void permission() {
        }
    }
}
