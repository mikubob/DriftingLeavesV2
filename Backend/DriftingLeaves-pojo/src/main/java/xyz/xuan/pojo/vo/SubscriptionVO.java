package xyz.xuan.pojo.vo;

import lombok.Data;

import java.time.LocalDateTime;

/**
 * 本人订阅偏好和投递状态
 */
@Data
public class SubscriptionVO {

    // 新文章通知，1 开启，0 关闭
    private Integer notifyArticle;

    // 评论回复通知，1 开启，0 关闭
    private Integer notifyCommentReply;

    // 留言回复通知，1 开启，0 关闭
    private Integer notifyGuestbookReply;

    // 用户订阅状态，1 已订阅，0 已退订
    private Integer isSubscribed;

    // 管理员暂停投递，1 暂停，0 正常
    private Integer isDisabled;

    // 最近订阅时间
    private LocalDateTime subscribeTime;

    // 最近退订时间，未退订过时为空
    private LocalDateTime unsubscribeTime;
}
