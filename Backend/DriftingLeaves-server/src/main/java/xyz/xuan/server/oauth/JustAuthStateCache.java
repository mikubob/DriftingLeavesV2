package xyz.xuan.server.oauth;

import lombok.Data;
import lombok.Getter;
import lombok.RequiredArgsConstructor;
import me.zhyd.oauth.cache.AuthStateCache;
import org.apache.commons.codec.digest.DigestUtils;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.stereotype.Component;
import org.springframework.web.context.annotation.RequestScope;
import tools.jackson.databind.json.JsonMapper;
import xyz.xuan.common.exception.BusinessException;
import xyz.xuan.server.properties.VerificationProperties;

import java.time.Duration;

/**
 * 每个请求只处理一笔授权。回调先原子取走 Redis 记录，JustAuth 再核对此次取出的状态。
 */
@Component
@RequestScope
@RequiredArgsConstructor
public class JustAuthStateCache implements AuthStateCache {

    private final StringRedisTemplate stringRedisTemplate;
    private final JsonMapper jsonMapper;
    private final VerificationProperties verificationProperties;

    @Value("${app.environment}")
    private String environment;

    // 当前请求发起或已消费的授权
    @Getter
    private Authorization authorization = new Authorization();

    /**
     * 按站点配置保存授权状态
     *
     * @param key   状态标识
     * @param value 状态值
     */
    @Override
    public void cache(String key, String value) {
        cache(key, value, verificationProperties.getOauthStateTtl().toMillis());
    }

    /**
     * 同时保存 JustAuth 状态和本站授权信息
     *
     * @param key     状态标识
     * @param value   状态值
     * @param timeout 有效毫秒数
     */
    @Override
    public void cache(String key, String value, long timeout) {
        authorization.setState(value);
        String stateKey = "dl:" + environment + ":oauth:state:" + key;
        stringRedisTemplate.opsForValue().set(stateKey, jsonMapper.writeValueAsString(authorization),
                Duration.ofMillis(timeout));
    }

    /**
     * 取出并删除授权记录，后续校验失败也不可重用
     *
     * @param state 回调状态值
     * @return 发起时的授权信息
     */
    public Authorization consume(String state) {
        String key = "dl:" + environment + ":oauth:state:" + state;
        String value = stringRedisTemplate.opsForValue().getAndDelete(key);
        if (value == null) {
            throw new BusinessException(400, "授权状态无效或已过期");
        }
        authorization = jsonMapper.readValue(value, Authorization.class);
        return authorization;
    }

    /**
     * 查询本次请求的状态值
     *
     * @param key 状态标识
     * @return 已匹配的状态值，不匹配时为空
     */
    @Override
    public String get(String key) {
        if (key.equals(authorization.getState())) {
            return key;
        }
        return null;
    }

    /**
     * 供 JustAuth 登录时核对本次授权
     *
     * @param key 回调状态值
     * @return 是否匹配
     */
    @Override
    public boolean containsKey(String key) {
        return get(key) != null;
    }

    /**
     * 按平台登记一次性授权码摘要
     *
     * @param code 平台授权码
     */
    public void consumeCode(String code) {
        String key = "dl:" + environment + ":oauth:code:" + authorization.getSource() + ":" + DigestUtils.sha256Hex(code);
        Boolean firstUse = stringRedisTemplate.opsForValue().setIfAbsent(key, "1", Duration.ofMinutes(10));
        if (!Boolean.TRUE.equals(firstUse)) {
            throw new BusinessException(400, "授权码已使用");
        }
    }

    /**
     * Redis 中的一次性授权信息
     */
    @Data
    public static class Authorization {

        // JustAuth 写入的状态值
        private String state;

        // 第三方平台
        private String source;

        // LOGIN 登录，BIND 绑定
        private String action;

        // 固定回跳地址
        private String redirectUri;

        // 原博客用户 ID，匿名登录为空
        private Long userId;

        // 原博客令牌摘要
        private String sessionHash;

        // GitHub 授权码校验值
        private String verifier;
    }
}
