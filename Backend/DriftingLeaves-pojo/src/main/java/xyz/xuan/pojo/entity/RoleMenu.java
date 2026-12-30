package xyz.xuan.pojo.entity;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

/**
 * 角色与后台菜单关联
 */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class RoleMenu {

    // 关联 ID
    private Long id;

    // 角色 ID
    private Long roleId;

    // 菜单 ID
    private Long menuId;
}
