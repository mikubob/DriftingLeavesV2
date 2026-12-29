package com.xuan.entity.stats;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;
import lombok.NoArgsConstructor;
import lombok.experimental.SuperBuilder;

import java.time.LocalDateTime;

/**
 * 记录访客访问的页面及访问时间。
 * 支持站点趋势、访客记录及按时间段文章排行。
 */
@Data
@SuperBuilder
@NoArgsConstructor
@TableName("blog_page_view")
public class BlogPageView {

    /**
     * 主键，浏览记录 ID
     */
    @TableId(value = "view_id", type = IdType.AUTO)
    private Long viewId;

    /**
     * 匿名访客 ID；访客统计记录清理后为NULL
     */
    private Long visitorId;

    /**
     * 访问时已登录的本站用户 ID，由服务端读取；匿名为NULL
     */
    private Long userId;

    /**
     * 文章详情访问对应的文章 ID；其他页面为NULL
     */
    private Long articleId;

    /**
     * home、blog或cv；由服务端核验站点
     */
    private String siteCode;

    /**
     * 页面路径；不记录Token等敏感查询参数
     */
    private String pagePath;

    /**
     * 访问时的页面标题
     */
    private String pageTitle;

    /**
     * 来源URL；应用去除敏感查询参数
     */
    private String referer;

    /**
     * 访问IP；仅从可信代理链提取
     */
    private String ipAddress;

    /**
     * 访问时的User-Agent
     */
    private String userAgent;

    /**
     * 访问时间
     */
    private LocalDateTime viewTime;
}
