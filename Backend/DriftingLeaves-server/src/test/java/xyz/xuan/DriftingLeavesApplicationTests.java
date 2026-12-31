package xyz.xuan;

import cn.dev33.satoken.SaManager;
import cn.dev33.satoken.dao.SaTokenDaoForRedisTemplate;
import com.alibaba.druid.pool.DruidDataSource;
import com.baomidou.mybatisplus.core.MybatisConfiguration;
import com.baomidou.mybatisplus.core.handlers.MetaObjectHandler;
import com.baomidou.mybatisplus.core.metadata.TableInfoHelper;
import com.baomidou.mybatisplus.core.toolkit.GlobalConfigUtils;
import com.baomidou.mybatisplus.extension.plugins.MybatisPlusInterceptor;
import com.baomidou.mybatisplus.extension.plugins.inner.BlockAttackInnerInterceptor;
import com.baomidou.mybatisplus.extension.plugins.inner.PaginationInnerInterceptor;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import xyz.xuan.common.result.PageResult;
import xyz.xuan.common.result.ResponseResult;
import xyz.xuan.pojo.dto.PageQuery;
import xyz.xuan.pojo.dto.PasswordLoginDTO;
import xyz.xuan.pojo.dto.admin.BatchDeleteDTO;
import xyz.xuan.pojo.dto.admin.UserDTO;
import xyz.xuan.pojo.entity.Article;
import xyz.xuan.pojo.entity.Category;
import xyz.xuan.pojo.entity.Experience;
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
import org.apache.ibatis.reflection.MetaObject;
import org.apache.ibatis.session.Configuration;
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
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

