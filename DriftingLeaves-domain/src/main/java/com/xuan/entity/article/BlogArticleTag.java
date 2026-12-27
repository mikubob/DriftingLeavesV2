package com.xuan.entity.article;

import com.baomidou.mybatisplus.annotation.TableField;
import com.baomidou.mybatisplus.annotation.TableName;
import java.io.Serial;
import java.io.Serializable;
import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;
import lombok.experimental.SuperBuilder;

/**
 * <p>
 * 文章标签关联实体类 - 记录文章和标签之间的多对多关系。
 * 对应数据库表 {@code blog_article_tag}。禁止逗号拼接标签ID。
 * 复合主键为 article_id、tag_id，按主键操作时须同时指定全部键列。
 * </p>
 */
@Data
@SuperBuilder
@NoArgsConstructor
@AllArgsConstructor
@TableName("blog_article_tag")
public class BlogArticleTag implements Serializable {

    @Serial
    private static final long serialVersionUID = 1L;

    /**
     * 文章ID，关联blog_article.article_id
     */
    @TableField("article_id")
    private Long articleId;

    /**
     * 标签ID，关联blog_tag.tag_id
     */
    @TableField("tag_id")
    private Long tagId;
}
