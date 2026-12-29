package com.xuan;

import cn.dev33.satoken.SaManager;
import cn.dev33.satoken.dao.SaTokenDaoForRedisTemplate;
import com.alibaba.druid.pool.DruidDataSource;
import com.baomidou.mybatisplus.extension.plugins.MybatisPlusInterceptor;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.xuan.dto.BinaryStatusDTO;
import com.xuan.dto.ProfilePatchDTO;
import com.xuan.dto.UserPatchDTO;
import com.xuan.utils.IpUtil;
import com.xuan.vo.auth.BindingVO;
import com.xuan.vo.auth.CaptchaVO;
import com.xuan.vo.auth.MobileSessionVO;
import com.xuan.vo.auth.OAuthAuthorizeVO;
import com.xuan.vo.auth.OAuthExchangeVO;
import com.xuan.vo.auth.SessionVO;
import com.xuan.vo.media.AdminTrackVO;
import com.xuan.vo.media.FileVO;
import com.xuan.vo.stats.DashboardVO;
import com.xuan.vo.stats.ReviewQueueVO;
import com.xuan.vo.system.RoleVO;
import org.apache.ibatis.session.Configuration;
import org.apache.ibatis.session.SqlSessionFactory;
import org.junit.jupiter.api.Test;
import org.springframework.aop.support.AopUtils;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.ApplicationContext;
import org.springframework.stereotype.Service;
import tools.jackson.core.JacksonException;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

import java.math.BigInteger;
import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/**
 * 基础组件集成测试 - 检查离线地址库、数据库连接池、分页插件和会话存储的装配情况。
 */
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
class InfrastructureTest {

    /**
     * 核对各业务包的服务接口与实际注入的实现，包含事务、缓存和异步代理。
     *
     * @param context 应用上下文
     * @throws ClassNotFoundException 服务缺少对应的业务接口
     */
    @Test
    void resolvesServicesByBusinessInterface(@Autowired ApplicationContext context) throws ClassNotFoundException {
        Map<String, Object> services = context.getBeansWithAnnotation(Service.class);
        assertThat(services).isNotEmpty();
        for (Object bean : services.values()) {
            // 从代理取得原始实现类，按接口取回的应是同一个 Spring Bean。
            Class<?> implementation = AopUtils.getTargetClass(bean);
            assertThat(implementation.getPackageName()).matches("com\\.xuan\\.service\\.[a-z]+\\.impl");
            assertThat(implementation.getSimpleName()).endsWith("ServiceImpl");
            String name = implementation.getName().replace(".impl.", ".I").replaceFirst("Impl$", "");
            Class<?> api = Class.forName(name);
            assertThat(api.isInterface()).isTrue();
            assertThat(context.getBean(api)).isSameAs(bean);
        }
    }

    /**
     * 验证两种 IP 地址的离线解析以及特殊地址的展示结果。
     *
     * @param ipUtil 应用实际使用的 IP 查询工具
     */
    @Test
    void resolvesOfflineAddresses(@Autowired IpUtil ipUtil) {
        assertThat(ipUtil.getGeoInfo("223.5.5.5")).containsEntry("country", "中国")
                .containsEntry("province", "浙江省").containsEntry("city", "杭州市");
        assertThat(ipUtil.getIpLocation("2400:3200::1")).isEqualTo("浙江省 杭州市");
        assertThat(ipUtil.getIpLocation("::1")).isEqualTo("本地");
        assertThat(ipUtil.getIpLocation("192.168.1.1")).isEqualTo("内网");
        assertThat(ipUtil.getIpLocation("example.com")).isEqualTo("未知");
    }

    /**
     * 检查 SQL 会话工厂使用的数据源和拦截器类型。
     *
     * @param factory 应用的 SQL 会话工厂
     */
    @Test
    void usesDruidAndMybatisPlus(@Autowired SqlSessionFactory factory) {
        Configuration configuration = factory.getConfiguration();
        assertThat(configuration.getEnvironment().getDataSource()).isInstanceOf(DruidDataSource.class);
        assertThat(configuration.getInterceptors()).hasAtLeastOneElementOfType(MybatisPlusInterceptor.class);
    }

    /**
     * 验证 Sa-Token 使用 Redis 会话存储实现，不发起实际的 Redis 读写。
     */
    @Test
    void saTokenUsesRedis() {
        assertThat(SaManager.getSaTokenDao()).isInstanceOf(SaTokenDaoForRedisTemplate.class);
    }

