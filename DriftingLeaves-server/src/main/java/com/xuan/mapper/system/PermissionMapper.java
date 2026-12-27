package com.xuan.mapper.system;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.xuan.entity.system.SysPermission;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;

import java.util.List;

/**
 * 权限字典 Mapper。
 */
@Mapper
public interface PermissionMapper extends BaseMapper<SysPermission> {

    /**
     * 按主键顺序锁定整批权限，供服务核对权限码和原状态。
     *
     * @param ids 所选权限 ID 列表
     * @return 实际存在的权限
     */
    List<SysPermission> selectForUpdate(@Param("ids") List<Long> ids);
}
