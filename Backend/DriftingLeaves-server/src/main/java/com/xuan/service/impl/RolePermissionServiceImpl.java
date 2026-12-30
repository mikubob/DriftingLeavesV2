package com.xuan.service.impl;

import com.baomidou.mybatisplus.spring.service.impl.ServiceImpl;
import com.xuan.entity.RolePermission;
import com.xuan.mapper.RolePermissionMapper;
import com.xuan.service.RolePermissionService;
import org.springframework.stereotype.Service;

/**
 * 角色与操作权限关联服务实现
 */
@Service("rolePermissionService")
public class RolePermissionServiceImpl extends ServiceImpl<RolePermissionMapper, RolePermission> implements RolePermissionService {
}
