package xyz.xuan.server.controller.admin;

import lombok.RequiredArgsConstructor;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.test.context.jdbc.Sql;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;
import xyz.xuan.pojo.entity.IpBlock;
import xyz.xuan.pojo.entity.OperationLog;
import xyz.xuan.server.AuthorizationTestSupport;
import xyz.xuan.server.service.IpBlockService;
import xyz.xuan.server.service.LoginLogService;
import xyz.xuan.server.service.OperationLogService;
import xyz.xuan.server.utils.IpUtils;

import java.time.Clock;
import java.time.LocalDateTime;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.clearInvocations;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * 后台 IP 封禁管理和前台入口拦截测试
 */
@Sql({"/authorization.sql", "/ip-block.sql"})
@RequiredArgsConstructor(onConstructor_ = @Autowired)
class IpBlockControllerTest extends AuthorizationTestSupport {

    private static final String BLOCKS = "/admin/ip-blocks";

    private final MockMvc mockMvc;
    private String admin;

    /**
     * 创建管理员会话
     *
     * @throws Exception 管理员登录失败
     */
    @BeforeEach
    void loginAdmin() throws Exception {
        admin = loginAndGetAuthorizationHeader(mockMvc, "/admin/auth/login", "admin");
    }

    /**
     * 验证 IPv4 映射地址的前台拦截和后台解封
     *
     * @param loginLogService 登录日志服务
     * @throws Exception 请求失败
     */
    @Test
    void blockAndRestoreAccess(@Autowired LoginLogService loginLogService) throws Exception {
        blockIp("""
                {"ip":"::ffff:127.0.0.1","reason":"异常访问"}
                """).andExpect(status().isOk());
        clearInvocations(stringRedisTemplate);
        mockMvc.perform(buildLoginRequest("/auth/login", "reader", " password ")
                        .header("X-Forwarded-For", "192.0.2.8"))
                .andExpect(status().isForbidden())
                .andExpect(header().string("Cache-Control", "no-store"))
                .andExpect(jsonPath("$.code").value(403))
                .andExpect(jsonPath("$.msg").value("当前 IP 已被封禁"))
                .andExpect(jsonPath("$.data").isEmpty());
        verifyNoInteractions(stringRedisTemplate);
        long loginCount = loginLogService.count();
        assertThat(loginCount).isEqualTo(1);

        for (String path : List.of("/me", "/blog/probe", "/site?probe", "/social-links?probe", "/cv/skills?probe")) {
            mockMvc.perform(get(path)).andExpect(status().isForbidden());
        }
        mockMvc.perform(post("/page-views?probe")).andExpect(status().isForbidden());
        mockMvc.perform(post("/heartbeat?probe")).andExpect(status().isForbidden());
        loginAndGetAuthorizationHeader(mockMvc, "/admin/auth/login", "admin");
        mockMvc.perform(delete(BLOCKS).header("Authorization", admin).param("ip", "127.0.0.1"))
                .andExpect(status().isOk());
        loginAndGetAuthorizationHeader(mockMvc, "/auth/login", "reader");
        mockMvc.perform(get("/site?probe")).andExpect(status().isOk());
    }

    /**
     * 验证操作日志分别记录目标 IP 和操作人 IP
     *
     * @param operationLogService 操作日志服务
     * @throws Exception 请求失败
     */
    @Test
    void recordIpTargets(@Autowired OperationLogService operationLogService) throws Exception {
        mockMvc.perform(put(BLOCKS).header("Authorization", admin)
                        .contentType("application/json").content("{\"ip\":\"::ffff:192.0.2.8\"}"))
                .andExpect(status().isOk());
        mockMvc.perform(delete(BLOCKS).header("Authorization", admin)
                        .param("ip", "2001:0DB8:0:0:0:0:0:1"))
                .andExpect(status().isOk());
        mockMvc.perform(delete(BLOCKS).header("Authorization", admin)
                        .param("ip", "invalid"))
                .andExpect(status().isBadRequest());

        List<OperationLog> logs = operationLogService.lambdaQuery()
                .orderByAsc(OperationLog::getId)
                .list();
        assertThat(logs).extracting(OperationLog::getTargetId).containsExactly("192.0.2.8", "2001:db8::1", null);
        assertThat(logs).extracting(OperationLog::getIpAddress).containsOnly("127.0.0.1");
        assertThat(logs).extracting(OperationLog::getSuccess).containsExactly(1, 1, 0);
        assertThat(logs.getLast().getFailureReason()).isEqualTo("IP 地址格式错误");
    }

    /**
     * 验证同一 IPv6 地址的不同写法共用封禁规则
     *
     * @throws Exception 请求失败
     */
    @Test
    void replaceIpv6Rule() throws Exception {
        blockIp("""
                {"ip":"2001:0DB8:0:0:0:0:0:1","reason":"临时","expireTime":"2099-05-18 12:00:00"}
                """).andExpect(status().isOk());
        mockMvc.perform(get(BLOCKS).header("Authorization", admin))
                .andExpect(jsonPath("$.data.rows[0].expireTime").value("2099-05-18 12:00:00"))
                .andExpect(jsonPath("$.data.rows[0].reason").value("临时"));
        String permanentBlock = "{\"ip\":\"2001:db8::1\",\"expireTime\":null}";
        blockIp(permanentBlock).andExpect(status().isOk());
        blockIp(permanentBlock).andExpect(status().isOk());
        mockMvc.perform(get(BLOCKS).header("Authorization", admin))
                .andExpect(jsonPath("$.data.total").value(1))
                .andExpect(jsonPath("$.data.rows[0].ip").value("2001:db8::1"))
                .andExpect(jsonPath("$.data.rows[0].reason").isEmpty())
                .andExpect(jsonPath("$.data.rows[0].expireTime").isEmpty())
                .andExpect(jsonPath("$.data.rows[0].createTime").isString())
                .andExpect(jsonPath("$.data.rows[0].updateTime").isString());
        mockMvc.perform(get("/cv/skills?probe").with(request -> {
            request.setRemoteAddr("2001:db8:0::1");
            return request;
        })).andExpect(status().isForbidden());
        mockMvc.perform(get("/cv/skills?probe").header("X-Forwarded-For", "2001:db8::1"))
                .andExpect(status().isOk());
        mockMvc.perform(delete(BLOCKS).header("Authorization", admin).param("ip", "2001:db8:0::1"))
                .andExpect(status().isOk());
        mockMvc.perform(get(BLOCKS).header("Authorization", admin))
                .andExpect(jsonPath("$.data.total").value(0));
    }