    /**
     * 验证码和会话摘要按接口约定返回，打印对象时不应泄露这些字段。
     *
     * @param jsonMapper 应用使用的 JSON 映射器
     */
    @Test
    void hidesCaptchaAndSessionDetailsFromLogs(@Autowired JsonMapper jsonMapper) {
        CaptchaVO captcha = CaptchaVO.builder()
                .captchaId("captcha-key")
                .imageBase64("private-image")
                .expiresIn(60)
                .build();
        assertThat(captcha.toString()).doesNotContain("captcha-key", "private-image");
        assertThat(jsonMapper.valueToTree(captcha).path("imageBase64").stringValue()).isEqualTo("private-image");
        assertThat(jsonMapper.valueToTree(captcha).has("question")).isFalse();

        MobileSessionVO session = MobileSessionVO.builder().sessionId("session-digest").build();
        assertThat(session.toString()).doesNotContain("session-digest");
        assertThat(jsonMapper.valueToTree(session).path("sessionId").stringValue()).isEqualTo("session-digest");
    }

    /**
     * 授权响应只展示当前操作的结果，授权地址和会话凭据不能进入日志。
     *
     * @param jsonMapper 应用实际使用的 JSON 映射器
     */
    @Test
    void keepsAuthorizationResponseFields(@Autowired JsonMapper jsonMapper) {
        OAuthAuthorizeVO authorization = new OAuthAuthorizeVO("https://example.test/?state=private-state", 300);
        assertThat(jsonMapper.valueToTree(authorization).path("authorizationUrl").asString())
                .isEqualTo(authorization.getAuthorizationUrl());
        assertThat(authorization.toString()).doesNotContain("private-state");

        OAuthExchangeVO login = new OAuthExchangeVO("LOGIN", SessionVO.builder().token("private-token").build(), null);
        assertThat(jsonMapper.valueToTree(login).has("session")).isTrue();
        assertThat(jsonMapper.valueToTree(login).has("binding")).isFalse();
        assertThat(login.toString()).doesNotContain("private-token");
        OAuthExchangeVO binding = new OAuthExchangeVO("BIND", null, new BindingVO("GITHUB", null));
        assertThat(jsonMapper.valueToTree(binding).has("session")).isFalse();
        assertThat(jsonMapper.valueToTree(binding).at("/binding/source").asString()).isEqualTo("GITHUB");
    }

    /**
     * 待审队列保留布尔字段名，大整数总数及提醒 ID 用字符串无损返回。
     *
     * @param jsonMapper 应用实际使用的 JSON 映射器
     */
    @Test
    void preservesReviewQueueJson(@Autowired JsonMapper jsonMapper) {
        long largeId = 9_007_199_254_740_993L;
        ReviewQueueVO.Items page = new ReviewQueueVO.Items(1, 1, largeId, largeId, List.of());
        JsonNode queue = jsonMapper.valueToTree(new ReviewQueueVO("ALL", false, page));
        assertThat(queue.path("canReview").isBoolean()).isTrue();
        assertThat(queue.has("isCanReview")).isFalse();
        assertThat(queue.at("/items/total").stringValue()).isEqualTo(Long.toString(largeId));
        assertThat(queue.at("/items/totalPages").stringValue()).isEqualTo(Long.toString(largeId));
        JsonNode reminder = jsonMapper.valueToTree(new DashboardVO.PendingItem(largeId, null));
        assertThat(reminder.path("id").stringValue()).isEqualTo(Long.toString(largeId));
    }

