package xyz.xuan.pojo.enums;

import lombok.AllArgsConstructor;
import lombok.Getter;

/**
 * 文章类型
 */
@Getter
@AllArgsConstructor
public enum ArticleTypeEnum {

    ORIGINAL(1, "原创"),
    REPRINT(2, "转载"),
    TRANSLATION(3, "翻译");

    // 数据库和接口使用的数值
    private final int code;

    // 文章类型说明
    private final String description;
}
