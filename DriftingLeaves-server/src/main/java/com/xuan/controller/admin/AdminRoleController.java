package com.xuan.controller.admin;

import cn.dev33.satoken.annotation.SaCheckPermission;
import cn.dev33.satoken.annotation.SaMode;
import com.xuan.annotation.OperationLog;
import com.xuan.dto.BatchIdsDTO;
import com.xuan.dto.BinaryStatusDTO;
import com.xuan.dto.system.RoleCreateDTO;
import com.xuan.dto.system.RolePatchDTO;
import com.xuan.dto.system.RoleQueryDTO;
import com.xuan.enumeration.OperationType;
import com.xuan.result.Result;
import com.xuan.service.system.IRoleService;
import com.xuan.vo.system.RoleSummaryVO;
import com.xuan.vo.system.RoleVO;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Size;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.ModelAttribute;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

/**
 * 管理端角色与授权接口
 */
@Slf4j
@RestController
@RequestMapping("/admin/roles")
@RequiredArgsConstructor
public class AdminRoleController {

    private final IRoleService roleService;

    /**
     * 查询后台角色
     *
     * @param roleQueryDTO 角色筛选参数
     * @return 角色列表
     */
    @GetMapping
    @SaCheckPermission("sys:role:query")
    public Result<List<RoleSummaryVO>> listRoles(@Valid @ModelAttribute RoleQueryDTO roleQueryDTO) {
        log.debug("查询后台角色，状态={}", roleQueryDTO.getStatus());
        return Result.ok(roleService.listRoles(roleQueryDTO));
    }

    /**
     * 查询单个角色及其授权
     *
     * @param roleId 角色 ID
     * @return 角色详情
     */
    @GetMapping("/{roleId}")
    @SaCheckPermission("sys:role:query")
    public Result<RoleVO> getRoleById(
            @PathVariable Long roleId) {
        log.debug("查询角色详情，角色 ID={}", roleId);
        return Result.ok(roleService.getRoleById(roleId));
    }

    /**
     * 新增角色
     *
     * @param roleCreateDTO 新增角色参数
     * @return 新增的角色
     */
    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    @SaCheckPermission("sys:role:create")
    @OperationLog(value = OperationType.CREATE, target = "sys:role", targetId = "#result.data.roleId",
            fieldsKey = "createDTO",
            fields = {"roleCode", "roleName", "description", "dataScope", "status"})
    public Result<RoleVO> addRole(@Valid @RequestBody RoleCreateDTO roleCreateDTO) {
        RoleVO role = roleService.addRole(roleCreateDTO);
        log.info("新增角色成功，角色 ID={}", role.getRoleId());
        return Result.ok(role);
    }

    /**
     * 修改角色资料或授权，同时提交时检查两项权限
     *
     * @param roleId 角色 ID
     * @param rolePatchDTO 本次提交的资料和授权
     * @return 修改后的角色
     */
    @PatchMapping("/{roleId}")
    @SaCheckPermission(value = {"sys:role:update", "sys:role:grant"}, mode = SaMode.OR)
    @OperationLog(value = OperationType.UPDATE, target = "sys:role", targetId = "#roleId",
            fieldsKey = "patchDTO",
            fields = {"roleName", "description", "dataScope", "status", "permissionIds", "menuIds"})
    public Result<RoleVO> updateRole(
            @PathVariable Long roleId,
            @Valid @RequestBody RolePatchDTO rolePatchDTO) {
        RoleVO role = roleService.updateRole(roleId, rolePatchDTO);
        log.info("修改角色成功，角色 ID={}", roleId);
        return Result.ok(role);
    }

    /**
     * 批量启停角色
     *
     * @param roleStatusDTO 角色 ID 列表及目标状态
     * @return 操作结果
     */
    @PutMapping("/status")
    @SaCheckPermission("sys:role:update")
    @OperationLog(value = OperationType.STATUS, target = "sys:role", targetId = "#roleStatusDTO.ids",
            fieldsKey = "statusDTO", fields = {"status"})
    public Result<Void> batchUpdateRoleStatus(@Valid @RequestBody BinaryStatusDTO roleStatusDTO) {
        roleService.batchUpdateRoleStatus(roleStatusDTO.getIds(), roleStatusDTO.getStatus());
        log.info("批量修改角色状态成功，数量={}，状态={}", roleStatusDTO.getIds().size(), roleStatusDTO.getStatus());
        return Result.ok(null);
    }

    /**
     * 删除一个或多个角色
     *
     * @param roleIds 以逗号分隔的角色 ID 列表
     * @return 操作结果
     */
    @DeleteMapping
    @SaCheckPermission("sys:role:delete")
    @OperationLog(value = OperationType.DELETE, target = "sys:role", targetId = "#roleIds")
    public Result<Void> batchDeleteRoles(
            @RequestParam("ids") @Size(min = 1, max = BatchIdsDTO.MAX_IDS) List<Long> roleIds) {
        roleService.batchDeleteRoles(roleIds);
        log.info("删除角色成功，数量={}", roleIds.size());
        return Result.ok(null);
    }
}
