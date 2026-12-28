package com.xuan.vo.stats;

import lombok.Data;

/**
 * 文章在所选区间内的浏览量。
 */
@Data
public class ArticleMetricVO {

    /**
     * 上榜文章 ID
     */
    private Long articleId;

    /**
     * 文章当前标题
     */
    private String title;

    /**
     * 文章当前别名
     */
    private String slug;

    /**
     * 所选统计区间内的浏览次数
     */
    private Long pageViewCount;
}
