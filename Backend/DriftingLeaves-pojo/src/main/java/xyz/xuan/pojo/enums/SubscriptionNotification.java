package xyz.xuan.pojo.enums;

import lombok.AllArgsConstructor;
import lombok.Getter;

/**
 * 订阅邮件的通知类型
 */
@Getter
@AllArgsConstructor
public enum SubscriptionNotification {

    // 新文章
    ARTICLE(EmailTemplate.ARTICLE),

    // 评论回复
    COMMENT_REPLY(EmailTemplate.COMMENT_REPLY),

    // 留言回复
    GUESTBOOK_REPLY(EmailTemplate.GUESTBOOK_REPLY);

    // 该通知对应的邮件主题和正文
    private final EmailTemplate template;
}
