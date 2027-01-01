package xyz.xuan.pojo.vo.blog;

import lombok.Data;
import lombok.EqualsAndHashCode;

/**
 * 博客主评论下的回复
 */
@Data
@EqualsAndHashCode(callSuper = true)
public class ArticleCommentReplyVO extends ArticleCommentContentVO {

    // 主评论 ID
    private Long rootId;

    // 直接回复目标 ID
    private Long replyId;
}
