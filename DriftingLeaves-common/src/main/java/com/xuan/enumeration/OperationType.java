package com.xuan.enumeration;

import lombok.Getter;
import lombok.RequiredArgsConstructor;

/**
 * 后台操作类型。
 */
@Getter
@RequiredArgsConstructor
public enum OperationType {

    CREATE("create", "新增"),
    UPDATE("update", "修改"),
    GRANT("grant", "分配授权"),
    EMAIL_CODE("email-change-code", "发送换绑验证码"),
    REVOKE_MOBILE("revoke-mobile", "撤销手机会话"),
    REVOKE_ALL("revoke-all", "撤销全部会话"),
    DELETE("delete", "删除"),
    STATUS("status", "修改状态"),
    SORT_ORDER("sort-order", "排序"),
    BATCH_DELETE("batch-delete", "批量删除"),
    BATCH_STATUS("batch-status", "批量修改状态"),
    BATCH_SORT_ORDER("batch-sort-order", "批量排序");

    private final String code;
    private final String label;
}
