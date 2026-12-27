package com.xuan.entity.site;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableField;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import com.xuan.entity.base.BaseEntity;
import java.io.Serial;
import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.EqualsAndHashCode;
import lombok.NoArgsConstructor;
import lombok.experimental.SuperBuilder;

/**
 * <p>
 * 站长资料实体类 - 保存首页、博客侧栏和简历共用的公开资料。
 * 对应数据库表 {@code site_owner_profile}。
 * </p>
 */
@Data
@SuperBuilder
@NoArgsConstructor
@AllArgsConstructor
@EqualsAndHashCode(callSuper = true)
@TableName("site_owner_profile")
public class SiteOwnerProfile extends BaseEntity {

    @Serial
    private static final long serialVersionUID = 1L;

    /**
     * 主键，单站展示资料固定为1，不按登录用户切换
     */
    @TableId(value = "profile_id", type = IdType.INPUT)
    private Long profileId;

    /**
     * 公开展示昵称
     */
    @TableField("nickname")
    private String nickname;

    /**
     * 个人标签或一句话介绍
     */
    @TableField("tagline")
    private String tagline;

    /**
     * 公开个人简介
     */
    @TableField("description")
    private String description;

    /**
     * 公开头像URL
     */
    @TableField("avatar")
    private String avatar;

    /**
     * 个人网站URL
     */
    @TableField("website")
    private String website;

    /**
     * 自愿公开的联系邮箱，不作为登录邮箱
     */
    @TableField("public_email")
    private String publicEmail;

    /**
     * GitHub主页URL
     */
    @TableField("github_url")
    private String githubUrl;

    /**
     * 公开所在地
     */
    @TableField("location")
    private String location;
}
