package com.xuan.vo.stats;

import lombok.Data;

import java.time.LocalDate;

/**
 * 单个 UTC 周期的访问量与选区内累计新增。
 */
@Data
public class TrendVO {

    /**
     * UTC 周期首日，首个周期可以早于选区起点
     */
    private LocalDate date;

    /**
     * 统计粒度，day 按日、month 按月、year 按年
     */
    private String granularity;

    /**
     * 本期选区内的浏览次数
     */
    private Long pageViewCount;

    /**
     * 本期选区内的去重访客数
     */
    private Long visitorCount;

    /**
     * 本期首次访问的访客数
     */
    private Long newVisitorCount;

    /**
     * 从选区首日累计至本期末的新增访客数
     */
    private Long cumulativeNewVisitorCount;
}
