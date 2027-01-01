package xyz.xuan.pojo.vo.home;

import lombok.Data;

import java.time.LocalDateTime;

/**
 * 首页和博客共用的公开站点资料
 */
@Data
public class SiteVO {

    // 网站名称
    private String siteName;

    // 网站简介
    private String description;

    // 网站 Logo 地址
    private String logo;

    // 浏览器图标地址
    private String favicon;

    // 备案信息
    private String recordInfo;

    // 建站时间
    private LocalDateTime startTime;

    // 顶部通知
    private String headerNotification;

    // 侧栏公告
    private String sidebarAnnouncement;

    // 页脚版权
    private String footerCopyright;

    // 评论和回复，1 开启，0 关闭
    private Integer commentEnabled;

    // 留言和回复，1 开启，0 关闭
    private Integer guestbookEnabled;

    // 友链申请，1 开启，0 关闭
    private Integer linkApplyEnabled;

    // 站长资料卡
    private PublicOwnerProfileVO owner;
}
