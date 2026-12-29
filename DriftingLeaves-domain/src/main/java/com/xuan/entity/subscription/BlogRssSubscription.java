package com.xuan.entity.subscription;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import com.xuan.entity.base.BaseEntity;
import lombok.Data;
import lombok.EqualsAndHashCode;

import java.time.LocalDateTime;

/**
 * 订阅实体 记录邮箱订阅的确认状态和退订时间。
 * 订阅确认和退订票据由 Redis 管理。
 */
@Data
@EqualsAndHashCode(callSuper = true)
@TableName("blog_rss_subscription")
public class BlogRssSubscription extends BaseEntity {

    /**
     * 主键，订阅 ID
     */
    @TableId(value = "subscription_id", type = IdType.AUTO)
    private Long subscriptionId;

    /**
     * 订阅用户，从当前登录会话读取
     */
    private Long userId;

    /**
     * 订阅邮箱；应用归一化并通过邮件验证，不直接信任登录资料邮箱
     */
    private String email;

    /**
     * 0待验证 1已订阅 2已退订；换邮箱必须重新验证
     */
    private Integer status;

    /**
     * 当前邮箱验证成功时间
     */
    private LocalDateTime verifiedAt;

    /**
     * 最近激活订阅时间
     */
    private LocalDateTime subscribeTime;

    /**
     * 最近退订时间
     */
    private LocalDateTime unsubscribeTime;
}
