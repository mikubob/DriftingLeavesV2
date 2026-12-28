package com.xuan.vo.stats;

import lombok.Data;

/**
 * 全站内容计数与选区访问概览。
 */
@Data
public class OverviewVO {

    /**
     * 区间内的浏览次数，含匿名访问
     */
    private Long pageViewCount;

    /**
     * 区间内有访客 ID 的去重访客数
     */
    private Long visitorCount;

    /**
     * 区间内首次访问所选站点的访客数
     */
    private Long newVisitorCount;

    /**
     * 未移入回收站的文章总数
     */
    private Long articleCount;

    /**
     * 未移入回收站且已发布的文章数
     */
    private Long publishedArticleCount;

    /**
     * 全部审核状态的评论总数
     */
    private Long commentCount;

    /**
     * 全部审核状态的留言总数
     */
    private Long messageCount;

    /**
     * 当前待审核的评论数
     */
    private Long pendingCommentCount;

    /**
     * 当前待审核的留言数
     */
    private Long pendingMessageCount;
}
