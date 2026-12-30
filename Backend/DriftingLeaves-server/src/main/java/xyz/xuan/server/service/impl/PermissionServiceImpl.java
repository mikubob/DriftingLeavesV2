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

    /**
     * 合并用户各角色授予的有效权限
     *
     * @param userId 用户 ID
     * @return 去重后的权限码列表，账号停用时返回空列表
     */
    @Override
    public List<String> getPermissionKeysByUserId(Long userId) {
        return baseMapper.selectPermissionKeysByUserId(userId);
    }
}
