package com.xuan.vo.stats;

import lombok.Data;

import java.time.LocalDateTime;

/**
 * 浏览明细，清理关联后保留访问时的页面和设备资料。
 */
@Data
public class ViewVO {

    /**
     * 浏览明细 ID
     */
    private Long viewId;

    /**
     * 关联访客 ID，解绑后为空
     */
    private Long visitorId;

    /**
     * 访问账号 ID，匿名或解绑时为空
     */
    private Long userId;

    /**
     * 关联文章 ID，非文章页面或解绑后为空
     */
    private Long articleId;

    /**
     * 访问的站点编码
     */
    private String siteCode;

    /**
     * 站内访问路径
     */
    private String pagePath;

    /**
     * 页面标题，采集时可省略
     */
    private String pageTitle;

    /**
     * 来源地址，直接访问时可为空
     */
    private String referer;

    /**
     * 本次访问的客户端 IP
     */
    private String ipAddress;

    /**
     * 本次访问的设备信息，未上报时为空
     */
    private String userAgent;

    /**
     * 本次浏览的数据库本地时间
     */
    private LocalDateTime viewTime;
}
