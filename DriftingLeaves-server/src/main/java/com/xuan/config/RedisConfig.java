package com.xuan.config;

import com.fasterxml.jackson.annotation.JsonAutoDetect;
import com.fasterxml.jackson.annotation.PropertyAccessor;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.cache.CacheManager;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.data.redis.cache.RedisCacheConfiguration;
import org.springframework.data.redis.cache.RedisCacheManager;
import org.springframework.data.redis.connection.RedisConnectionFactory;
import org.springframework.data.redis.core.RedisTemplate;
import org.springframework.data.redis.serializer.GenericJacksonJsonRedisSerializer;
import org.springframework.data.redis.serializer.RedisSerializationContext;
import org.springframework.data.redis.serializer.StringRedisSerializer;
import tools.jackson.databind.DeserializationFeature;
import tools.jackson.databind.SerializationFeature;

import java.time.Duration;
import java.util.HashMap;
import java.util.Map;

/**
 * Redis 与 Spring Cache 配置，按缓存空间设置不同的过期策略。
 */
@Configuration(proxyBeanMethods = false)
public class RedisConfig {

    /**
     * 创建支持多态类型和集合反序列化的 Redis JSON 序列化器。
     *
     * @return 供 RedisTemplate 和 Spring Cache 共用的 JSON 序列化器
     */
    @Bean
    public GenericJacksonJsonRedisSerializer redisJsonSerializer() {
        return GenericJacksonJsonRedisSerializer.builder()
                .enableUnsafeDefaultTyping()
                .customize(builder -> builder
                        .changeDefaultVisibility(vc ->
                                vc.withVisibility(PropertyAccessor.ALL, JsonAutoDetect.Visibility.ANY))
                        .configure(DeserializationFeature.FAIL_ON_UNKNOWN_PROPERTIES, false)
                        .configure(SerializationFeature.FAIL_ON_EMPTY_BEANS, false))
                .build();
    }

    /**
     * 配置通用 RedisTemplate，键使用字符串序列化，值使用 JSON 序列化。
     *
     * @param redisConnectionFactory Redis 连接工厂
     * @param redisJsonSerializer 缓存值的 JSON 序列化器
     * @return 使用统一键值格式的 Redis 操作模板
     */
    @Bean
    public RedisTemplate<String, Object> redisTemplate(RedisConnectionFactory redisConnectionFactory,
                                                       GenericJacksonJsonRedisSerializer redisJsonSerializer) {
        RedisTemplate<String, Object> redisTemplate = new RedisTemplate<>();
        redisTemplate.setConnectionFactory(redisConnectionFactory);

        StringRedisSerializer stringRedisSerializer = new StringRedisSerializer();
        redisTemplate.setKeySerializer(stringRedisSerializer);
        redisTemplate.setHashKeySerializer(stringRedisSerializer);
        redisTemplate.setValueSerializer(redisJsonSerializer);
        redisTemplate.setHashValueSerializer(redisJsonSerializer);
        redisTemplate.afterPropertiesSet();
        return redisTemplate;
    }

    /**
     * 为分类、标签、文章和统计数据分别设置缓存有效期。
     *
     * @param redisConnectionFactory Redis 连接工厂
     * @param redisJsonSerializer 缓存值的 JSON 序列化器
     * @return 按缓存名称应用过期策略的缓存管理器
     */
    @Bean
    @ConditionalOnProperty(name = "spring.cache.type", havingValue = "redis", matchIfMissing = true)
    public CacheManager cacheManager(RedisConnectionFactory redisConnectionFactory,
                                     GenericJacksonJsonRedisSerializer redisJsonSerializer) {
        // 1. 默认缓存 30 分钟，空值不写入 Redis。
        RedisCacheConfiguration defaultConfig = RedisCacheConfiguration.defaultCacheConfig()
                .entryTtl(Duration.ofMinutes(30))
                .serializeKeysWith(RedisSerializationContext.SerializationPair.fromSerializer(
                        new StringRedisSerializer()))
                .serializeValuesWith(RedisSerializationContext.SerializationPair.fromSerializer(redisJsonSerializer))
                .disableCachingNullValues();

        Map<String, RedisCacheConfiguration> cacheConfigurations = new HashMap<>();

        // 2. 分类和标签共用相同的有效期。
        cacheConfigurations.put("articleCategories", defaultConfig.entryTtl(Duration.ofMinutes(30)));
        cacheConfigurations.put("articleTags", defaultConfig.entryTtl(Duration.ofMinutes(30)));

        // 3. 分别配置文章列表、详情和归档，供分类和标签变更时联动清理。
        cacheConfigurations.put("articleList", defaultConfig.entryTtl(Duration.ofMinutes(10)));
        cacheConfigurations.put("articleDetail", defaultConfig.entryTtl(Duration.ofMinutes(15)));
        cacheConfigurations.put("articleArchive", defaultConfig.entryTtl(Duration.ofMinutes(30)));

        // 4. 统计数据变化频繁，缩短报表缓存时间。
        cacheConfigurations.put("blogReport", defaultConfig.entryTtl(Duration.ofMinutes(5)));

        return RedisCacheManager.builder(redisConnectionFactory)
                .cacheDefaults(defaultConfig)
                .withInitialCacheConfigurations(cacheConfigurations)
                .build();
    }
}
