package com.xuan.service.impl;

import com.baomidou.mybatisplus.spring.service.impl.ServiceImpl;
import com.xuan.entity.Permission;
import com.xuan.mapper.PermissionMapper;
import com.xuan.service.PermissionService;
import org.springframework.stereotype.Service;

/**
 * 操作权限服务实现
 */
@Service("permissionService")
public class PermissionServiceImpl extends ServiceImpl<PermissionMapper, Permission> implements PermissionService {
}
