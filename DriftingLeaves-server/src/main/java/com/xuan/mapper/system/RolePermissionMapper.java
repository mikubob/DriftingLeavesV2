package com.xuan.mapper.system;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.xuan.entity.system.SysRolePermission;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;

import java.util.List;

/**
 * 角色与权限关联 Mapper。
 */
@Mapper
public interface RolePermissionMapper extends BaseMapper<SysRolePermission> {

    /**
     * 一次写入角色的完整权限集合。
     *
     * @param roleId 角色 ID
     * @param permissionIds 已校验的权限 ID 列表
     */
    void insertRolePermissions(@Param("roleId") Long roleId, @Param("permissionIds") List<Long> permissionIds);
}
