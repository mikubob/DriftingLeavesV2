package xyz.xuan.pojo.vo.admin;

import lombok.Data;
import lombok.EqualsAndHashCode;

/**
 * 后台文章评论列表项
 */
@Data
@EqualsAndHashCode(callSuper = true)
public class ArticleCommentListVO extends DiscussionListVO {

    // 所属文章 ID
    private Long articleId;

    // 文章标题
    private String articleTitle;
}
