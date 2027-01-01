package xyz.xuan.pojo.enums;

import lombok.AllArgsConstructor;
import lombok.Getter;

/**
 * 社交链接和技能图标类型
 */
@Getter
@AllArgsConstructor
public enum IconTypeEnum {

    BUILT_IN(1, "内置图标"),
    CUSTOM(2, "自定义图片");

    // 数据库和接口使用的数值
    private final int code;

    // 社交链接和技能图标类型说明
    private final String description;
}
