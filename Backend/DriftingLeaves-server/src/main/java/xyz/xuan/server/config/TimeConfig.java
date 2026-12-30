package xyz.xuan.server.config;

import com.alibaba.druid.pool.DruidDataSource;
import org.springframework.beans.factory.config.BeanPostProcessor;
import org.springframework.boot.jackson.autoconfigure.JsonMapperBuilderCustomizer;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.format.FormatterRegistry;
import org.springframework.web.servlet.config.annotation.WebMvcConfigurer;
import tools.jackson.databind.ext.javatime.deser.LocalDateTimeDeserializer;
import tools.jackson.databind.ext.javatime.ser.LocalDateTimeSerializer;
import tools.jackson.databind.json.JsonMapper;
import tools.jackson.databind.module.SimpleModule;

import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.time.chrono.IsoEra;
import java.time.format.DateTimeFormatter;
import java.time.format.DateTimeFormatterBuilder;
import java.time.format.ResolverStyle;
import java.time.temporal.ChronoField;
import java.util.List;
import java.util.TimeZone;

/**
 * 统一北京时间和日期时间格式
 */
@Configuration
public class TimeConfig implements WebMvcConfigurer {

    private static final ZoneId ZONE_ID = ZoneId.of("Asia/Shanghai");
    // 严格解析 yyyy 时补全公元纪年，拒绝不存在的日期
    private static final DateTimeFormatter DATE_TIME_FORMATTER = new DateTimeFormatterBuilder()
            .appendPattern("yyyy-MM-dd HH:mm:ss")
            .parseDefaulting(ChronoField.ERA, IsoEra.CE.getValue())
            .toFormatter()
            .withResolverStyle(ResolverStyle.STRICT);

    /**
     * 统一 JVM 和 MySQL 会话时区
     *
     * @return 数据源初始化处理器
     */
    @Bean
    public static BeanPostProcessor timeZoneProcessor() {
        TimeZone.setDefault(TimeZone.getTimeZone(ZONE_ID));
        String zoneOffset = ZONE_ID.getRules().getOffset(Instant.now()).getId();
        return new BeanPostProcessor() {
            /**
             * 在连接池初始化前设置每个新连接的时区
             *
             * @param bean     待初始化的对象
             * @param beanName 对象名称
             * @return 原对象
             */
            @Override
            public Object postProcessBeforeInitialization(Object bean, String beanName) {
                if (bean instanceof DruidDataSource dataSource) {
                    dataSource.setConnectionInitSqls(List.of("SET time_zone = '" + zoneOffset + "'"));
                }
                return bean;
            }
        };
    }

    /**
     * 提供精确到秒的业务时钟
     *
     * @return 业务时钟
     */
    @Bean
    public Clock clock() {
        return Clock.tickSeconds(ZONE_ID);
    }

    /**
     * 配置接口 JSON 的日期时间格式
     *
     * @return Jackson 配置器
     */
    @Bean
    public JsonMapperBuilderCustomizer timeCustomizer() {
        return TimeConfig::configureJsonTime;
    }

    /**
     * 统一接口和业务缓存的日期时间读写
     *
     * @param jsonMapperBuilder JSON 映射器构建器
     */
    public static void configureJsonTime(JsonMapper.Builder jsonMapperBuilder) {
        SimpleModule dateTimeModule = new SimpleModule();
        dateTimeModule.addSerializer(LocalDateTime.class, new LocalDateTimeSerializer(DATE_TIME_FORMATTER));
        dateTimeModule.addDeserializer(LocalDateTime.class, new LocalDateTimeDeserializer(DATE_TIME_FORMATTER));
        jsonMapperBuilder.defaultTimeZone(TimeZone.getTimeZone(ZONE_ID)).addModule(dateTimeModule);
    }

    /**
     * 配置查询参数和表单的日期时间格式
     *
     * @param registry 格式化器注册表
     */
    @Override
    public void addFormatters(FormatterRegistry registry) {
        registry.addConverter(String.class, LocalDateTime.class, text -> LocalDateTime.parse(text, DATE_TIME_FORMATTER));
        registry.addConverter(LocalDateTime.class, String.class, DATE_TIME_FORMATTER::format);
        registry.addConverter(String.class, LocalDate.class, LocalDate::parse);
        registry.addConverter(LocalDate.class, String.class, LocalDate::toString);
    }
}
