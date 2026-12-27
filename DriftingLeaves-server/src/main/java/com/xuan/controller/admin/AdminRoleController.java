package com.xuan.controller.admin;

import cn.dev33.satoken.annotation.SaCheckPermission;
import cn.dev33.satoken.annotation.SaMode;
import com.xuan.annotation.OperationLog;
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
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.hibernate.validator.constraints.UniqueElements;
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
     * @param queryDTO 角色筛选参数
     * @return 角色列表
     */
    @GetMapping
    @SaCheckPermission("sys:role:query")
    public Result<List<RoleSummaryVO>> listRoles(@Valid @ModelAttribute RoleQueryDTO queryDTO) {
        log.debug("查询后台角色，状态={}", queryDTO.getStatus());
        return Result.ok(roleService.listRoles(queryDTO));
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
            @PathVariable @Pattern(regexp = "[1-9][0-9]{0,18}") @Max(Long.MAX_VALUE) String roleId) {
        log.debug("查询角色详情，角色 ID={}", roleId);
        return Result.ok(roleService.getRoleById(Long.valueOf(roleId)));
    }

    /**
     * 新增角色
     *
     * @param createDTO 新增角色参数
     * @return 新增的角色
     */
    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    @SaCheckPermission("sys:role:create")
    @OperationLog(value = OperationType.CREATE, target = "sys:role", targetId = "#result.data.roleId",
            fields = {"roleCode", "roleName", "description", "dataScope", "status"})
    public Result<RoleVO> addRole(@Valid @RequestBody RoleCreateDTO createDTO) {
        RoleVO role = roleService.addRole(createDTO);
        log.info("新增角色成功，角色 ID={}", role.getRoleId());
        return Result.ok(role);
    }

    /**
     * 修改角色资料或授权，同时提交时检查两项权限
     *
     * @param roleId 角色 ID
     * @param patchDTO 本次提交的资料和授权
     * @return 修改后的角色
     */
    @PatchMapping("/{roleId}")
    @SaCheckPermission(value = {"sys:role:update", "sys:role:grant"}, mode = SaMode.OR)
    @OperationLog(value = OperationType.UPDATE, target = "sys:role", targetId = "#roleId",
            fields = {"roleName", "description", "dataScope", "status", "permissionIds", "menuIds"})
    public Result<RoleVO> updateRole(
            @PathVariable @Pattern(regexp = "[1-9][0-9]{0,18}") @Max(Long.MAX_VALUE) String roleId,
            @Valid @RequestBody RolePatchDTO patchDTO) {
        RoleVO role = roleService.updateRole(Long.valueOf(roleId), patchDTO);
        log.info("修改角色成功，角色 ID={}", roleId);
        return Result.ok(role);
    }

    /**
     * 批量启停角色
     *
     * @param statusDTO 角色 ID 列表及目标状态
     * @return 操作结果
     */
    @PutMapping("/status")
    @SaCheckPermission("sys:role:update")
    @OperationLog(value = OperationType.STATUS, target = "sys:role", targetId = "#statusDTO.ids",
            fields = {"status"})
    public Result<Void> batchUpdateStatus(@Valid @RequestBody BinaryStatusDTO statusDTO) {
        roleService.batchUpdateStatus(statusDTO.getIds(), statusDTO.getStatus());
        log.info("批量修改角色状态成功，数量={}，状态={}", statusDTO.getIds().size(), statusDTO.getStatus());
        return Result.ok(null);
    }

    /**
     * 删除一个或多个角色
     *
     * @param ids 以逗号分隔的角色 ID 列表
     * @return 操作结果
     */
    @DeleteMapping
    @SaCheckPermission("sys:role:delete")
    @OperationLog(value = OperationType.DELETE, target = "sys:role", targetId = "#ids")
    public Result<Void> batchDeleteRoles(
            @RequestParam @Size(min = 1, max = 100) @UniqueElements
            List<@Pattern(regexp = "[1-9][0-9]{0,18}") @Max(Long.MAX_VALUE) String> ids) {
        roleService.batchDeleteRoles(ids.stream().map(Long::valueOf).toList());
        log.info("删除角色成功，数量={}", ids.size());
        return Result.ok(null);
    }
}
