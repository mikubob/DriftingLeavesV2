package com.xuan.listener;

import com.xuan.constant.CacheNames;
import com.xuan.model.article.ArticleChangedEvent;
import com.xuan.model.discussion.MessageRepliedEvent;
import com.xuan.service.subscription.ISubscriptionService;
import org.junit.jupiter.api.Test;
import org.mockito.InOrder;
import org.springframework.cache.Cache;
import org.springframework.cache.CacheManager;

import java.util.List;

import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.inOrder;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

/**
 * 验证文章与留言提交后的通知顺序和失败隔离。
 */
class NotificationListenerTest {

    /**
     * 首个缓存和首篇通知都失败时，仍先处理剩余缓存，再依次提交所有通知。
     */
    @Test
    void continuesAfterCacheAndNotificationFailures() {
        CacheManager caches = mock(CacheManager.class);
        Cache report = mock(Cache.class);
        ISubscriptionService notifications = mock(ISubscriptionService.class);
        when(caches.getCache(CacheNames.ARTICLE_LIST)).thenThrow(new IllegalStateException("模拟缓存异常"));
        when(caches.getCache(CacheNames.BLOG_REPORT)).thenReturn(report);
        doThrow(new IllegalStateException("模拟投递异常")).when(notifications).notifyArticlePublished(1L);

        NotificationListener listener = new NotificationListener(caches, notifications);
        listener.onArticleChanged(new ArticleChangedEvent(List.of(1L, 2L)));

        InOrder order = inOrder(caches, report, notifications);
        order.verify(caches).getCache(CacheNames.ARTICLE_LIST);
        order.verify(caches).getCache(CacheNames.ARTICLE_DETAIL);
        order.verify(caches).getCache(CacheNames.ARTICLE_ARCHIVE);
        order.verify(caches).getCache(CacheNames.BLOG_REPORT);
        order.verify(report).invalidate();
        order.verify(notifications).notifyArticlePublished(1L);
        order.verify(notifications).notifyArticlePublished(2L);
    }

    /** 留言提交后即使通知队列不可用，也不向调用方抛错或清理文章缓存。 */
    @Test
    void isolatesReplyNotificationFailure() {
        CacheManager caches = mock(CacheManager.class);
        ISubscriptionService subscriptions = mock(ISubscriptionService.class);
        List<Long> replies = List.of(7L, 8L);
        doThrow(new IllegalStateException("模拟投递异常")).when(subscriptions).notifyMessageReplies(replies);

        new NotificationListener(caches, subscriptions).onMessageReplied(new MessageRepliedEvent(replies));

        verify(subscriptions).notifyMessageReplies(replies);
        verifyNoInteractions(caches);
    }
}
