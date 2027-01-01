package xyz.xuan.pojo.dto;

import lombok.Data;

import java.time.LocalDateTime;

/**
 * 事务提交后查询的留言回复邮件资料
 */
@Data
public class GuestbookMessageNotification {

    // 主留言人 ID
    private Long rootUserId;

    // 所属讨论是否私密，0 公开，1 私密
    private Integer isPrivate;

    // 直接被回复人 ID
    private Long recipientId;

    // 直接被回复的正文
    private String parentContent;

    // 回复人昵称
    private String nickname;

    // 回复正文
    private String content;

    // 回复时间
    private LocalDateTime createTime;
}
