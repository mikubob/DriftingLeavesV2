package xyz.xuan.pojo.dto;

import lombok.Data;
import lombok.EqualsAndHashCode;

/**
 * 事务提交后查询的留言回复邮件资料
 */
@Data
@EqualsAndHashCode(callSuper = true)
public class GuestbookMessageNotification extends DiscussionNotification {

    // 主留言人 ID
    private Long rootUserId;

    // 所属讨论是否私密，0 公开，1 私密
    private Integer isPrivate;
}
