package com.xuan.config;

import org.springframework.beans.factory.annotation.Value;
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
     * MVC 和 Jackson 共用严格的日期时间格式，避免把不存在的日期自动调整到当月最后一天。
     *
     * @param pattern 全局日期时间格式
     * @return 查询参数和 JSON 共用的格式化器
     */
    @Bean
    DateTimeFormatter dateTimeFormatter(@Value("${spring.mvc.format.date-time}") String pattern) {
        return new DateTimeFormatterFactory(pattern).createDateTimeFormatter();
    }
}
