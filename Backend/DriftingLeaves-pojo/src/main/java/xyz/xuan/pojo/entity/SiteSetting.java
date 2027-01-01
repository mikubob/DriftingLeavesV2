package xyz.xuan.pojo.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.EqualsAndHashCode;
import lombok.NoArgsConstructor;

import java.time.LocalDateTime;

/**
 * 站点设置
 */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
@EqualsAndHashCode(callSuper = true)
public class SiteSetting extends BaseEntity {

    // 站点 ID
    @TableId(type = IdType.INPUT)
    private Long id;

    // 网站名称
    private String siteName;

    // 网站简介
    private String description;

    // 网站 Logo OSS 对象键
    private String logo;

    // 浏览器图标 OSS 对象键
    private String favicon;

    // 网站备案信息
    private String recordInfo;

    // 实际建站时间
    private LocalDateTime startTime;

    // 顶部通知
    private String headerNotification;

    // 侧栏公告
    private String sidebarAnnouncement;

    // 页脚版权信息
    private String footerCopyright;

    // 允许新增文章评论和回复，1 开启，0 关闭
    private Integer commentEnabled;

    // 允许新增留言和回复，1 开启，0 关闭
    private Integer guestbookEnabled;

    // 允许用户申请友链，1 开启，0 关闭
    private Integer linkApplyEnabled;

    // 文章评论和回复审核，1 开启，0 关闭，管理员回复免审
    private Integer commentReview;

    // 主留言审核，1 开启，0 关闭
    private Integer guestbookReview;

    // 新移入回收站的文章保留天数，0 关闭自动清理
    private Integer articleTrashDays;

    // 登录日志保留天数，0 关闭自动清理
    private Integer loginLogRetentionDays;

    // 操作日志保留天数，0 关闭自动清理
    private Integer operationLogRetentionDays;
}
