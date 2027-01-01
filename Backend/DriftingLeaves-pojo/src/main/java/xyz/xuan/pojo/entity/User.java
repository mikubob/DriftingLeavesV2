package xyz.xuan.pojo.entity;

import com.baomidou.mybatisplus.annotation.TableName;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.EqualsAndHashCode;
import lombok.NoArgsConstructor;
import lombok.experimental.Accessors;

import java.time.LocalDateTime;

/**
 * 用户
 */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
@EqualsAndHashCode(callSuper = true)
@Accessors(chain = true)
@TableName("`user`")
public class User extends BaseEntity {

    // 用户名允许汉字、英文字母、数字、下划线和连字符
    public static final String USERNAME_PATTERN = "[\\p{IsHan}a-zA-Z0-9_-]{1,64}";

    // 用户 ID
    private Long id;

    // 登录用户名
    private String username;

    // 密码哈希，未设置本站密码时为空
    private String passwordHash;

    // 邮箱，未绑定时为空
    private String email;

    // 当前邮箱的验证时间，未验证时为空
    private LocalDateTime emailVerifiedTime;

    // 显示昵称
    private String nickname;

    // 头像 OSS 对象键
    private String avatar;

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
}
