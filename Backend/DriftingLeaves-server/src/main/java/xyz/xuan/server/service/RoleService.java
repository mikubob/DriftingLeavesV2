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
     * 查询启用账号的已启用角色
     *
     * @param userId 用户 ID
     * @return 角色标识列表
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
     */
    void updateRole(Long roleId, RoleDTO roleDTO);

    /**
     * 设置角色状态
     *
     * @param roleId 角色 ID
     * @param status 1 启用，0 禁用
     */
    void updateRoleStatus(Long roleId, Integer status);

    /**
     * 批量删除角色及关联记录
     *
     * @param roleIds 角色 ID 列表
     */
    void deleteRoles(List<Long> roleIds);

    /**
     * 覆盖角色菜单，空列表清空授权
     *
     * @param roleId  角色 ID
     * @param menuIds 最终保留的菜单 ID 列表
     */
    void setRoleMenus(Long roleId, List<Long> menuIds);

    /**
     * 按实际增减项设置角色权限
     *
     * @param roleId        角色 ID
     * @param permissionIds 最终保留的权限 ID 列表
     */
    void setRolePermissions(Long roleId, List<Long> permissionIds);
}
