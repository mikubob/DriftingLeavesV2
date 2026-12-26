package com.xuan.config;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

import java.time.Clock;
import java.time.ZoneId;

/**
 * 为业务时间和数据库时间字段提供统一的时钟。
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
}
