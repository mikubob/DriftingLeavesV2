package com.xuan.entity.stats;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import com.xuan.entity.base.BaseEntity;
import lombok.Data;
import lombok.EqualsAndHashCode;
import lombok.NoArgsConstructor;
import lombok.experimental.SuperBuilder;

import java.time.LocalDateTime;

/**
 * 记录匿名访客的访问时间和最近一次访问的地区信息。
 * 访问次数按浏览明细聚合。
 */
@Data
@SuperBuilder
@NoArgsConstructor
@EqualsAndHashCode(callSuper = true)
@TableName("blog_visitor")
public class BlogVisitor extends BaseEntity {

    /**
     * 主键，统计访客 ID，不是本站用户 ID
     */
    @TableId(value = "visitor_id", type = IdType.AUTO)
    private Long visitorId;

    /**
     * 匿名统计标识，不作为可信身份或账号封禁依据
     */
    private String fingerprint;

    /**
     * 最近访问IP；仅从可信代理链提取
     */
    private String ipAddress;

    /**
     * 最近访问的User-Agent，应用限制长度
     */
    private String userAgent;

    /**
     * 国家
     */
    private String country;

    /**
     * 省份
     */
    private String province;

    /**
     * 城市
     */
    private String city;

    /**
     * 0正常 1已标记封禁；不能替代sys_user.status
     */
    private Integer isBlocked;

    /**
     * 封禁到期时间；已封禁且NULL表示不自动到期
     */
    private LocalDateTime blockedUntil;

    /**
     * 封禁时固定的IP；NULL表示没有IP封禁
     */
    private String blockedIpAddress;

    /**
     * 首次访问时间
     */
    private LocalDateTime firstVisitTime;

    /**
     * 最近访问时间
     */
    private LocalDateTime lastVisitTime;
}
