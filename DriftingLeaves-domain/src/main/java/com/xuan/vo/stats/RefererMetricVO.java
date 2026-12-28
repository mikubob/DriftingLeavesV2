package com.xuan.vo.stats;

import lombok.Data;

/**
 * 来源浏览量和去重访客数。
 */
@Data
public class RefererMetricVO {

    /**
     * 浏览记录归并后的来源
     */
    private String source;

    /**
     * 该来源的区间浏览次数
     */
    private Long pageViewCount;

    /**
     * 该来源的区间去重访客数
     */
    private Long visitorCount;
}
