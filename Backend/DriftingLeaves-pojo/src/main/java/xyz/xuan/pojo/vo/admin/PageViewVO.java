package xyz.xuan.pojo.vo.admin;

import lombok.Data;
import xyz.xuan.pojo.enums.SiteEnum;

import java.time.LocalDateTime;

/**
 * 后台页面访问明细
 */
@Data
public class PageViewVO {

    // 访问记录 ID
    private Long id;

    // 访问站点
    private SiteEnum site;

    // 访客 ID
    private Long visitorId;

    // 访问用户 ID，匿名访问时为空
    private Long userId;

    // 文章 ID，普通页面、文章已删除或无权查看时为空
    private Long articleId;

    // 页面路径，无权查看私密文章时为空
    private String pagePath;

    // 来源域名，直接访问或来源未知时为空
    private String referrerHost;

    // 国家或地区
    private String country;

    // 省份
    private String province;

    // 城市
    private String city;

    // 浏览器名称
    private String browser;

    // 设备类型，如电脑、手机、平板
    private String deviceType;

    // 访问时间
    private LocalDateTime viewTime;
}
