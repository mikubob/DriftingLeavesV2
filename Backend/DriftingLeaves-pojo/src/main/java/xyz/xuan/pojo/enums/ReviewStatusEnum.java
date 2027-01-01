package xyz.xuan.pojo.enums;

import lombok.AllArgsConstructor;
import lombok.Getter;

/**
 * 评论、留言和友链审核状态
 */
@Getter
@AllArgsConstructor
public enum ReviewStatusEnum {

    PENDING(0, "待审核"),
    APPROVED(1, "已通过");

    // 数据库和接口使用的数值
    private final int code;

    // 评论、留言和友链审核状态说明
    private final String description;
}
