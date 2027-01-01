package xyz.xuan.pojo.vo.home;

import lombok.Data;

/**
 * 首页、博客和简历共用的公开社交链接
 */
@Data
public class PublicSocialLinkVO {

    // 社交链接 ID
    private Long id;

    // 链接名称
    private String name;

    // 图标类型，1 内置图标，2 自定义图片
    private Integer iconType;

    // 内置图标名称或图片地址，图片已删除时为空
    private String icon;

    // 动作类型，1 网址，2 邮箱，3 二维码，4 复制账号
    private Integer actionType;

    // 网址、公开邮箱、二维码地址或账号文本，二维码已删除时为空
    private String actionValue;
}
