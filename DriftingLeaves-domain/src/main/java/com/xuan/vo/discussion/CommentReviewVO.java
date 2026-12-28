package com.xuan.vo.discussion;

import lombok.Data;
import lombok.EqualsAndHashCode;

/**
 * 后台评论及所属文章。
 */
@Data
@EqualsAndHashCode(callSuper = true)
public class CommentReviewVO extends ReviewVO {

    /**
     * 评论 ID
     */
    private Long commentId;

    /**
     * 所属文章 ID
     */
    private Long articleId;

    /**
     * 所属文章标题
     */
    private String articleTitle;

    /**
     * 所属文章别名
     */
    private String articleSlug;

    /**
     * 发表评论的账号 ID
     */
    private Long userId;

    /**
     * 发言人是否为本文作者
     */
    private boolean articleAuthor;
}
