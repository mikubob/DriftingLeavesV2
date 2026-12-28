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
import java.util.Map;

/**
 * Redis 与 Spring Cache 配置，按缓存空间设置不同的过期策略。
 */
@Configuration(proxyBeanMethods = false)
public class RedisConfig {

    public static final String ARTICLE_CATEGORIES = "articleCategories";
    public static final String ARTICLE_TAGS = "articleTags";
    public static final String ARTICLE_ARCHIVE = "articleArchive";
    public static final String ARTICLE_LIST = "articleList";
    public static final String ARTICLE_DETAIL = "articleDetail";
    public static final String BLOG_REPORT = "blogReport";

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

        // 2. 分类、标签和归档共用默认策略，更新更频繁的列表、详情和报表单独缩短有效期。
        Map<String, RedisCacheConfiguration> cacheConfigurations = Map.of(
                ARTICLE_CATEGORIES, defaultConfig,
                ARTICLE_TAGS, defaultConfig,
                ARTICLE_ARCHIVE, defaultConfig,
                ARTICLE_LIST, defaultConfig.entryTtl(Duration.ofMinutes(10)),
                ARTICLE_DETAIL, defaultConfig.entryTtl(Duration.ofMinutes(15)),
                BLOG_REPORT, defaultConfig.entryTtl(Duration.ofMinutes(5)));

        return RedisCacheManager.builder(redisConnectionFactory)
                .cacheDefaults(defaultConfig)
                .withInitialCacheConfigurations(cacheConfigurations)
                .build();
    }
}
