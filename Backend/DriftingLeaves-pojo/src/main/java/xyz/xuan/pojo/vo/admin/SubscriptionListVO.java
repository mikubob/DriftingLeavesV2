package xyz.xuan.pojo.vo.admin;

import lombok.Data;
import lombok.EqualsAndHashCode;
import xyz.xuan.pojo.vo.SubscriptionVO;

import java.time.LocalDateTime;

/**
 * 后台订阅列表中的订阅和账号资料
 */
@Data
@EqualsAndHashCode(callSuper = true)
public class SubscriptionListVO extends SubscriptionVO {

    // 订阅用户 ID
    private Long userId;

    // 用户昵称
    private String nickname;

    // 当前绑定邮箱，未绑定时为空
    private String email;

    // 当前邮箱验证时间，未验证时为空
    private LocalDateTime emailVerifiedTime;
}
