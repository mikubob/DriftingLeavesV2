package com.xuan.vo.auth;

import com.fasterxml.jackson.annotation.JsonFormat;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.NoArgsConstructor;
import lombok.Data;

import java.time.LocalDateTime;

/**
 * <p>
 * 账号资料视图类 - 展示账号基本信息，不返回密码哈希和登录地址。
 * </p>
 */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class UserVO {

    /**
     * 账号ID，关联sys_user.user_id
     */
    @JsonFormat(shape = JsonFormat.Shape.STRING)
    private Long userId;

    /**
     * 登录名
     */
    private String username;

    /**
     * 昵称
     */
    private String nickname;

    /**
     * 已绑定的邮箱
     */
    private String email;

    /**
     * 头像地址
     */
    private String avatar;

    /**
     * 个人简介
     */
    private String intro;

    /**
     * 账号状态，0停用，1启用
     */
    private Integer status;

    /**
     * 是否已设置本站密码
     */
    private boolean hasPassword;

    /**
     * 最近登录时间
     */
    private LocalDateTime lastLoginTime;

    /**
     * 创建时间
     */
    private LocalDateTime createTime;

    /**
     * 更新时间
     */
    private LocalDateTime updateTime;
}
