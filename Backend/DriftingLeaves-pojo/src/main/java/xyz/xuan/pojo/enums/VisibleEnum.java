package xyz.xuan.pojo.enums;

import lombok.AllArgsConstructor;
import lombok.Getter;

/**
 * 显示状态
 */
@Getter
@AllArgsConstructor
public enum VisibleEnum {

    HIDDEN(0, "隐藏"),
    VISIBLE(1, "显示");

    // 数据库和接口使用的数值
    private final int code;

    // 显示状态说明
    private final String description;
}
