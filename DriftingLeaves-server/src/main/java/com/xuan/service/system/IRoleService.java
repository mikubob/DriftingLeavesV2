package com.xuan.service.system;

import com.xuan.dto.system.RoleCreateDTO;
import com.xuan.dto.system.RolePatchDTO;
import com.xuan.dto.system.RoleQueryDTO;
import com.xuan.vo.system.RoleSummaryVO;
import com.xuan.vo.system.RoleVO;

import java.util.List;

/**
 * 角色与授权服务接口。
 */
public interface IRoleService {

    /**
     * 查询后台角色。
     *
     * @param roleQueryDTO 角色筛选参数
     * @return 按 ID 升序排列的角色摘要列表
     */
    List<RoleSummaryVO> listRoles(RoleQueryDTO roleQueryDTO);

    /**
     * 查询单个角色及其授权。
     *
     * @param roleId 角色 ID
     * @return 角色详情
     */
    RoleVO getRoleById(Long roleId);

    /**
     * 在注册事务里检查配置指定的角色，后台新增账号不使用它。
     *
     * @return 安全的候选角色 ID，未配置或校验不通过时为空
     */
    Long selectRegistrationRole();

    /**
     * 新增角色，不自动授权。
     *
     * @param roleCreateDTO 新增角色参数
     * @return 新增的角色
     */
    RoleVO addRole(RoleCreateDTO roleCreateDTO);

    /**
     * 修改角色资料或授权。权限和菜单要一起提交，两组都省略时保留原授权。
     *
     * @param roleId 角色 ID
     * @param rolePatchDTO 本次提交的资料和授权
     * @return 修改后的角色
     */
    RoleVO updateRole(Long roleId, RolePatchDTO rolePatchDTO);

    /**
     * 批量启停角色，保留原有权限和菜单。停用后仍须有账号能管理系统。
     * 只在提交成功后注销受角色状态变化影响的账号。
     *
     * @param roleIds 非空且互不重复的角色 ID 列表
     * @param status 目标状态，0 停用、1 启用
     */
    void batchUpdateRoleStatus(List<Long> roleIds, Integer status);

    /**
     * 删除角色并解除关联，保留账号、权限和菜单。
     *
     * @param roleIds 互不重复的角色 ID，任一目标缺失时整批回滚
     */
    void batchDeleteRoles(List<Long> roleIds);
}
