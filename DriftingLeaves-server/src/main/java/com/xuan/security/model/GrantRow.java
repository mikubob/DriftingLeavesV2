package com.xuan.security.model;

/**
 * 授权查询的一行。保留非空的账号 ID，避免无角色时整行空值被 MyBatis 映射为 null。
 *
 * @param userId 启用账号 ID
 * @param roleCode 启用角色码，未分配时为空
 * @param dataScope 角色的数据范围
 * @param permissionCode 启用权限码，未授权时为空
 */
public record GrantRow(long userId, String roleCode, String dataScope, String permissionCode) {
}
