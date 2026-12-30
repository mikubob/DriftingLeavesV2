package xyz.xuan.server.config;

import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.data.redis.connection.RedisConnectionFactory;
import org.springframework.data.redis.core.RedisTemplate;
import org.springframework.data.redis.serializer.GenericJacksonJsonRedisSerializer;
import org.springframework.data.redis.serializer.RedisSerializer;
import tools.jackson.databind.jsontype.BasicPolymorphicTypeValidator;

import java.util.Collection;
import java.util.Map;

/**
 * Redis 序列化配置
 */
@Configuration
public class RedisConfig {

    /**
     * 配置业务对象序列化
     *
     * @param connectionFactory Redis 连接工厂
     * @return 业务对象模板
     */
    @Bean
    public RedisTemplate<String, Object> redisTemplate(RedisConnectionFactory connectionFactory) {
        // 仅允许还原项目对象和常用数据类型
        var typeValidator = BasicPolymorphicTypeValidator.builder()
                .allowIfSubType("xyz.xuan.")
                .allowIfSubType("java.time.")
                .allowIfSubType(Number.class)
                .allowIfSubType(Collection.class)
                .allowIfSubType(Map.class)
                .build();
        var jsonSerializer = GenericJacksonJsonRedisSerializer.builder()
                .customize(TimeConfig::configureJsonTime)
                .enableDefaultTyping(typeValidator)
                .build();

        RedisTemplate<String, Object> redisTemplate = new RedisTemplate<>();
        redisTemplate.setConnectionFactory(connectionFactory);
        redisTemplate.setKeySerializer(RedisSerializer.string());
        redisTemplate.setHashKeySerializer(RedisSerializer.string());
        redisTemplate.setValueSerializer(jsonSerializer);
        redisTemplate.setHashValueSerializer(jsonSerializer);
        return redisTemplate;
    }
}
