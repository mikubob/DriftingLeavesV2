package com.xuan.config;

import com.xuan.time.ApiTimeFormats;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.webmvc.autoconfigure.WebMvcProperties;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.format.datetime.standard.DateTimeFormatterFactory;

import java.time.Clock;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;

/**
 * 为业务和数据库提供统一时钟，统一接口的日期时间格式。
 */
@Configuration(proxyBeanMethods = false)
public class TimeConfig {

    /**
     * 按数据库连接时区创建时钟，供业务取时和实体时间填充共用。
     *
     * @param zone 数据库连接时区
     * @return 使用指定时区的系统时钟
     */
    @Bean
    Clock databaseClock(@Value("${app.database-zone}") ZoneId zone) {
        return Clock.system(zone);
    }

    /**
     * 使用 Spring MVC 已绑定的格式配置，查询参数和 JSON 共用同一组严格格式化器。
     *
     * @param properties MVC 配置
     * @return 接口日期、时间和日期时间的统一读写格式
     */
    @Bean
    public ApiTimeFormats apiTimeFormats(WebMvcProperties properties) {
        WebMvcProperties.Format format = properties.getFormat();
        return new ApiTimeFormats(formatter(format.getDate()), formatter(format.getTime()), formatter(format.getDateTime()));
    }

    /**
     * 沿用 MVC 的严格日历解析，拒绝不存在的日期。
     *
     * @param pattern 全局格式
     * @return 可供多线程共用的格式化器
     */
    private DateTimeFormatter formatter(String pattern) {
        return new DateTimeFormatterFactory(pattern).createDateTimeFormatter();
    }
}
