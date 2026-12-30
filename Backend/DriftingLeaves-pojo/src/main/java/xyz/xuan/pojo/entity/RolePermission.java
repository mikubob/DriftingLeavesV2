package xyz.xuan.pojo.entity;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

/**
 * 角色与操作权限关联
 */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class RolePermission {

    // 关联 ID
    private Long id;

    // 角色 ID
    private Long roleId;

    // 权限 ID
    private Long permissionId;
}
