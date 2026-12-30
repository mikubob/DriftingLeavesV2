package com.xuan;

import cn.dev33.satoken.SaManager;
import cn.dev33.satoken.dao.SaTokenDaoForRedisTemplate;
import com.alibaba.druid.pool.DruidDataSource;
import com.baomidou.mybatisplus.core.MybatisConfiguration;
import com.baomidou.mybatisplus.core.metadata.TableInfoHelper;
import com.baomidou.mybatisplus.core.toolkit.GlobalConfigUtils;
import com.baomidou.mybatisplus.extension.plugins.MybatisPlusInterceptor;
import com.baomidou.mybatisplus.extension.plugins.inner.BlockAttackInnerInterceptor;
import com.baomidou.mybatisplus.extension.plugins.inner.PaginationInnerInterceptor;
import com.xuan.config.SaTokenConfig;
import com.xuan.entity.Category;
import com.xuan.entity.OperationLog;
import com.xuan.result.ResponseResult;
import org.apache.ibatis.builder.MapperBuilderAssistant;
import org.apache.ibatis.session.SqlSessionFactory;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.context.ConfigurableApplicationContext;
import org.springframework.core.convert.ConversionException;
import org.springframework.core.convert.ConversionService;
import org.springframework.data.redis.core.RedisTemplate;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.data.redis.serializer.GenericJacksonJsonRedisSerializer;
import org.springframework.data.redis.serializer.RedisSerializer;
import org.springframework.scheduling.concurrent.ThreadPoolTaskExecutor;
import org.springframework.test.web.servlet.client.RestTestClient;
import tools.jackson.core.JacksonException;
import tools.jackson.databind.json.JsonMapper;

import javax.sql.DataSource;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.ZoneId;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/**
 * 应用启动测试
 */
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT, properties = {
        "server.address=127.0.0.1",
        "spring.datasource.url=jdbc:mysql://127.0.0.1:1/drifting_leaves_test",
        "spring.data.redis.host=127.0.0.1",
        "spring.data.redis.port=1"
})
class DriftingLeavesApplicationTests {

    /**
     * 验证健康检查接口
     *
     * @param port 测试端口
     */
    @Test
    void healthReturnsUpOverHttp(@LocalServerPort int port) {
        RestTestClient client = RestTestClient.bindToServer().baseUrl("http://127.0.0.1:" + port).build();
        client.get().uri("/api/health").exchange()
                .expectStatus().isOk()
                .expectBody().jsonPath("$.status").isEqualTo("UP");
    }

    /**
     * 验证公共时间字段填充
     *
     * @param sqlSessionFactory 会话工厂
     */
    @Test
    void fillEntityTimes(@Autowired SqlSessionFactory sqlSessionFactory) {
        var configuration = sqlSessionFactory.getConfiguration();
        var handler = GlobalConfigUtils.getMetaObjectHandler(configuration).orElseThrow();
        TableInfoHelper.initTableInfo(new MapperBuilderAssistant(configuration, "test"), Category.class);
        Category category = Category.builder().categoryName("测试分类").build();
        var metaObject = configuration.newMetaObject(category);

        handler.insertFill(metaObject);
        LocalDateTime created = category.getCreateTime();
        assertThat(created).isNotNull().isEqualTo(category.getUpdateTime());
        assertThat(created.getNano()).isZero();

        LocalDateTime previous = created.minusDays(1);
        category.setUpdateTime(previous);
        handler.updateFill(metaObject);
        assertThat(category.getUpdateTime()).isAfter(previous);
        assertThat(category.getUpdateTime().getNano()).isZero();
        assertThat(category.getCreateTime()).isEqualTo(created);
    }

    /**
     * 验证北京时间以及接口的秒级时间格式
     *
     * @param mapper            JSON 映射器
     * @param conversionService 请求参数转换服务
     */
    @Test
    void dateTimeFormat(@Autowired JsonMapper mapper,
                        @Autowired @Qualifier("mvcConversionService") ConversionService conversionService) {
        assertThat(ZoneId.systemDefault()).isEqualTo(ZoneId.of("Asia/Shanghai"));
        assertThat(mapper.serializationConfig().getTimeZone().toZoneId()).isEqualTo(ZoneId.systemDefault());

        LocalDateTime time = LocalDateTime.of(2026, 5, 18, 10, 30, 0);
        String text = "2026-05-18 10:30:00";
        String json = "\"2026-05-18 10:30:00\"";
        assertThat(mapper.writeValueAsString(time.withNano(987654321))).isEqualTo(json);
        assertThat(mapper.readValue(json, LocalDateTime.class)).isEqualTo(time);
        assertThat(conversionService.convert(text, LocalDateTime.class)).isEqualTo(time);
        assertThat(conversionService.convert(time, String.class)).isEqualTo(text);
        assertThat(mapper.writeValueAsString(time.toLocalDate())).isEqualTo("\"2026-05-18\"");
        assertThat(conversionService.convert("2026-05-18", LocalDate.class)).isEqualTo(time.toLocalDate());
        assertThatThrownBy(() -> mapper.readValue("\"2026-05-18T10:30:00.123\"", LocalDateTime.class))
                .isInstanceOf(JacksonException.class);
        assertThatThrownBy(() -> conversionService.convert("2026-05-18T10:30:00", LocalDateTime.class))
                .isInstanceOf(ConversionException.class);
        assertThatThrownBy(() -> conversionService.convert("2026-02-30 10:30:00", LocalDateTime.class))
                .isInstanceOf(ConversionException.class);
    }

