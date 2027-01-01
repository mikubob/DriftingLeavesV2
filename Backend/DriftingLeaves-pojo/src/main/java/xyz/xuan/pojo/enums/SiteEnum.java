package xyz.xuan.pojo.enums;

import lombok.AllArgsConstructor;
import lombok.Getter;

/**
 * 访问统计站点
 */
@Getter
@AllArgsConstructor
public enum SiteEnum {

    BLOG("博客"),
    HOME("个人首页"),
    CV("在线简历");

    // 访问统计站点说明
    private final String description;
}