import javax.sql.DataSource;
import java.net.URI;
import java.time.Duration;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/**
 * 应用启动与基础配置测试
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
     * 验证图形验证码、邮箱验证码和第三方授权状态的有效期相互独立
     *
     * @param verificationProperties 验证配置
     */
    @Test
    void verifyCodeAndStateTimeouts(@Autowired VerificationProperties verificationProperties) {
        assertThat(verificationProperties.getCaptchaTtl()).isEqualTo(Duration.ofSeconds(90));
        assertThat(verificationProperties.getEmailCodeTtl()).isEqualTo(Duration.ofMinutes(4));
        assertThat(verificationProperties.getOauthStateTtl()).isEqualTo(Duration.ofMinutes(3));
    }

    /**
     * 验证新增和更新记录时自动填充的时间字段
     *
     * @param sqlSessionFactory 会话工厂
     */
    @Test
    void fillEntityTimes(@Autowired SqlSessionFactory sqlSessionFactory) {
        Configuration configuration = sqlSessionFactory.getConfiguration();
        MetaObjectHandler metaObjectHandler = GlobalConfigUtils.getMetaObjectHandler(configuration).orElseThrow();
        TableInfoHelper.initTableInfo(new MapperBuilderAssistant(configuration, "test"), Category.class);
        Category category = Category.builder().categoryName("测试分类").build();
        MetaObject metaObject = configuration.newMetaObject(category);

        metaObjectHandler.insertFill(metaObject);
        LocalDateTime createTime = category.getCreateTime();
        assertThat(createTime).isNotNull().isEqualTo(category.getUpdateTime());
        assertThat(createTime.getNano()).isZero();

        LocalDateTime previousUpdateTime = createTime.minusDays(1);
        category.setUpdateTime(previousUpdateTime);
        metaObjectHandler.updateFill(metaObject);
        assertThat(category.getUpdateTime()).isAfter(previousUpdateTime);
        assertThat(category.getUpdateTime().getNano()).isZero();
        assertThat(category.getCreateTime()).isEqualTo(createTime);

        Article article = Article.builder().updateTime(previousUpdateTime).build();
        metaObjectHandler.updateFill(configuration.newMetaObject(article));
        assertThat(article.getUpdateTime()).isEqualTo(previousUpdateTime);
    }

    /**
     * 验证北京时间以及接口的秒级时间格式
     *
     * @param jsonMapper        JSON 映射器
     * @param conversionService 请求参数转换服务
     */
    @Test
    void verifyDateTimeFormat(@Autowired JsonMapper jsonMapper,
                              @Autowired @Qualifier("mvcConversionService") ConversionService conversionService) {
        assertThat(ZoneId.systemDefault()).isEqualTo(ZoneId.of("Asia/Shanghai"));
        assertThat(jsonMapper.serializationConfig().getTimeZone().toZoneId()).isEqualTo(ZoneId.systemDefault());

        LocalDateTime dateTime = LocalDateTime.of(2026, 5, 18, 10, 30, 0);
        String dateTimeText = "2026-05-18 10:30:00";
        String dateTimeJson = "\"2026-05-18 10:30:00\"";
        assertThat(jsonMapper.writeValueAsString(dateTime.withNano(987654321))).isEqualTo(dateTimeJson);
        assertThat(jsonMapper.readValue(dateTimeJson, LocalDateTime.class)).isEqualTo(dateTime);
        assertThat(conversionService.convert(dateTimeText, LocalDateTime.class)).isEqualTo(dateTime);
        assertThat(conversionService.convert("", LocalDateTime.class)).isNull();
        assertThat(conversionService.convert("  ", LocalDateTime.class)).isNull();
        assertThat(conversionService.convert(dateTime, String.class)).isEqualTo(dateTimeText);
        assertThat(jsonMapper.writeValueAsString(dateTime.toLocalDate())).isEqualTo("\"2026-05-18\"");
        assertThat(jsonMapper.readValue("\"2026-05-18\"", LocalDate.class)).isEqualTo(dateTime.toLocalDate());
        assertThat(conversionService.convert("2026-05-18", LocalDate.class)).isEqualTo(dateTime.toLocalDate());
        assertThatThrownBy(() -> jsonMapper.readValue("\"2026-05-18T10:30:00.123\"", LocalDateTime.class))
                .isInstanceOf(JacksonException.class);
        assertThatThrownBy(() -> conversionService.convert("2026-05-18T10:30:00", LocalDateTime.class))
                .isInstanceOf(ConversionException.class);
        assertThatThrownBy(() -> conversionService.convert("2026-02-30 10:30:00", LocalDateTime.class))
                .isInstanceOf(ConversionException.class);
    }

    /**
     * 验证日期字段仅接受约定格式的字符串或 null
     *
     * @param jsonMapper 接口 JSON 映射器
     */
    @Test
    void verifyJsonDateInputs(@Autowired JsonMapper jsonMapper) {
        for (String input : List.of("1", "[2026,5,18]", "\"\"", "\"2026-02-29\"", "\"2026-05-18T12:00:00\"")) {
            assertThatThrownBy(() -> jsonMapper.readValue(input, LocalDate.class))
                    .as(input)
                    .isInstanceOf(JacksonException.class);
        }
        for (String input : List.of("[2026,5,18,12,0]", "\"2026-02-29 12:00:00\"", "\"2026-05-18 12:00\"")) {
            assertThatThrownBy(() -> jsonMapper.readValue(input, LocalDateTime.class))
                    .as(input)
                    .isInstanceOf(JacksonException.class);
        }
        Experience experience = jsonMapper.readValue("{\"endDate\":null}", Experience.class);
        assertThat(experience.getEndDate()).isNull();
    }

    /**
     * 验证 JSON 字符串与整数的类型约束及空数据的序列化
     *
     * @param jsonMapper 接口 JSON 映射器
     */
    @Test
    void verifyJsonFieldTypes(@Autowired JsonMapper jsonMapper) {
        for (String input : List.of("1", "1.5", "true")) {
            assertThatThrownBy(() -> jsonMapper.readValue(input, String.class))
                    .as(input)
                    .isInstanceOf(JacksonException.class);
        }
        for (String input : List.of("\"1\"", "\"\"", "1.5", "true")) {
            assertThatThrownBy(() -> jsonMapper.readValue(input, Integer.class))
                    .as(input)
                    .isInstanceOf(JacksonException.class);
        }
        String response = jsonMapper.writeValueAsString(ResponseResult.ok());
        assertThat(jsonMapper.readTree(response).get("data").isNull()).isTrue();
    }

    /**
     * 验证应用启动时无需建立数据库连接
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
        List<String> permissions = SaManager.getStpInterface().getPermissionList("7xyz", "admin");
        List<String> roles = SaManager.getStpInterface().getRoleList("7.5", "blog");
        assertThat(permissions).isEmpty();
        assertThat(roles).isEmpty();
    }

    /**
     * 验证 OSS 属性绑定和客户端延迟创建
     *
     * @param ossProperties      OSS 配置属性
     * @param applicationContext 应用上下文
     */
    @Test
    void ossClientLoadsOnDemand(@Autowired OssProperties ossProperties,
                                @Autowired ConfigurableApplicationContext applicationContext) {
        assertThat(ossProperties.getEndpoint()).isEqualTo("https://oss.example.com");
        assertThat(ossProperties.getRegion()).isEqualTo("cn-hangzhou");
        assertThat(ossProperties.getBucket()).isEqualTo("test-bucket");
        assertThat(ossProperties.getConnectTimeout()).isPositive();
        assertThat(ossProperties.getSocketTimeout()).isPositive();
        assertThat(applicationContext.containsBean("ossClient")).isTrue();
        assertThat(applicationContext.getBeanFactory().containsSingleton("ossClient")).isFalse();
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
    void verifyRedisSerialization(@Autowired RedisTemplate<String, Object> redisTemplate,
                                  @Autowired StringRedisTemplate stringRedisTemplate) {
        assertThat(redisTemplate.getKeySerializer()).isSameAs(RedisSerializer.string());
        assertThat(redisTemplate.getHashKeySerializer()).isSameAs(RedisSerializer.string());
        GenericJacksonJsonRedisSerializer serializer =
                (GenericJacksonJsonRedisSerializer) redisTemplate.getValueSerializer();
        assertThat(redisTemplate.getHashValueSerializer()).isSameAs(serializer);
        ResponseResult<String> responseResult = ResponseResult.ok("落叶");
        assertThat(serializer.deserialize(serializer.serialize(responseResult))).isEqualTo(responseResult);
        OperationLog operationLog = OperationLog.builder().operationTime(LocalDateTime.of(2026, 5, 18, 10, 30)).build();
        byte[] serializedLog = serializer.serialize(operationLog);
        assertThat(serializedLog).asString().contains("2026-05-18 10:30:00");
        assertThat(serializer.deserialize(serializedLog)).isEqualTo(operationLog);

        Experience experience = Experience.builder().startDate(LocalDate.of(2026, 5, 18)).build();
        byte[] serializedExperience = serializer.serialize(experience);
        assertThat(serializedExperience).asString().contains("2026-05-18");
        assertThat(serializer.deserialize(serializedExperience)).isEqualTo(experience);

        assertThat(stringRedisTemplate.getValueSerializer()).isSameAs(RedisSerializer.string());
        SaTokenDaoForRedisTemplate sessionStore = (SaTokenDaoForRedisTemplate) SaManager.getSaTokenDao();
        assertThat(sessionStore.stringRedisTemplate.getValueSerializer()).isSameAs(RedisSerializer.string());
    }

    /**
     * 账号和邮箱只去除首尾空白，密码保留原值，非法控制字符仍由参数校验拒绝
     *
     * @param validator 参数校验器
     */
    @Test
    void normalizeAccountFields(@Autowired Validator validator) {
        PasswordLoginDTO login = new PasswordLoginDTO();
        login.setAccount("\u3000reader\t");
        login.setPassword(" password ");
        assertThat(login.getAccount()).isEqualTo("reader");
        assertThat(login.getPassword()).isEqualTo(" password ");
        login.setAccount(null);
        assertThat(login.getAccount()).isNull();

        UserDTO user = new UserDTO();
        user.setUsername("reader\0");
        user.setNickname("Reader");
        user.setEmail(" \u3000");
        assertThat(user.getEmail()).isNull();
        assertThat(validator.validateProperty(user, "username")).hasSize(1);
        user.setEmail("\treader@example.com ");
        assertThat(user.getEmail()).isEqualTo("reader@example.com");
    }

    /**
     * 验证分页默认值和请求参数边界
     *
     * @param validator 参数校验器
     */
    @Test
    void verifyPageQueryLimits(@Autowired Validator validator) {
        PageQuery pageQuery = new PageQuery();
        assertThat(pageQuery.getPageNum()).isEqualTo(1);
        assertThat(pageQuery.getPageSize()).isEqualTo(10);
        pageQuery.setPageSize(100);
        assertThat(validator.validate(pageQuery)).isEmpty();
        pageQuery.setPageNum(0);
        pageQuery.setPageSize(101);
        assertThat(validator.validate(pageQuery)).hasSize(2);
        pageQuery.setPageSize(0);
        assertThat(validator.validate(pageQuery)).hasSize(2);
        pageQuery.setPageNum(null);
        pageQuery.setPageSize(null);
        assertThat(validator.validate(pageQuery)).hasSize(2);
    }

    /**
     * 验证批量业务 ID 的类型和取值范围
     *
     * @param jsonMapper 接口 JSON 映射器
     */
    @Test
    void verifyNumericIdList(@Autowired JsonMapper jsonMapper) {
        BatchDeleteDTO request = jsonMapper.readValue("""
                {"ids":[1,2147483648,9223372036854775807]}
                """, BatchDeleteDTO.class);
        assertThat(request.getIds()).containsExactly(1L, 2147483648L, Long.MAX_VALUE);

        for (String invalidId : List.of("\"1\"", "1.5", "9223372036854775808")) {
            String body = "{\"ids\":[" + invalidId + "]}";
            assertThatThrownBy(() -> jsonMapper.readValue(body, BatchDeleteDTO.class))
                    .as(body)
                    .isInstanceOf(JacksonException.class);
        }
    }

    /**
     * 验证分页响应中的数值 ID、计数和空页
     *
     * @param jsonMapper JSON 映射器
     */
    @Test
    void verifyArticlePageResponse(@Autowired JsonMapper jsonMapper) {
        ArticleListVO article = ArticleListVO.builder()
                .id(Long.MAX_VALUE)
                .authorId(12L)
                .tagIds(List.of(8L, 9L))
                .visitCount(2147483648L)
                .build();
        Page<ArticleListVO> page = new Page<>(1, 10, 15);
        page.setRecords(List.of(article));
        ResponseResult<PageResult<ArticleListVO>> response = ResponseResult.ok(PageResult.from(page));
        JsonNode pageData = jsonMapper.readTree(jsonMapper.writeValueAsString(response)).get("data");
        assertThat(pageData.get("total").isNumber()).isTrue();
        assertThat(pageData.get("total").asLong()).isEqualTo(15);
        JsonNode firstArticle = pageData.at("/rows/0");
        assertThat(firstArticle.get("id").isIntegralNumber()).isTrue();
        assertThat(firstArticle.get("id").asLong()).isEqualTo(Long.MAX_VALUE);
        assertThat(firstArticle.get("authorId").isIntegralNumber()).isTrue();
        assertThat(firstArticle.get("categoryId").isNull()).isTrue();
        assertThat(firstArticle.at("/tagIds/0").isIntegralNumber()).isTrue();
        assertThat(firstArticle.get("visitCount").isIntegralNumber()).isTrue();
        assertThat(firstArticle.get("visitCount").asLong()).isEqualTo(2147483648L);
        assertThat(PageResult.from(new Page<>(3, 10, 15)).getRows()).isEmpty();
        assertThat(new PageResult<>(0, null).getRows()).isEmpty();
    }

    /**
     * 验证图片上传限制和四端站点地址绑定
     *
     * @param imageProperties     图片限制
     * @param multipartProperties 文件上传配置
     * @param websiteProperties   站点地址
     */
    @Test
    void verifyUploadAndWebsiteProperties(@Autowired ImageProperties imageProperties,
                                          @Autowired MultipartProperties multipartProperties,
                                          @Autowired WebsiteProperties websiteProperties) {
        assertThat(imageProperties.getMaxSize())
                .isEqualTo(DataSize.ofMegabytes(3))
                .isEqualTo(multipartProperties.getMaxFileSize());
        assertThat(imageProperties.getMaxDimension()).isEqualTo(4096);
        assertThat(imageProperties.getMaxPixels()).isEqualTo(8000000);
        assertThat(imageProperties.getAllowedFormats()).containsExactlyInAnyOrder("jpeg", "webp");
        assertThat(websiteProperties.getAdmin()).isEqualTo(URI.create("https://admin.example.com"));
        assertThat(websiteProperties.getBlog()).isEqualTo(URI.create("https://blog.example.com"));
        assertThat(websiteProperties.getHome()).isEqualTo(URI.create("https://example.com"));
        assertThat(websiteProperties.getCv()).isEqualTo(URI.create("https://example.com/cv"));
    }

    /**
     * 验证站点基址允许子路径，拒绝用户信息、查询参数和片段
     */
    @Test
    void validateWebsiteBaseAddresses() {
        WebsiteProperties websiteProperties = new WebsiteProperties();
        websiteProperties.setBlog(URI.create("HTTP://example.com/blog"));
        assertThat(websiteProperties.isAddressValid()).isTrue();
        for (String address : List.of("ftp://example.com", "https:/blog", "https://user@example.com",
                "https://example.com?", "https://example.com#")) {
            websiteProperties.setHome(URI.create(address));
            assertThat(websiteProperties.isAddressValid()).as(address).isFalse();
        }
    }

    /**
     * 验证图片大小上限必填且为正数
     */
    @Test
    void validateImageSizeLimit() {
        ImageProperties imageProperties = new ImageProperties();
        assertThat(imageProperties.isMaxSizeValid()).isFalse();
        imageProperties.setMaxSize(DataSize.ofBytes(0));
        assertThat(imageProperties.isMaxSizeValid()).isFalse();
        imageProperties.setMaxSize(DataSize.ofBytes(1));
        assertThat(imageProperties.isMaxSizeValid()).isTrue();
    }

    /**
     * 验证数据库拦截器顺序、分页上限和异步线程池配置
     *
     * @param mybatisPlusInterceptor MyBatis-Plus 拦截器
     * @param taskExecutor           任务执行器
     */
    @Test
    void verifyPersistenceAndTaskConfiguration(@Autowired MybatisPlusInterceptor mybatisPlusInterceptor,
                                               @Autowired ThreadPoolTaskExecutor taskExecutor) {
        assertThat(mybatisPlusInterceptor.getInterceptors().getFirst()).isInstanceOf(BlockAttackInnerInterceptor.class);
        assertThat(mybatisPlusInterceptor.getInterceptors().getLast())
                .isInstanceOfSatisfying(PaginationInnerInterceptor.class, paginationInterceptor ->
                        assertThat(paginationInterceptor.getMaxLimit()).isEqualTo(PageQuery.MAX_PAGE_SIZE));
        assertThat(taskExecutor.getCorePoolSize()).isEqualTo(2);
        assertThat(taskExecutor.getMaxPoolSize()).isEqualTo(6);
        assertThat(taskExecutor.getQueueCapacity()).isEqualTo(200);
        assertThat(taskExecutor.getThreadPoolExecutor().getRejectedExecutionHandler())
                .isInstanceOf(java.util.concurrent.ThreadPoolExecutor.CallerRunsPolicy.class);
    }
}
