package com.xuan.constant;

/**
 * 文章和统计业务共用的缓存空间名称，过期时间由 RedisConfig 统一配置。
 */
public final class CacheNames {

    private CacheNames() {
    }

    /**
     * 文章分类列表、详情和排序
     */
    public static final String ARTICLE_CATEGORIES = "articleCategories";

    /**
     * 文章标签列表和详情
     */
    public static final String ARTICLE_TAGS = "articleTags";

    /**
     * 文章归档
     */
    public static final String ARTICLE_ARCHIVE = "articleArchive";

    /**
     * 文章列表
     */
    public static final String ARTICLE_LIST = "articleList";

    /**
     * 文章详情
     */
    public static final String ARTICLE_DETAIL = "articleDetail";

    /**
     * 博客统计报表
     */
    public static final String BLOG_REPORT = "blogReport";
}
