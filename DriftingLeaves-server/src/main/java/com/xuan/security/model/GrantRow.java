package com.xuan.security.model;

import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;
import lombok.experimental.SuperBuilder;

/**
 * 授权查询的一行。保留非空的账号 ID，避免无角色时整行空值被 MyBatis 映射为 null。
 */
@Data
@SuperBuilder
@NoArgsConstructor
@AllArgsConstructor
public class GrantRow {

    /**
     * 启用账号 ID
     */
    private long userId;

    /**
     * 启用角色码，未分配时为空
     */
    private String roleCode;

    /**
     * 角色的数据范围
     */
    private String dataScope;

    /**
     * 启用权限码，未授权时为空
     */
    private String permissionCode;
}
