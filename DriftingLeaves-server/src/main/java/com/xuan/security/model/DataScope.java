package com.xuan.security.model;

/**
 * 操作权限对应的数据范围。
 */
public enum DataScope {

    /**
     * 仅允许访问当前账号本人的数据。
     */
    SELF,

    /**
     * 允许访问该操作覆盖的全部数据。
     */
    ALL
}
