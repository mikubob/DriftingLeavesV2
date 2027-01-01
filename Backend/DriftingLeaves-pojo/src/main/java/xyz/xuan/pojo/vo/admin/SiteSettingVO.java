package xyz.xuan.pojo.vo.admin;

import lombok.Data;

import java.time.LocalDateTime;

/**
 * 后台站点设置详情
 */
@Data
public class SiteSettingVO {

    // 网站名称
    private String siteName;

    // 网站简介
    private String description;

    // 网站 Logo 对象键
    private String logo;

    // 网站 Logo 预览地址
    private String logoUrl;

    // 浏览器图标对象键
    private String favicon;

    // 浏览器图标预览地址
    private String faviconUrl;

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

    // 评论和作者回复审核，1 开启，0 关闭
    private Integer commentReview;

    // 主留言审核，1 开启，0 关闭
    private Integer guestbookReview;

    // 回收站保留天数，0 不自动清理
    private Integer articleTrashDays;

    // 登录日志保留天数，0 关闭自动清理
    private Integer loginLogRetentionDays;

    // 操作日志保留天数，0 关闭自动清理
    private Integer operationLogRetentionDays;

    // 站长资料卡
    private OwnerProfileVO owner;
}
