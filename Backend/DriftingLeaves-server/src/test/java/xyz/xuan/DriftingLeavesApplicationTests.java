package xyz.xuan;

import cn.dev33.satoken.SaManager;
import cn.dev33.satoken.dao.SaTokenDaoForRedisTemplate;
import com.alibaba.druid.pool.DruidDataSource;
import com.baomidou.mybatisplus.core.MybatisConfiguration;
import com.baomidou.mybatisplus.core.metadata.TableInfoHelper;
import com.baomidou.mybatisplus.core.toolkit.GlobalConfigUtils;
import com.baomidou.mybatisplus.extension.plugins.MybatisPlusInterceptor;
import com.baomidou.mybatisplus.extension.plugins.inner.BlockAttackInnerInterceptor;
import com.baomidou.mybatisplus.extension.plugins.inner.PaginationInnerInterceptor;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import xyz.xuan.common.result.PageResult;
import xyz.xuan.common.result.ResponseResult;
import xyz.xuan.pojo.dto.PageQuery;
import xyz.xuan.pojo.entity.Article;
import xyz.xuan.pojo.entity.Category;
import xyz.xuan.pojo.entity.OperationLog;
import xyz.xuan.pojo.vo.admin.ArticleListVO;
import xyz.xuan.server.config.SaTokenConfig;
import xyz.xuan.server.mapper.CategoryMapper;
import xyz.xuan.server.properties.ImageProperties;
import xyz.xuan.server.properties.OssProperties;
import xyz.xuan.server.properties.VerificationProperties;
import xyz.xuan.server.properties.WebsiteProperties;
import jakarta.validation.Validator;
import org.apache.ibatis.builder.MapperBuilderAssistant;
import org.apache.ibatis.session.SqlSessionFactory;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.boot.servlet.autoconfigure.MultipartProperties;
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
import org.springframework.util.unit.DataSize;
import tools.jackson.core.JacksonException;
import tools.jackson.databind.json.JsonMapper;

