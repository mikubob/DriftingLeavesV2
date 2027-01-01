package xyz.xuan.pojo.vo.admin;

import lombok.Data;

import java.time.LocalDateTime;

/**
 * 后台评论和留言列表的发言信息
 */
@Data
public abstract class DiscussionListVO {

    // 发言 ID
    private Long id;

    // 发言人 ID
    private Long userId;

    // 发言人昵称
    private String nickname;

    // 所属主评论或主留言 ID，主记录为空
    private Long rootId;

    // 直接回复目标 ID，主记录为空
    private Long replyId;

    // 审核状态，0 待审核，1 已通过
    private Integer status;

    // 发表时间
    private LocalDateTime createTime;

    // 发言正文
    private String content;
}
