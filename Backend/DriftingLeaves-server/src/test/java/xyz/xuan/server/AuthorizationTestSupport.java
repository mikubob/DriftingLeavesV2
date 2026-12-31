package xyz.xuan.server;

import cn.dev33.satoken.SaManager;
import cn.dev33.satoken.annotation.SaCheckLogin;
import cn.dev33.satoken.annotation.SaCheckPermission;
import cn.dev33.satoken.dao.SaTokenDao;
import cn.dev33.satoken.dao.SaTokenDaoDefaultImpl;
import com.aliyun.oss.OSS;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.mockito.ArgumentMatchers;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.context.TestComponent;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Import;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.data.redis.core.script.RedisScript;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import tools.jackson.databind.json.JsonMapper;

import static org.mockito.ArgumentMatchers.anyList;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * 授权接口测试环境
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
@Import(AuthorizationTestSupport.ProbeController.class)
public abstract class AuthorizationTestSupport {

    @MockitoBean
    protected StringRedisTemplate stringRedisTemplate;

    @MockitoBean
    protected OSS ossClient;

    private SaTokenDao originalSaTokenDao;

    /**
     * 初始化内存会话和模拟限流计数
     */
    @BeforeEach
    void useMemorySessions() {
        when(stringRedisTemplate.execute(ArgumentMatchers.<RedisScript<Long>>any(), anyList(), eq("60")))
                .thenReturn(1L);
        originalSaTokenDao = SaManager.getSaTokenDao();
        SaManager.setSaTokenDao(new SaTokenDaoDefaultImpl());
    }

    /**
     * 恢复测试前的会话存储
     */
    @AfterEach
    void restoreSessions() {
        SaManager.setSaTokenDao(originalSaTokenDao);
    }

    /**
     * 构造两端通用的密码登录请求
     *
     * @param path     登录接口路径
     * @param account  登录账号
     * @param password 本站密码
     * @return 登录请求构造器
     */
    protected MockHttpServletRequestBuilder buildLoginRequest(String path, String account, String password) {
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
    protected String loginAndGetAuthorizationHeader(MockMvc mockMvc, String path, String account) throws Exception {
        String response = mockMvc.perform(buildLoginRequest(path, account, " password "))
                .andExpect(status().isOk())
                .andExpect(header().string("Cache-Control", "no-store"))
                .andExpect(jsonPath("$.data.token").isNotEmpty())
                .andExpect(jsonPath("$.data.expiresIn").isNumber())
                .andExpect(jsonPath("$.data.password").doesNotHaveJsonPath())
                .andExpect(jsonPath("$.data.passwordHash").doesNotHaveJsonPath())
                .andReturn().getResponse().getContentAsString();
        return "Bearer " + JsonMapper.shared().readTree(response).at("/data/token").asString();
    }

    /**
     * 为会话和权限注解提供独立的测试接口
     */
    @TestComponent
    @RestController
    public static class ProbeController {

        /**
         * 提供首页和简历的 IP 封禁测试入口
         */
        @RequestMapping(value = {"/site", "/social-links", "/cv/skills", "/page-views", "/heartbeat"}, params = "probe")
        void checkPublicAccess() {
        }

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
