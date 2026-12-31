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

    // 直接授予的菜单 ID 列表，含停用项
    private List<Long> menuIds;

    // 直接授予的动作权限 ID 列表，含停用项
    private List<Long> permissionIds;
}
