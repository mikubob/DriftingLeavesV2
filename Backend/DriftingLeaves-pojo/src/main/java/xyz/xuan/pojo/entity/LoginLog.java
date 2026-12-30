package xyz.xuan.pojo.entity;

import com.baomidou.mybatisplus.annotation.TableName;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.time.LocalDateTime;

/**
 * 登录日志
 */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
@TableName("login_log")
public class LoginLog {

    // 登录日志 ID
    private Long id;

    // 登录用户 ID，失败时无法识别用户则为空
    private Long userId;

    // 登录入口，BLOG 或 ADMIN
    private String loginEntry;

    // 登录方式，USERNAME、EMAIL、GITHUB 或 GITEE
    private String loginMethod;

    // 登录结果，1 成功，0 失败
    private Integer success;

    // 业务失败原因原文，成功时为空
    private String failureReason;

    // 登录 IP
    private String ipAddress;

    // 登录地区
    private String region;

    // 浏览器名称
    private String browser;

    // 设备类型
    private String deviceType;

    // 登录时间
    private LocalDateTime loginTime;
}
