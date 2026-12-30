package xyz.xuan.pojo.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.EqualsAndHashCode;
import lombok.NoArgsConstructor;

import java.time.LocalDateTime;

/**
 * 邮件订阅及通知偏好
 */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
@EqualsAndHashCode(callSuper = true)
@TableName("subscription")
public class Subscription extends BaseEntity {

    // 订阅用户 ID
    @TableId(type = IdType.INPUT)
    private Long userId;

    // 新文章通知，1 接收，0 关闭
    private Integer notifyArticle;

    // 评论回复通知，1 接收，0 关闭
    private Integer notifyCommentReply;

    // 留言回复通知，1 接收，0 关闭
    private Integer notifyGuestbookReply;

    // 用户订阅状态，1 已订阅，0 已退订
    private Integer isSubscribed;

    // 管理员暂停投递，1 暂停，0 正常
    private Integer isDisabled;

    // 最近一次订阅时间
    private LocalDateTime subscribeTime;

    // 最近一次退订时间，重新订阅时保留
    private LocalDateTime unsubscribeTime;
}
