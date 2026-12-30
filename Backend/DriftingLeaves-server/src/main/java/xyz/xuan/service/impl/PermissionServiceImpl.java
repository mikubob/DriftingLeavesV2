package xyz.xuan.service.impl;

import com.baomidou.mybatisplus.spring.service.impl.ServiceImpl;
import xyz.xuan.entity.Permission;
import xyz.xuan.mapper.PermissionMapper;
import xyz.xuan.service.PermissionService;
import org.springframework.stereotype.Service;

/**
 * 操作权限服务实现
 */
@Service("permissionService")
public class PermissionServiceImpl extends ServiceImpl<PermissionMapper, Permission> implements PermissionService {
}
