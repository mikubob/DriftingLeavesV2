package xyz.xuan.pojo.vo.admin;

import lombok.Data;
import lombok.EqualsAndHashCode;

/**
 * 后台文章评论及上下文
 */
@Data
@EqualsAndHashCode(callSuper = true)
public class ArticleCommentDetailVO extends ArticleCommentListVO {

    // 主评论正文，当前为主评论时为空
    private String rootContent;

    // 直接回复目标正文，当前为主评论时为空
    private String replyContent;
}
