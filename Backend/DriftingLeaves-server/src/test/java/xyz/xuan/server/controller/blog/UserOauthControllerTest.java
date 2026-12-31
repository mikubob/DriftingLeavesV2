package xyz.xuan.server.controller.blog;

import cn.hutool.core.codec.Base64;
import cn.hutool.core.util.IdUtil;
import com.xkcoding.http.HttpUtil;
import com.xkcoding.http.support.HttpHeader;
import com.xkcoding.http.support.SimpleHttpResponse;
import lombok.RequiredArgsConstructor;
import org.apache.commons.codec.digest.DigestUtils;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentMatchers;
import org.mockito.MockedStatic;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.data.redis.core.ValueOperations;
import org.springframework.data.redis.core.script.RedisScript;
import org.springframework.http.HttpMethod;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.test.context.TestPropertySource;
import org.springframework.test.context.bean.override.convention.TestBean;
import org.springframework.test.context.jdbc.Sql;
import org.springframework.test.context.jdbc.SqlMergeMode;
import org.springframework.test.web.client.MockRestServiceServer;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.LinkedMultiValueMap;
import org.springframework.util.MultiValueMap;
import org.springframework.web.client.RestClient;
import org.springframework.web.util.UriComponentsBuilder;
import org.springframework.web.util.UriUtils;
import tools.jackson.databind.json.JsonMapper;
import xyz.xuan.pojo.entity.LoginLog;
import xyz.xuan.pojo.entity.User;
import xyz.xuan.server.AuthorizationTestSupport;
import xyz.xuan.server.properties.UserOauthProperties;
import xyz.xuan.server.service.LoginLogService;
import xyz.xuan.server.service.UserOauthService;
import xyz.xuan.server.service.UserRoleService;
import xyz.xuan.server.service.UserService;

import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.contains;
import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.nullValue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyList;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.doAnswer;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.mockStatic;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.content;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.header;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.method;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.requestTo;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withServerError;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withStatus;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withSuccess;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * 第三方登录、绑定及登录方式保护测试
 */
@Transactional(propagation = Propagation.NOT_SUPPORTED)
@SqlMergeMode(SqlMergeMode.MergeMode.MERGE)
@Sql(scripts = "/authorization.sql", statements = "SET DB_CLOSE_DELAY -1")
@Sql(statements = "SET DB_CLOSE_DELAY 0", executionPhase = Sql.ExecutionPhase.AFTER_TEST_METHOD)
@TestPropertySource(properties = {
        "app.environment=test", "app.verification.oauth-state-ttl=3m",
        "DL_BLOG_URL=https://blog.example.com", "DL_ORIGINS=https://blog.example.com,https://other.example.com",
        "DL_GITHUB_CLIENT_ID=gh", "DL_GITHUB_CLIENT_SECRET=secret",
        "DL_GITHUB_REDIRECT_URI=https://blog.example.com/oauth/callback/github",
        "DL_GITEE_CLIENT_ID=ge", "DL_GITEE_CLIENT_SECRET=secret",
        "DL_GITEE_REDIRECT_URI=https://blog.example.com/oauth/callback/gitee"
})
@RequiredArgsConstructor(onConstructor_ = @Autowired)
class UserOauthControllerTest extends AuthorizationTestSupport {

    private static final String AUTHORIZE = "/auth/oauth/{source}/authorize";
    private static final String CALLBACK = "/auth/oauth/{source}/callback";
    private static final String REDIRECT = "https://blog.example.com/oauth/callback/";
    private static final String AUTHOR = "10010";
    private static MockRestServiceServer platform;

    private MockedStatic<HttpUtil> githubHttp;

    @TestBean
    private RestClient justAuthRestClient;

    private final MockMvc mockMvc;
    private final UserOauthProperties properties;
    private final UserService userService;
    private final UserRoleService userRoleService;
    private final UserOauthService userOauthService;
    private final LoginLogService loginLogService;
    private final Map<String, String> cache = new ConcurrentHashMap<>();

    /**
     * 拦截平台 HTTP 请求，禁止访问真实平台
     *
     * @return 模拟授权客户端
     */
    static RestClient justAuthRestClient() {
        RestClient.Builder builder = RestClient.builder();
        platform = MockRestServiceServer.bindTo(builder).build();
        return builder.build();
    }

