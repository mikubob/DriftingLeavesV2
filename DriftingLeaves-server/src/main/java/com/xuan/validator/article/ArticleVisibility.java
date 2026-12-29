package com.xuan.validator.article;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.xuan.entity.article.BlogArticle;

import java.time.LocalDateTime;

/**
 * 公开文章的单表查询条件，与 ArticleMapper.xml 的 publicArticle 片段保持一致。
 */
public final class ArticleVisibility {

    private ArticleVisibility() {
    }

    /**
     * 创建与访问者身份无关的公开查询条件，首次发布时间恰好到达时即生效。
     *
     * @param now 本次请求的截止时刻
     * @return 可继续追加主键、别名或排序的查询条件
     */
    public static LambdaQueryWrapper<BlogArticle> publicArticles(LocalDateTime now) {
        return new LambdaQueryWrapper<BlogArticle>()
                .eq(BlogArticle::getStatus, 1)
                .eq(BlogArticle::getVisibility, 1)
                .isNull(BlogArticle::getDeletedAt)
                .le(BlogArticle::getPublishTime, now);
    }
}
