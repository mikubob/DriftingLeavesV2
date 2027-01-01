package xyz.xuan.pojo.vo.home;

import lombok.Data;

/**
 * 公开站长资料卡
 */
@Data
public class PublicOwnerProfileVO {

    // 站长公开昵称
    private String nickname;

    // 站长头像地址
    private String avatar;

    // 站长简介
    private String intro;

    // 资料卡背景图地址
    private String cardBackground;
}
