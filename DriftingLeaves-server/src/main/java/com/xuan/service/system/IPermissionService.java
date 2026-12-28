package com.xuan.service.system;

import com.xuan.dto.system.PermissionCreateDTO;
import com.xuan.dto.system.PermissionQueryDTO;
import com.xuan.dto.system.PermissionUpdateDTO;
import com.xuan.vo.system.PermissionVO;

import java.util.List;

/**
 * 权限字典服务接口。
 */
public interface IPermissionService {

    /**
     * 查询后台权限字典。
     *
     * @param permissionQueryDTO 权限筛选参数
     * @return 按 ID 升序排列的权限列表
     */
    List<PermissionVO> listPermissions(PermissionQueryDTO permissionQueryDTO);

    /**
     * 新增权限，不自动授权。
     *
     * @param permissionCreateDTO 新增权限参数
     * @return 新增的权限
     */
    PermissionVO addPermission(PermissionCreateDTO permissionCreateDTO);

    /**
     * 修改权限资料及状态。
     *
     * @param permissionId 权限 ID
     * @param permissionUpdateDTO 权限资料
     * @return 修改后的权限
     */
    PermissionVO updatePermission(Long permissionId, PermissionUpdateDTO permissionUpdateDTO);

    /**
     * 批量启停权限，停用时保留角色关联。若停用后无人能管理系统，整批回滚。
     * 提交成功后注销受权限状态变化影响的账号。
     *
     * @param permissionIds 非空且互不重复的权限 ID 列表
     * @param status 目标状态，0 停用、1 启用
     */
    void batchUpdatePermissionStatus(List<Long> permissionIds, Integer status);

    /**
     * 删除未受保护的权限及角色关联。
     *
     * @param permissionIds 互不重复的权限 ID，任一目标缺失时整批回滚
     */
    void batchDeletePermissions(List<Long> permissionIds);
}