    /**
     * 分页总数、ID 和字节数按字符串输出，页码、时长及内部数据保留数值类型。
     *
     * @param jsonMapper 应用实际使用的 JSON 映射器
     */
    @Test
    void limitsNumberFormattingToResponseFields(@Autowired JsonMapper jsonMapper) {
        long largeId = 9_007_199_254_740_993L;
        Page<AdminTrackVO> page = new Page<>(1, 1, largeId);
        AdminTrackVO track = new AdminTrackVO();
        track.setMusicId(largeId);
        track.setDurationSeconds(4_294_967_295L);
        page.setRecords(List.of(track));
        JsonNode response = jsonMapper.valueToTree(page);
        assertThat(response.path("page").isIntegralNumber()).isTrue();
        assertThat(response.path("pageSize").isIntegralNumber()).isTrue();
        assertThat(response.path("total").stringValue()).isEqualTo(Long.toString(largeId));
        assertThat(response.path("totalPages").stringValue()).isEqualTo(Long.toString(largeId));
        assertThat(response.at("/records/0/musicId").stringValue()).isEqualTo(Long.toString(largeId));
        assertThat(response.at("/records/0/durationSeconds").isIntegralNumber()).isTrue();

        RoleVO role = new RoleVO();
        role.setMenuIds(List.of(largeId, 1L));
        role.setPermissionIds(List.of());
        JsonNode roleJson = jsonMapper.valueToTree(role);
        assertThat(roleJson.at("/menuIds/0").stringValue()).isEqualTo(Long.toString(largeId));
        assertThat(roleJson.at("/menuIds/1").stringValue()).isEqualTo("1");
        assertThat(roleJson.path("permissionIds").isArray()).isTrue();
        assertThat(roleJson.path("permissionIds").isEmpty()).isTrue();

        FileVO file = new FileVO();
        file.setSizeBytes(new BigInteger("18446744073709551615"));
        assertThat(jsonMapper.valueToTree(file).path("sizeBytes").stringValue()).isEqualTo("18446744073709551615");
        assertThat(jsonMapper.valueToTree(Map.of("userId", largeId)).path("userId").isIntegralNumber()).isTrue();
    }

    /**
     * 验证请求字段的类型和存在性，确保去掉重复 setter 后仍拒绝隐式转换。
     *
     * @param jsonMapper 应用实际使用的 JSON 映射器
     */
    @Test
    void enforcesRequestFieldTypes(@Autowired JsonMapper jsonMapper) {
        for (String status : List.of("\"1\"", "\"\"", "\" \"", "1.0", "true", "2147483648")) {
            String body = "{\"ids\":[\"1\"],\"status\":" + status + "}";
            assertThatThrownBy(() -> jsonMapper.readValue(body, BinaryStatusDTO.class))
                    .isInstanceOf(JacksonException.class);
        }
        for (String body : List.of("{\"ids\":[1]}", "{\"ids\":[true]}", "{\"ids\":[\"01\"]}",
                "{\"ids\":[\"1\",\"1\"]}", "{\"ids\":[],\"extra\":1}")) {
            assertThatThrownBy(() -> jsonMapper.readValue(body, BinaryStatusDTO.class))
                    .isInstanceOf(JacksonException.class);
        }

        UserPatchDTO omitted = jsonMapper.readValue("{}", UserPatchDTO.class);
        assertThat(omitted.hasAvatar()).isFalse();
        assertThat(omitted.getRoleIds()).isNull();
        UserPatchDTO cleared = jsonMapper.readValue("{\"avatar\":null,\"roleIds\":[]}", UserPatchDTO.class);
        assertThat(cleared.hasAvatar()).isTrue();
        assertThat(cleared.getAvatar()).isNull();
        assertThat(cleared.getRoleIds()).isEmpty();
    }

    /**
     * 本人和后台换绑都区分未提交、无效值和保留前导零的文本验证码。
     *
     * @param jsonMapper 应用共用的 JSON 映射器
     */
    @Test
    void readsEmailCodesWithoutCoercion(@Autowired JsonMapper jsonMapper) {
        assertThat(jsonMapper.readValue("{}", UserPatchDTO.class).getEmailCode()).isNull();
        assertThat(jsonMapper.readValue("{}", ProfilePatchDTO.class).getEmailCode()).isNull();
        for (String value : List.of("null", "123456", "true", "{}", "[]")) {
            String body = "{\"emailCode\":" + value + "}";
            assertThat(jsonMapper.readValue(body, UserPatchDTO.class).getEmailCode()).isEmpty();
            assertThat(jsonMapper.readValue(body, ProfilePatchDTO.class).getEmailCode()).isEmpty();
        }
        String body = "{\"emailCode\":\"001234\"}";
        assertThat(jsonMapper.readValue(body, UserPatchDTO.class).getEmailCode()).isEqualTo("001234");
        assertThat(jsonMapper.readValue(body, ProfilePatchDTO.class).getEmailCode()).isEqualTo("001234");
    }
}
