package com.xuan.security.session;

import cn.dev33.satoken.SaManager;
import cn.dev33.satoken.dao.SaTokenDao;
import cn.dev33.satoken.dao.SaTokenDaoForRedisTemplate;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.data.redis.core.StringRedisTemplate;

import java.util.UUID;
import java.util.concurrent.TimeUnit;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * 在独立 Redis 中验证 Sa-Token 默认存储实现的更新语义。
 */
@EnabledIfEnvironmentVariable(named = "TEST_REDIS_PORT", matches = "[0-9]+")
@SpringBootTest(properties = {"spring.data.redis.host=127.0.0.1", "spring.data.redis.port=${TEST_REDIS_PORT}",
        "spring.data.redis.password=", "spring.data.redis.database=0"})
class SaTokenRedisTest {

    /**
     * 更新已有会话值时保留原到期时间。
     *
     * @param redis 测试实例的 Redis 访问对象
     */
    @Test
    void updatesExistingKeyWithoutExtendingSession(@Autowired StringRedisTemplate redis) {
        SaTokenDao dao = SaManager.getSaTokenDao();
        assertThat(dao).isExactlyInstanceOf(SaTokenDaoForRedisTemplate.class);
        String key = "test:sa-token:" + UUID.randomUUID();
        try {
            dao.set(key, "initial", 60);
            Long remaining = redis.getExpire(key, TimeUnit.MILLISECONDS);
            dao.update(key, "updated");
            assertThat(dao.get(key)).isEqualTo("updated");
            assertThat(redis.getExpire(key, TimeUnit.MILLISECONDS)).isPositive().isLessThanOrEqualTo(remaining);

            // 模拟注销后才到达的更新，确保不会重新创建已删除的键。
            dao.delete(key);
            dao.update(key, "late");
            assertThat(dao.get(key)).isNull();
        } finally {
            dao.delete(key);
        }
    }
}