import javax.sql.DataSource;
import java.math.BigInteger;
import java.net.URI;
import java.time.Duration;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/**
 * 应用启动测试
 */
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT, properties = {
        "server.address=127.0.0.1",
        "spring.datasource.url=jdbc:mysql://127.0.0.1:1/drifting_leaves_test",
        "spring.data.redis.host=127.0.0.1",
        "spring.data.redis.port=1",
        "DL_ORIGINS=https://blog.example.com",
        "DL_CAPTCHA_TTL=90s",
        "DL_EMAIL_CODE_TTL=4m",
        "DL_OAUTH_STATE_TTL=3m",
        "DL_OSS_ENDPOINT=https://oss.example.com",
        "DL_OSS_REGION=cn-hangzhou",
        "DL_OSS_BUCKET=test-bucket",
        "DL_OSS_ACCESS_KEY_ID=",
        "DL_OSS_ACCESS_KEY_SECRET=",
        "DL_IMAGE_MAX_SIZE=3MB",
        "DL_IMAGE_MAX_DIMENSION=4096",
        "DL_IMAGE_MAX_PIXELS=8000000",
        "DL_IMAGE_ALLOWED_FORMATS=jpeg,webp",
        "DL_ADMIN_URL=https://admin.example.com",
        "DL_BLOG_URL=https://blog.example.com",
        "DL_HOME_URL=https://example.com",
        "DL_CV_URL=https://example.com/cv"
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
     * 验证文章阅读请求头可通过跨域预检
     *
     * @param port 测试端口
     */
    @Test
    void allowArticleHeaders(@LocalServerPort int port) {
        RestTestClient client = RestTestClient.bindToServer().baseUrl("http://127.0.0.1:" + port).build();
        client.options().uri("/api/blog/articles/spring-walk")
                .header("Origin", "https://blog.example.com")
                .header("Access-Control-Request-Method", "GET")
                .header("Access-Control-Request-Headers", "X-Visitor-Key, X-Referrer-Host")
                .exchange()
                .expectStatus().isOk()
                .expectHeader().valueEquals("Access-Control-Allow-Origin", "https://blog.example.com")
                .expectHeader().valueEquals("Access-Control-Allow-Headers", "X-Visitor-Key, X-Referrer-Host");
    }

    /**
     * 验证各类有效期可独立配置
     *
     * @param verification 验证配置
     */
    @Test
    void verificationProperties(@Autowired VerificationProperties verification) {
        assertThat(verification.getCaptchaTtl()).isEqualTo(Duration.ofSeconds(90));
        assertThat(verification.getEmailCodeTtl()).isEqualTo(Duration.ofMinutes(4));
        assertThat(verification.getOauthStateTtl()).isEqualTo(Duration.ofMinutes(3));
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

        Article article = Article.builder().updateTime(previous).build();
        handler.updateFill(configuration.newMetaObject(article));
        assertThat(article.getUpdateTime()).isEqualTo(previous);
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
     */
    @Test
    void infrastructureLoadsWithoutDatabaseConnections(@Autowired DataSource dataSource,
                                                       @Autowired SqlSessionFactory sqlSessionFactory) {
        assertThat(dataSource).isInstanceOf(DruidDataSource.class);
        assertThat(((DruidDataSource) dataSource).getCreateCount()).isZero();
        assertThat(((DruidDataSource) dataSource).getConnectionInitSqls()).contains("SET time_zone = '+08:00'");
        assertThat(sqlSessionFactory.getConfiguration()).isInstanceOf(MybatisConfiguration.class);
        assertThat(sqlSessionFactory.getConfiguration().isMapUnderscoreToCamelCase()).isTrue();
        assertThat(TableInfoHelper.getTableInfo(OperationLog.class).getTableName()).isEqualTo("operation_log");
        assertThat(sqlSessionFactory.getConfiguration().hasMapper(CategoryMapper.class)).isTrue();
        assertThat(SaManager.getSaTokenDao()).isInstanceOf(SaTokenDaoForRedisTemplate.class);
        assertThat(SaManager.getStpInterface()).isInstanceOf(SaTokenConfig.class);
        assertThat(SaManager.getStpInterface().getPermissionList("7xyz", "login")).isEmpty();
        assertThat(SaManager.getStpInterface().getRoleList("7.5", "login")).isEmpty();
    }

    /**
     * 验证 OSS 属性绑定和客户端延迟创建
     *
     * @param ossProperties OSS 配置属性
     * @param context       应用上下文
     */
    @Test
    void ossClientLoadsOnDemand(@Autowired OssProperties ossProperties,
                                @Autowired ConfigurableApplicationContext context) {
        assertThat(ossProperties.getEndpoint()).isEqualTo("https://oss.example.com");
        assertThat(ossProperties.getRegion()).isEqualTo("cn-hangzhou");
        assertThat(ossProperties.getBucket()).isEqualTo("test-bucket");
        assertThat(ossProperties.getConnectTimeout()).isPositive();
        assertThat(ossProperties.getSocketTimeout()).isPositive();
        assertThat(context.containsBean("ossClient")).isTrue();
        assertThat(context.getBeanFactory().containsSingleton("ossClient")).isFalse();
        assertThatThrownBy(ossProperties::validate)
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessage("请配置 OSS AccessKey ID");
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
     * 验证分页默认值和请求参数边界
     *
     * @param validator 参数校验器
     */
    @Test
    void pageQueryLimits(@Autowired Validator validator) {
        PageQuery query = new PageQuery();
        assertThat(query.getPageNum()).isEqualTo(1);
        assertThat(query.getPageSize()).isEqualTo(10);
        query.setPageSize(100);
        assertThat(validator.validate(query)).isEmpty();
        query.setPageNum(0);
        query.setPageSize(101);
        assertThat(validator.validate(query)).hasSize(2);
        query.setPageSize(0);
        assertThat(validator.validate(query)).hasSize(2);
        query.setPageNum(null);
        query.setPageSize(null);
        assertThat(validator.validate(query)).hasSize(2);
    }

    /**
     * 验证分页响应中的字符串 ID、数值计数和空页
     *
     * @param mapper JSON 映射器
     */
    @Test
    void pageResponse(@Autowired JsonMapper mapper) {
        ArticleListVO article = ArticleListVO.builder()
                .id("9007199254740993")
                .authorId("12")
                .tagIds(List.of("8", "9"))
                .visitCount(BigInteger.TEN)
                .build();
        Page<ArticleListVO> page = new Page<>(1, 10, 15);
        page.setRecords(List.of(article));
        var response = ResponseResult.ok(PageResult.from(page));
        var data = mapper.readTree(mapper.writeValueAsString(response)).get("data");
        assertThat(data.get("total").isNumber()).isTrue();
        assertThat(data.get("total").asLong()).isEqualTo(15);
        var row = data.at("/rows/0");
        assertThat(row.get("id").isString()).isTrue();
        assertThat(row.get("id").asString()).isEqualTo("9007199254740993");
        assertThat(row.get("authorId").isString()).isTrue();
        assertThat(row.get("categoryId").isNull()).isTrue();
        assertThat(row.at("/tagIds/0").isString()).isTrue();
        assertThat(row.get("visitCount").isNumber()).isTrue();
        assertThat(PageResult.from(new Page<>(3, 10, 15)).rows()).isEmpty();
        assertThat(new PageResult<>(0, null).rows()).isEmpty();
    }

    /**
     * 验证图片上传限制和四端站点地址绑定
     *
     * @param image     图片限制
     * @param multipart 文件上传配置
     * @param website   站点地址
     */
    @Test
    void uploadAndWebsiteProperties(@Autowired ImageProperties image, @Autowired MultipartProperties multipart,
                                    @Autowired WebsiteProperties website) {
        assertThat(image.getMaxSize()).isEqualTo(DataSize.ofMegabytes(3)).isEqualTo(multipart.getMaxFileSize());
        assertThat(image.getMaxDimension()).isEqualTo(4096);
        assertThat(image.getMaxPixels()).isEqualTo(8000000);
        assertThat(image.getAllowedFormats()).containsExactlyInAnyOrder("jpeg", "webp");
        assertThat(website.getAdmin()).isEqualTo(URI.create("https://admin.example.com"));
        assertThat(website.getBlog()).isEqualTo(URI.create("https://blog.example.com"));
        assertThat(website.getHome()).isEqualTo(URI.create("https://example.com"));
        assertThat(website.getCv()).isEqualTo(URI.create("https://example.com/cv"));
    }

    /**
     * 验证站点可独立配置，基址只允许 HTTP 或 HTTPS 和可选路径
     */
    @Test
    void websiteBaseAddresses() {
        WebsiteProperties website = new WebsiteProperties();
        website.setBlog(URI.create("HTTP://example.com/blog"));
        assertThat(website.isAddressValid()).isTrue();
        for (String address : List.of("ftp://example.com", "https:/blog", "https://user@example.com",
                "https://example.com?", "https://example.com#")) {
            website.setHome(URI.create(address));
            assertThat(website.isAddressValid()).as(address).isFalse();
        }
    }

    /**
     * 验证图片大小上限必填且为正数
     */
    @Test
    void imageSizeLimit() {
        ImageProperties image = new ImageProperties();
        assertThat(image.isMaxSizeValid()).isFalse();
        image.setMaxSize(DataSize.ofBytes(0));
        assertThat(image.isMaxSizeValid()).isFalse();
        image.setMaxSize(DataSize.ofBytes(1));
        assertThat(image.isMaxSizeValid()).isTrue();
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
        assertThat(interceptor.getInterceptors().getLast()).isInstanceOfSatisfying(PaginationInnerInterceptor.class,
                pagination -> assertThat(pagination.getMaxLimit()).isEqualTo(PageQuery.MAX_PAGE_SIZE));
        assertThat(taskExecutor.getCorePoolSize()).isEqualTo(2);
        assertThat(taskExecutor.getMaxPoolSize()).isEqualTo(6);
        assertThat(taskExecutor.getQueueCapacity()).isEqualTo(200);
        assertThat(taskExecutor.getThreadPoolExecutor().getRejectedExecutionHandler())
                .isInstanceOf(java.util.concurrent.ThreadPoolExecutor.CallerRunsPolicy.class);
    }
}
