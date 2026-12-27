package com.xuan.service.system;

import com.baomidou.mybatisplus.spring.service.IService;
import com.xuan.dto.system.PermissionCreateDTO;
import com.xuan.dto.system.PermissionQueryDTO;
import com.xuan.dto.system.PermissionUpdateDTO;
import com.xuan.entity.system.SysPermission;
import com.xuan.vo.system.PermissionVO;

import java.util.List;

/**
 * 权限字典服务接口。
 */
public interface IPermissionService extends IService<SysPermission> {

    /**
     * 查询后台权限字典。
     *
     * @param queryDTO 权限筛选参数
     * @return 按 ID 升序排列的权限列表
     */
    List<PermissionVO> listPermissions(PermissionQueryDTO queryDTO);

    /**
     * 新增权限，不自动授权。
     *
     * @param createDTO 新增权限参数
     * @return 新增的权限
     */
    PermissionVO addPermission(PermissionCreateDTO createDTO);

    /**
     * 修改权限资料及状态。
     *
     * @param permissionId 权限 ID
     * @param updateDTO 权限资料
     * @return 修改后的权限
     */
    PermissionVO updatePermission(Long permissionId, PermissionUpdateDTO updateDTO);

    /**
     * 批量启停权限。
     *
     * @param ids 权限 ID 列表
     * @param status 目标状态，0 停用、1 启用
     */
    void batchUpdateStatus(List<Long> ids, Integer status);

    /**
     * 删除未受保护的权限及角色关联。
     *
     * @param ids 权限 ID 列表
     */
    void batchDeletePermissions(List<Long> ids);
}
