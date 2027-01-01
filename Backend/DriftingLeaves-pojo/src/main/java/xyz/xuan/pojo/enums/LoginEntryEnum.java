package xyz.xuan.pojo.enums;

import lombok.AllArgsConstructor;
import lombok.Getter;

/**
 * 登录入口
 */
@Getter
@AllArgsConstructor
public enum LoginEntryEnum {

    BLOG("blog", "博客"),
    ADMIN("admin", "管理后台");

    // Sa-Token 登录类型
    private final String loginType;

    // 登录入口说明
    private final String description;
}
