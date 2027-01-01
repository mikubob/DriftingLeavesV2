package xyz.xuan.pojo.dto;

import lombok.Data;

import java.time.LocalDateTime;

/**
 * 事务提交后查询的评论回复邮件资料
 */
@Data
public class ArticleCommentNotification {

    // 所属文章 ID
    private Long articleId;

    // 直接被回复人 ID
    private Long recipientId;

    // 直接被回复的正文
    private String parentContent;

    // 回复人 ID
    private Long userId;

    // 回复人昵称
    private String nickname;

    // 回复正文
    private String content;

    // 回复时间
    private LocalDateTime createTime;
}
