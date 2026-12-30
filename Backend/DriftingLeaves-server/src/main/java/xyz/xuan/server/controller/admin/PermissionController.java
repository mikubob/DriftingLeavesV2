package xyz.xuan.server.controller.admin;

import cn.dev33.satoken.SaManager;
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
import xyz.xuan.common.result.PageResult;
import xyz.xuan.common.result.ResponseResult;
import xyz.xuan.pojo.dto.admin.PermissionDTO;
import xyz.xuan.pojo.dto.admin.PermissionDeleteDTO;
import xyz.xuan.pojo.dto.admin.PermissionQueryDTO;
import xyz.xuan.pojo.dto.admin.PermissionStatusDTO;
import xyz.xuan.pojo.vo.admin.PermissionVO;
import xyz.xuan.server.annotation.LogOperation;
import xyz.xuan.server.service.PermissionService;

/**
 * 后台权限管理接口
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
    public ResponseResult<PageResult<PermissionVO>> getPermissionPage(@Valid PermissionQueryDTO permissionQueryDTO) {
        if (permissionQueryDTO.hasFilters()) {
            SaManager.getStpLogic("admin").checkPermission("system:permission:search");
        } else {
            SaManager.getStpLogic("admin").checkPermission("system:permission:list");
        }
        return ResponseResult.ok(permissionService.getPermissionPage(permissionQueryDTO));
    }

    /**
     * 查询权限详情
     *
     * @param id 权限 ID
     * @return 权限详情
     */
    @GetMapping("/{id}")
    @SaCheckPermission(type = "admin", value = "system:permission:details")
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
    @SaCheckPermission(type = "admin", value = "system:permission:add")
    @LogOperation(action = "新增", targetType = "权限")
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
    @SaCheckPermission(type = "admin", value = "system:permission:update")
    @LogOperation(action = "编辑", targetType = "权限")
    public ResponseResult<Void> updatePermission(@PathVariable @Positive Long id,
                                                 @Valid @RequestBody PermissionDTO permissionDTO) {
        permissionService.updatePermission(id, permissionDTO);
        return ResponseResult.ok();
    }

    /**
     * 启用或停用权限
     *
     * @param id                  权限 ID
     * @param permissionStatusDTO 启停参数
     * @return 启停结果
     */
    @PutMapping("/{id}/status")
    @SaCheckPermission(type = "admin", value = "system:permission:status:update")
    @LogOperation(action = "启停", targetType = "权限")
    public ResponseResult<Void> updatePermissionStatus(@PathVariable @Positive Long id,
                                                       @Valid @RequestBody PermissionStatusDTO permissionStatusDTO) {
        permissionService.updatePermissionStatus(id, permissionStatusDTO.getStatus());
        return ResponseResult.ok();
    }

    /**
     * 批量删除权限
     *
     * @param permissionDeleteDTO 待删除的权限 ID 列表
     * @return 删除结果
     */
    @DeleteMapping
    @SaCheckPermission(type = "admin", value = "system:permission:delete")
    @LogOperation(action = "删除", targetType = "权限")
    public ResponseResult<Void> deletePermissions(@Valid @RequestBody PermissionDeleteDTO permissionDeleteDTO) {
        permissionService.deletePermissions(permissionDeleteDTO.getIds());
        return ResponseResult.ok();
    }
}
