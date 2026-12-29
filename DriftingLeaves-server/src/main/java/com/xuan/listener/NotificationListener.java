package com.xuan.listener;

import com.xuan.constant.CacheNames;
import com.xuan.model.article.ArticleChangedEvent;
import com.xuan.model.discussion.MessageRepliedEvent;
import com.xuan.service.subscription.ISubscriptionService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.cache.Cache;
import org.springframework.cache.CacheManager;
import org.springframework.stereotype.Component;
import org.springframework.transaction.event.TransactionPhase;
import org.springframework.transaction.event.TransactionalEventListener;

import java.util.List;

/**
 * 事务提交后处理文章与留言事件。文章先清理缓存，再提交首发通知。
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class NotificationListener {

    private final CacheManager cacheManager;
    private final ISubscriptionService subscriptionService;

    /**
     * 只处理已提交的文章变更，单项失败不能影响其他缓存或通知。
     *
     * @param event 文章或评论数变更及本次首发清单
     */
    @TransactionalEventListener(phase = TransactionPhase.AFTER_COMMIT)
    public void onArticleChanged(ArticleChangedEvent event) {
        // 1. 在请求返回前失效缓存，保证下一次读取能看到已提交的内容。
        for (String cacheName : List.of(CacheNames.ARTICLE_LIST, CacheNames.ARTICLE_DETAIL,
                CacheNames.ARTICLE_ARCHIVE, CacheNames.BLOG_REPORT)) {
            try {
                Cache cache = cacheManager.getCache(cacheName);
                if (cache != null) {
                    cache.invalidate();
                }
            } catch (RuntimeException ex) {
                log.warn("清理文章缓存失败，缓存={}", cacheName);
            }
        }

        // 2. 每篇文章单独提交异步通知，单次失败不影响其余文章。
        for (Long articleId : event.getFirstPublishedArticleIds()) {
            try {
                subscriptionService.notifyArticlePublished(articleId);
            } catch (RuntimeException ex) {
                log.warn("提交文章通知失败，文章 ID={}", articleId);
            }
        }
    }

    /**
     * 投递失败时保留已写入的留言，日志不包含回复内容。
     *
     * @param event 本次通过的回复清单
     */
    @TransactionalEventListener(phase = TransactionPhase.AFTER_COMMIT)
    public void onMessageReplied(MessageRepliedEvent event) {
        try {
            subscriptionService.notifyMessageReplies(event.getReplyIds());
        } catch (RuntimeException ex) {
            log.warn("提交留言通知失败，数量={}", event.getReplyIds().size());
        }
    }
}
