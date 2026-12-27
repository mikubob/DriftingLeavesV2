package com.xuan.entity.stats;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableField;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import java.io.Serial;
import java.io.Serializable;
import java.time.LocalDateTime;
import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;
import lombok.experimental.SuperBuilder;

/**
 * <p>
 * 页面浏览实体类 - 记录访客访问的页面及访问时间。
 * 对应数据库表 {@code blog_page_view}。支持站点趋势、访客记录及按时间段文章排行。
 * </p>
 */
@Data
@SuperBuilder
@NoArgsConstructor
@AllArgsConstructor
@TableName("blog_page_view")
public class BlogPageView implements Serializable {

    @Serial
    private static final long serialVersionUID = 1L;

    /**
     * 主键，浏览记录ID
     */
    @TableId(value = "view_id", type = IdType.AUTO)
    private Long viewId;

    /**
     * 匿名访客ID；访客统计记录清理后为NULL
     */
    @TableField("visitor_id")
    private Long visitorId;

    /**
     * 访问时已登录的本站用户ID，由服务端读取；匿名为NULL
     */
    @TableField("user_id")
    private Long userId;

    /**
     * 文章详情访问对应的文章ID；其他页面为NULL
     */
    @TableField("article_id")
    private Long articleId;

    /**
     * home、blog或cv；由服务端核验站点
     */
    @TableField("site_code")
    private String siteCode;

    /**
     * 页面路径；不记录Token等敏感查询参数
     */
    @TableField("page_path")
    private String pagePath;

    /**
     * 访问时的页面标题
     */
    @TableField("page_title")
    private String pageTitle;

    /**
     * 来源URL；应用去除敏感查询参数
     */
    @TableField("referer")
    private String referer;

    /**
     * 访问IP；仅从可信代理链提取
     */
    @TableField("ip_address")
    private String ipAddress;

    /**
     * 访问时的User-Agent
     */
    @TableField("user_agent")
    private String userAgent;

    /**
     * 访问时间
     */
    @TableField("view_time")
    private LocalDateTime viewTime;
}
