package com.xuan.service.article;

import com.xuan.config.RedisConfig;
import com.xuan.service.subscription.INotificationService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.cache.Cache;
import org.springframework.cache.CacheManager;
import org.springframework.stereotype.Component;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;

import java.util.List;

/**
 * 文章内容和评论数变更共用的提交后处理。
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class ArticleRefresh {

    private final INotificationService notificationService;
    private final CacheManager cacheManager;

    /**
     * 回滚不影响缓存和邮件。提交后某项失败不能改变已落库的发布结果。
     *
     * @param firstPublishedArticleIds 本次首次公开发布的文章 ID
     */
    public void scheduleArticleRefresh(List<Long> firstPublishedArticleIds) {
        TransactionSynchronizationManager.registerSynchronization(new TransactionSynchronization() {
            /**
             * 只在提交成功后失效缓存和发送首发通知，单项失败不影响其他操作。
             */
            @Override
            public void afterCommit() {
                // 1. 先失效文章和统计缓存，让读者看到提交后的内容。
                for (String cacheName : List.of(RedisConfig.ARTICLE_LIST, RedisConfig.ARTICLE_DETAIL,
                        RedisConfig.ARTICLE_ARCHIVE, RedisConfig.BLOG_REPORT)) {
                    try {
                        Cache cache = cacheManager.getCache(cacheName);
                        if (cache != null) {
                            // clear 可能异步执行，返回成功前要让下一次读取看不到旧值。
                            cache.invalidate();
                        }
                    } catch (RuntimeException ex) {
                        log.warn("清理文章缓存失败，缓存={}", cacheName);
                    }
                }

                // 2. 每篇文章单独提交投递任务，单次失败不影响其余文章。
                for (Long articleId : firstPublishedArticleIds) {
                    try {
                        notificationService.notifyArticlePublished(articleId);
                    } catch (RuntimeException ex) {
                        log.warn("提交文章通知失败，文章 ID={}", articleId);
                    }
                }
            }
        });
    }
}
