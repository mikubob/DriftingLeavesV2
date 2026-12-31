package xyz.xuan.pojo.vo.admin;

import lombok.Data;

import java.time.LocalDateTime;

/**
 * 后台用户列表项
 */
@Data
public class UserVO {

    // 用户 ID
    private Long id;

    // 登录用户名
    private String username;

    // 邮箱，未绑定时为空
    private String email;

    // 当前邮箱的验证时间，未验证时为空
    private LocalDateTime emailVerifiedTime;

    // 显示昵称
    private String nickname;

    // 头像 OSS 对象键
    private String avatar;

    // 头像预览地址，未设置或文件已删除时为空
    private String avatarUrl;

    // 个人简介
    private String intro;

    // 账号状态，1 启用，0 禁用
    private Integer status;

    // 最近成功登录时间
    private LocalDateTime lastLoginTime;

    // 最近成功登录 IP
    private String lastLoginIp;

    // 最近成功登录 IP 所在地
    private String lastLoginLocation;

    // 创建时间
    private LocalDateTime createTime;

    // 更新时间
    private LocalDateTime updateTime;
}
