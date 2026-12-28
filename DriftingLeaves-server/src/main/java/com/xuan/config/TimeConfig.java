package com.xuan.config;

import lombok.Getter;
import lombok.RequiredArgsConstructor;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.webmvc.autoconfigure.WebMvcProperties;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.format.datetime.standard.DateTimeFormatterFactory;

import java.time.Clock;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;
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
    public Formats apiTimeFormats(WebMvcProperties properties) {
        WebMvcProperties.Format format = properties.getFormat();
        return new Formats(formatter(format.getDate()), formatter(format.getTime()), formatter(format.getDateTime()));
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

    /**
     * 统一处理接口的本地时间文本，UTC 统计日界由统计业务单独换算。
     */
    @Getter
    @RequiredArgsConstructor
    public static final class Formats {

        /**
         * 不含时刻的日历日期
         */
        private final DateTimeFormatter date;

        /**
         * 不含日期的本地时间
         */
        private final DateTimeFormatter time;

        /**
         * 不附带时区的本地日期时间
         */
        private final DateTimeFormatter dateTime;

        /**
         * 日期用于简历、建站日期和统计区间，沿用数据库支持的四位年份。
         *
         * @param text 日期文本
         * @return 已通过日历和年份校验的日期
         */
        public LocalDate parseDate(String text) {
            LocalDate value = LocalDate.parse(text, date);
            if (value.getYear() < 1000 || value.getYear() > 9999) {
                throw new IllegalArgumentException("年份须为 1000 至 9999");
            }
            return value;
        }

        /**
         * 解析不含日期的时间。
         *
         * @param text 时间文本
         * @return 本地时间
         */
        public LocalTime parseTime(String text) {
            return LocalTime.parse(text, time);
        }

        /**
         * 解析数据库本地时刻，保留全局配置的精度。
         *
         * @param text 日期时间文本
         * @return 本地日期时间
         */
        public LocalDateTime parseDateTime(String text) {
            return LocalDateTime.parse(text, dateTime);
        }
    }
}
