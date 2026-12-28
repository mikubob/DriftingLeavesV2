package com.xuan.service.stats.impl;

import com.xuan.mapper.stats.StatsRange;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.time.ZoneOffset;

/**
 * 工作台和报表按 UTC 自然日统计，查询边界使用统一数据库时钟的时区。
 */
@Component
@RequiredArgsConstructor
public class StatisticsCalendar {

    private static final ZoneId STATISTICS_ZONE = ZoneOffset.UTC;

    private final Clock databaseClock;

    /**
     * 工作台已取得快照时刻，沿用同一时刻确定统计日，避免跨午夜取到不同日期。
     *
     * @param instant 统计时刻
     * @return 所属的 UTC 日期
     */
    public LocalDate statisticsDate(Instant instant) {
        return LocalDate.ofInstant(instant, STATISTICS_ZONE);
    }

    /**
     * 省略起止日期时，报表按当前 UTC 日期补齐。
     *
     * @return 当前统计日
     */
    public LocalDate today() {
        return statisticsDate(databaseClock.instant());
    }

    /**
     * 将包含首尾两天的选区转换为数据库查询区间，末日的次日零点不计入。
     *
     * @param first 起始统计日
     * @param last 结束统计日
     * @param siteCode 站点编码，查全部站点时为空
     * @return 时间列可直接比较的左闭右开区间
     */
    public StatsRange range(LocalDate first, LocalDate last, String siteCode) {
        return new StatsRange(first, last, startOfDay(first), startOfDay(last.plusDays(1)), siteCode);
    }

    /**
     * 两端分别换算，避免数据库时区的夏令时变化使终点偏移一小时。
     *
     * @param date UTC 统计日
     * @return 当天 UTC 零点对应的数据库本地时间
     */
    private LocalDateTime startOfDay(LocalDate date) {
        return LocalDateTime.ofInstant(date.atStartOfDay(STATISTICS_ZONE).toInstant(), databaseClock.getZone());
    }
}
