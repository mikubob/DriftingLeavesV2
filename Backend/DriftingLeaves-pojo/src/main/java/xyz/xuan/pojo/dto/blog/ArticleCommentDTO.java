package xyz.xuan.pojo.dto.blog;

import jakarta.validation.constraints.Positive;
import lombok.Data;
import lombok.EqualsAndHashCode;
import xyz.xuan.pojo.dto.ArticleCommentReplyDTO;

/**
 * 博客发表评论或回复的参数
 */
@Data
@EqualsAndHashCode(callSuper = true)
public class ArticleCommentDTO extends ArticleCommentReplyDTO {

    // 直接回复目标 ID，发主评论时为空
    @Positive
    private Long replyId;
}
