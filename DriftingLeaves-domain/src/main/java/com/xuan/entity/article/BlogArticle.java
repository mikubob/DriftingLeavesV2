package com.xuan.entity.article;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import com.xuan.entity.base.BaseEntity;
import lombok.Data;
import lombok.EqualsAndHashCode;

import java.math.BigInteger;
import java.time.LocalDateTime;

/**
 * 保存文章摘要、分类、发布状态和访问统计，正文单独存储。
 * 发布状态、可见范围和回收站状态分别维护。
 */
@Data
@EqualsAndHashCode(callSuper = true)
@TableName("blog_article")
public class BlogArticle extends BaseEntity {

    /**
     * 主键，文章 ID
     */
    @TableId(value = "article_id", type = IdType.AUTO)
    private Long articleId;

    /**
     * 创建时取登录用户，不信任客户端提交的作者
     */
    private Long authorId;

    /**
     * 所属分类 ID，未分类或分类删除后为NULL
     */
    private Long categoryId;

    /**
     * 文章标题
     */
    private String title;

    /**
     * 文章URL别名，唯一且区分大小写
     */
    private String slug;

    /**
     * 文章摘要，用于列表及搜索结果展示
     */
    private String summary;

    /**
     * 文章封面图URL
     */
    private String coverUrl;

    /**
     * 1原创 2转载 3翻译
     */
    private Integer articleType;

    /**
     * 原文链接，转载或翻译时必填
     */
    private String originalUrl;

    /**
     * 0草稿 1已发布 2下架
     */
    private Integer status;

    /**
     * 1公开 2私密；私密仅作者或具备相应ALL权限者可读
     */
    private Integer visibility;

    /**
     * 是否置顶：0否 1是
     */
    private Integer isTop;

    /**
     * 是否允许评论：0否 1是
     */
    private Integer allowComment;

    /**
     * 累计浏览量
     */
    private BigInteger viewCount;

    /**
     * 自身及全部祖先审核通过的评论数
     */
    private BigInteger commentCount;

    /**
     * 首次发布时写入，编辑不覆盖
     */
    private LocalDateTime publishTime;

    /**
     * NULL正常，非NULL回收站；slug仍保留
     */
    private LocalDateTime deletedAt;
}
