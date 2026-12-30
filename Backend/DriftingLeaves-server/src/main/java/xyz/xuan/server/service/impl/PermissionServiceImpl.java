package xyz.xuan.server.service.impl;

import com.baomidou.mybatisplus.spring.service.impl.ServiceImpl;
import xyz.xuan.pojo.entity.Permission;
import xyz.xuan.server.mapper.PermissionMapper;
import xyz.xuan.server.service.PermissionService;
import org.springframework.stereotype.Service;

import java.util.List;

/**
 * 操作权限服务实现
 */
@Service("permissionService")
public class PermissionServiceImpl extends ServiceImpl<PermissionMapper, Permission> implements PermissionService {

    /** {@inheritDoc} */
    @Override
    public List<String> getPermissionListByUserId(Long userId) {
        return baseMapper.selectPermissionKeysByUserId(userId);
    }
}
