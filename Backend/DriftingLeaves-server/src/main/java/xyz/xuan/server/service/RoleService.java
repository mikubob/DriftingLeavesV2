package xyz.xuan.server.service;

import com.baomidou.mybatisplus.spring.service.IService;
import xyz.xuan.common.result.PageResult;
import xyz.xuan.pojo.dto.admin.RoleDTO;
import xyz.xuan.pojo.dto.admin.RoleQueryDTO;
import xyz.xuan.pojo.entity.Role;
import xyz.xuan.pojo.vo.admin.RoleDetailVO;
import xyz.xuan.pojo.vo.admin.RoleVO;

import java.util.List;

/**
 * 角色服务
 */
public interface RoleService extends IService<Role> {

    /**
     * 查询用户的有效角色标识
     *
     * @param userId 用户 ID
     * @return 已启用的角色标识，账号停用时返回空列表
     */
    List<String> getRoleKeysByUserId(Long userId);

    /**
     * 分页查询角色
     *
     * @param roleQueryDTO 分页、关键字和状态
     * @return 角色分页结果
     */
    PageResult<RoleVO> getRolePage(RoleQueryDTO roleQueryDTO);

    /**
     * 查询角色和已分配的菜单、权限
     *
     * @param roleId 角色 ID
     * @return 角色详情
     * @throws BusinessException 角色不存在
     */
    RoleDetailVO getRoleDetail(Long roleId);

    /**
     * 创建默认启用的角色
     *
     * @param roleDTO 角色资料
     * @return 角色 ID
     */
    Long addRole(RoleDTO roleDTO);

    /**
     * 编辑角色，保留状态和授权
     *
     * @param roleId  角色 ID
     * @param roleDTO 角色资料
     * @throws BusinessException 角色不存在
     */
    void updateRole(Long roleId, RoleDTO roleDTO);

    /**
     * 设置角色状态
     *
     * @param roleId 角色 ID
     * @param status 1 启用，0 禁用
     * @throws BusinessException 角色不存在
     */
    void updateRoleStatus(Long roleId, Integer status);

    /**
     * 批量删除角色并解除用户、菜单和动作权限关联
     *
     * @param roleIds 角色 ID 列表
     */
    void deleteRoles(List<Long> roleIds);

    /**
     * 按完整列表增减角色的菜单授权，不影响动作权限
     *
     * @param roleId  角色 ID
     * @param menuIds 完整的菜单 ID 列表，空列表清空菜单授权
     * @throws BusinessException 角色或菜单不存在，或未选择父目录
     */
    void setRoleMenus(Long roleId, List<Long> menuIds);

    /**
     * 根据提交的完整列表授予或撤销动作权限
     *
     * @param roleId        角色 ID
     * @param permissionIds 完整的动作权限 ID 列表，空列表清空动作权限
     * @throws BusinessException 角色或新增的权限不存在
     */
    void setRolePermissions(Long roleId, List<Long> permissionIds);
}
