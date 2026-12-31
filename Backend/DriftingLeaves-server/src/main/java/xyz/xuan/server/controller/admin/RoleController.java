package xyz.xuan.server.controller.admin;

import cn.dev33.satoken.SaManager;
import cn.dev33.satoken.annotation.SaCheckPermission;
import cn.dev33.satoken.annotation.SaMode;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Positive;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import xyz.xuan.common.result.PageResult;
import xyz.xuan.common.result.ResponseResult;
import xyz.xuan.pojo.dto.admin.BatchDeleteDTO;
import xyz.xuan.pojo.dto.admin.RoleDTO;
import xyz.xuan.pojo.dto.admin.RoleMenuDTO;
import xyz.xuan.pojo.dto.admin.RolePermissionDTO;
import xyz.xuan.pojo.dto.admin.RoleQueryDTO;
import xyz.xuan.pojo.dto.admin.StatusDTO;
import xyz.xuan.pojo.vo.admin.RoleDetailVO;
import xyz.xuan.pojo.vo.admin.RoleVO;
import xyz.xuan.server.annotation.LogOperation;
import xyz.xuan.server.service.RoleService;

/**
 * 角色管理接口
 */
@RestController
@RequestMapping("/admin/roles")
@RequiredArgsConstructor
public class RoleController {

    private final RoleService roleService;

    /**
     * 分页浏览或搜索角色
     *
     * @param roleQueryDTO 分页和筛选条件
     * @return 角色分页结果
     */
    @GetMapping
    public ResponseResult<PageResult<RoleVO>> getRolePage(@Valid RoleQueryDTO roleQueryDTO) {
        if (roleQueryDTO.hasFilters()) {
            SaManager.getStpLogic("admin").checkPermission("system:role:search");
        } else {
            SaManager.getStpLogic("admin").checkPermission("system:role:list");
        }
        return ResponseResult.ok(roleService.getRolePage(roleQueryDTO));
    }

    /**
     * 查询角色资料和已勾选的授权项
     *
     * @param id 角色 ID
     * @return 角色详情
     */
    @GetMapping("/{id}")
    @SaCheckPermission(type = "admin", value = "system:role:details")
    public ResponseResult<RoleDetailVO> getRoleDetail(@PathVariable @Positive Long id) {
        return ResponseResult.ok(roleService.getRoleDetail(id));
    }

    /**
     * 新增角色
     *
     * @param roleDTO 角色资料
     * @return 新增角色的 ID
     */
    @PostMapping
    @SaCheckPermission(type = "admin", value = "system:role:add")
    @LogOperation(action = "新增", targetType = "角色")
    public ResponseResult<Long> addRole(@Valid @RequestBody RoleDTO roleDTO) {
        Long roleId = roleService.addRole(roleDTO);
        return ResponseResult.ok(roleId);
    }

    /**
     * 编辑角色资料
     *
     * @param id      角色 ID
     * @param roleDTO 角色资料
     * @return 编辑结果
     */
    @PutMapping("/{id}")
    @SaCheckPermission(type = "admin", value = "system:role:update")
    @LogOperation(action = "编辑", targetType = "角色")
    public ResponseResult<Void> updateRole(@PathVariable @Positive Long id, @Valid @RequestBody RoleDTO roleDTO) {
        roleService.updateRole(id, roleDTO);
        return ResponseResult.ok();
    }

    /**
     * 启用或停用角色
     *
     * @param id        角色 ID
     * @param statusDTO 启停参数
     * @return 启停结果
     */
    @PutMapping("/{id}/status")
    @SaCheckPermission(type = "admin", value = "system:role:status:update")
    @LogOperation(action = "启停", targetType = "角色")
    public ResponseResult<Void> updateRoleStatus(@PathVariable @Positive Long id,
                                                 @Valid @RequestBody StatusDTO statusDTO) {
        roleService.updateRoleStatus(id, statusDTO.getStatus());
        return ResponseResult.ok();
    }

    /**
     * 删除角色和相关授权
     *
     * @param batchDeleteDTO 待删除的角色 ID 列表
     * @return 删除结果
     */
    @DeleteMapping
    @SaCheckPermission(type = "admin", value = "system:role:delete")
    @LogOperation(action = "删除", targetType = "角色")
    public ResponseResult<Void> deleteRoles(@Valid @RequestBody BatchDeleteDTO batchDeleteDTO) {
        roleService.deleteRoles(batchDeleteDTO.getIds());
        return ResponseResult.ok();
    }

    /**
     * 设置指定角色的菜单
     *
     * @param id          角色 ID
     * @param roleMenuDTO 最终保留的菜单
     * @return 设置结果
     */
    @PutMapping("/{id}/menus")
    @SaCheckPermission(type = "admin", value = "system:role:menu:assign")
    @LogOperation(action = "设置菜单", targetType = "角色")
    public ResponseResult<Void> setRoleMenus(@PathVariable @Positive Long id,
                                             @Valid @RequestBody RoleMenuDTO roleMenuDTO) {
        roleService.setRoleMenus(id, roleMenuDTO.getMenuIds());
        return ResponseResult.ok();
    }

    /**
     * 设置角色动作权限，实际增减范围由业务层校验
     *
     * @param id                角色 ID
     * @param rolePermissionDTO 最终保留的权限
     * @return 设置结果
     */
    @PutMapping("/{id}/permissions")
    @SaCheckPermission(type = "admin", mode = SaMode.OR,
            value = {"system:permission:role:add", "system:permission:role:delete"})
    @LogOperation(action = "设置权限", targetType = "角色")
    public ResponseResult<Void> setRolePermissions(@PathVariable @Positive Long id,
                                                   @Valid @RequestBody RolePermissionDTO rolePermissionDTO) {
        roleService.setRolePermissions(id, rolePermissionDTO.getPermissionIds());
        return ResponseResult.ok();
    }
}
