package com.xuan.entity.article;

import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;

/**
 * 记录文章和标签之间的多对多关系。
 * 禁止逗号拼接标签 ID。
 * 复合主键为 article_id、tag_id，按主键操作时须同时指定全部键列。
 */
@Data
@TableName("blog_article_tag")
public class BlogArticleTag {

    /**
     * 文章 ID，关联blog_article.article_id
     */
    private Long articleId;

    /**
     * 标签 ID，关联blog_tag.tag_id
     */
    private Long tagId;
}
