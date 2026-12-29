package com.xuan.mapper.system;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.xuan.entity.system.SysRole;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;

import java.util.List;
import java.util.Set;

/**
 * 角色及授权关系 Mapper。
 */
@Mapper
public interface RoleMapper extends BaseMapper<SysRole> {

    /**
     * 按账号合并启用的全站角色，判断是否仍有人拥有全部管理恢复权限。
     *
     * @param permissionCodes 恢复权限码集合
     * @return 至少一个启用账号拥有全部权限时为 true
     */
    boolean hasRecoveryAdmin(@Param("permissionCodes") Set<String> permissionCodes);

    /**
     * 只检查配置指定的注册角色，不符合条件就返回空。
     *
     * @param roleCode 配置指定的角色码
     * @param permissionCodes 注册允许关联的前台权限码
     * @return 唯一安全的注册角色 ID，无可用候选时为空
     */
    Long selectRegistrationRole(@Param("roleCode") String roleCode, @Param("permissionCodes") Set<String> permissionCodes);

    /**
     * 在权限启停或解除关联前查询受影响的启用账号。
     *
     * @param permissionIds 发生授权变更的权限 ID 列表
     * @return 受影响的账号 ID 列表
     */
    List<Long> listAffectedUserIds(@Param("permissionIds") List<Long> permissionIds);

    /**
     * 查询所选角色关联的启用账号，包括即将重新启用的角色。
     *
     * @param roleIds 有效授权发生变化的角色 ID 列表
     * @return 去重后的账号 ID 列表
     */
    List<Long> listUserIdsByRoleIds(@Param("roleIds") List<Long> roleIds);
}