    /**
     * 隔离 JustAuth 的网络请求并模拟 Redis 一次性状态和授权码去重
     */
    @BeforeEach
    @SuppressWarnings("unchecked")
    void prepareAuthorization() {
        // GitHub 用户资料由 JustAuth 直接通过 simple-http 请求
        githubHttp = mockStatic(HttpUtil.class);
        ValueOperations<String, String> values = mock(ValueOperations.class);
        when(stringRedisTemplate.opsForValue()).thenReturn(values);
        doAnswer(invocation -> {
            String key = invocation.getArgument(0);
            String value = invocation.getArgument(1);
            Duration ttl = invocation.getArgument(2);
            assertThat(key).startsWith("dl:test:oauth:state:");
            assertThat(ttl).isEqualTo(Duration.ofMinutes(3));
            cache.put(key, value);
            return null;
        }).when(values).set(anyString(), anyString(), any(Duration.class));
        when(values.getAndDelete(anyString())).thenAnswer(invocation -> cache.remove(invocation.getArgument(0)));
        when(values.setIfAbsent(anyString(), eq("1"), any(Duration.class))).thenAnswer(invocation -> {
            String key = invocation.getArgument(0);
            assertThat(key).matches("dl:test:oauth:code:(GITHUB|GITEE):[a-f0-9]{64}");
            String previous = cache.putIfAbsent(key, "1");
            return previous == null;
        });
    }

    /**
     * 恢复测试配置并核对平台请求次数
     */
    @AfterEach
    void verifyPlatform() {
        githubHttp.close();
        properties.getGithub().setRedirectUri(REDIRECT + "github");
        properties.getGitee().setClientSecret("secret");
        platform.verify();
        platform.reset();
    }

    /**
     * 校验固定回跳地址、来源、平台开关和用途
     *
     * @throws Exception 请求失败
     */
    @Test
    void validateProviders() throws Exception {
        mockMvc.perform(get("/auth/oauth/providers"))
                .andExpect(jsonPath("$.data", contains("GITHUB", "GITEE")));
        mockMvc.perform(get(AUTHORIZE, "github").param("action", "LOGIN")).andExpect(status().isBadRequest());
        mockMvc.perform(get(AUTHORIZE, "GITHUB").param("action", "OTHER")).andExpect(status().isBadRequest());
        mockMvc.perform(get(AUTHORIZE, "GITHUB").param("action", "BIND")).andExpect(status().isUnauthorized());
        mockMvc.perform(get(AUTHORIZE, "GITHUB").param("action", "LOGIN")
                        .header("Origin", "https://other.example.com"))
                .andExpect(status().isForbidden());
        properties.getGithub().setRedirectUri("https://blog.example.com.evil.test/oauth/callback/github");
        properties.getGitee().setClientSecret("");
        mockMvc.perform(get("/auth/oauth/providers")).andExpect(jsonPath("$.data").isEmpty());
        mockMvc.perform(get(AUTHORIZE, "GITHUB").param("action", "LOGIN")).andExpect(status().isNotFound());
        String confirmed = confirmPassword("author");
        mockMvc.perform(delete("/me/password").header("Authorization", confirmed)).andExpect(status().isConflict());
    }

