package com.xuan.vo.site;

import lombok.Data;

/**
 * <p>
 * 站长名片视图类 - 返回允许在站点公开展示的个人资料和联系方式。
 * </p>
 */
@Data
public class ProfileVO {

    /**
     * 展示昵称
     */
    private String nickname;

    /**
     * 个人标语
     */
    private String tagline;

    /**
     * 个人简介
     */
    private String description;

    /**
     * 头像地址
     */
    private String avatar;

    /**
     * 个人网站
     */
    private String website;

    /**
     * 公开联系邮箱，与账号登录邮箱无关
     */
    private String publicEmail;

    /**
     * GitHub 主页
     */
    private String githubUrl;

    /**
     * 所在地
     */
    private String location;
}
