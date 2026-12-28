package com.xuan.mapper.system;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.xuan.entity.system.SysRole;
import com.xuan.security.model.GrantRow;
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
     * 查询整批修改后，每个启用账号通过 ALL 角色还拥有哪些管理权限。
     *
     * @param permissionCodes 管理恢复必需的权限码
     * @return 按账号去重后的管理权限
     */
    List<GrantRow> listRecoveryGrants(@Param("permissionCodes") Set<String> permissionCodes);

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