    /**
     * 授权与回调按 IP 分开限流，切换平台或用途共用原额度，超限不消费票据
     *
     * @throws Exception 请求失败
     */
    @Test
    void limitAuthorizationAndCallbackByIp() throws Exception {
        Map<String, Long> counts = new HashMap<>();
        when(stringRedisTemplate.execute(ArgumentMatchers.<RedisScript<Long>>any(), anyList(), eq("60")))
                .thenAnswer(invocation -> {
                    List<String> keys = invocation.getArgument(1);
                    return counts.merge(keys.getFirst(), 1L, Long::sum);
                });

        String state = authorize("GITEE", "LOGIN", null);
        for (int count = 1; count < 5; count++) {
            authorize("GITHUB", "LOGIN", null);
        }
        mockMvc.perform(get(AUTHORIZE, "GITEE").param("action", "BIND"))
                .andExpect(status().isTooManyRequests())
                .andExpect(jsonPath("$.code").value(429));
        mockMvc.perform(get("/auth/oauth/providers")).andExpect(status().isOk());
        mockMvc.perform(get(AUTHORIZE, "GITEE").param("action", "LOGIN").with(request -> {
            request.setRemoteAddr("192.0.2.5");
            return request;
        })).andExpect(status().isOk());

        String expired = "00000000000000000000000000000000";
        for (int count = 0; count < 5; count++) {
            callback("GITHUB", expired, "unused", null).andExpect(status().isBadRequest());
        }
        callback("GITEE", state, "unused", null).andExpect(status().isTooManyRequests())
                .andExpect(jsonPath("$.code").value(429))
                .andExpect(jsonPath("$.data").value(nullValue()));
        assertThat(cache).hasSize(6).containsKey("dl:test:oauth:state:" + state);
        mockMvc.perform(post(CALLBACK, "GITEE").contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"state":"%s","code":"unused"}
                                """.formatted(expired))
                        .with(request -> {
                            request.setRemoteAddr("192.0.2.5");
                            return request;
                        }))
                .andExpect(status().isBadRequest());
        long loginCount = loginLogService.count();
        assertThat(loginCount).isZero();
    }

    /**
     * 拒绝跨平台、过期、重复和格式错误的票据
     *
     * @throws Exception 请求失败
     */
    @Test
    void consumeTicketsOnce() throws Exception {
        String state = authorize("GITHUB", "LOGIN", null);
        callback("GITEE", state, "test", null).andExpect(status().isBadRequest());
        callback("GITHUB", state, "test", null).andExpect(status().isBadRequest());
        String expired = authorize("GITHUB", "LOGIN", null);
        cache.clear();
        callback("GITHUB", expired, "test", null).andExpect(status().isBadRequest());
        String active = authorize("GITHUB", "LOGIN", null);
        callback("GITHUB", active, " test ", null).andExpect(status().isBadRequest());
        platform.expect(requestTo("https://github.com/login/oauth/access_token"))
                .andRespond(withSuccess("error=bad_verification_code&error_description=hidden",
                        MediaType.APPLICATION_FORM_URLENCODED));
        callback("GITHUB", active, "bad-code", null).andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.msg").value("授权码无效或已过期"));
        callback("GITHUB", active, "new-code", null).andExpect(status().isBadRequest());
        String next = authorize("GITHUB", "LOGIN", null);
        callback("GITHUB", next, "bad-code", null).andExpect(status().isBadRequest());
        List<LoginLog> logs = loginLogService.list();
        assertThat(logs).hasSize(2).allSatisfy(log -> {
            assertThat(log.getUserId()).isNull();
            assertThat(log.getSuccess()).isZero();
            assertThat(log.getFailureReason()).doesNotContain("bad-code", "hidden");
        });
    }

    /**
     * Redis 记录中的状态与回调不一致时，JustAuth 在换票前拒绝请求
     *
     * @throws Exception 请求失败
     */
    @Test
    void rejectMismatchedState() throws Exception {
        String state = authorize("GITHUB", "LOGIN", null);
        String other = authorize("GITHUB", "LOGIN", null);
        String prefix = "dl:test:oauth:state:";
        cache.put(prefix + state, cache.remove(prefix + other));
        callback("GITHUB", state, "unused", null).andExpect(status().isBadRequest());
    }

    /**
     * 平台报错时保留本站错误分类，响应和审计日志不包含上游正文
     *
     * @throws Exception 请求失败
     */
    @Test
    void hidePlatformFailure() throws Exception {
        String state = authorize("GITEE", "LOGIN", null);
        platform.expect(requestTo("https://gitee.com/oauth/token"))
                .andRespond(withServerError().body("private platform detail"));
        callback("GITEE", state, "private-code", null)
                .andExpect(status().isInternalServerError())
                .andExpect(jsonPath("$.msg").value("第三方授权服务不可用"))
                .andExpect(jsonPath("$.data").value(nullValue()));
        List<LoginLog> logs = loginLogService.list();
        assertThat(logs).hasSize(1);
        assertThat(logs.getFirst().getFailureReason()).isEqualTo("第三方授权服务不可用");
    }

    /**
     * GitHub 原生资料请求失败时，不向前端或登录日志传递平台错误原文
     *
     * @throws Exception 请求失败
     */
    @Test
    void hideGithubProfileError() throws Exception {
        String state = authorize("GITHUB", "LOGIN", null);
        platform.expect(requestTo("https://github.com/login/oauth/access_token"))
                .andRespond(withSuccess("access_token=mock-token&token_type=bearer",
                        MediaType.APPLICATION_FORM_URLENCODED));
        SimpleHttpResponse failure = new SimpleHttpResponse(false, 503, Map.of(), null, "private error");
        githubHttp.when(() -> HttpUtil.get(eq("https://api.github.com/user"), ArgumentMatchers.isNull(),
                any(HttpHeader.class), eq(false))).thenReturn(failure);
        callback("GITHUB", state, "test", null).andExpect(status().isInternalServerError())
                .andExpect(jsonPath("$.msg").value("第三方授权服务不可用"))
                .andExpect(jsonPath("$.data").value(nullValue()));
        List<LoginLog> logs = loginLogService.list();
        assertThat(logs).hasSize(1);
        assertThat(logs.getFirst().getFailureReason()).isEqualTo("第三方授权服务不可用");
    }

    /**
     * 两个平台返回的令牌缺失时不能继续获取用户资料
     *
     * @throws Exception 请求失败
     */
    @Test
    void rejectMissingAccessToken() throws Exception {
        String githubState = authorize("GITHUB", "LOGIN", null);
        String giteeState = authorize("GITEE", "LOGIN", null);
        platform.expect(requestTo("https://github.com/login/oauth/access_token"))
                .andRespond(withSuccess("scope=&token_type=bearer", MediaType.APPLICATION_FORM_URLENCODED));
        platform.expect(requestTo("https://gitee.com/oauth/token"))
                .andRespond(withSuccess("{}", MediaType.APPLICATION_JSON));
        callback("GITHUB", githubState, "github-code", null).andExpect(status().isBadRequest());
        callback("GITEE", giteeState, "gitee-code", null).andExpect(status().isBadRequest());
        githubHttp.verify(() -> HttpUtil.get(anyString(), any(), any(), ArgumentMatchers.anyBoolean()), never());
    }

    /**
     * 换票接口重定向时拒绝响应中的令牌，不再请求用户资料
     *
     * @throws Exception 请求失败
     */
    @Test
    void rejectPlatformRedirect() throws Exception {
        String state = authorize("GITEE", "LOGIN", null);
        platform.expect(requestTo("https://gitee.com/oauth/token"))
                .andRespond(withStatus(HttpStatus.TEMPORARY_REDIRECT)
                        .header("Location", "https://evil.test")
                        .body("{\"access_token\":\"hidden\"}"));
        callback("GITEE", state, "test", null).andExpect(status().isInternalServerError())
                .andExpect(jsonPath("$.msg").value("第三方授权服务不可用"));
    }

    /**
     * 平台重名和同邮箱均不合并用户，平台相同且 ID 相同才复用账号
     *
     * @throws Exception 请求失败
     */
    @Test
    void registerAndLogin() throws Exception {
        String blog = login("GITEE", AUTHOR, null);
        mockMvc.perform(get("/me").header("Authorization", blog))
                .andExpect(jsonPath("$.data.username").value(containsString("user_")))
                .andExpect(jsonPath("$.data.email").value(nullValue()))
                .andExpect(jsonPath("$.data.hasPassword").value(0))
                .andExpect(jsonPath("$.data.roles", contains("USER")))
                .andExpect(jsonPath("$.data.sources", contains("GITEE")));
        mockMvc.perform(get("/admin/me").header("Authorization", blog)).andExpect(status().isUnauthorized());
        login("GITEE", AUTHOR, null);
        List<LoginLog> logs = loginLogService.list();
        assertThat(logs).hasSize(2);
        Long userId = logs.getFirst().getUserId();
        assertThat(userId).isNotEqualTo(10L);
        assertThat(logs.getLast().getUserId()).isEqualTo(userId);
        assertThat(logs.getLast().getLoginEntry()).isEqualTo("BLOG");
        assertThat(logs.getLast().getLoginMethod()).isEqualTo("GITEE");
        User user = userService.getById(userId);
        assertThat(user.getLastLoginTime()).isEqualTo(logs.getLast().getLoginTime());
        assertThat(user.getLastLoginIp()).isEqualTo(logs.getLast().getIpAddress());
        assertThat(user.getPasswordHash()).isNull();
        List<Long> roleIds = userRoleService.getRoleIdsByUserId(userId);
        assertThat(roleIds).containsExactly(4L);
    }

    /**
     * 确认身份时拒绝新平台或其他账号，不能代替原账号注册或绑定
     *
     * @throws Exception 请求失败
     */
    @Test
    void rejectAccountSwitch() throws Exception {
        String blog = loginAndGetAuthorizationHeader(mockMvc, "/auth/login", "reader");
        mockMvc.perform(get(AUTHORIZE, "GITEE").param("action", "BIND").header("Authorization", blog))
                .andExpect(status().isUnauthorized());
        exchange("GITHUB", "LOGIN", AUTHOR, blog).andExpect(status().isUnauthorized());
        exchange("GITEE", "LOGIN", "300", blog).andExpect(status().isUnauthorized());
        long users = userService.count();
        assertThat(users).isEqualTo(5);
        String state = authorize("GITHUB", "LOGIN", null);
        callback("GITHUB", state, "other", blog).andExpect(status().isUnauthorized());
    }

    /**
     * 授权期间退出博客后，原令牌不能用于回调或恢复确认状态
     *
     * @throws Exception 请求失败
     */
    @Test
    void rejectLoggedOutSession() throws Exception {
        String confirmed = confirmPassword("author");
        String bind = authorize("GITEE", "BIND", confirmed);
        String login = authorize("GITHUB", "LOGIN", confirmed);
        mockMvc.perform(post("/auth/logout").header("Authorization", confirmed)).andExpect(status().isOk());
        callback("GITEE", bind, "bind", confirmed).andExpect(status().isUnauthorized());
        callback("GITHUB", login, "login", confirmed).andExpect(status().isUnauthorized());
        long bindings = userOauthService.count();
        assertThat(bindings).isOne();
    }

    /**
     * 平台资料缺少有效 ID 时，即使用户名和邮箱匹配也不能登录或创建账号
     *
     * @throws Exception 请求失败
     */
    @Test
    void rejectMissingIdentity() throws Exception {
        exchange("GITHUB", "LOGIN", "null", null).andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.msg").value("平台身份无效"));
        long users = userService.count();
        assertThat(users).isEqualTo(5);
        List<LoginLog> logs = loginLogService.list();
        assertThat(logs).hasSize(1);
        assertThat(logs.getFirst().getUserId()).isNull();
        assertThat(logs.getFirst().getFailureReason()).isEqualTo("平台身份无效");
    }

    /**
     * 绑定须由同一令牌完成，不能跨账号或覆盖已有绑定
     *
     * @throws Exception 请求失败
     */
    @Test
    void bindToOriginalSession() throws Exception {
        String confirmed = confirmPassword("reader");
        String another = confirmPassword("reader");
        String state = authorize("GITEE", "BIND", confirmed);
        callback("GITEE", state, "wrong", another).andExpect(status().isUnauthorized());
        callback("GITEE", state, "again", confirmed).andExpect(status().isBadRequest());
        exchange("GITHUB", "BIND", AUTHOR, confirmed).andExpect(status().isConflict());
        exchange("GITEE", "BIND", "42", confirmed).andExpect(status().isOk())
                .andExpect(jsonPath("$.data.action").value("BIND"))
                .andExpect(jsonPath("$.data.token").value(nullValue()))
                .andExpect(jsonPath("$.data.expiresIn").value(nullValue()));
        exchange("GITEE", "BIND", "43", another).andExpect(status().isConflict());
        long loginCount = loginLogService.count();
        assertThat(loginCount).isEqualTo(4);
        String blog = login("GITEE", "42", null);
        mockMvc.perform(get("/me").header("Authorization", blog)).andExpect(jsonPath("$.data.id").value(9));
        mockMvc.perform(delete("/me/oauth/GITEE").header("Authorization", another)).andExpect(status().isOk());
        long bindings = userOauthService.count();
        assertThat(bindings).isOne();
    }

    /**
     * 无密码用户可用原平台确认身份、换绑邮箱、绑定第二个平台并设置密码
     *
     * @throws Exception 请求失败
     */
    @Test
    void confirmWithoutPassword() throws Exception {
        String blog = login("GITEE", "65", null);
        String confirmed = login("GITEE", "65", blog);
        assertThat(confirmed).isNotEqualTo(blog);
        mockMvc.perform(delete("/me/oauth/GITEE").header("Authorization", blog)).andExpect(status().isUnauthorized());
        mockMvc.perform(delete("/me/oauth/GITEE").header("Authorization", confirmed)).andExpect(status().isConflict());
        when(stringRedisTemplate.execute(ArgumentMatchers.<RedisScript<Long>>any(), anyList(), eq("046281")))
                .thenReturn(1L);
        mockMvc.perform(put("/me/email").header("Authorization", confirmed).contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"email":"new@example.com","emailCode":"046281"}
                                """))
                .andExpect(status().isOk());
        mockMvc.perform(delete("/me/password").header("Authorization", confirmed)).andExpect(status().isUnauthorized());
        String binding = login("GITEE", "65", blog);
        exchange("GITHUB", "BIND", "65", binding).andExpect(status().isOk());
        String unbinding = login("GITEE", "65", blog);
        properties.getGithub().setRedirectUri("");
        mockMvc.perform(delete("/me/oauth/GITEE").header("Authorization", unbinding)).andExpect(status().isConflict());
        properties.getGithub().setRedirectUri(REDIRECT + "github");
        mockMvc.perform(delete("/me/oauth/GITEE").header("Authorization", unbinding)).andExpect(status().isOk());
        String password = login("GITHUB", "65", blog);
        mockMvc.perform(put("/me/password").header("Authorization", password).contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"newPassword":" password "}
                                """))
                .andExpect(status().isOk());
        mockMvc.perform(get("/me").header("Authorization", blog)).andExpect(status().isUnauthorized());
        loginAndGetAuthorizationHeader(mockMvc, "/auth/login", "new@example.com");
    }

    /**
     * 清除密码后注销博客和后台所有会话，原平台仍可登录
     *
     * @throws Exception 请求失败
     */
    @Test
    void clearPassword() throws Exception {
        String admin = loginAndGetAuthorizationHeader(mockMvc, "/admin/auth/login", "author");
        String blog = login("GITHUB", AUTHOR, null);
        String confirmed = login("GITHUB", AUTHOR, blog);
        mockMvc.perform(delete("/me/password").header("Authorization", blog)).andExpect(status().isUnauthorized());
        mockMvc.perform(delete("/me/password").header("Authorization", confirmed)).andExpect(status().isOk());
        mockMvc.perform(get("/me").header("Authorization", blog)).andExpect(status().isUnauthorized());
        mockMvc.perform(get("/me").header("Authorization", confirmed)).andExpect(status().isUnauthorized());
        mockMvc.perform(get("/admin/me").header("Authorization", admin)).andExpect(status().isUnauthorized());
        mockMvc.perform(buildLoginRequest("/auth/login", "author", " password ")).andExpect(status().isUnauthorized());
        String remaining = login("GITHUB", AUTHOR, null);
        mockMvc.perform(get("/me").header("Authorization", remaining)).andExpect(jsonPath("$.data.hasPassword").value(0));
    }

    /**
     * 两个已确认会话同时清除密码和解绑时，必须保留一种凭据
     *
     * @throws Exception 请求失败
     */
    @Test
    void keepLastCredential() throws Exception {
        String first = confirmPassword("author");
        String second = confirmPassword("author");
        CountDownLatch start = new CountDownLatch(1);
        try (ExecutorService executor = Executors.newFixedThreadPool(2)) {
            Future<Integer> clear = executor.submit(() -> {
                start.await();
                return mockMvc.perform(delete("/me/password").header("Authorization", first))
                        .andReturn().getResponse().getStatus();
            });
            Future<Integer> unbind = executor.submit(() -> {
                start.await();
                return mockMvc.perform(delete("/me/oauth/GITHUB").header("Authorization", second))
                        .andReturn().getResponse().getStatus();
            });
            start.countDown();
            List<Integer> results = List.of(clear.get(), unbind.get());
            assertThat(results).containsOnlyOnce(200).containsAnyOf(401, 409);
        }
        User user = userService.getById(10L);
        long bindings = userOauthService.count();
        if (user.getPasswordHash() == null) {
            assertThat(bindings).isOne();
        } else {
            assertThat(bindings).isZero();
        }
    }

    /**
     * 已停用账号不能登录，普通角色停用后不能自动注册
     *
     * @throws Exception 请求失败
     */
    @Test
    @Sql(statements = {"UPDATE `user` SET status = 0 WHERE id = 10", "UPDATE `role` SET status = 0 WHERE id = 4"})
    void rejectDisabledAccountAndRole() throws Exception {
        exchange("GITHUB", "LOGIN", AUTHOR, null).andExpect(status().isForbidden());
        exchange("GITEE", "LOGIN", "90", null).andExpect(status().isConflict())
                .andExpect(jsonPath("$.msg").value("普通用户角色不可用"));
        List<LoginLog> logs = loginLogService.list();
        assertThat(logs).hasSize(2);
        assertThat(logs.getFirst().getUserId()).isEqualTo(10L);
        assertThat(logs.getFirst().getFailureReason()).isEqualTo("账号已停用");
        assertThat(logs.getLast().getUserId()).isNull();
        long users = userService.count();
        assertThat(users).isEqualTo(5);
    }

    /**
     * 模拟创建绑定时约束失败，确认账号与角色写入均被业务事务回滚
     *
     * @throws Exception 请求失败
     */
    @Test
    @Sql(statements = "ALTER TABLE user_oauth ADD CHECK (uuid <> '70')")
    void rollbackRegistration() throws Exception {
        exchange("GITEE", "LOGIN", "70", null).andExpect(status().isConflict());
        long users = userService.count();
        long roles = userRoleService.count();
        long bindings = userOauthService.count();
        assertThat(users).isEqualTo(5);
        assertThat(roles).isEqualTo(7);
        assertThat(bindings).isOne();
        List<LoginLog> logs = loginLogService.list();
        assertThat(logs).hasSize(1);
        assertThat(logs.getFirst().getFailureReason()).isEqualTo("数据约束冲突");
        assertThat(logs.getFirst().getUserId()).isNull();
    }

    /**
     * 获取带身份确认的博客令牌
     *
     * @param username 测试用户名
     * @return 认证请求头
     * @throws Exception 请求失败
     */
    private String confirmPassword(String username) throws Exception {
        String original = loginAndGetAuthorizationHeader(mockMvc, "/auth/login", username);
        String response = mockMvc.perform(buildLoginRequest("/auth/login", username, " password ")
                        .header("Authorization", original))
                .andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString();
        return "Bearer " + JsonMapper.shared().readTree(response).at("/data/token").asString();
    }

    /**
     * 从真实授权地址提取回调状态，并校验回跳地址
     *
     * @param source 平台标识
     * @param action 授权用途
     * @param blog   原认证请求头
     * @return 授权状态值
     * @throws Exception 请求失败
     */
    private String authorize(String source, String action, String blog) throws Exception {
        MockHttpServletRequestBuilder request = get(AUTHORIZE, source).param("action", action)
                .param("redirect_uri", "https://evil.test").header("Origin", "https://blog.example.com");
        if (blog != null) {
            request.header("Authorization", blog);
        }
        String response = mockMvc.perform(request).andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString();
        String url = JsonMapper.shared().readTree(response).at("/data/authorizeUrl").asString();
        assertThat(url).doesNotContain("secret", "evil.test", "code_verifier");
        MultiValueMap<String, String> query = UriComponentsBuilder.fromUriString(url).build().getQueryParams();
        String redirect = UriUtils.decode(query.getFirst("redirect_uri"), StandardCharsets.UTF_8);
        assertThat(redirect).isEqualTo(REDIRECT + source.toLowerCase(Locale.ROOT));
        String state = query.getFirst("state");
        assertThat(state).matches("[a-f0-9]{32}");
        String stored = cache.get("dl:test:oauth:state:" + state);
        assertThat(stored).doesNotContain("secret", "mock-token");
        if (blog != null) {
            assertThat(stored).doesNotContain(blog.substring("Bearer ".length()));
        }
        if ("GITHUB".equals(source)) {
            assertThat(url).startsWith("https://github.com/login/oauth/authorize?");
            assertThat(query).doesNotContainKey("scope");
            assertThat(query.getFirst("code_challenge_method")).isEqualTo("S256");
            String verifier = JsonMapper.shared().readTree(stored).get("verifier").asString();
            assertThat(verifier).matches("[a-zA-Z0-9._~-]{43,128}");
            String challenge = Base64.encodeUrlSafe(DigestUtils.sha256(verifier));
            assertThat(query.getFirst("code_challenge")).isEqualTo(challenge);
        } else {
            assertThat(url).startsWith("https://gitee.com/oauth/authorize?");
            assertThat(query.get("scope")).containsExactly("user_info");
        }
        return state;
    }

    /**
     * 提交回调，额外字段不能更改用途及回跳地址
     *
     * @param source 平台标识
     * @param state  授权状态
     * @param code   平台授权码
     * @param blog   原认证请求头
     * @return 回调请求结果
     * @throws Exception 请求失败
     */
    private ResultActions callback(String source, String state, String code, String blog) throws Exception {
        MockHttpServletRequestBuilder request = post(CALLBACK, source).contentType(MediaType.APPLICATION_JSON)
                .content("""
                        {"state":"%s","code":"%s","action":"LOGIN","redirectUri":"https://evil.test"}
                        """.formatted(state, code));
        if (blog != null) {
            request.header("Authorization", blog);
        }
        return mockMvc.perform(request);
    }

    /**
     * 模拟令牌和资料接口，校验授权码、应用密钥及令牌的传递方式
     *
     * @param source 平台标识
     * @param action 授权用途
     * @param uuid   平台稳定用户 ID
     * @param blog   原认证请求头
     * @return 回调请求结果
     * @throws Exception 请求失败
     */
    private ResultActions exchange(String source, String action, String uuid, String blog) throws Exception {
        String state = authorize(source, action, blog);
        String code = IdUtil.randomUUID();
        String tokenUrl = "https://gitee.com/oauth/token";
        String tokenResponse = """
                {"access_token":"mock-token","refresh_token":"private"}
                """;
        MediaType tokenType = MediaType.APPLICATION_JSON;
        String profile = """
                {"id":%s,"login":"AUTHOR","email":"author@example.com"}
                """.formatted(uuid);
        MultiValueMap<String, String> parameters = new LinkedMultiValueMap<>();
        parameters.add("client_id", properties.getProvider(source).getClientId());
        parameters.add("code", code);
        parameters.add("client_secret", "secret");
        parameters.add("grant_type", "authorization_code");
        parameters.add("redirect_uri", REDIRECT + source.toLowerCase(Locale.ROOT));
        if ("GITHUB".equals(source)) {
            String stored = cache.get("dl:test:oauth:state:" + state);
            String verifier = JsonMapper.shared().readTree(stored).get("verifier").asString();
            parameters.add("code_verifier", verifier);
            tokenUrl = "https://github.com/login/oauth/access_token";
            tokenResponse = "access_token=mock-token&scope=&token_type=bearer";
            tokenType = MediaType.APPLICATION_FORM_URLENCODED;
            githubHttp.when(() -> HttpUtil.get(eq("https://api.github.com/user"), ArgumentMatchers.isNull(),
                    any(HttpHeader.class), eq(false))).thenAnswer(invocation -> {
                HttpHeader headers = invocation.getArgument(2);
                assertThat(headers.getHeaders()).containsEntry("Authorization", "token mock-token");
                return new SimpleHttpResponse(true, 200, Map.of(), profile, null);
            });
        }
        platform.expect(requestTo(tokenUrl))
                .andExpect(method(HttpMethod.POST))
                .andExpect(content().formData(parameters))
                .andRespond(withSuccess(tokenResponse, tokenType));
        if ("GITEE".equals(source)) {
            platform.expect(requestTo("https://gitee.com/api/v5/user"))
                    .andExpect(header("Authorization", "token mock-token"))
                    .andRespond(withSuccess(profile, MediaType.APPLICATION_JSON));
        }
        ResultActions result = callback(source, state, code, blog);
        platform.verify();
        platform.reset();
        assertThat(result.andReturn().getResponse().getContentAsString()).doesNotContain("mock-token", "private");
        return result;
    }

    /**
     * 使用平台登录或确认本人身份
     *
     * @param source 平台标识
     * @param uuid   稳定用户 ID
     * @param blog   原认证请求头
     * @return 新认证请求头
     * @throws Exception 请求失败
     */
    private String login(String source, String uuid, String blog) throws Exception {
        String response = exchange(source, "LOGIN", uuid, blog)
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.action").value("LOGIN"))
                .andExpect(jsonPath("$.data.expiresIn").isNumber())
                .andReturn().getResponse().getContentAsString();
        return "Bearer " + JsonMapper.shared().readTree(response).at("/data/token").asString();
    }
}
