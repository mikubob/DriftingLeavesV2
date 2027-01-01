package xyz.xuan.server.controller.admin;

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
import xyz.xuan.common.constants.AuthConstants;
import xyz.xuan.common.result.PageResult;
import xyz.xuan.common.result.ResponseResult;
import xyz.xuan.pojo.dto.admin.BatchIdDTO;
import xyz.xuan.pojo.dto.admin.RoleDTO;
import xyz.xuan.pojo.dto.admin.RoleMenuDTO;
import xyz.xuan.pojo.dto.admin.RolePermissionDTO;
import xyz.xuan.pojo.dto.admin.RoleQueryDTO;
import xyz.xuan.pojo.dto.admin.StatusDTO;
import xyz.xuan.pojo.enums.OperationType;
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
    @SaCheckPermission(type = AuthConstants.ADMIN_LOGIN_TYPE, value = "system:role:list")
    public ResponseResult<PageResult<RoleVO>> getRolePage(@Valid RoleQueryDTO roleQueryDTO) {
        return ResponseResult.ok(roleService.getRolePage(roleQueryDTO));
    }

    /**
     * 查询角色资料及授权项
     *
     * @param id 角色 ID
     * @return 角色详情
     */
    @GetMapping("/{id}")
    @SaCheckPermission(type = AuthConstants.ADMIN_LOGIN_TYPE, value = "system:role:details")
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
    @SaCheckPermission(type = AuthConstants.ADMIN_LOGIN_TYPE, value = "system:role:add")
    @LogOperation(action = OperationType.ADD, targetType = "角色")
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
    @SaCheckPermission(type = AuthConstants.ADMIN_LOGIN_TYPE, value = "system:role:update")
    @LogOperation(action = OperationType.UPDATE, targetType = "角色")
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
    @SaCheckPermission(type = AuthConstants.ADMIN_LOGIN_TYPE, value = "system:role:status:update")
    @LogOperation(action = OperationType.STATUS, targetType = "角色")
    public ResponseResult<Void> updateRoleStatus(@PathVariable @Positive Long id,
                                                 @Valid @RequestBody StatusDTO statusDTO) {
        roleService.updateRoleStatus(id, statusDTO.getStatus());
        return ResponseResult.ok();
    }

    /**
     * 批量删除角色及其关联授权
     *
     * @param batchIdDTO 待删除的角色 ID 列表
     * @return 删除结果
     */
    @DeleteMapping
    @SaCheckPermission(type = AuthConstants.ADMIN_LOGIN_TYPE, value = "system:role:delete")
    @LogOperation(action = OperationType.DELETE, targetType = "角色")
    public ResponseResult<Void> deleteRoles(@Valid @RequestBody BatchIdDTO batchIdDTO) {
        roleService.deleteRoles(batchIdDTO.getIds());
        return ResponseResult.ok();
    }

    /**
     * 覆盖角色的菜单授权
     *
     * @param id          角色 ID
     * @param roleMenuDTO 最终保留的菜单
     * @return 设置结果
     */
    @PutMapping("/{id}/menus")
    @SaCheckPermission(type = AuthConstants.ADMIN_LOGIN_TYPE, value = "system:role:menu:assign")
    @LogOperation(action = OperationType.SET_MENUS, targetType = "角色")
    public ResponseResult<Void> setRoleMenus(@PathVariable @Positive Long id,
                                             @Valid @RequestBody RoleMenuDTO roleMenuDTO) {
        roleService.setRoleMenus(id, roleMenuDTO.getMenuIds());
        return ResponseResult.ok();
    }

    /**
     * 更新角色的动作权限
     *
     * @param id                角色 ID
     * @param rolePermissionDTO 最终保留的权限
     * @return 设置结果
     */
    @PutMapping("/{id}/permissions")
    @SaCheckPermission(type = AuthConstants.ADMIN_LOGIN_TYPE, mode = SaMode.OR,
            value = {AuthConstants.ROLE_PERMISSION_ADD, AuthConstants.ROLE_PERMISSION_DELETE})
    @LogOperation(action = OperationType.SET_PERMISSIONS, targetType = "角色")
    public ResponseResult<Void> setRolePermissions(@PathVariable @Positive Long id,
                                                   @Valid @RequestBody RolePermissionDTO rolePermissionDTO) {
        roleService.setRolePermissions(id, rolePermissionDTO.getPermissionIds());
        return ResponseResult.ok();
    }
}
