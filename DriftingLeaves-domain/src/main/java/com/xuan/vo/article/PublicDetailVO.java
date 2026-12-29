package com.xuan.vo.article;

import lombok.Data;
import lombok.EqualsAndHashCode;

import java.util.List;

/**
 * 公开文章详情，附阅读时长和文章链接。
 */
@Data
@EqualsAndHashCode(callSuper = true)
public class PublicDetailVO extends ArticleVO {

    /**
     * 正文原文，空正文返回空字符串
     */
    private String markdownContent;

    /**
     * 忽略标记、链接地址及代码块后的字数
     */
    private Long wordCount;

    /**
     * 预计阅读分钟数，至少一分钟
     */
    private Integer readingMinutes;

    /**
     * 时间或同一时刻 ID 较小的相邻文章，没有时为空
     */
    private ArticleLinkVO prevArticle;

    /**
     * 时间或同一时刻 ID 较大的相邻文章，没有时为空
     */
    private ArticleLinkVO nextArticle;

    /**
     * 同一展示分类的其他公开文章，最多六篇，无推荐时为空列表
     */
    private List<ArticleLinkVO> relatedArticles;
}
