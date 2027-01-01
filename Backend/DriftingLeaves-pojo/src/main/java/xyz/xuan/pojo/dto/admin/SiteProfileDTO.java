package xyz.xuan.pojo.dto.admin;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import lombok.Data;

import java.time.LocalDateTime;

/**
 * 网站资料表单
 */
@Data
public class SiteProfileDTO {

    // 网站名称
    @NotBlank
    @Size(max = 100)
    private String siteName;

    // 网站简介
    @Size(max = 500)
    private String description;

    // 网站 Logo 对象键
    @Size(max = 512)
    private String logo;

    // 浏览器图标对象键
    @Size(max = 512)
    private String favicon;

    // 备案信息
    @Size(max = 255)
    private String recordInfo;

    // 建站时间
    private LocalDateTime startTime;

    // 顶部通知
    @Size(max = 255)
    private String headerNotification;

    // 侧栏公告
    @Size(max = 1000)
    private String sidebarAnnouncement;

    // 页脚版权
    @Size(max = 255)
    private String footerCopyright;
}
