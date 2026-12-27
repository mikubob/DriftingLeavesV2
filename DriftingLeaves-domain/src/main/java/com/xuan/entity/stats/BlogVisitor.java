package com.xuan.entity.stats;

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
 * 访客实体类 - 记录匿名访客的访问时间和最近一次访问的地区信息。
 * 对应数据库表 {@code blog_visitor}。访问次数按浏览明细聚合。
 * </p>
 */
@Data
@SuperBuilder
@NoArgsConstructor
@AllArgsConstructor
@EqualsAndHashCode(callSuper = true)
@TableName("blog_visitor")
public class BlogVisitor extends BaseEntity {

    @Serial
    private static final long serialVersionUID = 1L;

    /**
     * 主键，统计访客ID，不是本站用户ID
     */
    @TableId(value = "visitor_id", type = IdType.AUTO)
    private Long visitorId;

    /**
     * 匿名统计标识，不作为可信身份或账号封禁依据
     */
    @TableField("fingerprint")
    private String fingerprint;

    /**
     * 最近访问IP；仅从可信代理链提取
     */
    @TableField("ip_address")
    private String ipAddress;

    /**
     * 最近访问的User-Agent，应用限制长度
     */
    @TableField("user_agent")
    private String userAgent;

    /**
     * 国家
     */
    @TableField("country")
    private String country;

    /**
     * 省份
     */
    @TableField("province")
    private String province;

    /**
     * 城市
     */
    @TableField("city")
    private String city;

    /**
     * 0正常 1已标记封禁；不能替代sys_user.status
     */
    @TableField("is_blocked")
    private Integer isBlocked;

    /**
     * 封禁到期时间；已封禁且NULL表示不自动到期
     */
    @TableField("blocked_until")
    private LocalDateTime blockedUntil;

    /**
     * 封禁时固定的IP；NULL表示没有IP封禁
     */
    @TableField("blocked_ip_address")
    private String blockedIpAddress;

    /**
     * 首次访问时间
     */
    @TableField("first_visit_time")
    private LocalDateTime firstVisitTime;

    /**
     * 最近访问时间
     */
    @TableField("last_visit_time")
    private LocalDateTime lastVisitTime;
}
