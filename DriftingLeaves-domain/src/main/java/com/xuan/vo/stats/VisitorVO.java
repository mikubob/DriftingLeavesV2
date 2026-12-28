package com.xuan.vo.stats;

import lombok.Data;

import java.time.LocalDateTime;

/**
 * 访客最近访问资料、当前手动封禁和保留的浏览次数。
 */
@Data
public class VisitorVO {

    /**
     * 访客 ID
     */
    private Long visitorId;

    /**
     * 用于归并访问记录的访客指纹
     */
    private String fingerprint;

    /**
     * 最近一次访问的 IP
     */
    private String ipAddress;

    /**
     * 最近上报的设备信息，未上报时可为空
     */
    private String userAgent;

    /**
     * 最近访问地址所属国家或地区
     */
    private String country;

    /**
     * 最近访问地址所属省份
     */
    private String province;

    /**
     * 最近访问地址所属城市
     */
    private String city;

    /**
     * 仍关联此访客的浏览明细数
     */
    private Long totalViews;

    /**
     * 当前手动封禁状态，0 未封禁或已过期，1 封禁中
     */
    private Integer isBlocked;

    /**
     * 封禁截止时间，永久封禁或未生效时为空
     */
    private LocalDateTime blockedUntil;

    /**
     * 当前手动封禁固定的 IP，未生效时为空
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

    /**
     * 访客记录创建时间
     */
    private LocalDateTime createTime;

    /**
     * 访客记录更新时间
     */
    private LocalDateTime updateTime;
}
