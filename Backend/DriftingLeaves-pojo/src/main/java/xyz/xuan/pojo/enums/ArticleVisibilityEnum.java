package xyz.xuan.pojo.enums;

import lombok.AllArgsConstructor;
import lombok.Getter;

/**
 * 文章阅读范围
 */
@Getter
@AllArgsConstructor
public enum ArticleVisibilityEnum {

    PUBLIC(0, "公开"),
    LOGIN_REQUIRED(1, "登录可见"),
    PRIVATE(2, "私密");

    // 数据库和接口使用的数值
    private final int code;

    // 文章阅读范围说明
    private final String description;
}
