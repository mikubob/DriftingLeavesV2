package xyz.xuan.service.impl;

import com.baomidou.mybatisplus.spring.service.impl.ServiceImpl;
import xyz.xuan.entity.RolePermission;
import xyz.xuan.mapper.RolePermissionMapper;
import xyz.xuan.service.RolePermissionService;
import org.springframework.stereotype.Service;

/**
 * 角色与操作权限关联服务实现
 */
@Service("rolePermissionService")
public class RolePermissionServiceImpl extends ServiceImpl<RolePermissionMapper, RolePermission> implements RolePermissionService {
}
