package com.xuan.mapper.system;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.xuan.entity.system.SysPermission;
import org.apache.ibatis.annotations.Mapper;

/**
 * 权限字典 Mapper。
 */
@Mapper
public interface PermissionMapper extends BaseMapper<SysPermission> {
}
