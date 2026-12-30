package xyz.xuan.server.service.impl;

import com.baomidou.mybatisplus.spring.service.impl.ServiceImpl;
import xyz.xuan.pojo.entity.RolePermission;
import xyz.xuan.server.mapper.RolePermissionMapper;
import xyz.xuan.server.service.RolePermissionService;
import org.springframework.stereotype.Service;

/**
 * 角色与操作权限关联服务实现
 */
@Service("rolePermissionService")
public class RolePermissionServiceImpl extends ServiceImpl<RolePermissionMapper, RolePermission> implements RolePermissionService {
}