    /**
     * 验证无外部连接时的组件装配
     *
     * @param dataSource        数据源
     * @param sqlSessionFactory 会话工厂
     * @param context           应用上下文
     */
    @Test
    void infrastructureLoadsWithoutDatabaseConnections(@Autowired DataSource dataSource,
                                                       @Autowired SqlSessionFactory sqlSessionFactory,
                                                       @Autowired ConfigurableApplicationContext context) {
        assertThat(dataSource).isInstanceOf(DruidDataSource.class);
        assertThat(((DruidDataSource) dataSource).getCreateCount()).isZero();
        assertThat(((DruidDataSource) dataSource).getConnectionInitSqls()).contains("SET time_zone = '+08:00'");
        assertThat(sqlSessionFactory.getConfiguration()).isInstanceOf(MybatisConfiguration.class);
        assertThat(SaManager.getSaTokenDao()).isInstanceOf(SaTokenDaoForRedisTemplate.class);
        assertThat(SaManager.getStpInterface()).isInstanceOf(SaTokenConfig.class);
        assertThat(SaManager.getStpInterface().getPermissionList(1L, "login")).isEmpty();
        assertThat(SaManager.getStpInterface().getRoleList(1L, "login")).isEmpty();
        assertThat(context.containsBean("ossClient")).isTrue();
        assertThat(context.getBeanFactory().containsSingleton("ossClient")).isFalse();
    }

    /**
     * 验证业务对象、字符串和会话的序列化配置
     *
     * @param redisTemplate       业务对象模板
     * @param stringRedisTemplate 字符串模板
     */
    @Test
    void redisSerialization(@Autowired RedisTemplate<String, Object> redisTemplate,
                            @Autowired StringRedisTemplate stringRedisTemplate) {
        assertThat(redisTemplate.getKeySerializer()).isSameAs(RedisSerializer.string());
        assertThat(redisTemplate.getHashKeySerializer()).isSameAs(RedisSerializer.string());
        var serializer = (GenericJacksonJsonRedisSerializer) redisTemplate.getValueSerializer();
        assertThat(redisTemplate.getHashValueSerializer()).isSameAs(serializer);
        var result = ResponseResult.ok("落叶");
        assertThat(serializer.deserialize(serializer.serialize(result))).isEqualTo(result);
        OperationLog log = OperationLog.builder().operationTime(LocalDateTime.of(2026, 5, 18, 10, 30)).build();
        byte[] bytes = serializer.serialize(log);
        assertThat(bytes).asString().contains("2026-05-18 10:30:00");
        assertThat(serializer.deserialize(bytes)).isEqualTo(log);

        assertThat(stringRedisTemplate.getValueSerializer()).isSameAs(RedisSerializer.string());
        var sessionStore = (SaTokenDaoForRedisTemplate) SaManager.getSaTokenDao();
        assertThat(sessionStore.stringRedisTemplate.getValueSerializer()).isSameAs(RedisSerializer.string());
    }

    /**
     * 验证分页插件和线程池配置
     *
     * @param interceptor  MyBatis-Plus 拦截器
     * @param taskExecutor 任务执行器
     */
    @Test
    void persistenceAndTaskConfiguration(@Autowired MybatisPlusInterceptor interceptor,
                                         @Autowired ThreadPoolTaskExecutor taskExecutor) {
        assertThat(interceptor.getInterceptors().getFirst()).isInstanceOf(BlockAttackInnerInterceptor.class);
        assertThat(interceptor.getInterceptors().getLast()).isInstanceOf(PaginationInnerInterceptor.class);
        assertThat(taskExecutor.getCorePoolSize()).isEqualTo(2);
        assertThat(taskExecutor.getMaxPoolSize()).isEqualTo(6);
        assertThat(taskExecutor.getQueueCapacity()).isEqualTo(200);
        assertThat(taskExecutor.getThreadPoolExecutor().getRejectedExecutionHandler())
                .isInstanceOf(java.util.concurrent.ThreadPoolExecutor.CallerRunsPolicy.class);
    }
}
