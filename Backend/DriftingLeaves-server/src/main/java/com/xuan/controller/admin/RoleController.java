package com.xuan.controller.admin;

import com.xuan.service.RoleMenuService;
import com.xuan.service.RolePermissionService;
import com.xuan.service.RoleService;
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
