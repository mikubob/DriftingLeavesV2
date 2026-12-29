package com.xuan.model.article;

import lombok.Getter;

import java.util.List;

/**
 * 文章或可见评论数发生变化，提交后统一刷新文章与统计缓存。
 */
@Getter
public final class ArticleChangedEvent {

    /** 本次首次公开发布的文章 ID。仅刷新缓存时为空列表。 */
    private final List<Long> firstPublishedArticleIds;

    /**
     * 固定本次事务的首发清单，防止提交前被修改。
     *
     * @param firstPublishedArticleIds 需要通知订阅者的文章 ID，保持原顺序
     */
    public ArticleChangedEvent(List<Long> firstPublishedArticleIds) {
        this.firstPublishedArticleIds = List.copyOf(firstPublishedArticleIds);
    }
}
