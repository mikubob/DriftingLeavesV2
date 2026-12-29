package com.xuan.model.stats;

import lombok.Data;

import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.time.ZoneOffset;

/**
 * 工作台与报表共用的数据库时间区间，含起点、不含终点。
 */
@Data
public final class StatsRange {

    /**
     * UTC 起始日
     */
    private final LocalDate first;

    /**
     * UTC 结束日
     */
    private final LocalDate last;

    /**
     * 首日 UTC 零点对应的本地时间
     */
    private final LocalDateTime begin;

    /**
     * 末日次日 UTC 零点对应的本地时间
     */
    private final LocalDateTime end;

    /**
     * 站点编码，全部站点时为空
     */
    private final String siteCode;

    /**
     * 按采集时刻确定 UTC 统计日，工作台和报表使用相同的日界。
     *
     * @param instant 本次查询的快照时刻
     * @return 快照所在的 UTC 日期
     */
    public static LocalDate statisticsDate(Instant instant) {
        return LocalDate.ofInstant(instant, ZoneOffset.UTC);
    }

    /**
     * 将包含首尾两天的 UTC 日期范围换算为数据库查询区间。
     * 两端分别换算，避免跨夏令时时按固定时差偏移。
     *
     * @param first 首日
     * @param last 末日
     * @param siteCode 站点编码，查询全部站点时为空
     * @param databaseZone 数据库时钟的时区
     * @return 含起点、不含终点的统计区间
     */
    public static StatsRange ofUtcDays(LocalDate first, LocalDate last, String siteCode, ZoneId databaseZone) {
        LocalDateTime begin = LocalDateTime.ofInstant(first.atStartOfDay(ZoneOffset.UTC).toInstant(), databaseZone);
        LocalDateTime end = LocalDateTime.ofInstant(last.plusDays(1).atStartOfDay(ZoneOffset.UTC).toInstant(), databaseZone);
        return new StatsRange(first, last, begin, end, siteCode);
    }
}
