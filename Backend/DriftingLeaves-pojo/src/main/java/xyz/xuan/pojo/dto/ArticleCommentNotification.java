package xyz.xuan.pojo.dto;

import lombok.Data;
import lombok.EqualsAndHashCode;

/**
 * 事务提交后查询的评论回复邮件资料
 */
@Data
@EqualsAndHashCode(callSuper = true)
public class ArticleCommentNotification extends DiscussionNotification {

    // 所属文章 ID
    private Long articleId;

    // 回复人 ID
    private Long userId;
}
