package com.xuan.dto.stats;

import lombok.Data;

import java.time.LocalDate;

/**
 * 统计报表的 UTC 自然日范围，省略的日期按今天处理。
 */
@Data
public class StatsDateQueryDTO {

    /**
     * 起始统计日，包含当天
     */
    private LocalDate begin;

    /**
     * 结束统计日，包含当天
     */
    private LocalDate end;
}
