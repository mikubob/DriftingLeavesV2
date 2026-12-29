package com.xuan.entity.system;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import com.fasterxml.jackson.annotation.JsonIgnore;
import com.xuan.entity.base.BaseEntity;
import lombok.Data;
import lombok.EqualsAndHashCode;
import lombok.NoArgsConstructor;
import lombok.ToString;
import lombok.experimental.SuperBuilder;

import java.time.LocalDateTime;

/**
 * 保存用户的登录凭据、个人资料和最近登录信息。
 * 注销/停用使用status，避免删除作者记录。
 */
@Data
@SuperBuilder
@NoArgsConstructor
@EqualsAndHashCode(callSuper = true)
@TableName("sys_user")
public class SysUser extends BaseEntity {

    /**
     * 主键，用户 ID，Java Long；API返回字符串
     */
    @TableId(value = "user_id", type = IdType.AUTO)
    private Long userId;

    /**
     * 登录名，保留原大小写，查询时忽略大小写
     */
    private String username;

    /**
     * BCrypt 密码哈希，未设置本站密码时为空
     */
    @JsonIgnore
    @ToString.Exclude
    private String passwordHash;

    /**
     * 用户昵称
     */
    private String nickname;

    /**
     * 去除首尾空白并转为小写的邮箱，未绑定时为空
     */
    private String email;

    /**
     * 头像URL
     */
    private String avatar;

    /**
     * 个人简介
     */
    private String intro;

    /**
     * 0禁用 1启用
     */
    private Integer status;

    /**
     * 最近一次登录时间，未登录为NULL
     */
    private LocalDateTime lastLoginTime;

    /**
     * 最近成功登录的完整IP，仅管理端可见
     */
    private String lastLoginIp;

    /**
     * 最近成功登录的省市或国家
     */
    private String lastLoginLocation;
}
