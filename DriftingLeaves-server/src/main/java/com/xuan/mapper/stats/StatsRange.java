package com.xuan.mapper.stats;

import lombok.Data;

import java.time.LocalDate;
import java.time.LocalDateTime;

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
}
