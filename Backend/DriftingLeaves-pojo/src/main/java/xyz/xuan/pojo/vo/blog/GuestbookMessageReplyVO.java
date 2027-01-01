package xyz.xuan.pojo.vo.blog;

import lombok.Data;
import lombok.EqualsAndHashCode;

/**
 * 博客主留言下的回复
 */
@Data
@EqualsAndHashCode(callSuper = true)
public class GuestbookMessageReplyVO extends GuestbookMessageContentVO {

    // 主留言 ID
    private Long rootId;

    // 直接回复目标 ID
    private Long replyId;
}
