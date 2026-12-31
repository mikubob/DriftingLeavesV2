package xyz.xuan.server.controller.blog;

import lombok.RequiredArgsConstructor;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.mockito.ArgumentMatchers;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.data.redis.core.ValueOperations;
import org.springframework.data.redis.core.script.RedisScript;
import org.springframework.mail.MailSendException;
import org.springframework.mail.SimpleMailMessage;
import org.springframework.mail.javamail.JavaMailSender;
import org.springframework.test.context.TestPropertySource;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.context.jdbc.Sql;
import org.springframework.test.context.jdbc.SqlMergeMode;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;
import xyz.xuan.pojo.entity.User;
import xyz.xuan.server.AuthorizationTestSupport;
import xyz.xuan.server.service.UserRoleService;
import xyz.xuan.server.service.UserService;

import java.time.Duration;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.nullValue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyList;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.doAnswer;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * 博客注册、邮箱验证和个人中心测试
 */
@Transactional(propagation = Propagation.NOT_SUPPORTED)
@SqlMergeMode(SqlMergeMode.MergeMode.MERGE)
@Sql(scripts = "/authorization.sql", statements = "SET DB_CLOSE_DELAY -1")
@Sql(statements = "SET DB_CLOSE_DELAY 0", executionPhase = Sql.ExecutionPhase.AFTER_TEST_METHOD)
@TestPropertySource(properties = {"app.environment=test", "spring.mail.username=blog@example.com",
        "app.verification.captcha-ttl=2m", "app.verification.email-code-ttl=5m"})
@RequiredArgsConstructor(onConstructor_ = @Autowired)
class AccountControllerTest extends AuthorizationTestSupport {

    private static final String SEND = """
            {"email":"Lin@example.com","purpose":"REGISTER","captchaId":"demo","captcha":"K8MP"}
            """;
    private static final String REGISTER = """
            {"username":" 小林_1 ","nickname":" 小林 ","email":"lin@example.com","emailCode":"046281",
             "password":" password ","status":0,"roleIds":[1],"avatar":"other.png"}
            """;
    private static final String RESET = """
            {"email":"author@example.com","emailCode":"046281","newPassword":" newpass "}
            """;
    private static final String BIND = """
            {"email":"lin@example.com","emailCode":"046281"}
            """;
    private static final String PASSWORD = """
            {"newPassword":" newpass "}
            """;
    private static final String REGISTER_KEY = "dl:test:email-code:REGISTER:lin@example.com";

    private final MockMvc mockMvc;
    private final UserService userService;
    private final UserRoleService userRoleService;
    private final Map<String, String> codes = new HashMap<>();

    @MockitoBean
    private JavaMailSender mailSender;

    /**
     * 模拟 Redis 验证码存储和匹配成功后的删除
     */
    @BeforeEach
    @SuppressWarnings("unchecked")
    void prepareVerificationCodes() {
        ValueOperations<String, String> values = mock(ValueOperations.class);
        when(stringRedisTemplate.opsForValue()).thenReturn(values);
        doAnswer(invocation -> {
            String key = invocation.getArgument(0);
            String value = invocation.getArgument(1);
            Duration ttl = invocation.getArgument(2);
            if (key.startsWith("dl:test:captcha:")) {
                assertThat(ttl).isEqualTo(Duration.ofMinutes(2));
            } else {
                assertThat(ttl).isEqualTo(Duration.ofMinutes(5));
            }
            codes.put(key, value);
            return null;
        }).when(values).set(anyString(), anyString(), any(Duration.class));
        when(values.getAndDelete(anyString())).thenAnswer(invocation -> codes.remove(invocation.getArgument(0)));
        when(stringRedisTemplate.execute(ArgumentMatchers.<RedisScript<Long>>any(), anyList(),
                ArgumentMatchers.matches("[0-9]{6}"))).thenAnswer(invocation -> {
                    List<String> keys = invocation.getArgument(1);
                    String code = invocation.getArgument(2);
                    boolean consumed = codes.remove(keys.getFirst(), code + ":5");
                    if (consumed) {
                        return 1L;
                    }
                    return 0L;
                });
    }

