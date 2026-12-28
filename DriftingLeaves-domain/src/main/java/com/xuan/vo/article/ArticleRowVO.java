package com.xuan.vo.article;

import com.xuan.entity.article.BlogCategory;
import com.xuan.entity.article.BlogTag;
import lombok.Data;

import java.math.BigInteger;
import java.time.LocalDateTime;
import java.util.List;

/**
 * 后台文章摘要，分类和标签保留管理字段。
 */
@Data
public class ArticleRowVO {

    /**
     * 文章 ID
     */
    private Long articleId;

    /**
     * 创建文章的账号 ID
     */
    private Long authorId;

    /**
     * 作者的公开资料
     */
    private Author author;

    /**
     * 所属分类，未分类或分类已删除时为空
     */
    private BlogCategory category;

    /**
     * 按 ID 升序排列的标签
     */
    private List<BlogTag> tags;

    /**
     * 文章标题
     */
    private String title;

    /**
     * 区分大小写的文章别名
     */
    private String slug;

    /**
     * 列表和搜索结果展示的摘要
     */
    private String summary;

    /**
     * 封面地址，未设置时为空
     */
    private String coverUrl;

    /**
     * 文章类型，1 原创，2 转载，3 翻译
     */
    private Integer articleType;

    /**
     * 转载或翻译的原文地址，原创可为空
     */
    private String originalUrl;

    /**
     * 发布状态，0 草稿，1 已发布，2 下架
     */
    private Integer status;

    /**
     * 可见范围，1 公开，2 私密
     */
    private Integer visibility;

    /**
     * 是否置顶，0 否，1 是
     */
    private Integer isTop;

    /**
     * 是否允许新评论，0 否，1 是
     */
    private Integer allowComment;

    /**
     * 文章累计浏览量
     */
    private BigInteger viewCount;

    /**
     * 当前点赞数
     */
    private Long likeCount;

    /**
     * 自身和所有祖先均通过审核的评论数
     */
    private BigInteger commentCount;

    /**
     * 首次发布时间，尚未发布时为空
     */
    private LocalDateTime publishTime;

    /**
     * 移入回收站的时间，正常文章为空
     */
    private LocalDateTime deletedAt;

    /**
     * 文章创建时间
     */
    private LocalDateTime createTime;

    /**
     * 最近一次修改时间
     */
    private LocalDateTime updateTime;

    /**
     * 编辑器只需要作者 ID 和昵称。
     */
    @Data
    public static class Author {

        /**
         * 作者账号 ID
         */
        private Long userId;

        /**
         * 作者昵称
         */
        private String nickname;
    }
}
