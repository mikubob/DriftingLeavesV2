package com.xuan.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableField;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import com.fasterxml.jackson.annotation.JsonIgnore;
import com.xuan.entity.base.BaseEntity;
import java.io.Serial;
import java.time.LocalDateTime;
import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.EqualsAndHashCode;
import lombok.NoArgsConstructor;
import lombok.ToString;
import lombok.experimental.SuperBuilder;

/**
 * <p>
 * 用户实体类 - 保存用户的登录凭据、个人资料和最近登录信息。
 * 对应数据库表 {@code sys_user}。注销/停用使用status，避免删除作者记录。
 * </p>
 */
@Data
@SuperBuilder
@NoArgsConstructor
@AllArgsConstructor
@EqualsAndHashCode(callSuper = true)
@TableName("sys_user")
public class SysUser extends BaseEntity {

    @Serial
    private static final long serialVersionUID = 1L;

    /**
     * 主键，用户ID，Java Long；API返回字符串
     */
    @TableId(value = "user_id", type = IdType.AUTO)
    private Long userId;

    /**
     * 登录名，不区分大小写
     */
    @TableField("username")
    private String username;

    /**
     * 自适应密码哈希；NULL表示未设置本站密码，不可密码登录
     */
    @TableField("password_hash")
    @JsonIgnore
    @ToString.Exclude
    private String passwordHash;

    /**
     * 用户昵称
     */
    @TableField("nickname")
    private String nickname;

    /**
     * 未绑定为NULL，空字符串由应用归一化为NULL
     */
    @TableField("email")
    private String email;

    /**
     * 头像URL
     */
    @TableField("avatar")
    private String avatar;

    /**
     * 个人简介
     */
    @TableField("intro")
    private String intro;

    /**
     * 0禁用 1启用
     */
    @TableField("status")
    private Integer status;

    /**
     * 最近一次登录时间，未登录为NULL
     */
    @TableField("last_login_time")
    private LocalDateTime lastLoginTime;

    /**
     * 最近成功登录的完整IP，仅管理端可见
     */
    @TableField("last_login_ip")
    private String lastLoginIp;

    /**
     * 最近成功登录的省市或国家
     */
    @TableField("last_login_location")
    private String lastLoginLocation;
}
