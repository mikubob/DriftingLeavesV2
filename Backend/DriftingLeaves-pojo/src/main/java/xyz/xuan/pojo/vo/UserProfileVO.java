package xyz.xuan.pojo.vo;

import lombok.Data;
import xyz.xuan.pojo.enums.OauthSource;

import java.time.LocalDateTime;
import java.util.List;

/**
 * 当前账号资料与有效授权
 */
@Data
public class UserProfileVO {

    // 用户 ID
    private Long id;

    // 用户名
    private String username;

    // 昵称
    private String nickname;

    // 当前绑定的邮箱
    private String email;

    // 当前邮箱的验证时间，未验证时为空
    private LocalDateTime emailVerifiedTime;

    // 头像临时访问地址
    private String avatar;

    // 个人简介
    private String intro;

    // 是否设置本站密码，1 是，0 否
    private int hasPassword;

    // 已绑定的第三方登录平台
    private List<OauthSource> sources;

    // 已启用的角色标识
    private List<String> roles;

    // 合并各角色授权并去重后的权限码
    private List<String> permissions;
}
