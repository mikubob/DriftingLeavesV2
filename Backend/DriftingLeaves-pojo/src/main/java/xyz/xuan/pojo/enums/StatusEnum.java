package xyz.xuan.pojo.enums;

import lombok.AllArgsConstructor;
import lombok.Getter;

/**
 * 启停状态
 */
@Getter
@AllArgsConstructor
public enum StatusEnum {

    DISABLED(0, "禁用"),
    ENABLED(1, "启用");

    // 数据库和接口使用的数值
    private final int code;

    // 启停状态说明
    private final String description;
}
