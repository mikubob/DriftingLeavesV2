package xyz.xuan.pojo.vo.admin;

import lombok.Data;

import java.time.LocalDateTime;

/**
 * 后台留言列表项
 */
@Data
public class GuestbookMessageListVO {

    // 留言或回复 ID
    private Long id;

    // 发言人 ID
    private Long userId;

    // 发言人昵称
    private String nickname;

    // 所属主留言 ID，主留言为空
    private Long rootId;

    // 直接回复目标 ID，主留言为空
    private Long replyId;

    // 审核状态，0 待审核，1 已通过
    private Integer status;

    // 发表时间
    private LocalDateTime createTime;

    // 留言正文
    private String content;

    // 主留言 0 公开，1 私密，回复为空
    private Integer isPrivate;
}
