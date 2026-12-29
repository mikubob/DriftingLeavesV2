package com.xuan.config;

import lombok.Getter;
import lombok.RequiredArgsConstructor;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.time.format.DateTimeFormatter;

/**
 * 统一处理接口的本地时间文本，UTC 统计日界由统计业务单独换算。
 */
@Getter
@RequiredArgsConstructor
public final class ApiTimeFormats {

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
