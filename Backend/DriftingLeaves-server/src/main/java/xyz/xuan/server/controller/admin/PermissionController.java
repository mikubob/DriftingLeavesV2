package xyz.xuan.server.controller.admin;

import cn.dev33.satoken.annotation.SaCheckPermission;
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
import xyz.xuan.pojo.dto.admin.PermissionDTO;
import xyz.xuan.pojo.dto.admin.PermissionQueryDTO;
import xyz.xuan.pojo.dto.admin.StatusDTO;
import xyz.xuan.pojo.enums.OperationType;
import xyz.xuan.pojo.vo.admin.PermissionVO;
import xyz.xuan.server.annotation.LogOperation;
import xyz.xuan.server.service.PermissionService;

/**
 * 后台动作权限管理接口
 */
@RestController
@RequestMapping("/admin/permissions")
@RequiredArgsConstructor
public class PermissionController {

    private final PermissionService permissionService;

    /**
     * 分页查询或搜索动作权限
     *
     * @param permissionQueryDTO 分页和权限筛选条件
     * @return 权限分页结果
     */
    @GetMapping
    @SaCheckPermission(type = AuthConstants.ADMIN_LOGIN_TYPE, value = "system:permission:list")
    public ResponseResult<PageResult<PermissionVO>> getPermissionPage(@Valid PermissionQueryDTO permissionQueryDTO) {
        return ResponseResult.ok(permissionService.getPermissionPage(permissionQueryDTO));
    }

    /**
     * 查询权限详情
     *
     * @param id 权限 ID
     * @return 权限详情
     */
    @GetMapping("/{id}")
    @SaCheckPermission(type = AuthConstants.ADMIN_LOGIN_TYPE, value = "system:permission:details")
    public ResponseResult<PermissionVO> getPermissionDetail(@PathVariable @Positive Long id) {
        PermissionVO permission = permissionService.getPermissionDetail(id);
        return ResponseResult.ok(permission);
    }

    /**
     * 新增权限
     *
     * @param permissionDTO 权限资料
     * @return 新增权限的 ID
     */
    @PostMapping
    @SaCheckPermission(type = AuthConstants.ADMIN_LOGIN_TYPE, value = "system:permission:add")
    @LogOperation(action = OperationType.ADD, targetType = "权限")
    public ResponseResult<Long> addPermission(@Valid @RequestBody PermissionDTO permissionDTO) {
        Long permissionId = permissionService.addPermission(permissionDTO);
        return ResponseResult.ok(permissionId);
    }

    /**
     * 编辑权限资料
     *
     * @param id            权限 ID
     * @param permissionDTO 权限资料
     * @return 编辑结果
     */
    @PutMapping("/{id}")
    @SaCheckPermission(type = AuthConstants.ADMIN_LOGIN_TYPE, value = "system:permission:update")
    @LogOperation(action = OperationType.UPDATE, targetType = "权限")
    public ResponseResult<Void> updatePermission(@PathVariable @Positive Long id,
                                                 @Valid @RequestBody PermissionDTO permissionDTO) {
        permissionService.updatePermission(id, permissionDTO);
        return ResponseResult.ok();
    }

    /**
     * 启用或停用权限
     *
     * @param id        权限 ID
     * @param statusDTO 启停参数
     * @return 启停结果
     */
    @PutMapping("/{id}/status")
    @SaCheckPermission(type = AuthConstants.ADMIN_LOGIN_TYPE, value = "system:permission:status:update")
    @LogOperation(action = OperationType.STATUS, targetType = "权限")
    public ResponseResult<Void> updatePermissionStatus(@PathVariable @Positive Long id,
                                                       @Valid @RequestBody StatusDTO statusDTO) {
        permissionService.updatePermissionStatus(id, statusDTO.getStatus());
        return ResponseResult.ok();
    }

    /**
     * 批量删除权限
     *
     * @param batchIdDTO 待删除的权限 ID 列表
     * @return 删除结果
     */
    @DeleteMapping
    @SaCheckPermission(type = AuthConstants.ADMIN_LOGIN_TYPE, value = "system:permission:delete")
    @LogOperation(action = OperationType.DELETE, targetType = "权限")
    public ResponseResult<Void> deletePermissions(@Valid @RequestBody BatchIdDTO batchIdDTO) {
        permissionService.deletePermissions(batchIdDTO.getIds());
        return ResponseResult.ok();
    }
}
