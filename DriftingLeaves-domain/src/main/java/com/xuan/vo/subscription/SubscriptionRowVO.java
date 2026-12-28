package com.xuan.vo.subscription;

import lombok.Data;

import java.time.LocalDateTime;

/**
 * 后台订阅记录，仅返回地址、归属和各阶段时间。
 */
@Data
public class SubscriptionRowVO {

    /**
     * 订阅记录 ID
     */
    private Long subscriptionId;

    /**
     * 订阅账号 ID
     */
    private Long userId;

    /**
     * 订阅使用的邮箱
     */
    private String email;

    /**
     * 订阅状态，0 待验证，1 已订阅，2 已退订
     */
    private Integer status;

    /**
     * 邮箱验证时间，尚未验证时为空
     */
    private LocalDateTime verifiedAt;

    /**
     * 订阅时间
     */
    private LocalDateTime subscribeTime;

    /**
     * 退订时间，尚未退订时为空
     */
    private LocalDateTime unsubscribeTime;

    /**
     * 订阅记录创建时间
     */
    private LocalDateTime createTime;

    /**
     * 订阅记录最后更新时间
     */
    private LocalDateTime updateTime;
}
