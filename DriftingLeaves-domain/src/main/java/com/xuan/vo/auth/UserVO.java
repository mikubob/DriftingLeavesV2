package com.xuan.vo.auth;

import com.fasterxml.jackson.annotation.JsonFormat;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.NoArgsConstructor;
import lombok.Data;

import java.time.Instant;

/**
 * 本人账号资料，不返回密码哈希和登录地址。
 */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class UserVO {

    /** 用户 ID。 */
    @JsonFormat(shape = JsonFormat.Shape.STRING)
    private Long userId;

    /** 登录名。 */
    private String username;

    /** 昵称。 */
    private String nickname;

    /** 已绑定的邮箱。 */
    private String email;

    /** 头像地址。 */
    private String avatar;

    /** 个人简介。 */
    private String intro;

    /** 账号状态。 */
    private Integer status;

    /** 是否已设置本站密码。 */
    private boolean hasPassword;

    /** 最近登录时间。 */
    @JsonFormat(pattern = "yyyy-MM-dd'T'HH:mm:ss.SSS'Z'", timezone = "UTC")
    private Instant lastLoginTime;

    /** 创建时间。 */
    @JsonFormat(pattern = "yyyy-MM-dd'T'HH:mm:ss.SSS'Z'", timezone = "UTC")
    private Instant createTime;

    /** 更新时间。 */
    @JsonFormat(pattern = "yyyy-MM-dd'T'HH:mm:ss.SSS'Z'", timezone = "UTC")
    private Instant updateTime;
}
