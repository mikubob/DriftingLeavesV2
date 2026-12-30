package xyz.xuan.pojo.entity;

import com.baomidou.mybatisplus.annotation.TableName;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.time.LocalDateTime;

/**
 * 页面访问记录
 */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
@TableName("page_view")
public class PageView {

    // 访问记录 ID
    private Long id;

    // 访问站点
    private String site;

    // 访客 ID
    private Long visitorId;

    // 本次访问的登录用户 ID，匿名为空
    private Long userId;

    // 文章详情对应的文章 ID，其他页面为空
    private Long articleId;

    // 页面路径，去掉查询参数和片段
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
