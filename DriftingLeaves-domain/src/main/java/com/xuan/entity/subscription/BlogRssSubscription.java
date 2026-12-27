package com.xuan.entity.subscription;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableField;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import com.xuan.entity.base.BaseEntity;
import java.io.Serial;
import java.time.LocalDateTime;
import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.EqualsAndHashCode;
import lombok.NoArgsConstructor;
import lombok.experimental.SuperBuilder;

/**
 * <p>
 * RSS类 - 订阅实体 记录邮箱订阅的确认状态和退订时间。
 * 对应数据库表 {@code blog_rss_subscription}。订阅确认和退订票据由 Redis 管理。
 * </p>
 */
@Data
@SuperBuilder
@NoArgsConstructor
@AllArgsConstructor
@EqualsAndHashCode(callSuper = true)
@TableName("blog_rss_subscription")
public class BlogRssSubscription extends BaseEntity {

    @Serial
    private static final long serialVersionUID = 1L;

    /**
     * 主键，订阅ID
     */
    @TableId(value = "subscription_id", type = IdType.AUTO)
    private Long subscriptionId;

    /**
     * 订阅用户，从当前登录会话读取
     */
    @TableField("user_id")
    private Long userId;

    /**
     * 订阅邮箱；应用归一化并通过邮件验证，不直接信任登录资料邮箱
     */
    @TableField("email")
    private String email;

    /**
     * 0待验证 1已订阅 2已退订；换邮箱必须重新验证
     */
    @TableField("status")
    private Integer status;

    /**
     * 当前邮箱验证成功时间
     */
    @TableField("verified_at")
    private LocalDateTime verifiedAt;

    /**
     * 最近激活订阅时间
     */
    @TableField("subscribe_time")
    private LocalDateTime subscribeTime;

    /**
     * 最近退订时间
     */
    @TableField("unsubscribe_time")
    private LocalDateTime unsubscribeTime;
}
