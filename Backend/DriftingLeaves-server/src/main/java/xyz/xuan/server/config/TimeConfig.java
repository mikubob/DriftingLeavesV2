package xyz.xuan.server.config;

import com.alibaba.druid.pool.DruidDataSource;
import org.springframework.beans.factory.config.BeanPostProcessor;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.format.FormatterRegistry;
import org.springframework.web.servlet.config.annotation.WebMvcConfigurer;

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

    static final ZoneId ZONE_ID = ZoneId.of("Asia/Shanghai");
    // 严格模式下 yyyy 表示纪年内的年份，未指定纪元时按公元解析
    static final DateTimeFormatter DATE_TIME_FORMATTER = new DateTimeFormatterBuilder()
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
     * 配置查询参数和表单的日期时间格式
     *
     * @param registry 格式化器注册表
     */
    @Override
    public void addFormatters(FormatterRegistry registry) {
        registry.addConverter(String.class, LocalDateTime.class, text -> {
            if (text.isBlank()) {
                return null;
            }
            return LocalDateTime.parse(text, DATE_TIME_FORMATTER);
        });
        registry.addConverter(LocalDateTime.class, String.class, DATE_TIME_FORMATTER::format);
        registry.addConverter(String.class, LocalDate.class, LocalDate::parse);
        registry.addConverter(LocalDate.class, String.class, LocalDate::toString);
    }
}
