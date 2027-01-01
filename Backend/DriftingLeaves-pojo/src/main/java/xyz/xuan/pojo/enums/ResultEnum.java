package xyz.xuan.pojo.enums;

import lombok.AllArgsConstructor;
import lombok.Getter;

/**
 * 登录与后台操作执行结果
 */
@Getter
@AllArgsConstructor
public enum ResultEnum {

    FAILURE(0, "失败"),
    SUCCESS(1, "成功");

    // 数据库和接口使用的数值
    private final int code;

    // 登录与后台操作执行结果说明
    private final String description;
}
