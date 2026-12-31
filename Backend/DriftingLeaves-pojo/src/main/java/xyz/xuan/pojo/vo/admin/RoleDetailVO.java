package xyz.xuan.pojo.vo.admin;

import lombok.Data;
import lombok.EqualsAndHashCode;

import java.util.List;

/**
 * 角色资料及直接授予的菜单和动作权限
 */
@Data
@EqualsAndHashCode(callSuper = true)
public class RoleDetailVO extends RoleVO {

    // 菜单 ID，含已停用的菜单
    private List<Long> menuIds;

    // 权限 ID，含已停用的权限
    private List<Long> permissionIds;
}
