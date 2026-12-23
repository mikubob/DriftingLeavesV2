package com.xuan.enumeration;

import lombok.Getter;
import lombok.RequiredArgsConstructor;

/**
 * 后台操作类型。
 */
@Getter
@RequiredArgsConstructor
public enum OperationType {

    CREATE("create"),
    UPDATE("update"),
    DELETE("delete"),
    STATUS("status"),
    SORT_ORDER("sort-order");

    private final String code;
}
