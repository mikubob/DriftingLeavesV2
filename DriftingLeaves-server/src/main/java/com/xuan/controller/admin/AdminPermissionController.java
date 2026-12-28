package com.xuan.controller.admin;

import cn.dev33.satoken.annotation.SaCheckPermission;
import com.xuan.annotation.OperationLog;
import com.xuan.dto.BatchIdsDTO;
import com.xuan.dto.BinaryStatusDTO;
import com.xuan.dto.system.PermissionCreateDTO;
import com.xuan.dto.system.PermissionQueryDTO;
import com.xuan.dto.system.PermissionUpdateDTO;
import com.xuan.enumeration.OperationType;
import com.xuan.result.Result;
import com.xuan.service.system.IPermissionService;
import com.xuan.vo.system.PermissionVO;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Size;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.ModelAttribute;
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
 * 管理端权限字典接口
 */
@Slf4j
@RestController
@RequestMapping("/admin/permissions")
@RequiredArgsConstructor
public class AdminPermissionController {

    private final IPermissionService permissionService;

    /**
     * 查询后台权限字典
     *
     * @param permissionQueryDTO 权限筛选参数
     * @return 权限列表
     */
    @GetMapping
    @SaCheckPermission("sys:permission:query")
    public Result<List<PermissionVO>> listPermissions(@Valid @ModelAttribute PermissionQueryDTO permissionQueryDTO) {
        log.debug("查询后台权限字典，权限 ID={}，状态={}", permissionQueryDTO.getId(), permissionQueryDTO.getStatus());
        return Result.ok(permissionService.listPermissions(permissionQueryDTO));
    }

    /**
     * 新增权限
     *
     * @param permissionCreateDTO 新增权限参数
     * @return 新增的权限
     */
    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    @SaCheckPermission("sys:permission:create")
    @OperationLog(value = OperationType.CREATE, target = "sys:permission", targetId = "#result.data.permissionId",
            fieldsKey = "createDTO",
            fields = {"permissionCode", "permissionName", "module", "description", "status"})
    public Result<PermissionVO> addPermission(@Valid @RequestBody PermissionCreateDTO permissionCreateDTO) {
        PermissionVO permission = permissionService.addPermission(permissionCreateDTO);
        log.info("新增权限成功，权限 ID={}", permission.getPermissionId());
        return Result.ok(permission);
    }

    /**
     * 修改权限资料及状态
     *
     * @param permissionId 权限 ID
     * @param permissionUpdateDTO 权限资料
     * @return 修改后的权限
     */
    @PutMapping("/{permissionId}")
    @SaCheckPermission("sys:permission:update")
    @OperationLog(value = OperationType.UPDATE, target = "sys:permission", targetId = "#permissionId",
            fieldsKey = "updateDTO",
            fields = {"permissionName", "module", "description", "status"})
    public Result<PermissionVO> updatePermission(
            @PathVariable Long permissionId,
            @Valid @RequestBody PermissionUpdateDTO permissionUpdateDTO) {
        PermissionVO permission = permissionService.updatePermission(permissionId, permissionUpdateDTO);
        log.info("修改权限成功，权限 ID={}", permissionId);
        return Result.ok(permission);
    }

    /**
     * 批量启停权限
     *
     * @param permissionStatusDTO 权限 ID 列表及目标状态
     * @return 操作结果
     */
    @PutMapping("/status")
    @SaCheckPermission("sys:permission:update")
    @OperationLog(value = OperationType.STATUS, target = "sys:permission", targetId = "#permissionStatusDTO.ids",
            fieldsKey = "statusDTO", fields = {"status"})
    public Result<Void> batchUpdatePermissionStatus(@Valid @RequestBody BinaryStatusDTO permissionStatusDTO) {
        permissionService.batchUpdatePermissionStatus(permissionStatusDTO.getIds(), permissionStatusDTO.getStatus());
        log.info("批量修改权限状态成功，数量={}，状态={}", permissionStatusDTO.getIds().size(), permissionStatusDTO.getStatus());
        return Result.ok(null);
    }

    /**
     * 删除一个或多个权限
     *
     * @param permissionIds 以逗号分隔的权限 ID 列表
     * @return 操作结果
     */
    @DeleteMapping
    @SaCheckPermission("sys:permission:delete")
    @OperationLog(value = OperationType.DELETE, target = "sys:permission", targetId = "#permissionIds")
    public Result<Void> batchDeletePermissions(
            @RequestParam("ids") @Size(min = 1, max = BatchIdsDTO.MAX_IDS) List<Long> permissionIds) {
        permissionService.batchDeletePermissions(permissionIds);
        log.info("删除权限成功，数量={}", permissionIds.size());
        return Result.ok(null);
    }
}
