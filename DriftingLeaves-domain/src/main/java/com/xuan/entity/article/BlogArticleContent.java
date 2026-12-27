package com.xuan.entity.article;

import com.baomidou.mybatisplus.annotation.FieldFill;
import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableField;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import java.io.Serial;
import java.io.Serializable;
import java.time.LocalDateTime;
import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;
import lombok.experimental.SuperBuilder;

/**
 * <p>
 * 文章正文实体类 - 通过文章 ID 关联 Markdown 原文和渲染后的 HTML。
 * 对应数据库表 {@code blog_article_content}。查询文章列表时可跳过正文大字段。
 * </p>
 */
@Data
@SuperBuilder
@NoArgsConstructor
@AllArgsConstructor
@TableName("blog_article_content")
public class BlogArticleContent implements Serializable {

    @Serial
    private static final long serialVersionUID = 1L;

    /**
     * 主键，文章ID，同时作为主键，关联blog_article.article_id
     */
    @TableId(value = "article_id", type = IdType.INPUT)
    private Long articleId;

    /**
     * Markdown格式的文章正文
     */
    @TableField("markdown_content")
    private String markdownContent;

    /**
     * 可选渲染缓存；输出前由应用过滤不安全HTML
     */
    @TableField("html_content")
    private String htmlContent;

    /**
     * 最后更新时间，新增和更新实体时自动填充
     */
    @TableField(value = "update_time", fill = FieldFill.INSERT_UPDATE)
    private LocalDateTime updateTime;
}
