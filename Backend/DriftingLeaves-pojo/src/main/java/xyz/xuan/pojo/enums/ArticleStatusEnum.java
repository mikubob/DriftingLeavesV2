package xyz.xuan.pojo.enums;

import lombok.AllArgsConstructor;
import lombok.Getter;

/**
 * 文章发布状态
 */
@Getter
@AllArgsConstructor
public enum ArticleStatusEnum {

    DRAFT(0, "草稿"),
    PENDING(1, "待审核"),
    PUBLISHED(2, "已发布"),
    REJECTED(3, "已驳回"),
    OFFLINE(4, "已下架");

    // 数据库和接口使用的数值
    private final int code;

    // 文章发布状态说明
    private final String description;
}
