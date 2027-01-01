package xyz.xuan.pojo.enums;

import lombok.AllArgsConstructor;
import lombok.Getter;

/**
 * 图片上传用途，枚举名对应文件表的 purpose
 */
@Getter
@AllArgsConstructor
public enum UploadEnum {

    // 文章封面
    ARTICLE_COVER("articles/cover"),
    // 文章正文插图
    ARTICLE_CONTENT("articles/content"),
    // 用户头像
    USER_AVATAR("avatar"),
    // 友链 Logo
    LINK_LOGO("links"),
    // 网站 Logo
    SITE_LOGO("site"),
    // 浏览器图标
    SITE_FAVICON("site"),
    // 站长头像
    OWNER_AVATAR("owner"),
    // 站长资料卡背景
    OWNER_BACKGROUND("owner"),
    // 社交图标
    SOCIAL_ICON("social"),
    // 社交二维码
    SOCIAL_QR("social"),
    // 经历 Logo
    EXPERIENCE_LOGO("cv"),
    // 技能图标
    SKILL_ICON("cv");

    // OSS 对象目录，不含首尾斜杠
    private final String directory;
}
