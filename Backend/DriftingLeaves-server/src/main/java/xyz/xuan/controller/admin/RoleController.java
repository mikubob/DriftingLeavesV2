package xyz.xuan.controller.admin;

import xyz.xuan.service.RoleMenuService;
import xyz.xuan.service.RolePermissionService;
import xyz.xuan.service.RoleService;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * 角色管理接口
 */
@RestController
@RequestMapping("/admin/roles")
@RequiredArgsConstructor
public class RoleController {

    private final RoleService roleService;
    private final RoleMenuService roleMenuService;
    private final RolePermissionService rolePermissionService;
}
