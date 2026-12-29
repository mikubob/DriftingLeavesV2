package com.xuan.vo.article;

import lombok.Data;

/**
 * 上下篇和同分类推荐使用的文章链接。
 */
@Data
public class ArticleLinkVO {

    /**
     * 文章 ID
     */
    private Long articleId;

    /**
     * 文章标题
     */
    private String title;

    /**
     * 区分大小写的文章别名
     */
    private String slug;
}
