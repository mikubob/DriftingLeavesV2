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
     * 按主键顺序锁定管理恢复所需的权限。
     *
     * @param codes 管理恢复必需的权限码
     * @return 字典中实际存在的必需权限码，含已停用项
     */
    List<String> lockRecoveryPermissions(@Param("codes") Set<String> codes);

    /**
     * 查询整批修改后，每个启用账号通过 ALL 角色还拥有哪些管理权限。
     *
     * @param codes 管理恢复必需的权限码
     * @return 按账号和角色列出的权限，同一权限可能出现多次
     */
    List<GrantRow> listRecoveryGrantsForUpdate(@Param("codes") Set<String> codes);

    /**
     * 只检查配置指定的注册角色，不符合条件就返回空。
     *
     * @param roleCode 配置指定的角色码
     * @param codes 注册允许关联的前台权限码
     * @return 唯一安全的注册角色 ID，无可用候选时为空
     */
    Long selectRegistrationRoleForUpdate(@Param("roleCode") String roleCode, @Param("codes") Set<String> codes);

    /**
     * 在权限启停或解除关联前查询受影响的启用账号。
     *
     * @param ids 发生授权变更的权限 ID 列表
     * @return 受影响的账号 ID 列表
     */
    List<Long> listAffectedUserIds(@Param("ids") List<Long> ids);

    /**
     * 锁定管理所需的权限后，再按角色 ID 从小到大锁定选中的角色。
     *
     * @param ids 角色 ID 列表
     * @return 实际存在的角色及其原状态和范围
     */
    List<SysRole> selectForUpdate(@Param("ids") List<Long> ids);

    /**
     * 查询所选角色关联的启用账号，包括即将重新启用的角色。
     *
     * @param ids 有效授权发生变化的角色 ID 列表
     * @return 去重后的账号 ID 列表
     */
    List<Long> listUserIdsByRoleIds(@Param("ids") List<Long> ids);
}
