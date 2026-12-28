package com.xuan.listener.article;

import com.xuan.constant.CacheNames;
import com.xuan.event.article.ArticleChangedEvent;
import com.xuan.service.subscription.INotificationService;
import org.junit.jupiter.api.Test;
import org.mockito.InOrder;
import org.springframework.cache.Cache;
import org.springframework.cache.CacheManager;

import java.util.List;

import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.inOrder;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

/**
 * 验证文章提交后处理的顺序和单项故障隔离。
 */
class ArticleChangedListenerTest {

    /**
     * 首个缓存和首篇通知都失败时，仍先处理剩余缓存，再依次提交所有通知。
     */
    @Test
    void continuesAfterCacheAndNotificationFailures() {
        CacheManager caches = mock(CacheManager.class);
        Cache report = mock(Cache.class);
        INotificationService notifications = mock(INotificationService.class);
        when(caches.getCache(CacheNames.ARTICLE_LIST)).thenThrow(new IllegalStateException("模拟缓存异常"));
        when(caches.getCache(CacheNames.BLOG_REPORT)).thenReturn(report);
        doThrow(new IllegalStateException("模拟投递异常")).when(notifications).notifyArticlePublished(1L);

        ArticleChangedListener listener = new ArticleChangedListener(caches, notifications);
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
}
