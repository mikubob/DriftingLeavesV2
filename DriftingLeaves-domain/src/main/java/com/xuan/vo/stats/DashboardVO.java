package com.xuan.vo.stats;

import lombok.AllArgsConstructor;
import lombok.Data;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;

/**
 * 工作台摘要，无权读取的数字和提醒窗口保留为空。
 */
@Data
public class DashboardVO {

    /**
     * 当前登录账号 ID
     */
    private Long userId;

    /**
     * 生成快照时的数据库本地时间
     */
    private LocalDateTime asOf;

    /**
     * 快照对应的 UTC 统计日
     */
    private LocalDate statisticsDate;

    /**
     * 当日全站浏览次数，缺少全站统计权限时为空
     */
    private Long pageViewCount;

    /**
     * 评论查询和审核的交集范围，SELF 本人或 ALL 全站，无提醒权限时为空
     */
    private String commentReviewScope;

    /**
     * 授权范围内的待审评论总数，无提醒权限时为空
     */
    private Long pendingCommentCount;

    /**
     * 最近的待审评论，无提醒权限时为空
     */
    private List<PendingItem> pendingComments;

    /**
     * 留言审核范围，有全站提醒权限时为 ALL，否则为空
     */
    private String messageReviewScope;

    /**
     * 待审留言总数，无提醒权限时为空
     */
    private Long pendingMessageCount;

    /**
     * 最近的待审留言，无提醒权限时为空
     */
    private List<PendingItem> pendingMessages;

    /**
     * 轻量提醒只携带发言 ID 和创建时间。
     */
    @Data
    @AllArgsConstructor
    public static class PendingItem {

        /**
         * 发言 ID
         */
        private Long id;

        /**
         * 发言时间
         */
        private LocalDateTime createTime;
    }
}
