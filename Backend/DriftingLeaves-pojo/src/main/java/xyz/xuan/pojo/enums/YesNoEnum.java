package xyz.xuan.pojo.enums;

import lombok.AllArgsConstructor;
import lombok.Getter;

/**
 * 是否标记
 */
@Getter
@AllArgsConstructor
public enum YesNoEnum {

    NO(0, "否"),
    YES(1, "是");

    // 数据库和接口使用的数值
    private final int code;

    // 是否标记说明
    private final String description;
}