    /**
     * 验证重新封禁时保留规则的创建时间
     *
     * @param ipBlockService 封禁规则服务
     * @throws Exception 请求失败
     */
    @Test
    void renewExpiredBlock(@Autowired IpBlockService ipBlockService) throws Exception {
        LocalDateTime created = LocalDateTime.of(2020, 1, 1, 0, 0);
        IpBlock expired = IpBlock.builder()
                .ipAddress(IpUtils.toBytes("192.0.2.8"))
                .expireTime(created.plusDays(1))
                .build();
        expired.setCreateTime(created);
        expired.setUpdateTime(created);
        ipBlockService.save(expired);

        blockIp("{\"ip\":\"::ffff:192.0.2.8\",\"reason\":\"重新封禁\"}").andExpect(status().isOk());
        IpBlock renewed = ipBlockService.lambdaQuery()
                .eq(IpBlock::getIpAddress, expired.getIpAddress())
                .one();
        assertThat(renewed.getCreateTime()).isEqualTo(created);
        assertThat(renewed.getUpdateTime()).isAfter(created);
        assertThat(renewed.getReason()).isEqualTo("重新封禁");
        assertThat(renewed.getExpireTime()).isNull();
    }

    /**
     * 验证封禁到期后可正常登录且列表排除过期规则
     *
     * @param ipBlockService 封禁规则服务
     * @param clock          业务时钟
     * @throws Exception 请求失败
     */
    @Test
    void skipExpiredRules(@Autowired IpBlockService ipBlockService, @Autowired Clock clock) throws Exception {
        LocalDateTime now = LocalDateTime.now(clock);
        IpBlock expired = IpBlock.builder()
                .ipAddress(IpUtils.toBytes("127.0.0.1"))
                .expireTime(now)
                .build();
        IpBlock previous = IpBlock.builder()
                .ipAddress(IpUtils.toBytes("192.0.2.8"))
                .build();
        previous.setUpdateTime(now.minusDays(1));
        ipBlockService.save(expired);
        ipBlockService.save(previous);
        loginAndGetAuthorizationHeader(mockMvc, "/auth/login", "reader");
        blockIp("{\"ip\":\"192.0.2.9\"}").andExpect(status().isOk());
        mockMvc.perform(get(BLOCKS).header("Authorization", admin).param("pageSize", "1"))
                .andExpect(jsonPath("$.data.total").value(2))
                .andExpect(jsonPath("$.data.rows.length()").value(1))
                .andExpect(jsonPath("$.data.rows[0].ip").value("192.0.2.9"));
    }

    /**
     * 验证封禁管理接口的操作权限
     *
     * @throws Exception 请求失败
     */
    @Test
    void requireManagementPermissions() throws Exception {
        String author = loginAndGetAuthorizationHeader(mockMvc, "/admin/auth/login", "author");
        mockMvc.perform(get(BLOCKS)).andExpect(status().isUnauthorized());
        mockMvc.perform(get(BLOCKS).header("Authorization", author)).andExpect(status().isForbidden());
        mockMvc.perform(put(BLOCKS).header("Authorization", author).contentType("application/json")
                        .content("{\"ip\":\"127.0.0.1\"}"))
                .andExpect(status().isForbidden());
        mockMvc.perform(delete(BLOCKS).header("Authorization", author).param("ip", "127.0.0.1"))
                .andExpect(status().isForbidden());
    }

    /**
     * 验证封禁参数和分页范围
     *
     * @throws Exception 请求失败
     */
    @Test
    void validateRequests() throws Exception {
        for (String ip : List.of("localhost", "192.0.2.0/24", "192.0.2.1:80", "fe80::1%eth0", "1::2::3")) {
            blockIp("{\"ip\":\"" + ip + "\"}").andExpect(status().isBadRequest());
            mockMvc.perform(delete(BLOCKS).header("Authorization", admin).param("ip", ip))
                    .andExpect(status().isBadRequest());
        }
        blockIp("{}").andExpect(status().isBadRequest());
        blockIp("{\"ip\":\"127.0.0.1\",\"expireTime\":\"2000-01-01 00:00:00\"}")
                .andExpect(status().isBadRequest());
        blockIp("{\"ip\":\"127.0.0.1\",\"reason\":\"" + "长".repeat(256) + "\"}")
                .andExpect(status().isBadRequest());
        mockMvc.perform(delete(BLOCKS).header("Authorization", admin)).andExpect(status().isBadRequest());
        mockMvc.perform(get(BLOCKS).header("Authorization", admin).param("pageSize", "101"))
                .andExpect(status().isBadRequest());
    }

    /**
     * 以管理员身份提交封禁规则
     *
     * @param body JSON 请求体
     * @return 响应断言入口
     * @throws Exception 请求失败
     */
    private ResultActions blockIp(String body) throws Exception {
        return mockMvc.perform(put(BLOCKS).header("Authorization", admin).contentType("application/json").content(body));
    }
}