    /**
     * 验证图片、邮件和注册流程，检查初始角色、邮箱登录和验证码重放
     *
     * @throws Exception 请求失败
     */
    @Test
    void registerWithEmail() throws Exception {
        String response = mockMvc.perform(get("/auth/captcha"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.captcha").doesNotHaveJsonPath())
                .andReturn().getResponse().getContentAsString();
        JsonNode captcha = JsonMapper.shared().readTree(response).get("data");
        assertThat(captcha.get("image").asString()).startsWith("data:image/png;base64,iVBOR");
        String captchaId = captcha.get("captchaId").asString();
        String answer = codes.get("dl:test:captcha:" + captchaId);
        assertThat(answer).hasSize(4);
        String body = SEND.replace("demo", captchaId).replace("K8MP", answer);
        codes.put(REGISTER_KEY, "previous");
        mockMvc.perform(jsonPost("/auth/email-codes", body)).andExpect(status().isOk())
                .andExpect(jsonPath("$.data").value(nullValue()));
        mockMvc.perform(jsonPost("/auth/email-codes", body)).andExpect(status().isBadRequest());
        ArgumentCaptor<SimpleMailMessage> captor = ArgumentCaptor.forClass(SimpleMailMessage.class);
        verify(mailSender).send(captor.capture());
        SimpleMailMessage message = captor.getValue();
        assertThat(message.getTo()).containsExactly("Lin@example.com");
        assertThat(message.getFrom()).isEqualTo("blog@example.com");
        String stored = codes.get(REGISTER_KEY);
        assertThat(stored).matches("[0-9]{6}:5");
        String code = stored.substring(0, 6);
        assertThat(message.getText()).contains(code);
        String registration = REGISTER.replace("046281", code);
        String registered = mockMvc.perform(jsonPost("/auth/register", registration))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data").isNumber())
                .andReturn().getResponse().getContentAsString();
        Long userId = JsonMapper.shared().readTree(registered).get("data").asLong();
        List<Long> roleIds = userRoleService.getRoleIdsByUserId(userId);
        assertThat(roleIds).containsExactly(4L);
        User user = userService.getById(userId);
        assertThat(user.getUsername()).isEqualTo("小林_1");
        assertThat(user.getNickname()).isEqualTo("小林");
        assertThat(user.getAvatar()).isNull();
        assertThat(user.getStatus()).isOne();
        assertThat(user.getEmailVerifiedTime()).isNotNull();
        loginAndGetAuthorizationHeader(mockMvc, "/auth/login", "lin@example.com");
        mockMvc.perform(buildLoginRequest("/admin/auth/login", "小林_1", " password "))
                .andExpect(status().isForbidden());
        mockMvc.perform(jsonPost("/auth/register", registration)).andExpect(status().isBadRequest());
    }

    /**
     * 验证同一 IP 不同用途共用发送限额，其他 IP 和图形验证码独立计数
     *
     * @throws Exception 请求失败
     */
    @Test
    void limitEmailAndCaptchaByIp() throws Exception {
        Map<String, Long> counts = new HashMap<>();
        when(stringRedisTemplate.execute(ArgumentMatchers.<RedisScript<Long>>any(), anyList(), eq("60")))
                .thenAnswer(invocation -> {
                    List<String> keys = invocation.getArgument(1);
                    return counts.merge(keys.getFirst(), 1L, Long::sum);
                });
        codes.put("dl:test:captcha:demo", "K8MP");
        mockMvc.perform(jsonPost("/auth/email-codes", SEND.replace("K8MP", "wrong")))
                .andExpect(status().isBadRequest());
        mockMvc.perform(jsonPost("/auth/email-codes", SEND.replace("REGISTER", "RESET_PASSWORD")))
                .andExpect(status().isTooManyRequests());
        mockMvc.perform(jsonPost("/auth/email-codes", SEND).with(request -> {
            request.setRemoteAddr("192.0.2.5");
            return request;
        })).andExpect(status().isBadRequest());
        verifyNoInteractions(mailSender);
        for (int count = 0; count < 10; count++) {
            mockMvc.perform(get("/auth/captcha")).andExpect(status().isOk());
        }
        mockMvc.perform(get("/auth/captcha")).andExpect(status().isTooManyRequests());
    }

    /**
     * 验证邮件发送失败不产生可用验证码，换绑用途仅接受博客登录
     *
     * @throws Exception 请求失败
     */
    @Test
    void rejectInvalidDelivery() throws Exception {
        String bind = SEND.replace("REGISTER", "BIND_EMAIL");
        String admin = loginAndGetAuthorizationHeader(mockMvc, "/admin/auth/login", "admin");
        mockMvc.perform(jsonPost("/auth/email-codes", bind)).andExpect(status().isUnauthorized());
        mockMvc.perform(jsonPost("/auth/email-codes", bind).header("Authorization", admin))
                .andExpect(status().isUnauthorized());
        mockMvc.perform(jsonPost("/auth/email-codes", SEND.replace("REGISTER", "OTHER")))
                .andExpect(status().isBadRequest());
        mockMvc.perform(jsonPost("/auth/email-codes", SEND.replace("Lin@example.com", "invalid")))
                .andExpect(status().isBadRequest());
        codes.put("dl:test:captcha:demo", "K8MP");
        doThrow(new MailSendException("test")).when(mailSender).send(any(SimpleMailMessage.class));
        mockMvc.perform(jsonPost("/auth/email-codes", SEND)).andExpect(status().isInternalServerError());
        assertThat(codes).isEmpty();
    }

    /**
     * 验证邮箱、用途和前导零严格匹配，用户名和邮箱分别判重
     *
     * @throws Exception 请求失败
     */
    @Test
    void rejectInvalidRegistration() throws Exception {
        codes.put(REGISTER_KEY, "046281:5");
        mockMvc.perform(jsonPost("/auth/reset-password", RESET.replace("author@", "lin@")))
                .andExpect(status().isBadRequest());
        mockMvc.perform(jsonPost("/auth/register", REGISTER.replace("lin@", "other@")))
                .andExpect(status().isBadRequest());
        for (String invalid : List.of("46281", "046280", "04628a", " 046281")) {
            mockMvc.perform(jsonPost("/auth/register", REGISTER.replace("046281", invalid)))
                    .andExpect(status().isBadRequest());
        }
        mockMvc.perform(jsonPost("/auth/register", REGISTER.replace("小林_1", "a@b")))
                .andExpect(status().isBadRequest());
        mockMvc.perform(jsonPost("/auth/register", REGISTER.replace(" password ", "a".repeat(21))))
                .andExpect(status().isBadRequest());
        mockMvc.perform(jsonPost("/auth/register", REGISTER.replace("小林_1", "ADMIN")))
                .andExpect(status().isConflict());
        codes.put("dl:test:email-code:REGISTER:reader@example.com", "046281:5");
        mockMvc.perform(jsonPost("/auth/register", REGISTER.replace("lin@", "READER@")))
                .andExpect(status().isConflict());
    }

    /**
     * 验证停用普通用户角色后注册失败
     *
     * @throws Exception 请求失败
     */
    @Test
    @Sql(statements = "UPDATE `role` SET status = 0 WHERE id = 4")
    void rejectUnavailableRole() throws Exception {
        codes.put(REGISTER_KEY, "046281:5");
        mockMvc.perform(jsonPost("/auth/register", REGISTER)).andExpect(status().isConflict())
                .andExpect(jsonPath("$.msg").value("普通用户角色不可用"));
        long count = userService.count();
        assertThat(count).isEqualTo(5);
    }

    /**
     * 验证角色关联写入失败时账号一并回滚
     *
     * @throws Exception 请求失败
     */
    @Test
    @Sql(statements = "ALTER TABLE user_role ADD CHECK (user_id <= 11)")
    void rollBackRegistration() throws Exception {
        codes.put(REGISTER_KEY, "046281:5");
        mockMvc.perform(jsonPost("/auth/register", REGISTER)).andExpect(status().isConflict());
        long count = userService.count();
        assertThat(count).isEqualTo(5);
    }

    /**
     * 验证资料编辑仅更新当前用户的昵称和简介
     *
     * @throws Exception 请求失败
     */
    @Test
    void editProfile() throws Exception {
        String blog = loginAndGetAuthorizationHeader(mockMvc, "/auth/login", "reader");
        String admin = loginAndGetAuthorizationHeader(mockMvc, "/admin/auth/login", "admin");
        String body = """
                {"nickname":" 小林 ","intro":"徒步","id":7,"username":"other","email":"other@example.com",
                 "avatar":"other.png","status":0,"password":"different"}
                """;
        mockMvc.perform(jsonPut("/me", admin, body)).andExpect(status().isUnauthorized());
        mockMvc.perform(jsonPut("/me", blog, body.replace("小林", " "))).andExpect(status().isBadRequest());
        mockMvc.perform(jsonPut("/me", blog, body)).andExpect(status().isOk());
        mockMvc.perform(get("/me").header("Authorization", blog))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.id").value(9))
                .andExpect(jsonPath("$.data.username").value("reader"))
                .andExpect(jsonPath("$.data.nickname").value("小林"))
                .andExpect(jsonPath("$.data.intro").value("徒步"))
                .andExpect(jsonPath("$.data.email").value("reader@example.com"));
        mockMvc.perform(jsonPut("/me", blog, body.replace("\"徒步\"", "null"))).andExpect(status().isOk());
        User reader = userService.getById(9L);
        assertThat(reader.getIntro()).isNull();
        assertThat(reader.getAvatar()).isNull();
        loginAndGetAuthorizationHeader(mockMvc, "/auth/login", "reader");
    }

    /**
     * 验证换绑需要同一账号重新登录，旧令牌及其他账号均不能使用确认结果
     *
     * @throws Exception 请求失败
     */
    @Test
    void bindEmail() throws Exception {
        String blog = loginAndGetAuthorizationHeader(mockMvc, "/auth/login", "author");
        codes.put("dl:test:captcha:demo", "K8MP");
        mockMvc.perform(jsonPost("/auth/email-codes", SEND.replace("REGISTER", "BIND_EMAIL"))
                        .header("Authorization", blog))
                .andExpect(status().isOk());
        String stored = codes.get("dl:test:email-code:BIND_EMAIL:10:lin@example.com");
        String body = BIND.replace("046281", stored.substring(0, 6));
        mockMvc.perform(jsonPut("/me/email", blog, body)).andExpect(status().isUnauthorized());
        mockMvc.perform(buildLoginRequest("/auth/login", "reader", " password ").header("Authorization", blog))
                .andExpect(status().isUnauthorized());
        String reader = loginAndGetAuthorizationHeader(mockMvc, "/auth/login", "reader");
        String other = confirmIdentity(reader, "reader");
        mockMvc.perform(jsonPut("/me/email", other, body)).andExpect(status().isBadRequest());

        String confirmed = confirmIdentity(blog, "author");
        mockMvc.perform(jsonPut("/me/email", blog, body)).andExpect(status().isUnauthorized());
        mockMvc.perform(jsonPut("/me/email", confirmed, body)).andExpect(status().isOk());
        mockMvc.perform(jsonPut("/me/password", confirmed, PASSWORD)).andExpect(status().isUnauthorized());
        mockMvc.perform(buildLoginRequest("/auth/login", "author@example.com", " password "))
                .andExpect(status().isUnauthorized());
        loginAndGetAuthorizationHeader(mockMvc, "/auth/login", "lin@example.com");
    }

    /**
     * 验证绑定其他账号的邮箱失败，原绑定保持不变
     *
     * @throws Exception 请求失败
     */
    @Test
    void rejectDuplicateEmail() throws Exception {
        String blog = loginAndGetAuthorizationHeader(mockMvc, "/auth/login", "reader");
        String confirmed = confirmIdentity(blog, "reader");
        codes.put("dl:test:email-code:BIND_EMAIL:9:author@example.com", "046281:5");
        mockMvc.perform(jsonPut("/me/email", confirmed, BIND.replace("lin@", "author@")))
                .andExpect(status().isConflict());
        User reader = userService.getById(9L);
        assertThat(reader.getEmail()).isEqualTo("reader@example.com");
        assertThat(reader.getEmailVerifiedTime()).isNull();
    }

    /**
     * 验证重置仅接受当前已验证邮箱的验证码并清理两端会话
     *
     * @throws Exception 请求失败
     */
    @Test
    void resetPassword() throws Exception {
        String blog = loginAndGetAuthorizationHeader(mockMvc, "/auth/login", "author");
        String admin = loginAndGetAuthorizationHeader(mockMvc, "/admin/auth/login", "author");
        codes.put("dl:test:email-code:RESET_PASSWORD:reader@example.com", "046281:5");
        mockMvc.perform(jsonPost("/auth/reset-password", RESET.replace("author@", "reader@")))
                .andExpect(status().isBadRequest());
        codes.put("dl:test:email-code:RESET_PASSWORD:author@example.com", "046281:5");
        mockMvc.perform(jsonPost("/auth/reset-password", RESET.replace(" newpass ", "1234567")))
                .andExpect(status().isBadRequest());
        mockMvc.perform(jsonPost("/auth/reset-password", RESET)).andExpect(status().isOk());
        mockMvc.perform(jsonPost("/auth/reset-password", RESET)).andExpect(status().isBadRequest());
        verifyPasswordChanged(blog, admin);
    }

    /**
     * 验证修改密码必须重新登录，修改后新旧博客令牌均失效
     *
     * @throws Exception 请求失败
     */
    @Test
    void changePassword() throws Exception {
        String blog = loginAndGetAuthorizationHeader(mockMvc, "/auth/login", "author");
        String admin = loginAndGetAuthorizationHeader(mockMvc, "/admin/auth/login", "author");
        mockMvc.perform(jsonPut("/me/password", blog, PASSWORD)).andExpect(status().isUnauthorized());
        String confirmed = confirmIdentity(blog, "author");
        mockMvc.perform(jsonPut("/me/password", confirmed, PASSWORD)).andExpect(status().isOk());
        mockMvc.perform(get("/me").header("Authorization", confirmed)).andExpect(status().isUnauthorized());
        verifyPasswordChanged(blog, admin);
    }

    /**
     * 校验旧会话、旧密码和新密码
     *
     * @param blog  原博客令牌
     * @param admin 原后台令牌
     * @throws Exception 请求失败
     */
    private void verifyPasswordChanged(String blog, String admin) throws Exception {
        mockMvc.perform(get("/me").header("Authorization", blog)).andExpect(status().isUnauthorized());
        mockMvc.perform(get("/admin/me").header("Authorization", admin)).andExpect(status().isUnauthorized());
        mockMvc.perform(buildLoginRequest("/auth/login", "author", " password ")).andExpect(status().isUnauthorized());
        mockMvc.perform(buildLoginRequest("/admin/auth/login", "author", " newpass ")).andExpect(status().isOk());
    }

    /**
     * 携带原博客令牌重新登录
     *
     * @param blog    原博客令牌
     * @param account 原账号用户名
     * @return 确认身份后的新令牌
     * @throws Exception 请求失败
     */
    private String confirmIdentity(String blog, String account) throws Exception {
        String response = mockMvc.perform(buildLoginRequest("/auth/login", account, " password ")
                        .header("Authorization", blog))
                .andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString();
        return "Bearer " + JsonMapper.shared().readTree(response).at("/data/token").asString();
    }

    /**
     * 构造注册与找回密码的请求
     *
     * @param path 接口路径
     * @param body 请求体
     * @return 请求构造器
     */
    private MockHttpServletRequestBuilder jsonPost(String path, String body) {
        return post(path).contentType("application/json").content(body);
    }

    /**
     * 构造个人中心的更新请求
     *
     * @param path          接口路径
     * @param authorization 认证请求头
     * @param body          请求体
     * @return 请求构造器
     */
    private MockHttpServletRequestBuilder jsonPut(String path, String authorization, String body) {
        return put(path).header("Authorization", authorization).contentType("application/json").content(body);
    }
}
