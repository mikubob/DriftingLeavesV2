package xyz.xuan.pojo.vo.admin;

import lombok.Data;

/**
 * 后台站长资料卡
 */
@Data
public class OwnerProfileVO {

    // 站长公开昵称
    private String nickname;

    // 站长头像对象键
    private String avatar;

    // 站长头像预览地址
    private String avatarUrl;

    // 站长简介
    private String intro;

    // 资料卡背景图对象键
    private String cardBackground;

    // 资料卡背景图预览地址
    private String cardBackgroundUrl;
}
