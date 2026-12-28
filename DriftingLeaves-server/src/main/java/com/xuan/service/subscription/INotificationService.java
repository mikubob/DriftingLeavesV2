package com.xuan.service.subscription;

import java.util.List;

/**
 * 处理事务成功后的订阅通知。
 */
public interface INotificationService {

    /**
     * 首发时公开的文章在投递前还要满足公开条件。
     *
     * @param articleId 本次首次发布的文章 ID
     */
    void notifyArticlePublished(Long articleId);

    /**
     * 回复提交后，只通知有权查看整条分支且愿意接收邮件的直接父留言作者。
     *
     * @param replyIds 本次实际通过的回复 ID
     */
    void notifyMessageReplies(List<Long> replyIds);
}
