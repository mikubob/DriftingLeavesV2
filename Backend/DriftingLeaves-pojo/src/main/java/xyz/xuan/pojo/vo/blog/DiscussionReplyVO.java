package xyz.xuan.pojo.vo.blog;

import lombok.Data;
import lombok.EqualsAndHashCode;

/**
 * 博客评论或留言下的回复
 */
@Data
@EqualsAndHashCode(callSuper = true)
public class DiscussionReplyVO extends DiscussionContentVO {

    // 所属主评论或主留言 ID
    private Long rootId;

    // 直接回复目标 ID
    private Long replyId;
}
