package com.xuan.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.xuan.entity.SysRole;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;

import java.util.List;

/**
 * 角色及授权关系 Mapper。
 */
@Mapper
public interface RoleMapper extends BaseMapper<SysRole> {

    /**
     * 锁定管理员角色，同一时刻只允许一个事务调整受保护的授权。
     *
     * @return 管理员角色 ID
     */
    Long lockAdminRole();

    /**
     * 查找仍具有全部数据范围的有效管理员。
     *
     * @param roleId 管理员角色 ID
     * @return 一个启用的管理员账号 ID，无匹配时为空
     */
    Long selectActiveAdminForUpdate(@Param("roleId") Long roleId);

    /**
     * 读取指定角色直接获授且仍启用的权限。
     *
     * @param roleId 角色 ID
     * @return 有效权限码
     */
    List<String> selectPermissionCodesForUpdate(@Param("roleId") Long roleId);

    /**
     * 在权限启停或解除关联前查询受影响的启用账号。
     *
     * @param ids 发生授权变更的权限 ID 列表
     * @return 受影响的账号 ID 列表
     */
    List<Long> listAffectedUserIds(@Param("ids") List<Long> ids);

    /**
     * 清除所有角色对所选权限的授权。
     *
     * @param ids 待删除的权限 ID 列表
     */
    void deletePermissionRelations(@Param("ids") List<Long> ids);

    /**
     * 清除所有角色对所选叶子菜单的关联，保留独立操作权限。
     *
     * @param ids 待删除的菜单 ID 列表
     */
    void deleteMenuRelations(@Param("ids") List<Long> ids);
}
