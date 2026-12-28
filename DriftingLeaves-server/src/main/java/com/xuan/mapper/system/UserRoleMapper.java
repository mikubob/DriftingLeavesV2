package com.xuan.mapper.system;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.xuan.entity.system.SysUserRole;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;

import java.util.List;

/**
 * 账号与角色关联 Mapper。
 */
@Mapper
public interface UserRoleMapper extends BaseMapper<SysUserRole> {

    /**
     * 批量保存账号与角色的关联。
     *
     * @param userId 目标账号 ID
     * @param roleIds 已核对的角色 ID
     */
    void insertUserRoles(@Param("userId") Long userId, @Param("roleIds") List<Long> roleIds);
}
