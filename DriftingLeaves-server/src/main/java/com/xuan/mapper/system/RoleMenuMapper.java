package com.xuan.mapper.system;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.xuan.entity.system.SysRoleMenu;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;

import java.util.List;

/**
 * 角色与菜单关联 Mapper。
 */
@Mapper
public interface RoleMenuMapper extends BaseMapper<SysRoleMenu> {

    /**
     * 一次写入角色的完整菜单集合。
     *
     * @param roleId 角色 ID
     * @param menuIds 已校验的菜单 ID 列表
     */
    void insertRoleMenus(@Param("roleId") Long roleId, @Param("menuIds") List<Long> menuIds);
}
